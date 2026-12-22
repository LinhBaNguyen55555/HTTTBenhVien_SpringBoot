package com.benhvien.htttbenhvien;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import org.jsoup.Jsoup;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

/** Optional, local-only samples for the browser interaction audit. */
@Component
@ConditionalOnProperty(name="browser.fixtures",havingValue="true")
class BrowserFixtures implements MockMvcBuilderCustomizer {
    // A larger page from an earlier Maven run must not mask a template change.
    private static final java.util.Set<String> rendered=java.util.concurrent.ConcurrentHashMap.newKeySet();
    @Override public void customize(ConfigurableMockMvcBuilder<?> builder) {
        builder.alwaysDo(result -> {
            var mv=result.getModelAndView();
            var res=result.getResponse();
            if(mv==null || mv.getViewName()==null || !mv.getViewName().matches("[a-zA-Z0-9_/]+")
                    || res.getStatus()!=200 || res.getContentType()==null || !res.getContentType().startsWith("text/html")) return;
            var doc=Jsoup.parse(res.getContentAsString(StandardCharsets.UTF_8));
            doc.outputSettings().prettyPrint(false);
            doc.select("input[name=_csrf],input[type=password]").attr("value","");
            doc.select("meta[name=_csrf]").remove();
            var dir=Files.createDirectories(Path.of("target","browser-fixtures"));
            String name=mv.getViewName().replace('/','_');
            // The admin menu is larger. Keep its read-only page separate from the staff actions.
            if (name.endsWith("Workspace_Index") && Boolean.TRUE.equals(mv.getModel().get("workspaceReadOnly"))) {
                name += "_readonly";
            } else if (name.endsWith("CashierWorkspace_Index") && doc.select("button[onclick*=openPaymentModal]").isEmpty()) {
                name += "_noPayment";
            }
            var file=dir.resolve(name+".html");
            String html=doc.outerHtml();
            if (mv.getModel().containsKey("intakeDraft")) {
                Files.writeString(dir.resolve(name+"_retry.html"),html);
                return;
            }
            if (name.endsWith("CashierWorkspace_PrintInvoice") || name.endsWith("PharmacyWorkspace_PrintPrescription")) {
                boolean done=doc.title().startsWith("Biên lai") || doc.title().startsWith("Phiếu xuất");
                Files.writeString(dir.resolve(name+(done ? "_done" : "_open")+".html"),html);
            }
            boolean report=name.endsWith("FinancialReport_Index");
            boolean populated=report && !html.contains("var pieData = []");
            if(rendered.add(name) || !Files.exists(file) || populated || (!report && Files.size(file)<html.getBytes(StandardCharsets.UTF_8).length))
                Files.writeString(file,html);
            if(name.equals("Booking_Index") && !doc.select("#deptSelect option[selected]:not([value=''])").isEmpty()
                    && !doc.select("#doctorSelect option[selected]").isEmpty() && doc.select("#relativeSelect[data-restore=relative]").isEmpty())
                Files.writeString(dir.resolve("BookingDoctor.html"),html);
            if(name.endsWith("DoctorWorkspace_Examine") && !doc.select("button[title*=VNPay]").isEmpty())
                Files.writeString(dir.resolve("DoctorQR.html"),html);
        });
    }
}
