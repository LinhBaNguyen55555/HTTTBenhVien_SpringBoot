-- From the project root, use sqlcmd -b -I -f 65001. Existing 24-table test databases only.
:ON ERROR EXIT
SET NOCOUNT ON;
SET XACT_ABORT ON;
SET LOCK_TIMEOUT 5000;
IF DB_NAME() <> N'HTTTBENHVIEN_SPRING_TEST'
   OR (SELECT COUNT(*) FROM sys.tables WHERE schema_id = SCHEMA_ID('dbo') AND name <> 'sysdiagrams') <> 24
   OR EXISTS (SELECT 1 FROM sys.tables WHERE name IN
          ('PrescriptionPayments','PrescriptionPaymentDetails','PaymentTransactions','PaymentTransactionLines'))
    THROW 51000, 'Expected original 24-table test database without payment tables.', 1;
BEGIN TRANSACTION;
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
GO
:r docs/sql/PaymentTransactions.sql
GO
IF @@TRANCOUNT <> 1 OR XACT_STATE() <> 1 OR DB_NAME() <> N'HTTTBENHVIEN_SPRING_TEST'
    THROW 51001, 'Invalid test migration state.', 1;
COMMIT TRANSACTION;
