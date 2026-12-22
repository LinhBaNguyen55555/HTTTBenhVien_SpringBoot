package com.benhvien.htttbenhvien.catalog;

import com.benhvien.htttbenhvien.validation.InputRules;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

public record CatalogField(String name, String label, Kind kind, boolean required, int length, Lookup lookup) {
    public enum Kind { TEXT, NOTES, EMAIL, NUMBER, PRICE, DONG, DATE, FLAG, GENDER, REFERENCE, IMAGE }

    public enum Lookup {
        DEPT_TYPE("DeptTypes", "DeptTypeID", "DeptTypeName"),
        DEPARTMENT("Departments", "DeptID", "DeptName"),
        ROOM_TYPE("RoomTypes", "RoomTypeID", "RoomTypeName"),
        ROOM("Rooms", "RoomID", "RoomNumber");

        public final String table, key, label;
        Lookup(String table, String key, String label) {
            this.table = table;
            this.key = key;
            this.label = label;
        }
    }

    static CatalogField text(String name, String label, int length, boolean required) {
        return new CatalogField(name, label, Kind.TEXT, required, length, null);
    }

    static CatalogField field(String name, String label, Kind kind, boolean required, int length) {
        return new CatalogField(name, label, kind, required, length, null);
    }

    static CatalogField reference(String name, String label, Lookup source) {
        return new CatalogField(name, label, Kind.REFERENCE, true, 0, source);
    }

    Object parse(String raw) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty()) {
            if (required) throw new IllegalArgumentException("Vui lòng nhập " + label + ".");
            return null;
        }
        if (length > 0 && value.length() > length)
            throw new IllegalArgumentException(label + " vượt quá " + length + " ký tự.");
        try {
            return switch (kind) {
                case NUMBER, REFERENCE -> {
                    int number = Integer.parseInt(value);
                    if (number < 0 || (kind == Kind.REFERENCE && number == 0)) throw new NumberFormatException();
                    yield number;
                }
                case PRICE, DONG -> {
                    int scale = kind == Kind.DONG ? 0 : 2;
                    int precision = kind == Kind.DONG ? 12 : 18;
                    BigDecimal price = new BigDecimal(value);
                    if (price.signum() < 0 || price.scale() > scale || price.precision() - price.scale() > precision - scale)
                        throw new NumberFormatException();
                    yield price;
                }
                case DATE -> java.sql.Date.valueOf(LocalDate.parse(value));
                case FLAG, GENDER -> {
                    if (!value.equals("true") && !value.equals("false")) throw new NumberFormatException();
                    yield Boolean.valueOf(value);
                }
                case EMAIL -> {
                    if (!InputRules.validEmail(value)) throw new IllegalArgumentException("Email không hợp lệ.");
                    yield value;
                }
                default -> value;
            };
        } catch (NumberFormatException | DateTimeParseException ex) {
            throw new IllegalArgumentException(label + " không hợp lệ.");
        }
    }
}
