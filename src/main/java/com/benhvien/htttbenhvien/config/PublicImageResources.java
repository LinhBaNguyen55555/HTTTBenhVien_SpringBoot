package com.benhvien.htttbenhvien.config;

import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class PublicImageResources implements WebMvcConfigurer {
    private final Path uploads;

    public PublicImageResources(@Value("${hospital.catalog.uploads:.local/catalog-images}") Path uploads) {
        this.uploads=uploads.toAbsolutePath().normalize();
    }

    public String doctorImage(String path) {
        String prefix = "/assets/img/imagedoctor/";
        if (path != null) {
            if (path.startsWith("http://") || path.startsWith("https://")) return path;
            if (path.startsWith(prefix)) {
                Path root = uploads.resolve("imagedoctor");
                Path file = root.resolve(path.substring(prefix.length())).normalize();
                if (file.startsWith(root) && (java.nio.file.Files.isRegularFile(file)
                        || new org.springframework.core.io.ClassPathResource("static" + path).exists())) return path;
            }
        }
        return "/assets/his/patient-avatar.svg";
    }

    @Override public void addResourceHandlers(ResourceHandlerRegistry registry) {
        for(String folder:java.util.List.of("imagedoctor","articles")) {
            String uri=uploads.resolve(folder).toUri().toASCIIString();
            registry.addResourceHandler("/assets/img/"+folder+"/**")
                    .addResourceLocations(uri.endsWith("/")?uri:uri+"/","classpath:/static/assets/img/"+folder+"/");
        }
    }
}
