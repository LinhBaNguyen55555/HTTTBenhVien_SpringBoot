package com.benhvien.htttbenhvien;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.IntStream;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.web.servlet.JakartaServletWebApplication;

/** Render the real templates with synthetic data only. Use -Dprint.samples=true to inspect the HTML. */
class PrintTemplateTests {
    private final SpringTemplateEngine engine = new SpringTemplateEngine();
    private static final String PATIENT = "Nguyễn Minh An";
    private static final String DOCTOR = "Trần Hoàng Minh";
    private static final String SERVICE = "Dịch vụ kiểm tra mẫu";
    private static final String DATE = "15/06/2026 08:30";

    PrintTemplateTests() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        engine.setTemplateResolver(resolver);
    }

    private void render(String file, String template, Map<String, Object> data, String expected) throws Exception {
        var servlet = new MockServletContext();
        var exchange = JakartaServletWebApplication.buildApplication(servlet)
                .buildExchange(new MockHttpServletRequest(servlet), new MockHttpServletResponse());
        var html = engine.process("Areas/Admin/" + template, new WebContext(exchange, Locale.forLanguageTag("vi-VN"), data));
        var page = Jsoup.parse(html);
        assertThat(page.text()).containsIgnoringCase(expected);
        assertThat(page.select(".paper-identity h2").text()).isEqualTo("BỆNH VIỆN ĐẠI HỌC VINH");
        assertThat(page.select("link[media=print][href$=print-a4.css]")).hasSize(1);
        if (file.startsWith("03-result-images")) {
            assertThat(page.select(".result-images img")).hasSize(file.endsWith("-long") ? 12 : 2);
        }
        if (file.startsWith("07-")) {
            assertThat(page.text()).contains("Bệnh nhân đã thanh toán").doesNotContain("Bệnh nhân cần thanh toán");
        }
        assertThat(page.select("[onclick*=window.print]")).hasSize(1);
        if (Boolean.getBoolean("print.samples")) {
            var dir = Files.createDirectories(Path.of("target", "tmp", "pdfs"));
            Files.writeString(dir.resolve(file + ".html"), html);
        }
    }

    @Test void printSamples() throws Exception {
        for (boolean stress : List.of(false, true)) {
            String suffix = stress ? "-long" : "";
            int count = stress ? 48 : 4;
            var patient = stress ? "Nguyễn Thị Hoàng Minh Châu Ánh Dương" : PATIENT;
            var entries = IntStream.rangeClosed(1, count).mapToObj(i -> Map.ofEntries(
                    Map.entry("ServiceName", SERVICE + " số " + i),
                    Map.entry("BasePrice", 120000), Map.entry("ItemName", SERVICE + " số " + i),
                    Map.entry("ItemType", "Dịch vụ"), Map.entry("Quantity", 1),
                    Map.entry("UnitPrice", 120000), Map.entry("amount", 120000),
                    Map.entry("MedicineName", "Thuốc mẫu số " + i + (stress ? " – tên sản phẩm dài để kiểm tra xuống dòng" : "")),
                    Map.entry("Unit", "Hộp"), Map.entry("Dosage", "Theo hướng dẫn trên đơn mẫu"),
                    Map.entry("Price", 120000), Map.entry("lineTotal", 120000))).toList();
            var record = Map.ofEntries(Map.entry("RecordId", 1076), Map.entry("PatientName", patient),
                    Map.entry("VisitText", DATE), Map.entry("DobText", "12/04/1990"), Map.entry("Gender", false),
                    Map.entry("Phone", "0900000000"), Map.entry("Address", "Phường Thành Vinh, tỉnh Nghệ An"),
                    Map.entry("BhytCode", "TE0000000000000"), Map.entry("Symptoms", "Thông tin triệu chứng do người bệnh cung cấp."),
                    Map.entry("Diagnosis", "Chẩn đoán minh họa"), Map.entry("IcdCode", ""),
                    Map.entry("DeptName", "Khoa Nội tổng hợp"), Map.entry("DeptLocation", "Tầng 2, nhà A"),
                    Map.entry("AdmissionNotes", "Thông tin minh họa dùng để kiểm tra bản in. ".repeat(stress ? 80 : 1)),
                    Map.entry("DoctorName", DOCTOR));
            Map<String,Object> visit = Map.of("r", record, "orders", entries, "serviceTotal", count * 120000,
                    "today", LocalDate.of(2026,6,15));
            render("01-admission"+suffix, "DoctorWorkspace/PrintAdmissionSlip", visit, "GIẤY CHỈ ĐỊNH NHẬP VIỆN");
            render("02-request"+suffix, "DoctorWorkspace/PrintRequisition", visit, "PHIẾU CHỈ ĐỊNH CẬN LÂM SÀNG");
            var info = new HashMap<String,Object>(Map.of("id", 219, "RecordID", 1076, "patient", patient,
                    "PatientCode", "BN000123", "Phone", "0900000000", "doctor", DOCTOR, "printDate", DATE,
                    "date", DATE, "service", "Xét nghiệm tổng hợp"));
            info.put("ResultValue", "Kết quả mẫu dùng để kiểm tra định dạng.\n".repeat(stress ? 90 : 3));
            info.put("ResultImages", stress ? "https://example.org/" + "x".repeat(180) : "");
            render("03-result"+suffix, "LabWorkspace/PrintResult", Map.of("row",info,"imageLinks",List.of()), "PHIẾU KẾT QUẢ");
            var scans = IntStream.rangeClosed(1,stress ? 12 : 2).mapToObj(i -> "/lab-results/sample-"+i+".png").toList();
            info.put("ResultImages", String.join(", ", scans));
            render("03-result-images"+suffix, "LabWorkspace/PrintResult", Map.of("row",info,"imageLinks",scans), "PHIẾU KẾT QUẢ");
            info.put("Note", "Dữ liệu minh họa, không có giá trị điều trị.");
            info.put("rxStatus", "ChoCapPhat");
            for (boolean done : List.of(false, true)) {
                info.put("dispensed", done ? 1 : 0);
                render((done ? "05-dispense" : "04-prescription")+suffix, "PharmacyWorkspace/PrintPrescription",
                        Map.of("order", info, "lines", entries, "total", count*120000), done ? "PHIẾU XUẤT THUỐC" : "ĐƠN THUỐC");
                var invoice = Map.ofEntries(Map.entry("InvoiceId", 801), Map.entry("RecordId", 1076),
                        Map.entry("FullName", patient), Map.entry("Phone","0900000000"), Map.entry("BhytCode","TE0000000000000"),
                        Map.entry("date",DATE), Map.entry("PaymentMethod","Tiền mặt"), Map.entry("TotalAmount",count*120000),
                        Map.entry("BhytAmount", 80000), Map.entry("DiscountAmount", 10000), Map.entry("PatientAmount",count*120000-90000));
                render((done ? "07-receipt" : "06-invoice")+suffix, "CashierWorkspace/PrintInvoice",
                        Map.of("invoice",invoice,"lines",entries,"isPaid",done), done ? "BIÊN LAI THU TIỀN" : "PHIẾU BÁO THU");
            }
        }
    }

    @Test void financialReport() throws Exception {
        var top = IntStream.range(1,6).mapToObj(i -> Map.of("InvoiceID", 800+i, "paymentDate", DATE,
                "fullName",PATIENT, "PaymentMethod", i%2==0?"Chuyển khoản":"Tiền mặt", "patientAmount", 450000)).toList();
        var amounts = IntStream.rangeClosed(1,30).map(i -> (i%5+1)*150000).boxed().toList();
        for (boolean empty : List.of(false,true)) {
            render(empty ? "08-report-empty" : "08-report", "FinancialReport/Index", Map.ofEntries(
                    Map.entry("staffRole","ADMIN"), Map.entry("currentController","FinancialReport"),
                    Map.entry("staffName","Tài khoản mẫu"), Map.entry("roleName","Quản trị viên"),
                    Map.entry("years",List.of(2026)), Map.entry("selectedMonth",6), Map.entry("selectedYear",2026),
                    Map.entry("timeRange","custom_month"), Map.entry("reportTitle","Tháng 6/2026"),
                    Map.entry("totalRevenue",empty?0:13500000), Map.entry("previousRevenue",10000000),
                    Map.entry("previousPeriod","tháng trước"), Map.entry("totalUnpaid",600000),
                    Map.entry("totalDiscount",empty?0:240000), Map.entry("totalTransactions",empty?0:48),
                    Map.entry("chartTitle","Biểu đồ dòng tiền (Theo ngày)"), Map.entry("chartData",empty?List.of():amounts),
                    Map.entry("chartLabels",IntStream.rangeClosed(1,30).mapToObj(i -> i+"/6").toList()),
                    Map.entry("pieLabels",empty?List.of():List.of("Tiền mặt","Chuyển khoản","VNPay")),
                    Map.entry("pieData",empty?List.of():List.of(8000000,3500000,2000000)),
                    Map.entry("topTransactions",empty?List.of():top)), "Báo cáo doanh thu");
        }
    }
}
