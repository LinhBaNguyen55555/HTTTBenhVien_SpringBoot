package com.benhvien.htttbenhvien.dto.request;

import java.util.Map;

public record WebMenuRequest(String menuName, String menuUrl, String parentId, String displayOrder, String iconClass, String roleRequired) {
    public static WebMenuRequest from(Map<String,String> form) {
        return new WebMenuRequest(form.get("MenuName"),
                form.get("MenuUrl"),
                form.get("ParentId"),
                form.get("DisplayOrder"),
                form.get("IconClass"),
                form.get("RoleRequired"));
    }
}
