package com.benhvien.htttbenhvien.service;

import com.benhvien.htttbenhvien.repository.PharmacyRepository;
import com.benhvien.htttbenhvien.dto.request.DispenseRequest;
import com.benhvien.htttbenhvien.repository.InvoiceRepository;
import com.benhvien.htttbenhvien.dto.request.InvoiceRequest;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PaymentRulesTests {
    @ParameterizedTest
    @CsvSource({"250000,50000,10000,190000","250000,200000,50000,0","0,0,0,0","100.25,50.10,0.15,50.00"})
    void calculatesPatientShareIncludingFullyCoveredInvoice(String total,String insurance,String discount,String due) {
        assertThat(CashierBilling.amountDue(new BigDecimal(total),new BigDecimal(insurance),new BigDecimal(discount)))
                .isEqualByComparingTo(due);
    }

    @ParameterizedTest
    @CsvSource({"250000,200000,50001","250000,250001,0","250000,0,250001","0,0,0.01"})
    void rejectsCombinedInsuranceAndDiscountAboveInvoice(String total,String insurance,String discount) {
        assertThatIllegalArgumentException().isThrownBy(()->CashierBilling.amountDue(
                new BigDecimal(total),new BigDecimal(insurance),new BigDecimal(discount)))
                .withMessage(CashierBilling.EXCESS_REDUCTION);
    }

    @ParameterizedTest
    @CsvSource({"-1,0,0","100,-1,0","100,0,-1","100,0.001,0","10000000000000000,0,0"})
    void rejectsInvalidMoneyAtServiceBoundary(String total,String insurance,String discount) {
        assertThatIllegalArgumentException().isThrownBy(()->CashierBilling.amountDue(
                new BigDecimal(total),new BigDecimal(insurance),new BigDecimal(discount)));
    }

    @Test void rejectsMissingMoneyWithoutNullPointer() {
        assertThatIllegalArgumentException().isThrownBy(()->CashierBilling.amountDue(BigDecimal.TEN,null,BigDecimal.ZERO));
    }

    @Test void debtStatesMatchCollectibleInvoiceStates() {
        assertThat(CashierBilling.DEBT_STATUSES).containsAll(DoctorBilling.UNPAID).contains("CapCuu_ChuaThanhToan")
                .doesNotContain("ChuaChot","Huy","Paid","DaThanhToan");
        for(String state:CashierBilling.DEBT_STATUSES) assertThat(CashierBilling.collectible(state)).isTrue();
    }

    @Test void expiredSecondMedicineStopsBeforeAnyStockOrFinancialWrite() {
        var db=mock(JdbcClient.class,RETURNS_DEEP_STUBS);
        var payments=mock(PrescriptionPayments.class);
        when(db.sql(startsWith("SELECT p.RecordID")).param(7).query().listOfRows())
                .thenReturn(List.of(Map.of("RecordID",1,"PatientID",2)));
        var healthy=new HashMap<String,Object>();
        healthy.put("Quantity",2);healthy.put("Price",new BigDecimal("100"));healthy.put("StockQuantity",5);
        healthy.put("lineTotal",new BigDecimal("200"));healthy.put("MedicineName","Thuốc còn hạn");healthy.put("expired",false);
        var expired=new HashMap<String,Object>(healthy);
        expired.put("MedicineName","Thuốc hết hạn");expired.put("expired",true);
        when(db.sql(startsWith("SELECT d.PrescriptionID")).param(7).query().listOfRows()).thenReturn(List.of(healthy,expired));
        when(db.sql(startsWith("SELECT i.InvoiceID")).param("id",7).param("patient",2).param("record",1)
                .query().listOfRows()).thenReturn(List.of());
        assertThatIllegalArgumentException().isThrownBy(()->new PharmacyService(new PharmacyRepository(db),payments,mock(PaymentLedger.class)).dispense(new DispenseRequest(7,true,3,null)))
                .withMessage("Không thể cấp phát thuốc đã hết hạn: Thuốc hết hạn.");
        verify(db,never()).sql(startsWith("UPDATE"));
        verify(db,never()).sql(startsWith("INSERT"));
        verify(payments,never()).settle(anyInt(),anyInt(),anyInt(),any(),anyList());
    }
    @Test void paidInvoiceCannotBeReopenedOrDeletedThroughManagementService() {
        var db=mock(JdbcClient.class,RETURNS_DEEP_STUBS);
        var payments=mock(PrescriptionPayments.class);
        when(db.sql(startsWith("SELECT InvoiceID,Status")).param(9).query().listOfRows())
                .thenReturn(List.of(Map.of("InvoiceID",9,"Status","Paid")));
        var service=new InvoiceService(new InvoiceRepository(db),payments);
        var form=new org.springframework.util.LinkedMultiValueMap<String,String>();
        form.add("Status","ChuaThanhToan");
        assertThatIllegalArgumentException().isThrownBy(()->service.save(9,InvoiceRequest.from(form))).withMessageContaining("đã thanh toán");
        assertThatIllegalArgumentException().isThrownBy(()->service.delete(9)).withMessageContaining("đã thanh toán");
        verify(db,never()).sql(startsWith("UPDATE"));
        verify(db,never()).sql(startsWith("DELETE"));
    }

    @Test void invoiceCreationChecksCombinedReductionsBeforeAnyWrite() {
        var db=mock(JdbcClient.class,RETURNS_DEEP_STUBS);
        when(db.sql(startsWith("SELECT COUNT(*) FROM dbo.MedicalRecords")).param("3").param("2")
                .query(Integer.class).single()).thenReturn(1);
        var form=new org.springframework.util.LinkedMultiValueMap<String,String>();
        form.add("RecordId","3");form.add("PatientId","2");form.add("ItemNames","Khám");
        form.add("ItemQuantities","1");form.add("ItemPrices","250000");
        form.add("BhytAmount","200000");form.add("DiscountAmount","50001");
        assertThatIllegalArgumentException().isThrownBy(()->new InvoiceService(new InvoiceRepository(db),mock(PrescriptionPayments.class)).save(null,InvoiceRequest.from(form)))
                .withMessage(CashierBilling.EXCESS_REDUCTION);
        verify(db,never()).sql(startsWith("INSERT"));
        verify(db,never()).sql(startsWith("UPDATE"));
    }
}