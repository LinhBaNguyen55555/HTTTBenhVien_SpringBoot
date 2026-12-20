-- After deploying the compatible application, run from the repository root:
-- sqlcmd -S localhost -E -C -I -b -d HTTTBENHVIEN -i docs/sql/InvoiceReductionsConstraint.sql
-- Existing invalid amounts must be reviewed and corrected separately.
SET NOCOUNT ON;
SET XACT_ABORT ON;
SET LOCK_TIMEOUT 10000;

IF DB_NAME() NOT IN (N'HTTTBENHVIEN', N'HTTTBENHVIEN_SPRING_TEST')
    THROW 50001, 'Wrong database for invoice migration.', 1;

BEGIN TRANSACTION;

IF EXISTS (
    SELECT 1 FROM dbo.Invoices
    WHERE COALESCE(BhytAmount, 0) + COALESCE(DiscountAmount, 0) > COALESCE(TotalAmount, 0)
)
    THROW 50002, 'Resolve invoices with reductions above the invoice total before migration.', 1;

IF OBJECT_ID(N'dbo.CK_Invoices_ReductionsWithinTotal', N'C') IS NULL
    ALTER TABLE dbo.Invoices WITH CHECK
        ADD CONSTRAINT CK_Invoices_ReductionsWithinTotal CHECK (
            COALESCE(BhytAmount, 0) + COALESCE(DiscountAmount, 0) <= COALESCE(TotalAmount, 0)
        );
ELSE
    ALTER TABLE dbo.Invoices WITH CHECK CHECK CONSTRAINT CK_Invoices_ReductionsWithinTotal;

COMMIT TRANSACTION;
