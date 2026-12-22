package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.MedicalServiceRow;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class ClinicalCatalogRepository {
    private final JdbcClient db;

    public List<MedicalServiceRow> services(String searchString) {
        return db.sql("""
            SELECT ServiceID,ServiceName,Description,BasePrice,MIN(BasePrice) OVER() minPrice,MAX(BasePrice) OVER() maxPrice
            FROM dbo.MedicalServices WHERE :q='' OR CHARINDEX(:q,ServiceName)>0 OR CHARINDEX(:q,Description)>0
            ORDER BY ServiceName,ServiceID
            """).param("q",searchString).query(MedicalServiceRow.class).list();
    }

    public int serviceUses(String id) {
        return db.sql("SELECT COUNT(*) FROM dbo.RecordServices WHERE ServiceID=?").param(id).query(Integer.class).single();
    }

    public List<Map<String,Object>> icdEntries(String searchString, String chapterFilter) {
        return db.sql("""
            SELECT * FROM dbo.ICD_Dictionary WHERE (:q='' OR CHARINDEX(:q,ICD_Code)>0 OR CHARINDEX(:q,DiseaseName)>0)
              AND (:chapter='' OR Chapter=:chapter) ORDER BY ICD_Code
            """).param("q",searchString).param("chapter",chapterFilter).query().listOfRows();
    }

    public List<String> chapters() {
        return db.sql("SELECT DISTINCT Chapter FROM dbo.ICD_Dictionary WHERE Chapter IS NOT NULL ORDER BY Chapter").query(String.class).list();
    }

    public int icdUses(String code) {
        return db.sql("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE ICD_Code=?").param(code).query(Integer.class).single();
    }
}
