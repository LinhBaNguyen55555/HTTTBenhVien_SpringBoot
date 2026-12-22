package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.LabBoard;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class LabWorkspaceRepository {
    private final JdbcClient db;

    private static final String PENDING = "(COALESCE(rs.Status,'') IN ('','ChoThucHien',N'Chờ thực hiện','Pending','New',N'Mới'))";
    private static final String ACTIVE = "rs.Status IN ('DangThucHien',N'Đang thực hiện','InProgress','Processing')";
    private static final String DONE = "rs.Status IN ('HoanThanh',N'Hoàn thành','Completed','Done','DaCoKetQua',N'Đã có kết quả')";
    private static final String PAID = """
            (r.IsEmergency=1 OR EXISTS(SELECT 1 FROM dbo.InvoiceDetails d JOIN dbo.Invoices i ON i.InvoiceID=d.InvoiceID
             WHERE i.RecordID=r.RecordID AND d.ItemID=rs.ServiceID AND d.ItemType=N'Dịch vụ' AND i.Status IN (:paidStatuses)))
            """;
    private static final String SELECT = """
            SELECT rs.RS_ID id,rs.RecordID,rs.ResultValue,rs.ResultImages,rs.Status,FORMAT(rs.ExecuteDate,'dd/MM/yyyy HH:mm') date,
                   FORMAT(COALESCE(rs.ExecuteDate,GETDATE()),'dd/MM/yyyy HH:mm') printDate,
                   CASE WHEN CAST(rs.ExecuteDate AS date)=CAST(GETDATE() AS date) THEN 1 ELSE 0 END today,
                   p.FullName patient,p.PatientCode,p.Phone,s.ServiceName service,s.Description description,e.FullName doctor,
                   CAST(COALESCE(r.IsEmergency,0) AS bit) emergency,
            """+"CASE WHEN "+PAID+" THEN 1 ELSE 0 END paid, CASE WHEN "+PENDING+" THEN 'pending' WHEN "+ACTIVE+
            " THEN 'active' WHEN "+DONE+" THEN 'done' ELSE 'other' END state "+
            "FROM dbo.RecordServices rs JOIN dbo.MedicalRecords r ON r.RecordID=rs.RecordID JOIN dbo.Patients p ON p.PatientID=r.PatientID "+
            "JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID LEFT JOIN dbo.Employees e ON e.EmpID=rs.DoctorID ";
    public List<Map<String,Object>> requests(Set<String> paid) {
        return db.sql(SELECT+" ORDER BY rs.RS_ID DESC")
                .param("paidStatuses", paid).query().listOfRows();
    }

    public List<LabBoard.Stat> statistics() {
        return db.sql("""
                SELECT TOP(5) s.ServiceName name,COUNT(*) amount FROM dbo.RecordServices rs JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID
                GROUP BY s.ServiceName ORDER BY COUNT(*) DESC,s.ServiceName
                """).query(LabBoard.Stat.class).list();
    }

    public int accept(int rsId, Set<String> paid) {
        return db.sql("UPDATE rs SET Status='DangThucHien',ExecuteDate=GETDATE() FROM dbo.RecordServices rs JOIN dbo.MedicalRecords r ON r.RecordID=rs.RecordID WHERE RS_ID=:id AND "+PENDING+" AND "+PAID)
                .param("id",rsId).param("paidStatuses",paid).update();
    }

    public Optional<Integer> pending(int rsId) {
        return db.sql("SELECT CASE WHEN "+PENDING+" THEN 1 ELSE 0 END FROM dbo.RecordServices rs WHERE rs.RS_ID=?")
                    .param(rsId).query(Integer.class).optional();
    }

    public Optional<String> lockImages(int rsId, boolean update) {
        return db.sql("SELECT COALESCE(rs.ResultImages,N'') FROM dbo.RecordServices rs WITH(UPDLOCK,HOLDLOCK) "+
                "WHERE rs.RS_ID=? AND "+(update ? DONE : ACTIVE)).param(rsId).query(String.class).optional();
    }

    public int submit(int rsId, boolean update, String resultValue, String stored) {
        return db.sql("UPDATE rs SET ResultValue=?,ResultImages=?,Status='HoanThanh',ExecuteDate=GETDATE() FROM dbo.RecordServices rs WHERE RS_ID=? AND "+(update ? DONE : ACTIVE))
                .param(resultValue.strip()).param(stored).param(rsId).update();
    }

    public List<Map<String,Object>> find(int id, Set<String> paid) {
        return db.sql(SELECT+" WHERE rs.RS_ID=:id")
                .param("id",id).param("paidStatuses",paid).query().listOfRows();
    }

    public record ImageReference(String ResultImages, String Status, Integer OrderingDoctor, Integer AttendingDoctor,
                                 Boolean IsEmergency, Integer PatientID, Integer CreatedByPatientId) {}

    public List<ImageReference> references(String url) {
        return db.sql("""
                SELECT rs.ResultImages, rs.Status, rs.DoctorID AS OrderingDoctor,
                       r.DoctorID AS AttendingDoctor, r.IsEmergency, r.PatientID, p.CreatedByPatientId
                FROM dbo.RecordServices rs
                JOIN dbo.MedicalRecords r ON r.RecordID = rs.RecordID
                JOIN dbo.Patients p ON p.PatientID = r.PatientID
                WHERE CHARINDEX(?, rs.ResultImages) > 0
                """).param(url).query(ImageReference.class).list();
    }
}
