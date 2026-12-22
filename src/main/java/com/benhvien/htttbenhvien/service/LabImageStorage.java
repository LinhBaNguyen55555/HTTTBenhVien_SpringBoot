package com.benhvien.htttbenhvien.service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LabImageStorage {
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Map<String, String> EXT_MEDIA = Map.of(
        "jpg", "image/jpeg",
        "jpeg", "image/jpeg",
        "png", "image/png",
        "webp", "image/webp",
        "gif", "image/gif",
        "avif", "image/avif"
    );
    private final Path root;

    public LabImageStorage(@Value("${hospital.lab-upload-dir:.local/uploads/lab-results}") String uploadDir) {
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
    }

    public record StoredImage(Resource resource, MediaType mediaType) {}

    static boolean validName(String filename) {
        return filename != null && filename.matches("lab-[a-f0-9]{8}(-[a-f0-9]{4}){3}-[a-f0-9]{12}[.](jpg|jpeg|png|gif|webp|avif)");
    }

    // Submitted links may retain existing uploads, but only the server can create a new private link.
    public String combine(String submitted, String previous, List<MultipartFile> files) {
        var links = new ArrayList<>(ResultImageLinks.read(submitted));
        if (submitted != null && !submitted.isBlank() && links.isEmpty()) {
            throw new IllegalArgumentException("Đường dẫn hình ảnh kết quả không hợp lệ.");
        }
        var original = ResultImageLinks.read(previous);
        for (String link : links) {
            if (link.startsWith("/lab-results/") && !original.contains(link)) {
                throw new IllegalArgumentException("Ảnh không thuộc phiếu này. Vui lòng tải ảnh trực tiếp.");
            }
        }
        if (files != null) {
            for (MultipartFile file : files) {
                String saved = store(file);
                if (saved != null) links.add(saved);
            }
        }
        return ResultImageLinks.format(links);
    }

    private String store(MultipartFile file) {
        if (file == null || file.isEmpty()) return null;
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("Kích thước ảnh vượt quá giới hạn 5MB.");
        }
        String original = Objects.toString(file.getOriginalFilename(), "");
        int dot = original.lastIndexOf('.');
        String ext = dot >= 0 ? original.substring(dot + 1).toLowerCase(Locale.ROOT).strip() : "";
        if (!EXT_MEDIA.containsKey(ext)) {
            throw new IllegalArgumentException("Chỉ hỗ trợ tải lên file ảnh JPG, PNG, WEBP, GIF hoặc AVIF.");
        }
        try {
            byte[] header = new byte[16];
            int read;
            try (InputStream in = file.getInputStream()) {
                read = in.read(header);
            }
            if (!looksLikeImage(ext, header, read)) {
                throw new IllegalArgumentException("Nội dung file không phải hình ảnh hợp lệ.");
            }
            Files.createDirectories(root);
            String filename = "lab-" + UUID.randomUUID() + "." + ext;
            Path target = root.resolve(filename).normalize();
            if (!target.startsWith(root)) {
                throw new IllegalArgumentException("Tên file không hợp lệ.");
            }
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target);
            }
            return "/lab-results/" + filename;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Không thể lưu hình ảnh kết quả. Vui lòng thử lại.");
        }
    }

    public StoredImage load(String filename) {
        if (!validName(filename)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        Path file = root.resolve(filename).normalize();
        if (!file.startsWith(root) || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        int dot = filename.lastIndexOf('.');
        String ext = dot >= 0 ? filename.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        String mime = EXT_MEDIA.get(ext);
        if (mime == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return new StoredImage(new FileSystemResource(file), MediaType.parseMediaType(mime));
    }

    private static boolean looksLikeImage(String ext, byte[] h, int len) {
        if (len < 4) return false;
        return switch (ext) {
            case "png" -> len >= 8 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
            case "jpg", "jpeg" -> (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
            case "gif" -> h[0] == 'G' && h[1] == 'I' && h[2] == 'F' && h[3] == '8';
            case "webp" -> len >= 12 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                    && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P';
            case "avif" -> len >= 12 && h[4] == 'f' && h[5] == 't' && h[6] == 'y' && h[7] == 'p';
            default -> false;
        };
    }
}
