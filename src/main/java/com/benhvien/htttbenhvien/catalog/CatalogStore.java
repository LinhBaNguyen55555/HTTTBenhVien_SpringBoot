package com.benhvien.htttbenhvien.catalog;

import com.benhvien.htttbenhvien.dto.request.CatalogQuery;
import com.benhvien.htttbenhvien.dto.request.CatalogSaveRequest;
import com.benhvien.htttbenhvien.dto.response.CatalogOption;
import com.benhvien.htttbenhvien.dto.response.CatalogPage;
import com.benhvien.htttbenhvien.dto.response.CatalogRelated;
import com.benhvien.htttbenhvien.repository.CatalogRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CatalogStore {
    private final CatalogRepository repository;
    private final CatalogImages images;

    CatalogStore(CatalogRepository repository, CatalogImages images) {
        this.repository = repository;
        this.images = images;
    }

    CatalogPage list(Catalog c, String search, String filter, int page) {
        return list(c, new CatalogQuery(search, filter, page));
    }

    CatalogPage list(Catalog c, CatalogQuery query) {
        if (c.hasStock() && !List.of("", "low", "out", "expired").contains(query.filter())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        return repository.list(c, query);
    }

    List<String> chapters() {
        return repository.chapters();
    }

    public Map<String,List<CatalogOption>> options(Catalog c) {
        return repository.options(c);
    }

    public Map<String,Object> get(Catalog c, String id) {
        return repository.find(c, id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    List<CatalogRelated> related(Catalog c, String id) {
        return repository.related(c, id);
    }

    public String version(Catalog c, Map<String,Object> row) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            List<Object> values = new ArrayList<>();
            values.add(row.get(c.key));
            for (var f : c.fields) values.add(row.get(f.name()));
            for (Object value : values) {
                String text = value == null ? "-1:" : value.toString().length() + ":" + value;
                digest.update(text.getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }

    private Map<String,Object> lock(Catalog c, String id, String version) {
        var row = repository.findForUpdate(c, id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (!version(c, row).equals(version)) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Dữ liệu vừa thay đổi. Hãy tải lại trước khi tiếp tục.");
        return row;
    }

    @Transactional
    public String save(Catalog c, String id, String version, Map<String,String> form, MultipartFile image, boolean remove) {
        return save(c, CatalogSaveRequest.from(c, id, version, form, remove), image);
    }

    @Transactional
    public String save(Catalog c, CatalogSaveRequest request, MultipartFile image) {
        String id = request.id();
        String version = request.version();
        Map<String,String> form = request.fields();
        boolean remove = request.removeImage();
        var previous = id == null ? Map.<String,Object>of() : lock(c, id, version);
        Map<String,Object> values = new LinkedHashMap<>();
        for (var f : c.fields) {
            if (f.kind() == CatalogField.Kind.IMAGE || (id != null && f.name().equals(c.key))) continue;
            Object value = f.parse(form.get(f.name()));
            if (id == null && value == null) {
                if (f.name().equals("IsActive")) value = true;
                if (f.name().equals("IsOccupied")) value = false;
                if (c == Catalog.SUPPLY && f.name().equals("StockQuantity")) value = 0;
            }
            values.put(f.name(), value);
        }
        if (c.hasImage()) {
            String column = c == Catalog.EMPLOYEE ? "AvatarUrl" : "ImageUrl";
            Object value = previous.get(column);
            if (remove && c == Catalog.EMPLOYEE) value = null;
            if (image != null && !image.isEmpty()) value = images.save(c, image);
            values.put(column, value);
        }
        return repository.persist(c, id, values);
    }

    @Transactional
    public void delete(Catalog c, String id, String version) {
        lock(c, id, version);
        if (c == Catalog.EMPLOYEE) {
            int references = repository.employeeReferences(id);
            if (references > 0) throw new IllegalArgumentException("Nhân viên này đã lập đơn thuốc hoặc chỉ định dịch vụ.");
        }
        if (c == Catalog.MEDICINE || c == Catalog.SERVICE) {
            if (repository.clinicalUses(c, id) > 0)
                throw new IllegalArgumentException(c==Catalog.MEDICINE
                        ? "Không thể xóa thuốc này vì đã được sử dụng trong đơn thuốc!"
                        : "Không thể xóa dịch vụ này vì đã được sử dụng trong bệnh án!");
            int references = repository.invoiceUses(c, id);
            if (references > 0) throw new IllegalArgumentException("Mục này đã có trong hóa đơn.");
        }
        repository.delete(c, id);
    }

    @Transactional
    public void toggleIcd(String id, String version) {
        lock(Catalog.ICD, id, version);
        repository.toggleIcd(id);
    }
}
