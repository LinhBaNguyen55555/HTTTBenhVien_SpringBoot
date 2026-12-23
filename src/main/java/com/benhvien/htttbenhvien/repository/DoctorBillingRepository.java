package com.benhvien.htttbenhvien.repository;

import java.math.BigDecimal;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class DoctorBillingRepository {
    private final JdbcClient db;

    public List<Map<String,Object>> lockInvoice(int record) {
        return db.sql("SELECT InvoiceID,Status,PatientID FROM dbo.Invoices WITH(UPDLOCK,HOLDLOCK) WHERE RecordID=?").param(record).query().listOfRows();
    }

    public Integer insertInvoice(int record, int patient) {
        return db.sql("""
                    INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,BhytAmount,DiscountAmount,PatientAmount,Status,PaymentMethod,Notes)
                    OUTPUT inserted.InvoiceID VALUES(?,?,0,0,0,0,'ChuaChot',N'Tiền mặt',N'Hóa đơn tự động sinh từ Bàn khám')
                    """).param(patient).param(record).query(Integer.class).single();
    }

    public Integer consultationCount(int id) {
        return db.sql("SELECT COUNT(*) FROM dbo.InvoiceDetails WHERE InvoiceID=? AND ItemType=N'Tiền khám'").param(id).query(Integer.class).single();
    }

    public int addConsultation(int id) {
        return db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Tiền khám',0,N'Tiền khám lâm sàng',1,150000)").param(id).update();
    }

    public int adjust(int invoice, BigDecimal difference) {
        return db.sql("""
                UPDATE dbo.Invoices SET TotalAmount=CASE WHEN COALESCE(TotalAmount,0)+:diff<0 THEN 0 ELSE COALESCE(TotalAmount,0)+:diff END,
                PatientAmount=CASE WHEN COALESCE(TotalAmount,0)+:diff-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0)>0
                THEN COALESCE(TotalAmount,0)+:diff-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0) ELSE 0 END WHERE InvoiceID=:id
                """).param("diff",difference).param("id",invoice).update();
    }

    public Integer departmentCount(Object department) {
        return db.sql("SELECT COUNT(*) FROM dbo.Departments WHERE DeptID=TRY_CONVERT(int,?) AND DeptTypeID=1 AND DeptID<>1")
                    .param(department).query(Integer.class).single();
    }

    public int saveRecord(int record, Map<String,Object> p) {
        return db.sql("""
                UPDATE dbo.MedicalRecords SET Symptoms=:Symptoms,Diagnosis=:Diagnosis,Conclusion=:Conclusion,ICD_Code=:IcdCode,Notes=:Notes,BloodPressure=:BloodPressure,
                PulseRate=:PulseRate,Temperature=:Temperature,Height=:Height,Weight=:Weight,SpO2=:SpO2,RecordType=:RecordType,TargetDeptId=:TargetDeptId,AdmissionNotes=:AdmissionNotes WHERE RecordID=:id
                """).params(p).param("id",record).update();
    }

    public int completeAppointment(Object appointment) {
        return db.sql("UPDATE dbo.Appointments SET Status='CheckedIn' WHERE AppID=?").param(appointment).update();
    }

    public int finalizeInvoice(int invoice, int record) {
        return db.sql("UPDATE dbo.Invoices SET Status='ChuaThanhToan' WHERE InvoiceID=? AND Status='ChuaChot' AND NOT EXISTS(SELECT 1 FROM dbo.RecordServices WHERE RecordID=?)").param(invoice).param(record).update();
    }

    public List<Map<String,Object>> lockLine(int invoice, String type, int item, int quantity) {
        return db.sql("""
                SELECT TOP(1) InvDetailID,Quantity*UnitPrice amount FROM dbo.InvoiceDetails WITH(UPDLOCK,HOLDLOCK)
                WHERE InvoiceID=? AND ItemType=? AND ItemID=? AND Quantity=? ORDER BY InvDetailID
                """).param(invoice).param(type).param(item).param(quantity).query().listOfRows();
    }

    public int deleteLine(Object line) {
        return db.sql("DELETE dbo.InvoiceDetails WHERE InvDetailID=?").param(line).update();
    }

    public List<Map<String,Object>> lockOrder(int rsId, int record) {
        return db.sql("SELECT ServiceID,Status FROM dbo.RecordServices WITH(UPDLOCK,HOLDLOCK) WHERE RS_ID=? AND RecordID=?")
                    .param(rsId).param(record).query().listOfRows();
    }

    public int updateNote(int rsId, String note) {
        return db.sql("UPDATE dbo.RecordServices SET ResultValue=:note WHERE RS_ID=:id").param("note",note).param("id",rsId).update();
    }

    public int deleteOrder(int rsId) {
        return db.sql("DELETE dbo.RecordServices WHERE RS_ID=?").param(rsId).update();
    }

    public List<Map<String,Object>> services(Set<Integer> ids) {
        return db.sql("SELECT ServiceID,ServiceName,BasePrice FROM dbo.MedicalServices WHERE ServiceID IN (:ids)")
                .param("ids", ids).query().listOfRows();
    }

    public List<Map<String,Object>> service(Integer service) {
        return db.sql("SELECT ServiceName,BasePrice FROM dbo.MedicalServices WHERE ServiceID=?").param(service).query().listOfRows();
    }

    public int addOrder(int record, int doctor, int service, String note) {
        return db.sql("INSERT dbo.RecordServices(RecordID,DoctorID,ServiceID,ExecuteDate,Status,ResultValue) VALUES(:record,:doctor,:service,GETDATE(),N'Chờ thực hiện',:note)")
                .param("record",record).param("doctor",doctor).param("service",service).param("note",note).update();
    }

    public int changeService(int rsId, int service, String note) {
        return db.sql("UPDATE dbo.RecordServices SET ServiceID=:service,ResultValue=:note WHERE RS_ID=:rs").param("service",service).param("note",note).param("rs",rsId).update();
    }

    public int addServiceLine(int invoice, int service, String name, BigDecimal price) {
        return db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Dịch vụ',?,?,1,?)")
                .param(invoice).param(service).param(name).param(price).update();
    }

    public Integer orderCount(int record) {
        return db.sql("SELECT COUNT(*) FROM dbo.RecordServices WHERE RecordID=?").param(record).query(Integer.class).single();
    }

    public int setStatus(int invoice, String status) {
        return db.sql("UPDATE dbo.Invoices SET Status=? WHERE InvoiceID=?").param(status).param(invoice).update();
    }

    public List<Map<String,Object>> lockPrescription(int rx, int record, boolean emergency, int doctor) {
        return db.sql("SELECT Status FROM dbo.Prescriptions WITH(UPDLOCK,HOLDLOCK) WHERE PrescriptionID=? AND RecordID=? AND (?=1 OR DoctorID=?)").param(rx).param(record).param(emergency?1:0).param(doctor).query().listOfRows();
    }

    public List<Map<String,Object>> prescriptionLines(int rx) {
        return db.sql("SELECT MedicineID,Quantity FROM dbo.PrescriptionDetails WHERE PrescriptionID=?").param(rx).query().listOfRows();
    }

    public int deleteLines(int rx) {
        return db.sql("DELETE dbo.PrescriptionDetails WHERE PrescriptionID=?").param(rx).update();
    }

    public int deletePrescription(int rx) {
        return db.sql("DELETE dbo.Prescriptions WHERE PrescriptionID=?").param(rx).update();
    }

    public Integer insertPrescription(int record, int doctor, String note) {
        return db.sql("INSERT dbo.Prescriptions(RecordID,DoctorID,CreateDate,Status,Note) OUTPUT inserted.PrescriptionID VALUES(?,?,GETDATE(),'ChoCapPhat',?)")
                    .param(record).param(doctor).param(note).query(Integer.class).single();
    }

    public List<Map<String,Object>> medicine(int medicine) {
        return db.sql("SELECT MedicineName,Price FROM dbo.Medicines WHERE MedicineID=? AND COALESCE(IsActive,1)=1").param(medicine).query().listOfRows();
    }

    public int addMedicine(int rx, int medicine, int qty, String dosage) {
        return db.sql("INSERT dbo.PrescriptionDetails(PrescriptionID,MedicineID,Quantity,Dosage) VALUES(?,?,?,?)").param(rx).param(medicine).param(qty).param(dosage).update();
    }

    public int addMedicineLine(int invoice, int medicine, String name, int qty, BigDecimal price) {
        return db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Thuốc',?,?,?,?)")
                    .param(invoice).param(medicine).param(name).param(qty).param(price).update();
    }

    public List<Map<String,Object>> lockPayment(int id, int doctor) {
        return db.sql("""
                SELECT i.Status,i.PaymentMethod,i.PatientAmount,i.TotalAmount,i.BhytAmount,i.DiscountAmount FROM dbo.Invoices i WITH(UPDLOCK,HOLDLOCK)
                JOIN dbo.MedicalRecords r ON i.RecordID=r.RecordID WHERE i.InvoiceID=? AND r.DoctorID=?
                """).param(id).param(doctor).query().listOfRows();
    }

    public int confirmTransfer(int id) {
        return db.sql("""
                UPDATE dbo.Invoices SET Status='DaThanhToan',PaymentDate=GETDATE(),PaymentMethod=N'Chuyển khoản',Notes=N'Bác sĩ xác nhận chuyển khoản ngân hàng tại phòng khám.',
                PatientAmount=CASE WHEN COALESCE(PatientAmount,0)<>0 THEN PatientAmount WHEN COALESCE(TotalAmount,0)-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0)>0
                THEN COALESCE(TotalAmount,0)-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0) ELSE 0 END WHERE InvoiceID=?
                """).param(id).update();
    }
}
