package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.LabResultRequest;
import com.benhvien.htttbenhvien.dto.response.LabBoard;
import com.benhvien.htttbenhvien.repository.LabWorkspaceRepository;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class LabWorkspaceService {
    private final LabWorkspaceRepository repository;
    private final LabImageStorage images;

    public LabBoard dashboard() {
        var rows=repository.requests(DoctorBilling.PAID);
        rows.forEach(r->r.put("imageLinks",ResultImageLinks.read((String)r.get("ResultImages"))));
        var pending=rows.stream().filter(r->"pending".equals(r.get("state"))).toList();
        var active=rows.stream().filter(r->"active".equals(r.get("state"))).toList();
        var done=rows.stream().filter(r->"done".equals(r.get("state"))).toList();
        return new LabBoard(pending, active, done.stream().limit(30).toList(), done.size(),
                done.stream().filter(r -> Integer.valueOf(1).equals(r.get("today"))).count(),
                rows.stream().filter(r -> Integer.valueOf(1).equals(r.get("today"))).count(), repository.statistics());
    }

    public Optional<String> accept(int rsId) {
        int count=repository.accept(rsId, DoctorBilling.PAID);
        if (count == 0) {
            var pending = repository.pending(rsId);
            String message = pending.map(value -> value == 1
                    ? "Dịch vụ cận lâm sàng này chưa được thanh toán! Bệnh nhân cần đóng phí trước khi thực hiện."
                    : "Phiếu không còn chờ thực hiện.").orElse("Không tìm thấy phiếu yêu cầu.");
            return Optional.of(message);
        }
        return Optional.empty();
    }

    @Transactional
    public Optional<String> submit(LabResultRequest request, List<MultipartFile> imageFiles) {
        int rsId = request.id();
        boolean update = request.update();
        if (request.value().isBlank()) return Optional.of("Vui lòng nhập kết quả thực hiện.");
        String error = update ? "Chỉ có thể cập nhật phiếu đã hoàn thành." : "Phiếu không ở trạng thái đang thực hiện.";
        var old = repository.lockImages(rsId, update);
        if (old.isEmpty()) return Optional.of(error);
        String stored;
        try {
            stored = images.combine(request.images(), old.get(), imageFiles);
        } catch (IllegalArgumentException ex) {
            return Optional.of(ex.getMessage());
        }
        int count = repository.submit(rsId, update, request.value(), stored);
        return count == 0 ? Optional.of(error) : Optional.empty();
    }

    public Map<String,Object> print(int id) {
        return repository.find(id, DoctorBilling.PAID).stream().findFirst().orElseThrow(DoctorVisitService::missing);
    }
}
