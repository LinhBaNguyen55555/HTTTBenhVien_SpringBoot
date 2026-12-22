package com.benhvien.htttbenhvien.dto.response;

public record RoomRow(Integer RoomID, String RoomNumber, String DeptName, String RoomTypeName,
                      int bedCount, int occupiedCount) {}
