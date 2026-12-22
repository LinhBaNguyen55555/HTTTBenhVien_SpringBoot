package com.benhvien.htttbenhvien.repository;

import com.benhvien.htttbenhvien.dto.response.EmergencyDoctor;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class EmergencyVisitRepository {
    private final JdbcClient db;

    private static final String DEPARTMENTS="SELECT DeptID,DeptName FROM dbo.Departments WHERE DeptName<>N'Khoa Cấp cứu' AND DeptName NOT LIKE N'%Hành chính%' ORDER BY DeptName";
    private static final String DOCTORS="""
            FROM dbo.Employees e LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            WHERE e.JobTitle LIKE N'%Bác sĩ%' OR e.Specialty LIKE N'%Cấp cứu%' OR d.DeptName LIKE N'%Cấp cứu%'
            """;
    public List<Map<String,Object>> active(Set<String> paid) {
        return db.sql("""
            SELECT r.RecordID,r.TriageLevel,CONVERT(char(19),r.TriageTime,126) stamp,r.Symptoms,r.BloodPressure,r.PulseRate,
                r.Temperature,r.SpO2,p.FullName,p.PatientCode,p.Gender,COALESCE(YEAR(GETDATE())-YEAR(p.DOB),30) age,
                e.FullName doctorName,DATEDIFF_BIG(second,r.TriageTime,GETDATE()) seconds
            FROM dbo.MedicalRecords r JOIN dbo.Invoices i ON i.RecordID=r.RecordID JOIN dbo.Patients p ON p.PatientID=r.PatientID
            JOIN dbo.Employees e ON e.EmpID=r.DoctorID WHERE r.IsEmergency=1
              AND (i.Status='CapCuu_ChuaThanhToan' OR (r.RecordType=N'Cấp cứu' AND i.Status IN (:paid)))
            ORDER BY r.TriageLevel,r.TriageTime,r.RecordID
            """).param("paid",paid).query().listOfRows();
    }

    public Map<String,Object> counts() {
        return db.sql("""
            SELECT COUNT(CASE WHEN COALESCE(r.RecordType,'') IN (N'Xuất viện',N'Khám ngoại trú','') THEN 1 END) completedCount,
                   COUNT(CASE WHEN r.RecordType IN (N'Nhập viện',N'Chuyển viện') THEN 1 END) transferredCount
            FROM dbo.MedicalRecords r LEFT JOIN dbo.Invoices i ON i.RecordID=r.RecordID WHERE r.IsEmergency=1
            AND r.VisitDate>=CONVERT(date,GETDATE()) AND COALESCE(i.Status,'')<>'CapCuu_ChuaThanhToan'
            """).query().singleRow();
    }

    public List<EmergencyDoctor> emergencyDoctors() {
        return db.sql("SELECT e.EmpID,e.FullName,e.JobTitle,e.Specialty "+DOCTORS+" ORDER BY e.FullName").query(EmergencyDoctor.class).list();
    }

    public List<EmergencyDoctor> fallbackDoctors() {
        return db.sql("SELECT TOP(20) EmpID,FullName,JobTitle,Specialty FROM dbo.Employees ORDER BY EmpID").query(EmergencyDoctor.class).list();
    }

    public List<Map<String,Object>> departments() {
        return db.sql(DEPARTMENTS).query().listOfRows();
    }

    public List<Map<String,Object>> record(int id, boolean write) {
        String sql="""
            SELECT r.PatientID,r.VitalSigns,r.RecordType,i.InvoiceID,i.Status FROM dbo.MedicalRecords r %s
            LEFT JOIN dbo.Invoices i %s ON i.RecordID=r.RecordID WHERE r.RecordID=? AND r.IsEmergency=1
            """;
        String lock=write?"WITH(UPDLOCK,HOLDLOCK)":"";
        return db.sql(sql.formatted(lock,lock)).param(id).query().listOfRows();
    }

    public Map<String,Object> demographics(int id) {
        return db.sql("""
            SELECT p.PatientCode,CONVERT(char(10),p.DOB,23) dob,COALESCE(YEAR(GETDATE())-YEAR(p.DOB),30) age,i.TotalAmount
            FROM dbo.MedicalRecords r JOIN dbo.Patients p ON r.PatientID=p.PatientID LEFT JOIN dbo.Invoices i ON i.RecordID=r.RecordID WHERE r.RecordID=?
            """).param(id).query().singleRow();
    }

    public List<Map<String,Object>> debtItems(int id) {
        return db.sql("""
            SELECT d.ItemName,d.Quantity,d.Quantity*d.UnitPrice amount FROM dbo.InvoiceDetails d JOIN dbo.Invoices i ON d.InvoiceID=i.InvoiceID
            WHERE i.RecordID=? AND d.ItemType<>N'Tiền khám' ORDER BY d.InvDetailID
            """).param(id).query().listOfRows();
    }

    public List<Map<String,Object>> byPhone(String phone) {
        return db.sql("""
            SELECT TOP(2) PatientID,FullName,PatientCode,Gender,COALESCE(YEAR(GETDATE())-YEAR(DOB),30) age,COALESCE(Address,'') Address
            FROM dbo.Patients WHERE Phone=? ORDER BY PatientID
            """).param(phone).query().listOfRows();
    }

    public int changeAddress(String address, int id) {
        return db.sql("UPDATE dbo.Patients SET Address=? WHERE PatientID=?").param(address).param(id).update();
    }

    public List<Map<String,Object>> lockByPhone(String phone) {
        return db.sql("""
                    SELECT TOP(2) PatientID,FullName,Gender,YEAR(GETDATE())-YEAR(DOB) age,Address
                    FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK) WHERE Phone=? ORDER BY PatientID
                    """).param(phone).query().listOfRows();
    }

    public Integer nextNumber(String prefix) {
        return db.sql("SELECT COALESCE(MAX(TRY_CONVERT(int,SUBSTRING(PatientCode,LEN(:prefix)+1,20))),0)+1 FROM dbo.Patients WITH(UPDLOCK,HOLDLOCK) WHERE PatientCode LIKE :prefix+'%'")
                .param("prefix",prefix).query(Integer.class).single();
    }

    public Integer insertPatient(String code, String name, LocalDate dob, boolean gender, String phone, String address, String notes) {
        return db.sql("""
            INSERT dbo.Patients(PatientCode,FullName,DOB,Gender,Phone,Address,Notes)
            OUTPUT inserted.PatientID VALUES(?,?,?,?,?,?,?)
            """).param(code).param(name).param(dob).param(gender).param(phone)
            .param(address).param(notes).query(Integer.class).single();
    }

    public Integer insertRecord(Map<String,Object> data) {
        return db.sql("""
            INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate,RecordType,Symptoms,IsEmergency,TriageLevel,TriageTime,TriageNotes,
                  BloodPressure,PulseRate,Temperature,Height,Weight,SpO2,VitalSigns)
            OUTPUT inserted.RecordID VALUES(:patient,:doctor,GETDATE(),N'Cấp cứu',COALESCE(:notes,N'Chấn thương / Cấp cứu khẩn cấp'),1,
                  :level,GETDATE(),:notes,:BloodPressure,:PulseRate,:Temperature,:Height,:Weight,:SpO2,:vitals)
            """).params(data).query(Integer.class).single();
    }

    public Integer insertInvoice(int patient, int id) {
        return db.sql("""
            INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,BhytAmount,DiscountAmount,PatientAmount,Status,PaymentMethod,Notes)
            OUTPUT inserted.InvoiceID VALUES(?,?,150000,0,0,150000,'CapCuu_ChuaThanhToan',N'Chuyển khoản',N'Hóa đơn ghi nợ cấp cứu ban đầu')
            """).param(patient).param(id).query(Integer.class).single();
    }

    public int addEmergencyFee(int invoice) {
        return db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Tiền khám',0,N'Tiền khám lâm sàng cấp cứu',1,150000)").param(invoice).update();
    }

    public int retriage(int id, int priority, String notes) {
        return db.sql("""
            UPDATE dbo.MedicalRecords SET TriageLevel=:level,TriageNotes=CASE WHEN NULLIF(:notes,'') IS NULL THEN TriageNotes
            ELSE CONCAT_WS(' | ',NULLIF(TriageNotes,''),:notes) END WHERE RecordID=:id
            """).param("level",priority).param("notes",notes).param("id",id).update();
    }

    public int identify(int patient, String name, LocalDate dob, boolean gender, String phone, String address, String citizen) {
        return db.sql("""
            UPDATE dbo.Patients SET FullName=?,DOB=COALESCE(?,DOB),Gender=?,Phone=?,Address=?,CitizenID=?,Notes=N'Đã xác thực danh tính sau cấp cứu.' WHERE PatientID=?
            """).param(name).param(dob).param(gender).param(phone).param(address).param(citizen).param(patient).update();
    }

    public Integer vitalCapacity() {
        return db.sql("SELECT COL_LENGTH('dbo.MedicalRecords','VitalSigns')").query(Integer.class).single();
    }

    public int saveClinical(Map<String,Object> data) {
        return db.sql("""
            UPDATE dbo.MedicalRecords SET Symptoms=:Symptoms,Diagnosis=:Diagnosis,Conclusion=:Conclusion,ICD_Code=:IcdCode,Notes=:Notes WHERE RecordID=:id
            """).params(data).update();
    }

    public int saveVitals(Map<String,Object> data) {
        return db.sql("""
            UPDATE dbo.MedicalRecords SET BloodPressure=:BloodPressure,PulseRate=:PulseRate,Temperature=:Temperature,
                   SpO2=:SpO2,VitalSigns=:history WHERE RecordID=:id
            """).params(data).update();
    }

    public List<Map<String,Object>> service(int service) {
        return db.sql("SELECT ServiceName,BasePrice FROM dbo.MedicalServices WHERE ServiceID=?").param(service)
            .query().listOfRows();
    }

    public int addOrder(int id, int employee, int service, String note) {
        return db.sql("INSERT dbo.RecordServices(RecordID,DoctorID,ServiceID,ExecuteDate,Status,ResultValue) VALUES(?,?,?,GETDATE(),N'Chờ thực hiện',?)")
            .param(id).param(employee).param(service).param(note).update();
    }

    public int addServiceCharge(int invoice, int service, String name, BigDecimal price) {
        return db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Dịch vụ',?,?,1,?)")
            .param(invoice).param(service).param(name).param(price).update();
    }

    public List<Map<String,Object>> lockOrder(int rsId, int id) {
        return db.sql("SELECT ServiceID,Status FROM dbo.RecordServices WITH(UPDLOCK,HOLDLOCK) WHERE RS_ID=? AND RecordID=?")
            .param(rsId).param(id).query().listOfRows();
    }

    public int deleteOrder(int rsId, int id) {
        return db.sql("DELETE FROM dbo.RecordServices WHERE RS_ID=? AND RecordID=?").param(rsId).param(id).update();
    }

    public Optional<BigDecimal> removeCharge(int invoice, int service) {
        return db.sql("""
            DELETE TOP(1) FROM dbo.InvoiceDetails OUTPUT deleted.Quantity*deleted.UnitPrice
            WHERE InvoiceID=? AND ItemType=N'Dịch vụ' AND ItemID=?
            """).param(invoice).param(service).query(BigDecimal.class).optional();
    }

    public Optional<String> department(int dept) {
        return db.sql("SELECT DeptName FROM dbo.Departments WHERE DeptID=? AND DeptName<>N'Khoa Cấp cứu' AND DeptName NOT LIKE N'%Hành chính%'")
                .param(dept).query(String.class).optional();
    }

    public int finish(int id, String type, String conclusion, Integer dept, String note) {
        return db.sql("UPDATE dbo.MedicalRecords SET RecordType=?,Conclusion=?,TargetDeptId=?,Notes=CONCAT_WS(' | ',NULLIF(Notes,''),?) WHERE RecordID=?")
            .param(type).param(conclusion).param(dept).param(note).param(id).update();
    }

    public int closeInvoice(String type, int invoice, String status) {
        return db.sql("UPDATE dbo.Invoices SET Status='ChuaThanhToan',Notes=CONCAT_WS(' | ',NULLIF(Notes,''),?) WHERE InvoiceID=? AND Status=?")
                .param("Chốt hóa đơn do "+type).param(invoice).param(status).update();
    }
}
