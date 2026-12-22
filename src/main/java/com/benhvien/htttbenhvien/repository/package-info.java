/**
 * Truy cập SQL Server bằng JdbcClient hoặc JPA. Giữ nguyên tham số SQL,
 * cách xử lý NULL, thứ tự kết quả và các khóa khi tách truy vấn hiện có.
 * Các thao tác thuộc cùng một nghiệp vụ dùng chung giao dịch do service quản lý.
 * Repository không phụ thuộc vào Model, HTTP hay mẫu Thymeleaf.
 */
package com.benhvien.htttbenhvien.repository;
