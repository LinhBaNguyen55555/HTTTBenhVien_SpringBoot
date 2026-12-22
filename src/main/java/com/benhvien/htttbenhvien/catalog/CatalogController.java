package com.benhvien.htttbenhvien.catalog;

import com.benhvien.htttbenhvien.dto.request.CatalogQuery;
import com.benhvien.htttbenhvien.dto.request.CatalogSaveRequest;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import java.util.Arrays;
import java.util.Map;
import org.springframework.core.io.Resource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/danh-muc")
public class CatalogController {
    private final CatalogStore store;
    private final CatalogImages images;

    CatalogController(CatalogStore store, CatalogImages images) {
        this.store = store;
        this.images = images;
    }

    @GetMapping
    String index(@AuthenticationPrincipal HospitalPrincipal user, Model model) {
        model.addAttribute("catalogs", Arrays.stream(Catalog.values()).filter(c -> c.visibleTo(user.role())).toList());
        return "catalog/index";
    }

    @GetMapping("/{slug}")
    String list(@PathVariable String slug, @RequestParam(defaultValue = "") String q,
                @RequestParam(defaultValue = "") String filter, @RequestParam(defaultValue = "1") int page, Model model) {
        var c = Catalog.find(slug);
        model.addAttribute("c", c);
        model.addAttribute("result", store.list(c, new CatalogQuery(q, filter, page)));
        model.addAttribute("q", q);
        model.addAttribute("filter", filter);
        if (c == Catalog.ICD) model.addAttribute("chapters", store.chapters());
        return "catalog/list";
    }

    @GetMapping("/{slug}/them")
    String create(@PathVariable String slug, Model model) {
        return form(Catalog.find(slug), null, "", Map.of("IsActive", true, "IsOccupied", false), model);
    }

    @GetMapping("/{slug}/sua")
    String edit(@PathVariable String slug, @RequestParam String id, Model model) {
        var c = Catalog.find(slug);
        var row = store.get(c, id);
        return form(c, id, store.version(c, row), row, model);
    }

    private String form(Catalog c, String id, String version, Map<String,?> values, Model model) {
        model.addAttribute("c", c);
        model.addAttribute("id", id);
        model.addAttribute("version", version);
        model.addAttribute("v", values);
        model.addAttribute("options", store.options(c));
        return "catalog/form";
    }

    @PostMapping("/{slug}/luu")
    String save(@PathVariable String slug, @RequestParam(required = false) String id,
                @RequestParam(defaultValue = "") String version, @RequestParam Map<String,String> values,
                @RequestParam(required = false) MultipartFile image,
                @RequestParam(defaultValue = "false") boolean removeImage, Model model, RedirectAttributes flash) {
        var c = Catalog.find(slug);
        String saved;
        try {
            saved = store.save(c, CatalogSaveRequest.from(c, id, version, values, removeImage), image);
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
            return form(c, id, version, values, model);
        } catch (DataIntegrityViolationException ex) {
            String message = ex instanceof DuplicateKeyException && c == Catalog.ICD ? "Mã ICD đã tồn tại." :
                    "Không thể lưu. Vui lòng kiểm tra dữ liệu và các mục liên kết.";
            model.addAttribute("error", message);
            return form(c, id, version, values, model);
        }
        flash.addFlashAttribute("notice", "Đã lưu.");
        flash.addAttribute("id", saved);
        return "redirect:" + c.path() + "/xem";
    }

    @GetMapping({"/{slug}/xem", "/{slug}/xac-nhan-xoa"})
    String detail(@PathVariable String slug, @RequestParam String id, jakarta.servlet.http.HttpServletRequest request, Model model) {
        var c = Catalog.find(slug);
        var row = store.get(c, id);
        model.addAttribute("c", c);
        model.addAttribute("row", row);
        model.addAttribute("id", id);
        model.addAttribute("version", store.version(c, row));
        model.addAttribute("deleting", request.getRequestURI().endsWith("/xac-nhan-xoa"));
        model.addAttribute("related", store.related(c, id));
        return "catalog/detail";
    }

    @PostMapping("/{slug}/xoa")
    String delete(@PathVariable String slug, @RequestParam String id, @RequestParam String version, RedirectAttributes flash) {
        var c = Catalog.find(slug);
        try {
            store.delete(c, id, version);
        } catch (DataIntegrityViolationException | IllegalArgumentException ex) {
            flash.addFlashAttribute("error", ex instanceof IllegalArgumentException ? ex.getMessage() :
                    "Không thể xóa vì mục này đang được dữ liệu khác tham chiếu.");
            flash.addAttribute("id", id);
            return "redirect:" + c.path() + "/xem";
        }
        flash.addFlashAttribute("notice", "Đã xóa.");
        return "redirect:" + c.path();
    }

    @PostMapping("/icd/doi-trang-thai")
    String toggle(@RequestParam String id, @RequestParam String version, RedirectAttributes flash) {
        store.toggleIcd(id, version);
        flash.addAttribute("id", id);
        flash.addFlashAttribute("notice", "Đã đổi trạng thái mã ICD.");
        return "redirect:/danh-muc/icd/xem";
    }

    @GetMapping("/{slug}/anh")
    @ResponseBody
    ResponseEntity<Resource> image(@PathVariable String slug, @RequestParam String id) {
        var c = Catalog.find(slug);
        if (!c.hasImage()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        String column = c == Catalog.EMPLOYEE ? "AvatarUrl" : "ImageUrl";
        var file = images.read(c, (String) store.get(c, id).get(column));
        return ResponseEntity.ok().contentType(MediaTypeFactory.getMediaType(file).orElse(MediaType.APPLICATION_OCTET_STREAM)).body(file);
    }
}
