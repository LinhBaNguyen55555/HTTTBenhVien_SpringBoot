package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.security.HospitalPrincipal;
import com.benhvien.htttbenhvien.security.Workspace;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RecordServiceDirectory {
    private final JdbcClient db;
    private static final String SELECT="""
        SELECT rs.RS_ID RsId,rs.RecordID,rs.ServiceID,rs.DoctorID,rs.ResultValue,rs.ResultImages,rs.Status,
               CONVERT(char(10),rs.ExecuteDate,23) ExecuteDate,CONVERT(char(10),rs.ExecuteDate,103) dateShort,
               FORMAT(rs.ExecuteDate,'dd/MM/yyyy HH:mm') dateFull,p.FullName PatientName,s.ServiceName,e.FullName DoctorName
        FROM dbo.RecordServices rs %s JOIN dbo.MedicalRecords r ON r.RecordID=rs.RecordID
        JOIN dbo.Patients p ON p.PatientID=r.PatientID JOIN dbo.MedicalServices s ON s.ServiceID=rs.ServiceID
        LEFT JOIN dbo.Employees e ON e.EmpID=rs.DoctorID
        """;
    private static final String SCOPE="(:doctor IS NULL OR rs.DoctorID=:doctor)";
    private final LabImageStorage images;
    public RecordServiceDirectory(JdbcClient db, LabImageStorage images) {
        this.db=db;
        this.images=images;
    }

    static Integer doctor(HospitalPrincipal user) {
        if(user.role()!=Workspace.DOCTOR) return null;
        if(user.employeeId()==null) throw DoctorVisitService.missing();
        return user.employeeId();
    }

    public Map<String,Object> page(HospitalPrincipal user,String search,String filter) {
        var rows=db.sql(SELECT.formatted("")+" WHERE "+SCOPE+"""
             AND (:q='' OR CHARINDEX(:q,p.FullName)>0 OR CHARINDEX(:q,s.ServiceName)>0 OR CHARINDEX(:q,e.FullName)>0)
             ORDER BY rs.ExecuteDate DESC,rs.RS_ID DESC
            """).param("doctor",doctor(user)).param("q",search).query().listOfRows().stream()
                .filter(r->filter.isBlank() || state((String)r.get("Status")).equals(state(filter))).toList();
        rows.forEach(r->r.put("displayStatus",state((String)r.get("Status"))));
        Map<String,Object> model=new HashMap<>();
        model.put("rows",rows);
        for(String st:List.of("Chờ thực hiện","Đang thực hiện","Đã có kết quả"))
            model.put(st.equals("Chờ thực hiện")?"pending":st.equals("Đang thực hiện")?"processing":"completed",
                    rows.stream().filter(r->st.equals(state((String)r.get("Status")))).count());
        return model;
    }
    public static String state(String status) {
        return switch(Objects.toString(status,"")){
            case "ChoThucHien","Pending","New","Mới" -> "Chờ thực hiện";
            case "DangThucHien","InProgress","Processing" -> "Đang thực hiện";
            case "HoanThanh","Hoàn thành","DaCoKetQua","Completed","Done" -> "Đã có kết quả";
            default -> Objects.toString(status,"");
        };
    }
    public Map<String,Object> get(HospitalPrincipal user,int id,boolean lock) {
        var rows=db.sql(SELECT.formatted(lock?"WITH(UPDLOCK,HOLDLOCK)":"")+" WHERE rs.RS_ID=:id AND "+SCOPE)
                .param("doctor",doctor(user)).param("id",id).query().listOfRows();
        if(rows.isEmpty()) throw DoctorVisitService.missing();
        var row=rows.getFirst();
        row.put("displayStatus",state((String)row.get("Status")));
        return row;
    }

    public Map<String,Object> options(HospitalPrincipal user) {
        Integer scope=doctor(user);
        var records=db.sql("""
            SELECT r.RecordID id,CONCAT('BA #',r.RecordID,' - ',p.FullName) label FROM dbo.MedicalRecords r
            JOIN dbo.Patients p ON p.PatientID=r.PatientID WHERE :doc IS NULL OR r.DoctorID=:doc
            OR EXISTS(SELECT 1 FROM dbo.RecordServices rs WHERE rs.RecordID=r.RecordID AND rs.DoctorID=:doc)
            ORDER BY r.RecordID DESC
            """).param("doc",scope).query().listOfRows();
        var doctors=db.sql("SELECT EmpID id,FullName label FROM dbo.Employees WHERE JobTitle=N'Bác sĩ' AND (:doc IS NULL OR EmpID=:doc) ORDER BY FullName")
                .param("doc",scope).query().listOfRows();
        return Map.of("RecordId",records,"DoctorId",doctors,"ServiceId",db.sql("SELECT ServiceID id,ServiceName label FROM dbo.MedicalServices ORDER BY ServiceName").query().listOfRows());
    }

    private boolean billed(int record,int service) {
        return db.sql("""
                SELECT COUNT(*) FROM dbo.InvoiceDetails d WITH(UPDLOCK,HOLDLOCK) JOIN dbo.Invoices i ON d.InvoiceID=i.InvoiceID
                WHERE i.RecordID=? AND d.ItemType=N'Dịch vụ' AND d.ItemID=? AND COALESCE(i.Status,'')<>'Huy'
                """).param(record).param(service).query(Integer.class).single()>0;
    }
    @Transactional
    public void save(HospitalPrincipal user,Integer id,Map<String,String> f,List<MultipartFile> files) {
        Map<String,Object> old=id==null?Map.of():get(user,id,true);
        int record=Integer.parseInt(f.get("RecordId")),service=Integer.parseInt(f.get("ServiceId")),doctor=Integer.parseInt(f.get("DoctorId"));
        Integer scope=doctor(user);
        if(scope!=null && (scope!=doctor || (!Objects.equals(old.get("RecordID"),record) &&
            db.sql("SELECT COUNT(*) FROM dbo.MedicalRecords WHERE RecordID=? AND DoctorID=?").param(record).param(scope).query(Integer.class).single()==0)))
            throw DoctorVisitService.missing();
        if(db.sql("SELECT COUNT(*) FROM dbo.Employees WHERE EmpID=? AND JobTitle=N'Bác sĩ'").param(doctor).query(Integer.class).single()==0
                && !Objects.equals(old.get("DoctorID"),doctor)) throw new IllegalArgumentException("Vui lòng chọn bác sĩ thực hiện.");
        if(id!=null && (!Objects.equals(old.get("RecordID"),record) || !Objects.equals(old.get("ServiceID"),service))
                && billed((int)old.get("RecordID"),(int)old.get("ServiceID")))
            throw new IllegalArgumentException("Chỉ định đã có trên hóa đơn. Hãy điều chỉnh dịch vụ từ màn hình khám.");
        String img=f.get("ResultImages");
        String raw=f.get("ExecuteDate"),status=f.get("Status");
        LocalDate date=raw==null || raw.isBlank()?null:LocalDate.parse(raw);
        if(status==null || status.isBlank()) status="Chờ thực hiện";
        if(id!=null && !state((String)old.get("Status")).equals(state(status)) && billed(record,service)){
            String previous=state((String)old.get("Status"));
            if(previous.equals("Đã có kết quả") || previous.equals("Đang thực hiện") && !state(status).equals("Đã có kết quả"))
                throw new IllegalArgumentException("Chỉ định đang thực hiện hoặc đã có kết quả không thể chuyển về trạng thái chờ.");
            if(db.sql("""
                SELECT COUNT(*) FROM dbo.MedicalRecords r WHERE r.RecordID=:record AND (r.IsEmergency=1 OR EXISTS(
                    SELECT 1 FROM dbo.Invoices i JOIN dbo.InvoiceDetails d ON d.InvoiceID=i.InvoiceID
                    WHERE i.RecordID=r.RecordID AND d.ItemType=N'Dịch vụ' AND d.ItemID=:service
                    AND i.Status IN ('DaThanhToan',N'Đã thanh toán','Paid','Completed',N'Hoàn thành')))
                """).param("record",record).param("service",service).query(Integer.class).single()==0)
                throw new IllegalArgumentException("Chỉ định đang chờ thanh toán. Vui lòng đối chiếu với quầy thu ngân.");
        }
        if(id!=null && Objects.equals(state((String)old.get("Status")),status)) status=(String)old.get("Status");
        String previous = (String)old.get("ResultImages");
        boolean sameRecord = Objects.equals(record, old.get("RecordID"));
        if (!Objects.equals(img, previous) || !sameRecord || (files != null && files.stream().anyMatch(file -> !file.isEmpty()))) {
            img = images.combine(img, sameRecord ? previous : null, files);
        }
        String sql=id==null?"""
            INSERT dbo.RecordServices(RecordID,ServiceID,DoctorID,ResultValue,ResultImages,Status,ExecuteDate)
            VALUES(:record,:service,:doctor,:result,:img,:status,COALESCE(:date,GETDATE()))
            """:"""
            UPDATE dbo.RecordServices SET RecordID=:record,ServiceID=:service,DoctorID=:doctor,ResultValue=:result,ResultImages=:img,
                Status=:status,ExecuteDate=CASE WHEN CAST(ExecuteDate AS date)=:date THEN ExecuteDate ELSE :date END WHERE RS_ID=:id
            """;
        var cmd=db.sql(sql).param("record",record).param("service",service).param("doctor",doctor)
                .param("result",f.get("ResultValue")).param("img",img).param("status",status).param("date",date);
        if(id!=null)cmd=cmd.param("id",id);
        cmd.update();
    }
    @Transactional
    public void delete(HospitalPrincipal user,int id) {
        var old=get(user,id,true);
        if(billed((int)old.get("RecordID"),(int)old.get("ServiceID")))
            throw new IllegalArgumentException("Chỉ định đã có trên hóa đơn. Hãy thu hồi từ màn hình khám để điều chỉnh số tiền.");
        db.sql("DELETE dbo.RecordServices WHERE RS_ID=?").param(id).update();
    }
}
