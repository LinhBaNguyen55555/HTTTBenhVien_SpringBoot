package com.benhvien.htttbenhvien.service;

import java.math.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmergencyVisitService {
    private final JdbcClient db;
    private final DoctorVisitService visits;
    private final DoctorBilling billing;
    private static final String DEPARTMENTS="SELECT DeptID,DeptName FROM dbo.Departments WHERE DeptName<>N'Khoa Cấp cứu' AND DeptName NOT LIKE N'%Hành chính%' ORDER BY DeptName";
    private static final String DOCTORS="""
            FROM dbo.Employees e LEFT JOIN dbo.Departments d ON d.DeptID=e.DeptID
            WHERE e.JobTitle LIKE N'%Bác sĩ%' OR e.Specialty LIKE N'%Cấp cứu%' OR d.DeptName LIKE N'%Cấp cứu%'
            """;
    private static final DateTimeFormatter STAMP=DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

    public EmergencyVisitService(JdbcClient db,DoctorVisitService visits,DoctorBilling billing) {
        this.db=db;this.visits=visits;this.billing=billing;
    }

    public Map<String,Object> dashboard() {
        var rows=db.sql("""
            SELECT r.RecordID,r.TriageLevel,CONVERT(char(19),r.TriageTime,126) stamp,r.Symptoms,r.BloodPressure,r.PulseRate,
                r.Temperature,r.SpO2,p.FullName,p.PatientCode,p.Gender,COALESCE(YEAR(GETDATE())-YEAR(p.DOB),30) age,
                e.FullName doctorName,DATEDIFF_BIG(second,r.TriageTime,GETDATE()) seconds
            FROM dbo.MedicalRecords r JOIN dbo.Invoices i ON i.RecordID=r.RecordID JOIN dbo.Patients p ON p.PatientID=r.PatientID
            JOIN dbo.Employees e ON e.EmpID=r.DoctorID WHERE r.IsEmergency=1
              AND (i.Status='CapCuu_ChuaThanhToan' OR (r.RecordType=N'Cấp cứu' AND i.Status IN (:paid)))
            ORDER BY r.TriageLevel,r.TriageTime,r.RecordID
            """).param("paid",DoctorBilling.PAID).query().listOfRows();
        var model=new HashMap<String,Object>();
        model.put("activeCount",rows.size());
        double seconds=rows.stream().map(row->(Number)row.get("seconds")).filter(Objects::nonNull).mapToDouble(Number::doubleValue).average().orElse(0);
        model.put("avgWait",BigDecimal.valueOf(seconds/60).setScale(1,RoundingMode.HALF_EVEN));
        for(int level=1;level<=5;level++){
            final int current=level;
            model.put("triage"+level,rows.stream().filter(r->Objects.equals(r.get("TriageLevel"),current)).toList());
        }
        var counts=db.sql("""
            SELECT COUNT(CASE WHEN COALESCE(r.RecordType,'') IN (N'Xuất viện',N'Khám ngoại trú','') THEN 1 END) completedCount,
                   COUNT(CASE WHEN r.RecordType IN (N'Nhập viện',N'Chuyển viện') THEN 1 END) transferredCount
            FROM dbo.MedicalRecords r LEFT JOIN dbo.Invoices i ON i.RecordID=r.RecordID WHERE r.IsEmergency=1
            AND r.VisitDate>=CONVERT(date,GETDATE()) AND COALESCE(i.Status,'')<>'CapCuu_ChuaThanhToan'
            """).query().singleRow();
        model.putAll(counts);
        var doctors=db.sql("SELECT e.EmpID,e.FullName,e.JobTitle,e.Specialty "+DOCTORS+" ORDER BY e.FullName").query().listOfRows();
        if(doctors.isEmpty()) doctors=db.sql("SELECT TOP(20) EmpID,FullName,JobTitle,Specialty FROM dbo.Employees ORDER BY EmpID").query().listOfRows();
        model.put("doctors",doctors);
        model.put("departments",db.sql(DEPARTMENTS).query().listOfRows());
        return model;
    }

    private enum Access { READ, CLINICAL, BILLING }

    private Map<String,Object> record(int id,Access access) {
        String sql="""
            SELECT r.PatientID,r.VitalSigns,r.RecordType,i.InvoiceID,i.Status FROM dbo.MedicalRecords r %s
            LEFT JOIN dbo.Invoices i %s ON i.RecordID=r.RecordID WHERE r.RecordID=? AND r.IsEmergency=1
            """;
        String lock=access!=Access.READ?"WITH(UPDLOCK,HOLDLOCK)":"";
        var row=db.sql(sql.formatted(lock,lock)).param(id).query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
        boolean paidActive=access==Access.CLINICAL && "Cấp cứu".equals(row.get("RecordType"))
                && DoctorBilling.PAID.contains(Objects.toString(row.get("Status"),""));
        if(access!=Access.READ && !paidActive && !CashierBilling.EMERGENCY.equals(row.get("Status")))
            throw new IllegalArgumentException("Hồ sơ cấp cứu đã chốt hoặc hóa đơn không còn ở trạng thái ghi nợ.");
        return row;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> examine(int id) {
        record(id,Access.READ);
        var model=visits.view(0,id,true,true);
        model.put("demographics",db.sql("""
            SELECT p.PatientCode,CONVERT(char(10),p.DOB,23) dob,COALESCE(YEAR(GETDATE())-YEAR(p.DOB),30) age,i.TotalAmount
            FROM dbo.MedicalRecords r JOIN dbo.Patients p ON r.PatientID=p.PatientID LEFT JOIN dbo.Invoices i ON i.RecordID=r.RecordID WHERE r.RecordID=?
            """).param(id).query().singleRow());
        model.put("debtItems",db.sql("""
            SELECT d.ItemName,d.Quantity,d.Quantity*d.UnitPrice amount FROM dbo.InvoiceDetails d JOIN dbo.Invoices i ON d.InvoiceID=i.InvoiceID
            WHERE i.RecordID=? AND d.ItemType<>N'Tiền khám' ORDER BY d.InvDetailID
            """).param(id).query().listOfRows());
        model.put("departments",db.sql(DEPARTMENTS).query().listOfRows());
        return model;
    }

    private static String field(Map<String,String> form,String key) {
        String s=form.get(key);
        return s==null || s.isBlank()?null:s.strip();
    }
    private static int level(int value) {
        if(value<1 || value>5) throw new IllegalArgumentException("Vui lòng chọn mức phân loại từ 1 đến 5.");
        return value;
    }
    private static String observation(Map<String,Object> vitals) {
        var fields=new StringJoiner("|");
        for(String k:List.of("BloodPressure","PulseRate","Temperature","SpO2")) fields.add(Objects.toString(vitals.get(k),""));
        return fields.add(LocalDateTime.now().format(STAMP)).toString();
    }

    public Map<String,Object> lookup(String phone) {
        if (phone.isBlank()) return Map.of("success",false);
        var rows=db.sql("""
            SELECT TOP(2) PatientID,FullName,PatientCode,Gender,COALESCE(YEAR(GETDATE())-YEAR(DOB),30) age,COALESCE(Address,'') Address
            FROM dbo.Patients WHERE Phone=? ORDER BY PatientID
            """).param(phone).query().listOfRows();
        if (rows.size()>1) return Map.of("success",false,"ambiguous",true);
        if (rows.size()==1) {
            var row=rows.getFirst();
            return Map.of(
                "success",true,
                "patientId",row.get("PatientID"),
                "fullName",Objects.toString(row.get("FullName"),""),
                "patientCode",Objects.toString(row.get("PatientCode"),""),
                "age",row.get("age"),
                "gender",Boolean.TRUE.equals(row.get("Gender")),
                "address",Objects.toString(row.get("Address"),"")
            );
        }
        return Map.of("success",false);
    }

    private int existingPatient(Map<String,Object> row, Map<String,String> form, boolean matched) {
        int id = (int) row.get("PatientID");
        String age = field(form,"Age"), gender = field(form,"Gender");
        // Tuổi ước lượng không thay thế ngày sinh đã xác minh.
        if (!row.get("FullName").toString().strip().equalsIgnoreCase(field(form,"FullName"))
                || (age != null && !age.equals(row.get("age").toString()))
                || (gender != null && !gender.equals(row.get("Gender").toString()))) {
            throw new IllegalArgumentException("Thông tin không khớp hồ sơ. Hãy tìm lại theo số điện thoại và xác minh danh tính.");
        }
        String address = field(form,"Address");
        String previous = Objects.toString(row.get("Address"),"").strip();
        if (address != null && !address.equals(previous)) {
            if (!matched || !previous.equals(form.getOrDefault("OriginalAddress","").strip()))
                throw new IllegalArgumentException("Vui lòng tìm lại hồ sơ và kiểm tra địa chỉ trước khi cập nhật.");
            db.sql("UPDATE dbo.Patients SET Address=? WHERE PatientID=?").param(address).param(id).update();
        }
        return id;
    }

    private int patient(Map<String,String> form) {
        boolean anonymous=Boolean.parseBoolean(form.get("IsAnonymous"));
        String phone=anonymous?null:field(form,"Phone");
        String selected = anonymous ? null : field(form,"MatchedPatientId");
        if (phone != null || selected != null) {
            var found=db.sql("""
                    SELECT TOP(2) PatientID,FullName,Gender,YEAR(GETDATE())-YEAR(DOB) age,Address
                    FROM dbo.Patients WITH (UPDLOCK,HOLDLOCK) WHERE Phone=? ORDER BY PatientID
                    """).param(phone).query().listOfRows();
            if (found.size()>1) throw new IllegalArgumentException("Nhiều hồ sơ cùng số điện thoại. Vui lòng xác minh danh tính trước khi tiếp nhận theo số này.");
            if (selected != null && (found.isEmpty() || !selected.equals(found.getFirst().get("PatientID").toString())))
                throw new IllegalArgumentException("Hồ sơ đã thay đổi. Vui lòng tìm lại theo số điện thoại.");
            if (!found.isEmpty()) return existingPatient(found.getFirst(),form,selected != null);
        }
        String prefix=(anonymous?"CC-":"BN")+LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)+"-";
        int seq=db.sql("SELECT COALESCE(MAX(TRY_CONVERT(int,SUBSTRING(PatientCode,LEN(:prefix)+1,20))),0)+1 FROM dbo.Patients WITH(UPDLOCK,HOLDLOCK) WHERE PatientCode LIKE :prefix+'%'")
                .param("prefix",prefix).query(Integer.class).single();
        String code=prefix+String.format(Locale.ROOT,"%03d",seq);
        int age=Integer.parseInt(Objects.requireNonNullElse(field(form,"Age"),"30"));
        if(age<0) throw new IllegalArgumentException("Tuổi không hợp lệ.");
        return db.sql("""
            INSERT dbo.Patients(PatientCode,FullName,DOB,Gender,Phone,Address,Notes)
            OUTPUT inserted.PatientID VALUES(?,?,?,?,?,?,?)
            """).param(code).param(Objects.requireNonNullElse(field(form,"FullName"),anonymous?"BN CẤP CỨU "+code:"Bệnh nhân Cấp cứu"))
            .param(LocalDate.now().minusYears(age)).param(Boolean.parseBoolean(form.get("Gender"))).param(phone)
            .param(anonymous?"Không rõ":Objects.requireNonNullElse(field(form,"Address"),"Chưa rõ"))
            .param(anonymous?"Bệnh nhân cấp cứu - chưa xác định danh tính.":"Bệnh nhân cấp cứu.").query(Integer.class).single();
    }

    @Transactional
    public int triage(int employee,Map<String,String> form) {
        var data=VitalSigns.fromForm(form);
        int doctor=Integer.parseInt(Objects.requireNonNullElse(field(form,"DoctorId"),"0"));
        data.put("doctor",doctor>0?doctor:employee);data.put("level",level(Integer.parseInt(form.get("TriageLevel"))));
        data.put("notes",field(form,"TriageNotes"));data.put("vitals",observation(data));
        int patient=patient(form);data.put("patient",patient);
        int id=db.sql("""
            INSERT dbo.MedicalRecords(PatientID,DoctorID,VisitDate,RecordType,Symptoms,IsEmergency,TriageLevel,TriageTime,TriageNotes,
                  BloodPressure,PulseRate,Temperature,Height,Weight,SpO2,VitalSigns)
            OUTPUT inserted.RecordID VALUES(:patient,:doctor,GETDATE(),N'Cấp cứu',COALESCE(:notes,N'Chấn thương / Cấp cứu khẩn cấp'),1,
                  :level,GETDATE(),:notes,:BloodPressure,:PulseRate,:Temperature,:Height,:Weight,:SpO2,:vitals)
            """).params(data).query(Integer.class).single();
        int invoice=db.sql("""
            INSERT dbo.Invoices(PatientID,RecordID,TotalAmount,BhytAmount,DiscountAmount,PatientAmount,Status,PaymentMethod,Notes)
            OUTPUT inserted.InvoiceID VALUES(?,?,150000,0,0,150000,'CapCuu_ChuaThanhToan',N'Chuyển khoản',N'Hóa đơn ghi nợ cấp cứu ban đầu')
            """).param(patient).param(id).query(Integer.class).single();
        db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Tiền khám',0,N'Tiền khám lâm sàng cấp cứu',1,150000)").param(invoice).update();
        return id;
    }

    @Transactional
    public void retriage(int id,int priority,String notes) {
        record(id,Access.CLINICAL);
        db.sql("""
            UPDATE dbo.MedicalRecords SET TriageLevel=:level,TriageNotes=CASE WHEN NULLIF(:notes,'') IS NULL THEN TriageNotes
            ELSE CONCAT_WS(' | ',NULLIF(TriageNotes,''),:notes) END WHERE RecordID=:id
            """).param("level",level(priority)).param("notes",notes).param("id",id).update();
    }

    @Transactional
    public void identify(int id,int patient,Map<String,String> form) {
        if(!Objects.equals(record(id,Access.CLINICAL).get("PatientID"),patient)) throw DoctorVisitService.missing();
        String name=field(form,"fullName");
        if(name==null) throw new IllegalArgumentException("Vui lòng nhập họ tên thật.");
        String dob=field(form,"dob");
        db.sql("""
            UPDATE dbo.Patients SET FullName=?,DOB=COALESCE(?,DOB),Gender=?,Phone=?,Address=?,CitizenID=?,Notes=N'Đã xác thực danh tính sau cấp cứu.' WHERE PatientID=?
            """).param(name).param(dob==null?null:LocalDate.parse(dob)).param(Boolean.parseBoolean(form.get("gender")))
              .param(field(form,"phone")).param(field(form,"address")).param(field(form,"citizenId")).param(patient).update();
    }

    @Transactional
    public void save(int id,Map<String,String> form) {
        var row=record(id,Access.CLINICAL);
        String section=Objects.toString(form.get("section"),"");
        if (!section.equals("vitals") && !section.equals("clinical")) throw new IllegalArgumentException("Vui lòng chọn biểu mẫu cần lưu.");
        var data=section.equals("vitals")?VitalSigns.fromForm(form):new HashMap<String,Object>();
        String history=Objects.toString(row.get("VitalSigns"),"");
        boolean clinical="clinical".equals(form.get("section"));
        if (!clinical && List.of("BloodPressure","PulseRate","Temperature","SpO2").stream().anyMatch(k->data.get(k)!=null)) {
            history=(history.isBlank()?"":history+";")+observation(data);
        }
        if (!clinical) {
            int bytes=db.sql("SELECT COL_LENGTH('dbo.MedicalRecords','VitalSigns')").query(Integer.class).single();
            if(bytes>=0 && history.length()>bytes/2) throw new IllegalArgumentException("Cột VitalSigns đã đầy. Chưa lưu lần đo mới; các lần đo trước vẫn còn nguyên.");
        }
        data.put("history",history);data.put("id",id);
        for(String k:List.of("Symptoms","Diagnosis","Conclusion","IcdCode","Notes")) data.put(k,field(form,k));
        if (!"vitals".equals(form.get("section"))) db.sql("""
            UPDATE dbo.MedicalRecords SET Symptoms=:Symptoms,Diagnosis=:Diagnosis,Conclusion=:Conclusion,ICD_Code=:IcdCode,Notes=:Notes WHERE RecordID=:id
            """).params(data).update();
        if(!clinical) db.sql("""
            UPDATE dbo.MedicalRecords SET BloodPressure=:BloodPressure,PulseRate=:PulseRate,Temperature=:Temperature,
                   SpO2=:SpO2,VitalSigns=:history WHERE RecordID=:id
            """).params(data).update();
    }

    public List<Map<String,String>> history(int id) {
        String history=Objects.toString(record(id,Access.READ).get("VitalSigns"),"");
        List<Map<String,String>> entries=new ArrayList<>();
        for(String entry:history.split(";")) {
            String[] parts=entry.split("\\|",-1);
            if(parts.length>=5) entries.add(Map.of("bloodPressure",parts[0],"pulseRate",parts[1],"temperature",parts[2],"spO2",parts[3],"time",parts[4]));
        }
        return entries;
    }

    @Transactional
    public void order(int id,int employee,int service,String note) {
        int invoice=(int)record(id,Access.BILLING).get("InvoiceID");
        var item=db.sql("SELECT ServiceName,BasePrice FROM dbo.MedicalServices WHERE ServiceID=?").param(service)
            .query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
        db.sql("INSERT dbo.RecordServices(RecordID,DoctorID,ServiceID,ExecuteDate,Status,ResultValue) VALUES(?,?,?,GETDATE(),N'Chờ thực hiện',?)")
            .param(id).param(employee).param(service).param(note).update();
        db.sql("INSERT dbo.InvoiceDetails(InvoiceID,ItemType,ItemID,ItemName,Quantity,UnitPrice) VALUES(?,N'Dịch vụ',?,?,1,?)")
            .param(invoice).param(service).param(item.get("ServiceName")).param(item.get("BasePrice")).update();
        billing.adjust(invoice,(BigDecimal)item.get("BasePrice"));
    }

    @Transactional
    public void deleteOrder(int id,int rsId) {
        int invoice=(int)record(id,Access.BILLING).get("InvoiceID");
        var item=db.sql("SELECT ServiceID,Status FROM dbo.RecordServices WITH(UPDLOCK,HOLDLOCK) WHERE RS_ID=? AND RecordID=?")
            .param(rsId).param(id).query().listOfRows().stream().findFirst().orElseThrow(DoctorVisitService::missing);
        if(!"Chờ thực hiện".equals(Objects.toString(item.get("Status"),"")))
            throw new IllegalArgumentException("Chỉ có thể hủy chỉ định khi dịch vụ chưa được thực hiện.");
        db.sql("DELETE FROM dbo.RecordServices WHERE RS_ID=? AND RecordID=?").param(rsId).param(id).update();
        BigDecimal removed=db.sql("""
            DELETE TOP(1) FROM dbo.InvoiceDetails OUTPUT deleted.Quantity*deleted.UnitPrice
            WHERE InvoiceID=? AND ItemType=N'Dịch vụ' AND ItemID=?
            """).param(invoice).param(item.get("ServiceID")).query(BigDecimal.class).optional().orElse(BigDecimal.ZERO);
        if(removed.signum()>0) billing.adjust(invoice,removed.negate());
    }

    @Transactional
    public void prescribe(int id,int employee,Integer rx,List<Integer> medicines,List<Integer> quantities,List<String> dosages,boolean delete) {
        int invoice=(int)record(id,Access.BILLING).get("InvoiceID");
        billing.updatePrescription(employee,id,invoice,rx,medicines,quantities,dosages,delete,true,false);
    }

    @Transactional
    public void finish(int id,String action,Map<String,String> form) {
        var visit=record(id,Access.CLINICAL);
        String type,conclusion,note;Integer dept=null;
        String reason=field(form,"transferReason");
        if ("Discharge".equals(action)) {
            type="Xuất viện";conclusion=field(form,"conclusion");note="Xuất viện: "+Objects.toString(field(form,"dischargeNotes"),"");
        } else if ("ChuyenKhoa".equals(form.get("transferType"))) {
            dept=Integer.valueOf(form.get("targetDeptId"));
            String name=db.sql("SELECT DeptName FROM dbo.Departments WHERE DeptID=? AND DeptName<>N'Khoa Cấp cứu' AND DeptName NOT LIKE N'%Hành chính%'")
                .param(dept).query(String.class).optional().orElseThrow(()->new IllegalArgumentException("Vui lòng chọn khoa tiếp nhận."));
            type="Nhập viện";conclusion="Chuyển viện nội bộ - Nhập viện khoa: "+name;
            note="Đã chuyển bệnh nhân #"+id+" nhập viện tại "+name+". Lý do: "+Objects.requireNonNullElse(reason,"Cấp cứu ổn định");
        } else if ("ChuyenVien".equals(form.get("transferType"))) {
            String hospital=Objects.requireNonNullElse(field(form,"targetHospital"),"Bệnh viện đa khoa tỉnh");
            type="Chuyển viện";conclusion="Chuyển viện tuyến trên: "+hospital;
            note="Đã chuyển bệnh nhân #"+id+" tới "+hospital+". Lý do: "+Objects.requireNonNullElse(reason,"Vượt quá khả năng chuyên môn");
        } else throw new IllegalArgumentException("Hình thức chuyển viện không hợp lệ.");
        db.sql("UPDATE dbo.MedicalRecords SET RecordType=?,Conclusion=?,TargetDeptId=?,Notes=CONCAT_WS(' | ',NULLIF(Notes,''),?) WHERE RecordID=?")
            .param(type).param(conclusion).param(dept).param(note).param(id).update();
        if(CashierBilling.EMERGENCY.equals(visit.get("Status"))) {
            db.sql("UPDATE dbo.Invoices SET Status='ChuaThanhToan',Notes=CONCAT_WS(' | ',NULLIF(Notes,''),?) WHERE InvoiceID=? AND Status=?")
                .param("Chốt hóa đơn do "+type).param(visit.get("InvoiceID")).param(CashierBilling.EMERGENCY).update();
        }
    }
}
