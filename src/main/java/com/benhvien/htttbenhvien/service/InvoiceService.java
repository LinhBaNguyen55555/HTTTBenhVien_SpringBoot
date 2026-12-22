package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.dto.request.InvoiceRequest;
import com.benhvien.htttbenhvien.dto.response.InvoiceRow;
import com.benhvien.htttbenhvien.repository.InvoiceRepository;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvoiceService {
    private final InvoiceRepository repository;
    @org.springframework.beans.factory.annotation.Value("${hospital.payment-ledger-enabled:false}")
    private boolean ledgerEnabled;
    private final PrescriptionPayments payments;
    public InvoiceService(InvoiceRepository repository,PrescriptionPayments payments) { this.repository=repository; this.payments=payments; }

    public List<InvoiceRow> find(String search,String status) {
        Set<String> matches = switch (status) {
            case "DaThanhToan" -> DoctorBilling.PAID;
            case "ChuaThanhToan" -> DoctorBilling.UNPAID;
            default -> Set.of(status);
        };
        return repository.find(search, status.isEmpty(), matches, DoctorBilling.PAID, DoctorBilling.UNPAID);
    }

    public InvoiceRow invoice(int id) {
        return repository.findById(id, DoctorBilling.PAID, DoctorBilling.UNPAID).stream()
                 .findFirst().orElseThrow(DoctorVisitService::missing);
    }

    public List<InvoiceRow.Line> lines(int id) {
        return repository.lines(id);
    }

    public Map<String,Object> options() {
        return Map.of("patients",repository.patients(),
                      "records",repository.records());
    }

    private boolean lock(int id) {
        var rows=repository.lock(id);
        if(rows.isEmpty()) return false;
        if(payments.linked(id))
            throw new IllegalArgumentException("Hóa đơn đã liên kết với phiếu thu thuốc phát sinh. Vui lòng giữ nguyên hóa đơn gốc.");
        if(DoctorBilling.PAID.contains(Objects.toString(rows.getFirst().get("Status"),"")))
            throw new IllegalArgumentException("Hóa đơn đã thanh toán không được sửa hoặc xóa. Vui lòng đối soát với thu ngân.");
        if(ledgerEnabled && repository.transactionCount(id)>0)
            throw new IllegalArgumentException("Hóa đơn có lịch sử giao dịch VNPay. Vui lòng đối soát, không sửa hoặc xóa trực tiếp.");
        return true;
    }
    private static String at(List<String> values,int idx,String fallback) {
        return idx<values.size() && !values.get(idx).isBlank() ? values.get(idx) : fallback;
    }

    private static BigDecimal money(String input) {
        var amount=input==null || input.isBlank()?BigDecimal.ZERO:new BigDecimal(input);
        if (amount.signum()<0 || amount.stripTrailingZeros().scale()>2 || amount.compareTo(BigDecimal.TEN.pow(16))>=0)
            throw new IllegalArgumentException("Số tiền không hợp lệ.");
        return amount;
    }

    @Transactional
    public int save(Integer id,InvoiceRequest form) {
        if (id!=null && !lock(id)) throw DoctorVisitService.missing();
        String record=form.recordId(),patient=form.patientId();
        if (record==null || record.isBlank() || patient==null || patient.isBlank() ||
            repository.matchingRecordCount(record, patient)!=1)
            throw new IllegalArgumentException("Vui lòng chọn bệnh án của bệnh nhân lập hóa đơn.");
        var existing=repository.lockForRecord(record);
        if (!existing.isEmpty() && !Objects.equals(existing.getFirst(),id))
            throw new IllegalArgumentException("Bệnh án này đã có hóa đơn.");
        var insurance=money(form.bhytAmount());
        var discount=money(form.discountAmount());
        String method = form.method() == null || form.method().isBlank() ? "Tiền mặt" : form.method();
        String status = form.status() == null || form.status().isBlank() ? "ChuaThanhToan" : form.status();
        List<String> names = form.names(), quantities = form.quantities(), prices = form.prices();
        if (!Set.of("ChuaThanhToan","DaThanhToan","Huy","ChuaChot","CapCuu_ChuaThanhToan").contains(status))
            throw new IllegalArgumentException("Trạng thái hóa đơn không hợp lệ.");
        if (!Set.of("Tiền mặt","Thẻ","Chuyển khoản").contains(method))
            throw new IllegalArgumentException("Vui lòng thực hiện thanh toán trực tuyến tại quầy thu ngân.");
        List<String> lineIds=form.detailIds();
        List<String> lineTypes=form.types();
        if (names.isEmpty() || quantities.size()!=names.size() || prices.size()!=names.size()
                || (!lineTypes.isEmpty() && lineTypes.size()!=names.size())
                || (id!=null && lineIds.size()!=names.size()))
            throw new IllegalArgumentException("Vui lòng kiểm tra các dòng chi tiết hóa đơn.");
        var total=BigDecimal.ZERO;
        for (int i=0;i<names.size();i++) {
            if (names.get(i).isBlank() || quantities.get(i).isBlank() || prices.get(i).isBlank())
                throw new IllegalArgumentException("Cần nhập đủ tên, số lượng và đơn giá.");
            int qty=Integer.parseInt(at(quantities,i,"1"));
            if (qty<=0) throw new IllegalArgumentException("Số lượng phải lớn hơn 0.");
            total=total.add(money(at(prices,i,"0")).multiply(BigDecimal.valueOf(qty)));
        }
        var due=CashierBilling.amountDue(total,insurance,discount);
        var data=new HashMap<String,Object>();
        data.put("patient",patient);data.put("record",record);data.put("insurance",insurance);data.put("discount",discount);
        data.put("total",total);data.put("due",due);data.put("method",method);data.put("status",status);data.put("notes",form.notes());
        var previous=new HashSet<Integer>();
        if (id==null) {
            id=repository.insert(data);
        } else {
            repository.update(data, id);
            previous.addAll(repository.detailIds(id));
        }

        for (int i=0;i<names.size();i++) {
            String type=at(lineTypes,i,"Khác"),lineId=at(lineIds,i,"");
            int qty=Integer.parseInt(at(quantities,i,"1"));
            if (qty<=0) throw new IllegalArgumentException("Số lượng phải lớn hơn 0.");
            var price=money(at(prices,i,"0"));

            if (lineId.isEmpty()) {
                repository.insertLine(id, type, names.get(i), qty, price);
            } else {
                int key=Integer.parseInt(lineId);
                if (!previous.remove(key)) throw new IllegalArgumentException("Khoản mục không thuộc hóa đơn này.");
                repository.updateLine(type, names.get(i), qty, price, key, id);
            }
        }
        if (!previous.isEmpty()) repository.deleteSelectedLines(id, previous);
        return id;
    }

    @Transactional
    public void delete(int id) {
        if (!lock(id)) return;
        repository.deleteLines(id);
        repository.delete(id);
    }
}
