package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.ProfileUpdateRequest;
import com.benhvien.htttbenhvien.entity.Patient;
import com.benhvien.htttbenhvien.repository.PatientProfileRepository;
import com.benhvien.htttbenhvien.validation.InputRules;
import java.io.IOException;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

@Service
public class PatientProfileEditor {
    private final Path directory;
    private final PatientProfileRepository profiles;

    public PatientProfileEditor(PatientProfileRepository profiles, @Value("${hospital.patient-avatars:.local/patient-avatars}") Path directory) {
        this.profiles = profiles;
        this.directory = directory.toAbsolutePath().normalize();
    }

    public Path avatar(String name) {
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\") || name.contains(":")) return null;
        Path file = directory.resolve(name).normalize();
        return file.startsWith(directory) && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) ? file : null;
    }

    @Transactional(rollbackFor=IOException.class)
    public void update(int owner, ProfileUpdateRequest input, MultipartFile photo) throws IOException {
        String fullName = input.fullName();
        LocalDate dob = InputRules.birthDate(input.dob());
        boolean gender = input.gender();
        if (fullName == null || fullName.isBlank()) throw new IllegalArgumentException("Vui lòng nhập Họ và tên.");
        String email = InputRules.optionalEmail(input.email());
        String citizen = field(input.citizenId(),20);
        String insurance = field(input.bhytCode(),20);
        if (citizen != null || insurance != null) {
            if (profiles.identifiersInUse(owner, citizen, insurance))
                throw new IllegalArgumentException("CCCD/CMND hoặc mã thẻ BHYT đã được sử dụng.");
        }
        Patient p = profiles.find(owner);
        if (citizen != null) p.setCitizenId(citizen);
        if (insurance != null) p.setBhytCode(insurance);
        p.setFullName(field(fullName,100)); p.setDateOfBirth(dob); p.setGender(gender);
        if (input.email() != null) p.setEmail(email);
        if (input.address() != null) p.setAddress(field(input.address(),255));
        if (input.occupation() != null) p.setOccupation(field(input.occupation(),200));
        if (input.workplaceOrSchool() != null) p.setWorkplaceOrSchool(field(input.workplaceOrSchool(),500));
        if (input.personalMedicalHistory() != null) p.setPersonalMedicalHistory(input.personalMedicalHistory());
        if (photo != null && !photo.isEmpty()) p.setAvatarUrl(savePhoto(owner,photo));
    }

    private static String field(String value,int limit) {
        if (value != null && value.length()>limit) throw new IllegalArgumentException("Thông tin vượt quá độ dài cho phép.");
        return value == null || value.isBlank() ? null : value.strip();
    }

    String savePhoto(int id, MultipartFile photo) throws IOException {
        if (photo.getSize() > 8_000_000) throw new IllegalArgumentException("Vui lòng chọn ảnh dưới 8 MB.");
        try (var stream = photo.getInputStream(); var input = ImageIO.createImageInputStream(stream)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("Vui lòng chọn ảnh PNG hoặc JPEG.");
            var reader = readers.next();
            try {
                reader.setInput(input);
                String format = reader.getFormatName().toLowerCase(Locale.ROOT);
                if (!Set.of("png","jpeg","jpg").contains(format) || (long) reader.getWidth(0)*reader.getHeight(0)>16_000_000)
                    throw new IllegalArgumentException("Vui lòng chọn ảnh PNG hoặc JPEG dưới 16 megapixel.");
                var image = reader.read(0);
                Files.createDirectories(directory);
                String suffix = format.equals("png") ? "png" : "jpg";
                Path file = directory.resolve("BN_"+id+"_"+UUID.randomUUID()+"."+suffix);
                try (var output = Files.newOutputStream(file, StandardOpenOption.CREATE_NEW)) {
                    if (!ImageIO.write(image,suffix,output)) throw new IOException("Không lưu được ảnh.");
                } catch (IOException ex) { Files.deleteIfExists(file); throw ex; }
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override public void afterCompletion(int status) {
                        if (status != STATUS_COMMITTED) {
                            try { Files.deleteIfExists(file); } catch (IOException ex) { file.toFile().deleteOnExit(); }
                        }
                    }
                });
                return file.getFileName().toString();
            } finally { reader.dispose(); }
        }
    }
}
