package com.benhvien.htttbenhvien.dto.request;

import com.benhvien.htttbenhvien.catalog.Catalog;
import com.benhvien.htttbenhvien.catalog.CatalogField;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record CatalogSaveRequest(String id, String version, Map<String,String> fields, boolean removeImage) {
    public CatalogSaveRequest {
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    public static CatalogSaveRequest from(Catalog catalog, String id, String version,
                                          Map<String,String> form, boolean removeImage) {
        Map<String,String> fields = new LinkedHashMap<>();
        for (var field : catalog.fields) {
            if (field.kind() != CatalogField.Kind.IMAGE && (id == null || !field.name().equals(catalog.key))) {
                fields.put(field.name(), form.get(field.name()));
            }
        }
        return new CatalogSaveRequest(id, version, fields, removeImage);
    }
}
