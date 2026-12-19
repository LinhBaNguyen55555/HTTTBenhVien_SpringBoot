-- Run explicitly using sqlcmd -I -b against the intended database. No patient data is changed.
SET NOCOUNT ON;
SET XACT_ABORT ON;
SET QUOTED_IDENTIFIER ON;
SET LOCK_TIMEOUT 10000;
-- HTTTBENHVIEN requires explicit opt-in in this session before running this file.
-- EXEC sys.sp_set_session_context @key=N'InstallPaymentLedger', @value=N'HTTTBENHVIEN';
IF DB_NAME() <> N'HTTTBENHVIEN_SPRING_TEST'
   AND NOT (DB_NAME() = N'HTTTBENHVIEN' AND
            ISNULL(CONVERT(nvarchar(128), SESSION_CONTEXT(N'InstallPaymentLedger')), N'') = DB_NAME())
    THROW 50001, N'Sai cơ sở dữ liệu cho phân hệ thanh toán.', 1;
BEGIN TRANSACTION;
IF OBJECT_ID(N'dbo.PaymentTransactions',N'U') IS NULL
BEGIN
 CREATE TABLE dbo.PaymentTransactions (
    TransactionID bigint IDENTITY(1,1) NOT NULL CONSTRAINT PK_PaymentTransactions PRIMARY KEY,
    TxnRef varchar(100) NOT NULL CONSTRAINT UQ_PaymentTransactions_TxnRef UNIQUE,
    Kind varchar(12) NOT NULL,
    InvoiceID int NOT NULL CONSTRAINT FK_PaymentTransactions_Invoice REFERENCES dbo.Invoices(InvoiceID),
    PrescriptionID int NULL CONSTRAINT FK_PaymentTransactions_Prescription REFERENCES dbo.Prescriptions(PrescriptionID) ON DELETE SET NULL,
    TargetPrescriptionID int NULL,
    CollectedBy int NULL CONSTRAINT FK_PaymentTransactions_Employee REFERENCES dbo.Employees(EmpID),
    Amount decimal(18,2) NOT NULL,
    BhytAmount decimal(18,2) NOT NULL CONSTRAINT DF_PaymentTransactions_Bhyt DEFAULT 0,
    DiscountAmount decimal(18,2) NOT NULL CONSTRAINT DF_PaymentTransactions_Discount DEFAULT 0,
    Status varchar(12) NOT NULL CONSTRAINT DF_PaymentTransactions_Status DEFAULT 'Pending',
    CreatedAt datetime2(3) NOT NULL CONSTRAINT DF_PaymentTransactions_Created DEFAULT SYSDATETIME(),
    ExpiresAt datetime2(3) NOT NULL CONSTRAINT DF_PaymentTransactions_Expires DEFAULT DATEADD(minute,15,SYSDATETIME()),
    CompletedAt datetime2(3) NULL,
    ResponseCode varchar(2) NULL,
    ProviderTransactionNo varchar(50) NULL,
    Message nvarchar(300) NULL,
    CONSTRAINT CK_PaymentTransactions_Amount CHECK (Amount>0 AND BhytAmount>=0 AND DiscountAmount>=0),
    CONSTRAINT CK_PaymentTransactions_Status CHECK (Status IN ('Pending','Paid','Failed','Review')),
    CONSTRAINT CK_PaymentTransactions_Target CHECK (
       (Kind='Invoice' AND TargetPrescriptionID IS NULL AND PrescriptionID IS NULL) OR
       (Kind='Prescription' AND TargetPrescriptionID IS NOT NULL AND CollectedBy IS NOT NULL))
 );
 CREATE INDEX IX_PaymentTransactions_Created ON dbo.PaymentTransactions(CreatedAt DESC) INCLUDE(Status,InvoiceID,Amount);
 CREATE INDEX IX_PaymentTransactions_Prescription ON dbo.PaymentTransactions(PrescriptionID);
 CREATE UNIQUE INDEX UX_PaymentTransactions_PaidInvoice ON dbo.PaymentTransactions(InvoiceID) WHERE Kind='Invoice' AND Status='Paid';
 CREATE UNIQUE INDEX UX_PaymentTransactions_PaidPrescription ON dbo.PaymentTransactions(TargetPrescriptionID) WHERE Kind='Prescription' AND Status='Paid';
 CREATE UNIQUE INDEX UX_PaymentTransactions_Provider ON dbo.PaymentTransactions(ProviderTransactionNo) WHERE ProviderTransactionNo IS NOT NULL AND Status='Paid';
END;
IF OBJECT_ID(N'dbo.PaymentTransactionLines',N'U') IS NULL
 CREATE TABLE dbo.PaymentTransactionLines (
    TransactionID bigint NOT NULL CONSTRAINT FK_PaymentTransactionLines_Transaction REFERENCES dbo.PaymentTransactions(TransactionID),
    MedicineID int NOT NULL CONSTRAINT FK_PaymentTransactionLines_Medicine REFERENCES dbo.Medicines(MedicineID),
    MedicineName nvarchar(150) NOT NULL,
    Quantity int NOT NULL CHECK (Quantity>0),
    UnitPrice decimal(18,2) NOT NULL CHECK (UnitPrice>=0),
    Dosage nvarchar(500) NULL,
    CONSTRAINT PK_PaymentTransactionLines PRIMARY KEY(TransactionID,MedicineID)
 );
IF ISNULL(COL_LENGTH('dbo.PaymentTransactions','TxnRef'),-1)<>100 OR ISNULL(COL_LENGTH('dbo.PaymentTransactions','Message'),-1)<>600
 OR ISNULL(COL_LENGTH('dbo.PaymentTransactionLines','MedicineName'),-1)<>300
    THROW 50002, N'Cấu trúc bảng giao dịch không đúng phiên bản; dừng để kiểm tra.', 1;
COMMIT TRANSACTION;
SELECT DB_NAME() AS DatabaseName,OBJECT_ID('dbo.PaymentTransactions') AS TransactionsTable,
       OBJECT_ID('dbo.PaymentTransactionLines') AS LinesTable;