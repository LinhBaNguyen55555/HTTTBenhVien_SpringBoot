package com.benhvien.htttbenhvien;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.TreeSet;
import org.jsoup.Jsoup;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;

/** Records only MVC action names, response categories, template names and structural issues; no response bodies or patient data. */
@Component
class ViewCoverage implements MockMvcBuilderCustomizer {
    @Override
    public void customize(ConfigurableMockMvcBuilder<?> builder) {
        builder.alwaysDo(result -> {
            var request=result.getRequest();
            if ("POST".equals(request.getMethod()) && Boolean.getBoolean("audit.actions")) {
                // Retain only controller and action, never request bodies, identifiers or query strings.
                var match=java.util.regex.Pattern.compile("^/((?:Admin/)?[A-Za-z]+/[A-Za-z]+)(?:/.*)?$").matcher(request.getRequestURI());
                if(match.matches()){
                    var status=result.getResponse().getStatus();
                    var flash=result.getFlashMap();
                    String outcome=flash!=null && flash.containsKey("error")?"error":flash!=null && flash.containsKey("success")?"success":
                            result.getModelAndView()!=null && result.getModelAndView().getModel().containsKey("error")?"invalid":"response";
                    synchronized(ViewCoverage.class) {
                        Files.writeString(Path.of("target","post-coverage-"+ProcessHandle.current().pid()+".tsv"),match.group(1)+"\t"+status+"\t"+outcome+"\n",
                                StandardOpenOption.CREATE,StandardOpenOption.APPEND);
                    }
                }
            }
            var mv=result.getModelAndView();
            var response=result.getResponse();
            if(mv==null || mv.getViewName()==null || response.getStatus()/100!=2 ||
                    response.getContentType()==null || !response.getContentType().startsWith("text/html")) return;
            var view=mv.getViewName();
            if(!view.matches("[a-zA-Z0-9_/]+")) return;
            var html=response.getContentAsString(StandardCharsets.UTF_8);
            if(html.isBlank()) return;
            var doc=Jsoup.parse(html);
            var issues=new TreeSet<String>();
            var ids=new java.util.HashSet<String>();
            for(var el:doc.select("[id]")) if(!el.id().isBlank() && !ids.add(el.id())) issues.add("duplicate-id");
            for(var form:doc.select("form[method=post]")) {
                if(form.select("input[name=_csrf]").isEmpty()) issues.add("check-csrf");
            }
            for(var el:doc.select("a[href^=/],form[action^=/]")) {
                if(el.attr("href").contains("/null") || el.attr("action").contains("/null")) issues.add("null-url");
            }
            if(html.contains("th:href=") || html.contains("th:action=")) issues.add("unresolved-link");
            synchronized(ViewCoverage.class) {
                Files.writeString(Path.of("target","view-coverage.tsv"),view+"\t"+String.join(",",issues)+"\n",
                        StandardOpenOption.CREATE,StandardOpenOption.APPEND);
            }
        });
    }
}
