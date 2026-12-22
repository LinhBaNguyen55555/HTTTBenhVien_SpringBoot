package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.benhvien.htttbenhvien.dto.response.NewsArticle;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Kiểm tra kết quả HTTP và dữ liệu, không phụ thuộc vào việc dùng Map hay DTO. */
@SpringBootTest(properties = "GEMINI_API_KEY=")
@AutoConfigureMockMvc
@TestPropertySource("classpath:hospital-test.properties")
@Transactional
class PublicWebsiteContractTests {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    private final String key = UUID.randomUUID().toString();

    @BeforeEach
    void requireTestDatabase() {
        assertThat(db.queryForObject("SELECT DB_NAME()", String.class)).isEqualTo("HTTTBENHVIEN_SPRING_TEST");
    }

    @Test
    void homeShowsThreePublishedArticlesInStableOrder() throws Exception {
        int dept = db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",
                Integer.class, key);
        int author = db.queryForObject("""
                INSERT dbo.Employees(DeptID,FullName,JobTitle)
                OUTPUT inserted.EmpID VALUES(?,?,N'Biên tập viên')
                """, Integer.class, dept, key);
        // Ngày xa trong tương lai chỉ để phân biệt với các bài mẫu đã có trong CSDL thử.
        for (int i = 0; i < 5; i++) {
            db.update("""
                    INSERT dbo.Articles(Title,Slug,Content,Category,AuthorID,Status,PublishDate)
                    VALUES(?,?,N'Nội dung',N'Tin bệnh viện',?,?,?)
                    """, "Bài " + i, key + "-" + i, author, i == 4 ? "Draft" : "Published",
                    switch (i) {
                        case 0 -> "20990101";
                        case 2, 4 -> "20990103";
                        default -> "20990102";
                    });
        }

        var response = mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(view().name("Home/Index"))
                .andExpect(model().attributeExists("doctors", "overview", "latestNews"))
                .andReturn().getResponse();
        var cards = Jsoup.parse(response.getContentAsString(StandardCharsets.UTF_8)).select("a.news-preview");
        assertThat(cards.eachAttr("href")).containsExactly(
                "/tin-tuc/" + key + "-2", "/tin-tuc/" + key + "-1", "/tin-tuc/" + key + "-3");
        assertThat(cards.select("h3").eachText()).containsExactly("Bài 2", "Bài 1", "Bài 3");
        assertThat(cards.select("small").eachText()).containsExactly("03/01/2099", "02/01/2099", "02/01/2099");
    }

    @Test
    void contactFormSavesOnlyUserFieldsAndRedirects() throws Exception {
        var html = mvc.perform(get("/Contact")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        var fields = Jsoup.parse(html).select("form[action='/Contact/Index'] [name]");
        assertThat(fields.eachAttr("name")).contains("FullName", "Email", "Phone", "Subject", "MessageContent");

        mvc.perform(post("/Contact/Index").with(csrf()).param("FullName", "Người gửi thử")
                .param("Email", "contact@example.org").param("Phone", "0900000000")
                .param("Subject", key).param("MessageContent", "Hỏi lịch khám")
                .param("Status", "Resolved"))
                .andExpect(redirectedUrl("/Contact/Index")).andExpect(flash().attributeExists("sent"));
        assertThat(db.queryForMap("""
                SELECT FullName,Email,Phone,MessageContent,Status FROM dbo.Contacts WHERE Subject=?
                """, key)).containsEntry("FullName", "Người gửi thử").containsEntry("Email", "contact@example.org")
                .containsEntry("Phone", "0900000000").containsEntry("MessageContent", "Hỏi lịch khám")
                .containsEntry("Status", "New");
    }

    @Test
    void invalidEmailKeepsContactViewAndDoesNotWrite() throws Exception {
        mvc.perform(post("/Contact/Index").with(csrf()).param("FullName", "Người gửi thử")
                .param("Email", "invalid").param("Subject", key).param("MessageContent", "Hỏi lịch khám"))
                .andExpect(status().isOk()).andExpect(view().name("Contact/Index"))
                .andExpect(model().attributeExists("formError"))
                .andExpect(content().string(containsString("Vui lòng kiểm tra lại thông tin liên hệ.")));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM dbo.Contacts WHERE Subject=?", Integer.class, key))
                .isZero();
    }

    @Test
    void onlyPublishedNewsGetsAViewAndTheRenderedCountIsCurrent() throws Exception {
        int department = db.queryForObject("INSERT dbo.Departments(DeptName) OUTPUT inserted.DeptID VALUES(?)",
                Integer.class, key);
        int author = db.queryForObject("""
                INSERT dbo.Employees(DeptID,FullName,JobTitle) OUTPUT inserted.EmpID VALUES(?,?,N'Biên tập viên')
                """, Integer.class, department, key);
        for (String status : List.of("Draft", "Published")) {
            db.update("""
                    INSERT dbo.Articles(Title,Slug,Content,Category,AuthorID,Status,PublishDate,ViewCount)
                    VALUES(?,?,N'Nội dung',N'Tin bệnh viện',?,?,GETDATE(),7)
                    """, key, key + status, author, status);
        }
        mvc.perform(get("/tin-tuc/" + key + "Draft")).andExpect(status().isNotFound());
        var result = mvc.perform(get("/tin-tuc/" + key + "Published"))
                .andExpect(status().isOk()).andExpect(view().name("News/Details")).andReturn();
        var article = (NewsArticle)
                result.getModelAndView().getModel().get("article");
        assertThat(article.ViewCount()).isEqualTo(8);
        assertThat(db.queryForList("SELECT ViewCount FROM dbo.Articles WHERE AuthorID=? ORDER BY Status",
                Integer.class, author)).containsExactly(7, 8);
    }
}
