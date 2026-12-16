package com.benhvien.htttbenhvien.catalog;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CatalogImages {
    private final Path uploads;
    private final Path legacy;

    CatalogImages(@Value("${hospital.catalog.uploads:.local/catalog-images}") String uploads,
                  @Value("${hospital.catalog.legacy-images:../../HTTTBenhVien/HTTTBenhVien/wwwroot}") String legacy) {
        this.uploads = Path.of(uploads).toAbsolutePath().normalize();
        this.legacy = Path.of(legacy).toAbsolutePath().normalize();
    }

    String save(Catalog catalog, MultipartFile file) {
        String folder=catalog==Catalog.EMPLOYEE?"imagedoctor":"medicine";
        String name=saveImage(folder,file);
        return catalog==Catalog.EMPLOYEE?name:"/assets/img/medicine/"+name;
    }

    public String saveEmployeeAvatar(MultipartFile file) {
        return save(Catalog.EMPLOYEE, file);
    }

    public String saveArticleThumbnail(MultipartFile file) {
        return "/assets/img/articles/"+saveImage("articles",file);
    }

    private String saveImage(String folder,MultipartFile file) {
        if (file.getSize() > 5 * 1024 * 1024) throw new IllegalArgumentException("Ảnh vượt quá 5 MB.");
        String name = UUID.randomUUID() + ".png";
        Path target = uploads.resolve(folder).resolve(name);
        try (var input = file.getInputStream(); var stream = ImageIO.createImageInputStream(input)) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("Vui lòng chọn ảnh PNG, JPEG hoặc GIF.");
            var reader = readers.next();
            BufferedImage image;
            try {
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!java.util.Set.of("png", "jpeg", "gif").contains(format))
                    throw new IllegalArgumentException("Vui lòng chọn ảnh PNG, JPEG hoặc GIF.");
                reader.setInput(stream);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > 16000000)
                    throw new IllegalArgumentException("Kích thước ảnh vượt quá 16 triệu điểm ảnh.");
                image = reader.read(0);
            } finally { reader.dispose(); }
            Files.createDirectories(target.getParent());
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) {
                        try { Files.deleteIfExists(target); }
                        catch (IOException ex) { org.slf4j.LoggerFactory.getLogger(CatalogImages.class).warn("Không thể dọn ảnh {}", target, ex); }
                    }
                }
            });
            if (!ImageIO.write(image, "png", target.toFile())) throw new IOException("PNG writer unavailable");
            return name;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Không thể đọc hoặc lưu ảnh.", ex);
        }
    }

    FileSystemResource read(Catalog catalog, String stored) {
        if (stored == null || stored.isBlank()) throw missing();
        String folder = catalog == Catalog.EMPLOYEE ? "imagedoctor" : "medicine";
        String prefix = "/assets/img/" + folder + "/";
        String value = stored.replace('\\', '/');
        if (!value.startsWith("/")) value = prefix + value;
        boolean oldMedicine = catalog == Catalog.MEDICINE && value.startsWith("/med/");
        if (!value.startsWith(prefix) && !oldMedicine) throw missing();
        String name = value.substring(oldMedicine ? 5 : prefix.length());
        if (name.contains("/") || name.contains(":") || !name.toLowerCase(Locale.ROOT).matches(".+\\.(png|jpe?g|gif|webp)")) throw missing();
        Path local = uploads.resolve(folder).resolve(name);
        if (!oldMedicine && Files.isRegularFile(local)) return new FileSystemResource(local);
        Path original = legacy.resolve(value.substring(1)).normalize();
        if (!original.startsWith(legacy) || !Files.isRegularFile(original)) throw missing();
        return new FileSystemResource(original);
    }

    private static ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND); }
}
