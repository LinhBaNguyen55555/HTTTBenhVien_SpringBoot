package com.benhvien.htttbenhvien.dto.response;

public record ContactRow(Integer ContactID, String FullName, String Email, String Phone, String Subject,
                         String MessageContent, String Status, Integer ResolvedBy, String ResolveNote,
                         String resolvedName, String shortDate, String fullDate, String resolutionDate) {}
