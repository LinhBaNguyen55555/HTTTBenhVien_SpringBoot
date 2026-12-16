package com.benhvien.htttbenhvien.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource("classpath:hospital-test.properties")
@Transactional
@WithMockUser(roles = "ADMIN")
class CatalogTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired CatalogStore store;
    private final String tag = UUID.randomUUID().toString().substring(0, 8);

    @BeforeEach void requireTestDatabase() {
        assertThat(jdbc.queryForObject("SELECT DB_NAME()", String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
    }

    private String insert(String sql) {
        return jdbc.queryForObject(sql, String.class, tag);
    }

    private Map<String,String> fields(Catalog c) {
        Map<String,String> form = new LinkedHashMap<>();
        for (var f : c.fields) {
            if (f.lookup() != null) {
                String value = switch (f.lookup()) {
                    case DEPT_TYPE -> insert("INSERT dbo.DeptTypes(DeptTypeName) OUTPUT inserted.DeptTypeID VALUES (?)");
                    case ROOM_TYPE -> insert("INSERT dbo.RoomTypes(RoomTypeName) OUTPUT inserted.RoomTypeID VALUES (?)");
                    case DEPARTMENT -> insert("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES (?)");
                    case ROOM -> {
                        String dept = insert("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES (?)");
                        yield jdbc.queryForObject("INSERT dbo.Rooms(RoomNumber,DeptID) OUTPUT inserted.RoomID VALUES (?,?)",String.class,tag,dept);
                    }
                };
                form.put(f.name(),value);
            } else {
                String value = switch (f.kind()) {
                    case DATE -> "2001-01-02";
                    case NUMBER, PRICE, DONG -> "12";
                    case FLAG, GENDER -> "true";
                    case IMAGE -> "";
                    case EMAIL -> "test@example.org";
                    default -> tag;
                };
                form.put(f.name(), value);
            }
        }
        return form;
    }

    @ParameterizedTest @EnumSource(Catalog.class)
    void catalogRoundTrip(Catalog c) throws Exception {
        String path = c.path();
        var form = fields(c);
        mvc.perform(get(path + "/them")).andExpect(status().isOk()).andExpect(view().name("catalog/form"));
        var create = post(path + "/luu").with(csrf());
        form.forEach(create::param);
        var location = mvc.perform(create).andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        String id = location.substring(location.indexOf("id=") + 3);
        mvc.perform(get(path).param("q",tag)).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString(tag)));
        mvc.perform(get(location)).andExpect(status().isOk());
        mvc.perform(get(path + "/sua").param("id",id)).andExpect(status().isOk());
        String version = store.version(c,store.get(c,id));
        var edit = post(path + "/luu").with(csrf()).param("id",id).param("version",version);
        String change = c == Catalog.ICD ? "DiseaseName" : c.order;
        form.put(change, tag + "X");
        form.forEach(edit::param);
        mvc.perform(edit).andExpect(status().is3xxRedirection());
        var updated = store.get(c,id);
        assertThat(updated.get(change)).isEqualTo(tag+"X");
        mvc.perform(post(path + "/xoa").with(csrf()).param("id",id).param("version",version)).andExpect(status().isConflict());
        mvc.perform(get(path + "/xac-nhan-xoa").param("id",id)).andExpect(status().isOk());
        mvc.perform(post(path + "/xoa").with(csrf()).param("id",id).param("version",store.version(c,updated)))
                .andExpect(redirectedUrl(path));
        mvc.perform(get(path + "/xem").param("id",id)).andExpect(status().isNotFound());
    }

    @Test void rolesAndCsrf() throws Exception {
        for (Catalog c : Catalog.values()) {
            mvc.perform(get(c.path()).with(user("pharm").roles("PHARMACY")))
                    .andExpect(status().is(c.hasStock() ? 200 : 403));
            mvc.perform(get(c.path()).with(user("lab").roles("LAB")))
                    .andExpect(status().is(c == Catalog.SERVICE ? 200 : 403));
            mvc.perform(post(c.path()+"/luu").with(csrf()).with(user("pat").roles("PATIENT")))
                    .andExpect(status().isForbidden());
            mvc.perform(post(c.path()+"/xoa")).andExpect(status().isForbidden());
        }
    }

    @Test void catalogMenuShowsOnlyTheSignedInRolesCatalogs() throws Exception {
        for (var role : java.util.List.of(com.benhvien.htttbenhvien.security.Workspace.ADMIN,
                com.benhvien.htttbenhvien.security.Workspace.PHARMACY, com.benhvien.htttbenhvien.security.Workspace.LAB)) {
            var person = new com.benhvien.htttbenhvien.security.HospitalPrincipal(1, 1, null, "Kiểm thử", role);
            var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                    person, null, org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_" + role.name()));
            var access = org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication(auth);
            mvc.perform(get(role.getPath()).with(access)).andExpect(redirectedUrl(role.landingPage()));
            var menu = mvc.perform(get("/danh-muc").with(access)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            for (Catalog c : Catalog.values()) assertThat(menu.contains("href=\"" + c.path() + "\"")).isEqualTo(c.visibleTo(role));
        }
    }

    @Test void referencedRoomCannotBeDeleted() throws Exception {
        var bed = fields(Catalog.BED);
        String room = bed.get("RoomID");
        store.save(Catalog.BED,null,"",bed,null,false);
        mvc.perform(post("/danh-muc/phong/xoa").with(csrf()).param("id",room)
                .param("version",store.version(Catalog.ROOM,store.get(Catalog.ROOM,room))))
                .andExpect(flash().attributeExists("error"));
        assertThat(store.get(Catalog.ROOM,room)).isNotEmpty();
    }

    @Test void icdDuplicateAndToggle() throws Exception {
        var form = fields(Catalog.ICD);
        String id = store.save(Catalog.ICD,null,"",form,null,false);
        mvc.perform(post("/danh-muc/icd/doi-trang-thai").with(csrf()).param("id",id)
                .param("version",store.version(Catalog.ICD,store.get(Catalog.ICD,id)))).andExpect(status().is3xxRedirection());
        assertThat(store.get(Catalog.ICD,id).get("IsActive")).isEqualTo(false);
        var duplicate = post("/danh-muc/icd/luu").with(csrf());
        form.forEach(duplicate::param);
        mvc.perform(duplicate).andExpect(model().attribute("error","Mã ICD đã tồn tại."));
    }

    @Test void stockFiltersAndValidation() {
        var fields = fields(Catalog.MEDICINE);
        store.save(Catalog.MEDICINE,null,"",fields,null,false);
        assertThat(store.list(Catalog.MEDICINE,tag,"low",1).total()).isOne();
        assertThat(store.list(Catalog.MEDICINE,tag,"out",1).total()).isZero();
        assertThat(store.list(Catalog.MEDICINE,tag,"expired",1).total()).isOne();
        fields.put("StockQuantity","-1");
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> store.save(Catalog.MEDICINE,null,"",fields,null,false))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test void photoUploadRetentionAndRemoval() throws Exception {
        var form = fields(Catalog.EMPLOYEE);
        var bytes = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB), "png", bytes);
        var upload = multipart("/danh-muc/nhan-vien/luu").file("image",bytes.toByteArray()).with(csrf());
        form.forEach(upload::param);
        var url = mvc.perform(upload).andExpect(status().is3xxRedirection()).andReturn().getResponse().getRedirectedUrl();
        String id = url.substring(url.indexOf("id=")+3);
        mvc.perform(get("/danh-muc/nhan-vien/anh").param("id",id)).andExpect(status().isOk())
                .andExpect(content().contentType("image/png"));
        var row = store.get(Catalog.EMPLOYEE,id);
        store.save(Catalog.EMPLOYEE,id,store.version(Catalog.EMPLOYEE,row),form,null,false);
        assertThat(store.get(Catalog.EMPLOYEE,id).get("AvatarUrl")).isEqualTo(row.get("AvatarUrl"));
        store.save(Catalog.EMPLOYEE,id,store.version(Catalog.EMPLOYEE,row),form,null,true);
        assertThat(store.get(Catalog.EMPLOYEE,id).get("AvatarUrl")).isNull();
    }

    @Test void icdUsedInMedicalRecordCanBeDeactivatedButNotDeleted() throws Exception {
        String code = store.save(Catalog.ICD,null,"",fields(Catalog.ICD),null,false);
        String doctor = store.save(Catalog.EMPLOYEE,null,"",fields(Catalog.EMPLOYEE),null,false);
        String patient = insert("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES (?,'20000101',0)");
        jdbc.update("INSERT dbo.MedicalRecords(PatientID,DoctorID,ICD_Code) VALUES (?,?,?)",patient,doctor,code);
        var target = store.get(Catalog.ICD,code);
        store.toggleIcd(code,store.version(Catalog.ICD,target));
        target = store.get(Catalog.ICD,code);
        mvc.perform(post("/danh-muc/icd/xoa").with(csrf()).param("id",code).param("version",store.version(Catalog.ICD,target)))
                .andExpect(flash().attributeExists("error"));
        assertThat(store.get(Catalog.ICD,code).get("IsActive")).isEqualTo(false);
    }

    @Test void originalIcdScreensManageCodesAndProtectClinicalReferences() throws Exception {
        String base="/Admin/IcdDictionary/";
        String code="T"+tag;
        var principal=new com.benhvien.htttbenhvien.security.HospitalPrincipal(1,1,null,"Quản trị",com.benhvien.htttbenhvien.security.Workspace.ADMIN);
        var admin=org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication(
                org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(principal,null,
                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
        mvc.perform(get(base+"Create").with(admin)).andExpect(status().isOk());
        mvc.perform(post(base+"Create").with(admin).with(csrf()).param("IcdCode",code).param("DiseaseName","Tên thử").param("Chapter",tag))
                .andExpect(redirectedUrl(base+"Index"));
        mvc.perform(get(base+"Index").with(admin).param("searchString",code).param("chapterFilter",tag)).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Tên thử")));
        mvc.perform(post(base+"Create").with(admin).with(csrf()).param("IcdCode",code).param("DiseaseName","Tên thử")).andExpect(model().attributeExists("error"));
        mvc.perform(get(base+"Edit").with(admin).param("id",code)).andExpect(status().isOk());
        mvc.perform(post(base+"Edit/"+code).with(admin).with(csrf()).param("IcdCode",code).param("DiseaseName","Đã sửa").param("IsActive","true"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post(base+"ToggleStatus").with(admin).with(csrf()).param("id",code)).andExpect(flash().attributeExists("success"));
        assertThat(store.get(Catalog.ICD,code).get("IsActive")).isEqualTo(false);
        String doctor=store.save(Catalog.EMPLOYEE,null,"",fields(Catalog.EMPLOYEE),null,false);
        String patient=insert("INSERT dbo.Patients(FullName,DOB,Gender) OUTPUT inserted.PatientID VALUES (?,'20000101',0)");
        jdbc.update("INSERT dbo.MedicalRecords(PatientID,DoctorID,ICD_Code) VALUES(?,?,?)",patient,doctor,code);
        mvc.perform(get(base+"Delete/"+code).with(admin)).andExpect(status().isOk()).andExpect(model().attribute("used",1));
        mvc.perform(post(base+"Delete").with(admin).with(csrf()).param("IcdCode",code)).andExpect(flash().attributeExists("error"));
        jdbc.update("UPDATE dbo.MedicalRecords SET ICD_Code=NULL WHERE PatientID=?",patient);
        mvc.perform(post(base+"Delete").with(admin).with(csrf()).param("IcdCode",code)).andExpect(flash().attributeExists("success"));
        mvc.perform(get(base+"Delete/"+code).with(admin)).andExpect(status().isNotFound());
    }
}
