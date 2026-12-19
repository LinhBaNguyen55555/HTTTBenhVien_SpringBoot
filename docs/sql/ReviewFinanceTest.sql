-- Chỉ đọc. Đối chiếu báo cáo Toàn thời gian trên dữ liệu kiểm thử.
SET NOCOUNT ON;
IF DB_NAME() <> N'HTTTBENHVIEN_SPRING_TEST' THROW 50001, 'Wrong database', 1;
WITH Receipts AS (
 SELECT PaymentMethod, COALESCE(PatientAmount,TotalAmount,0) amount FROM dbo.Invoices
 WHERE PaymentDate IS NOT NULL AND Status IN ('Paid','DaThanhToan',N'Đã thanh toán',N'Hoàn thành','Completed')
 UNION ALL
 SELECT pp.PaymentMethod,pp.TotalAmount FROM dbo.PrescriptionPayments pp
 JOIN dbo.Invoices i ON i.InvoiceID=pp.InvoiceID WHERE pp.PaymentDate IS NOT NULL
)
SELECT COALESCE(PaymentMethod,N'Tiền mặt') method,COUNT(*) receipts,SUM(amount) revenue
FROM Receipts GROUP BY COALESCE(PaymentMethod,N'Tiền mặt');
WITH Debts AS (
 SELECT COALESCE(TotalAmount,0)-COALESCE(BhytAmount,0)-COALESCE(DiscountAmount,0) amount
 FROM dbo.Invoices WHERE Status IN ('CapCuu_ChuaThanhToan','ChuaThanhToan',N'Chưa thanh toán','Pending',N'Mới','New','Unpaid')
)
SELECT COALESCE(SUM(CASE WHEN amount>0 THEN amount ELSE 0 END),0) invoiceDebt FROM Debts;
SELECT COALESCE(SUM(CAST(d.Quantity AS decimal(18,2))*m.Price),0) prescriptionDebt
FROM dbo.PrescriptionPayments pp JOIN dbo.Prescriptions p ON p.PrescriptionID=pp.PrescriptionID
JOIN dbo.MedicalRecords r ON r.RecordID=p.RecordID JOIN dbo.Invoices i ON i.InvoiceID=pp.InvoiceID AND i.PatientID=r.PatientID
JOIN dbo.PrescriptionDetails d ON d.PrescriptionID=p.PrescriptionID JOIN dbo.Medicines m ON m.MedicineID=d.MedicineID
WHERE pp.PaymentDate IS NULL AND p.Status IN ('ChoCapPhat',N'Chờ cấp phát','Pending',N'Mới','New')
AND i.Status IN ('Paid','DaThanhToan',N'Đã thanh toán',N'Hoàn thành','Completed');
SELECT 'Medicines' sourceName,COUNT(*) items,COALESCE(SUM(CONVERT(bigint,StockQuantity)),0) units,MIN(StockQuantity) minimumStock FROM dbo.Medicines
UNION ALL SELECT 'MedicalSupplies',COUNT(*),COALESCE(SUM(CONVERT(bigint,StockQuantity)),0),MIN(StockQuantity) FROM dbo.MedicalSupplies;
SELECT Status,COUNT(*) transactions FROM dbo.PaymentTransactions GROUP BY Status;
SELECT COUNT(*) repeatedProviderNumbers FROM (
 SELECT ProviderTransactionNo FROM dbo.PaymentTransactions WHERE Status='Paid' AND ProviderTransactionNo IS NOT NULL
 GROUP BY ProviderTransactionNo HAVING COUNT(*)>1
) repeated;
