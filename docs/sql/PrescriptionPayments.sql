-- Triển khai một lần cho HTTTBENHVIEN. Spring không tự thay đổi cấu trúc CSDL.
SET NOCOUNT ON;
SET LOCK_TIMEOUT 10000;
-- Mỗi đơn phát sinh có một phiếu. Phiếu chưa thu chỉ lưu liên kết với hóa đơn gốc.
-- Chốt chi tiết, số tiền và cấp phát trong cùng một giao dịch.
SET XACT_ABORT ON;
IF DB_NAME() <> N'HTTTBENHVIEN'
    THROW 50001, N'Sai cơ sở dữ liệu bệnh viện.', 1;
IF OBJECT_ID(N'dbo.PrescriptionPayments') IS NOT NULL OR OBJECT_ID(N'dbo.PrescriptionPaymentDetails') IS NOT NULL
    THROW 50002, N'Đã có bảng phiếu thu. Kiểm tra cấu trúc trước khi tiếp tục.', 1;
IF NOT EXISTS (SELECT 1 FROM sys.columns WHERE object_id=OBJECT_ID(N'dbo.MedicalRecords')
        AND name=N'VitalSigns' AND TYPE_NAME(user_type_id)=N'nvarchar' AND max_length=510 AND is_nullable=1)
    THROW 50003, N'Cấu trúc VitalSigns đã thay đổi.', 1;
BEGIN TRY
BEGIN TRANSACTION;
DECLARE @before bigint, @values bigint, @bytes bigint;
SELECT @before=COUNT_BIG(*), @values=COUNT_BIG(VitalSigns), @bytes=COALESCE(SUM(CONVERT(bigint,DATALENGTH(VitalSigns))),0)
FROM dbo.MedicalRecords WITH (TABLOCKX,HOLDLOCK);
ALTER TABLE dbo.MedicalRecords ALTER COLUMN VitalSigns nvarchar(max) COLLATE SQL_Latin1_General_CP1_CI_AS NULL;
CREATE TABLE dbo.PrescriptionPayments (
    PrescriptionID int NOT NULL PRIMARY KEY REFERENCES dbo.Prescriptions(PrescriptionID),
    InvoiceID int NOT NULL REFERENCES dbo.Invoices(InvoiceID),
    CreatedAt datetime2(3) NOT NULL DEFAULT SYSDATETIME(),
    PaymentDate datetime2(3) NULL,
    PaymentMethod nvarchar(50) NULL,
    CollectedBy int NULL REFERENCES dbo.Employees(EmpID),
    TotalAmount decimal(18,2) NULL,
    CONSTRAINT CK_PrescriptionPayments_Settlement CHECK (
        (PaymentDate IS NULL AND TotalAmount IS NULL AND PaymentMethod IS NULL AND CollectedBy IS NULL)
        OR (PaymentDate IS NOT NULL AND TotalAmount IS NOT NULL AND TotalAmount >= 0
            AND PaymentMethod IS NOT NULL AND LEN(PaymentMethod)>0 AND CollectedBy IS NOT NULL)
    )
);
CREATE INDEX IX_PrescriptionPayments_InvoiceID ON dbo.PrescriptionPayments(InvoiceID);
CREATE INDEX IX_PrescriptionPayments_PaymentDate ON dbo.PrescriptionPayments(PaymentDate) INCLUDE(TotalAmount);
CREATE TABLE dbo.PrescriptionPaymentDetails (
    PrescriptionID int NOT NULL REFERENCES dbo.PrescriptionPayments(PrescriptionID),
    MedicineID int NOT NULL REFERENCES dbo.Medicines(MedicineID),
    MedicineName nvarchar(150) NOT NULL,
    Quantity int NOT NULL CHECK (Quantity>0),
    UnitPrice decimal(18,2) NOT NULL CHECK (UnitPrice>=0),
    PRIMARY KEY(PrescriptionID,MedicineID)
);
IF COL_LENGTH('dbo.MedicalRecords','VitalSigns')<>-1 OR NOT EXISTS (
    SELECT 1 FROM dbo.MedicalRecords HAVING COUNT_BIG(*)=@before AND COUNT_BIG(VitalSigns)=@values
        AND COALESCE(SUM(CONVERT(bigint,DATALENGTH(VitalSigns))),0)=@bytes)
    THROW 50004, N'Không xác minh được dữ liệu sinh hiệu.', 1;
IF (SELECT COUNT(*) FROM sys.foreign_keys WHERE parent_object_id IN
    (OBJECT_ID('dbo.PrescriptionPayments'),OBJECT_ID('dbo.PrescriptionPaymentDetails'))
    AND is_disabled=0 AND is_not_trusted=0)<>5
    THROW 50005, N'Chưa đủ khóa ngoại cho phiếu thu.', 1;
COMMIT TRANSACTION;
SELECT DB_NAME() AS dbname,@before AS recordsPreserved,@values AS vitalEntriesPreserved;
END TRY
BEGIN CATCH
    IF XACT_STATE()<>0 ROLLBACK TRANSACTION;
    THROW;
END CATCH;
