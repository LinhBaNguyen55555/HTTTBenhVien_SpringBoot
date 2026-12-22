package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogStore;
import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import com.benhvien.htttbenhvien.dto.request.CatalogSaveRequest;
import java.util.HashMap;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = {"VNPAY_TMN_CODE=TESTONLY", "VNPAY_HASH_SECRET=integration-test-only"})
@AutoConfigureMockMvc
@Transactional
@TestPropertySource("classpath:hospital-test.properties")
class FacilityManagementTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired CatalogStore store;

    String tag = "CSVC-" + UUID.randomUUID().toString().substring(0, 8);
    RequestPostProcessor admin, emergency;

    @BeforeEach
    void setup() {
        assertThat(db.queryForObject("SELECT DB_NAME()", String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
        admin = role(Workspace.ADMIN);
        emergency = role(Workspace.EMERGENCY);
    }

    RequestPostProcessor role(Workspace workspace) {
        var principal = new HospitalPrincipal(1, 1, null, tag, workspace);
        return authentication(UsernamePasswordAuthenticationToken.authenticated(
                principal, null, AuthorityUtils.createAuthorityList("ROLE_" + workspace.name())));
    }

    @Test
    void departmentRoomAndBedFiltersDetailsAndOccupancyToggleWorkEndToEnd() throws Exception {
        int deptType1 = db.queryForObject("INSERT dbo.DeptTypes(DeptTypeName) OUTPUT inserted.DeptTypeID VALUES(?)", Integer.class, tag + "-T1");
        int deptType2 = db.queryForObject("INSERT dbo.DeptTypes(DeptTypeName) OUTPUT inserted.DeptTypeID VALUES(?)", Integer.class, tag + "-T2");
        int roomType1 = db.queryForObject("INSERT dbo.RoomTypes(RoomTypeName) OUTPUT inserted.RoomTypeID VALUES(?)", Integer.class, tag + "-RT1");
        int roomType2 = db.queryForObject("INSERT dbo.RoomTypes(RoomTypeName) OUTPUT inserted.RoomTypeID VALUES(?)", Integer.class, tag + "-RT2");

        mvc.perform(post("/Admin/Department/Create").with(admin).with(csrf())
                .param("DeptName", tag + "-Khoa1").param("DeptTypeID", "" + deptType1).param("Location", "Tầng 1"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post("/Admin/Department/Create").with(admin).with(csrf())
                .param("DeptName", tag + "-Khoa2").param("DeptTypeID", "" + deptType2).param("Location", "Tầng 2"))
                .andExpect(flash().attributeExists("success"));

        int dept1 = db.queryForObject("SELECT DeptID FROM dbo.Departments WHERE DeptName=?", Integer.class, tag + "-Khoa1");
        int dept2 = db.queryForObject("SELECT DeptID FROM dbo.Departments WHERE DeptName=?", Integer.class, tag + "-Khoa2");

        String deptFiltered = mvc.perform(get("/Admin/Department/Index").with(admin)
                .param("searchString", tag).param("deptTypeId", "" + deptType1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(deptFiltered).contains(tag + "-Khoa1").doesNotContain(tag + "-Khoa2");

        mvc.perform(post("/Admin/Room/Create").with(admin).with(csrf())
                .param("DeptID", "" + dept1).param("RoomTypeID", "" + roomType1).param("RoomNumber", tag + "-P101"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post("/Admin/Room/Create").with(admin).with(csrf())
                .param("DeptID", "" + dept2).param("RoomTypeID", "" + roomType2).param("RoomNumber", tag + "-P202"))
                .andExpect(flash().attributeExists("success"));

        int room1 = db.queryForObject("SELECT RoomID FROM dbo.Rooms WHERE RoomNumber=?", Integer.class, tag + "-P101");
        int room2 = db.queryForObject("SELECT RoomID FROM dbo.Rooms WHERE RoomNumber=?", Integer.class, tag + "-P202");

        String roomFiltered = mvc.perform(get("/Admin/Room/Index").with(admin)
                .param("searchString", tag).param("deptId", "" + dept1).param("roomTypeId", "" + roomType1))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(roomFiltered).contains(tag + "-P101").doesNotContain(tag + "-P202");

        mvc.perform(post("/Admin/Bed/Create").with(admin).with(csrf())
                .param("RoomID", "" + room1).param("BedNumber", "").param("PricePerDay", "250000").param("IsOccupied", "true", "false"))
                .andExpect(model().attributeExists("error"))
                .andExpect(content().string(containsString("checked=\"checked\"")));

        mvc.perform(post("/Admin/Bed/Create").with(admin).with(csrf())
                .param("RoomID", "" + room1).param("BedNumber", tag + "-G01").param("PricePerDay", "250000").param("IsOccupied", "false"))
                .andExpect(flash().attributeExists("success"));
        mvc.perform(post("/Admin/Bed/Create").with(admin).with(csrf())
                .param("RoomID", "" + room2).param("BedNumber", tag + "-G02").param("PricePerDay", "350000").param("IsOccupied", "true", "false"))
                .andExpect(flash().attributeExists("success"));

        int bed1 = db.queryForObject("SELECT BedID FROM dbo.Beds WHERE BedNumber=?", Integer.class, tag + "-G01");

        String roomDetailsHtml = mvc.perform(get("/Admin/Room/Details/" + room1).with(admin)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(roomDetailsHtml).contains(tag + "-G01").contains("/Admin/Bed/Details/" + bed1);

        String emptyBedsHtml = mvc.perform(get("/Admin/Bed/Index").with(admin)
                .param("searchString", tag).param("deptId", "" + dept1).param("status", "empty"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var bedDoc = Jsoup.parse(emptyBedsHtml);
        assertThat(emptyBedsHtml).contains(tag + "-G01").doesNotContain(tag + "-G02");
        assertThat(bedDoc.select("a[href='/Admin/Bed/Details/" + bed1 + "']")).hasSize(1);

        mvc.perform(post("/Admin/Bed/ToggleOccupied").with(admin).with(csrf()).param("bedId", "" + bed1))
                .andExpect(redirectedUrl("/Admin/Bed/Index"))
                .andExpect(flash().attribute("success", containsString("Có bệnh nhân")));
        assertThat(db.queryForObject("SELECT IsOccupied FROM dbo.Beds WHERE BedID=?", Boolean.class, bed1)).isTrue();

        mvc.perform(post("/Admin/Bed/ToggleOccupied").with(admin).with(csrf()).param("bedId", "" + bed1))
                .andExpect(redirectedUrl("/Admin/Bed/Index"))
                .andExpect(flash().attribute("success", containsString("Trống")));
        assertThat(db.queryForObject("SELECT IsOccupied FROM dbo.Beds WHERE BedID=?", Boolean.class, bed1)).isFalse();

        mvc.perform(post("/Admin/Bed/ToggleOccupied").with(emergency).with(csrf()).param("bedId", "" + bed1))
                .andExpect(status().isForbidden());
        mvc.perform(get("/Admin/Department/Index").with(emergency)).andExpect(status().isForbidden());
        mvc.perform(get("/Admin/Room/Index").with(emergency)).andExpect(status().isForbidden());
        mvc.perform(get("/Admin/Bed/Index").with(emergency)).andExpect(status().isForbidden());
    }

    @Test
    void bothDepartmentEditorsRespectTheSameVersion() throws Exception {
        int type = db.queryForObject("INSERT dbo.DeptTypes(DeptTypeName) OUTPUT inserted.DeptTypeID VALUES(?)",
                Integer.class, tag);
        String id = db.queryForObject("""
                INSERT dbo.Departments(DeptName,DeptTypeID,Location) OUTPUT inserted.DeptID VALUES(?,?,?)
                """, String.class, tag, type, "Tầng 1");
        String version = (String) mvc.perform(get("/Admin/Department/Edit/" + id).with(admin))
                .andExpect(status().isOk()).andReturn().getModelAndView().getModel().get("version");
        assertThat(version).isNotBlank();
        mvc.perform(post(Catalog.DEPARTMENT.path() + "/luu").with(admin).with(csrf())
                .param("id", id).param("version", version).param("DeptName", tag)
                .param("Location", "Tầng 2").param("DeptTypeID", String.valueOf(type)))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/Admin/Department/Edit/" + id).with(admin).with(csrf())
                .param("DeptID", id).param("version", version).param("DeptName", tag)
                .param("Location", "Tầng 3").param("DeptTypeID", String.valueOf(type)))
                .andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT Location FROM dbo.Departments WHERE DeptID=?", String.class, id))
                .isEqualTo("Tầng 2");
    }

    @Test
    void employeeRequestAcceptsOnlyEditableFieldsAndKeepsNulls() {
        var form = new HashMap<String,String>();
        form.put("EmpID", "55");
        form.put("FullName", tag);
        form.put("AvatarUrl", "untrusted.png");
        form.put("Role", "ADMIN");
        form.put("Email", null);
        var request = CatalogSaveRequest.from(
                Catalog.EMPLOYEE, "1", "v1", form, false);
        form.put("FullName", "Changed");
        assertThat(request.fields()).containsEntry("FullName", tag).containsEntry("Email", null)
                .doesNotContainKeys("EmpID", "AvatarUrl", "Role");
    }
}
