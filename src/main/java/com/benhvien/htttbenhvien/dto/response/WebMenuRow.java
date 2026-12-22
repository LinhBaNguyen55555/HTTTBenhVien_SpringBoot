package com.benhvien.htttbenhvien.dto.response;

public record WebMenuRow(Integer MenuId, String MenuName, String MenuUrl, Integer ParentId,
                         Integer DisplayOrder, String IconClass, String RoleRequired, String ParentName) {}
