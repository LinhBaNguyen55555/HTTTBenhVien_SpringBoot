-- Run with sqlcmd -b -I -f 65001. Reconcile each mismatch separately before deploying.
-- The existing RecordID and PatientID foreign keys stay in place.
SET NOCOUNT ON;
SET XACT_ABORT ON;
SET LOCK_TIMEOUT 10000;
IF DB_NAME() NOT IN (N'HTTTBENHVIEN', N'HTTTBENHVIEN_SPRING_TEST')
    THROW 51000, 'Unexpected database for invoice patient constraint.', 1;

BEGIN TRANSACTION;
IF (SELECT COUNT(*) FROM sys.columns
    WHERE object_id IN (OBJECT_ID('dbo.MedicalRecords'), OBJECT_ID('dbo.Invoices'))
      AND name IN ('RecordID','PatientID') AND is_nullable=0) <> 4
    THROW 51001, 'RecordID and PatientID must be present and NOT NULL on both tables.', 1;

IF EXISTS (
    SELECT 1 FROM dbo.Invoices i
    WHERE NOT EXISTS (
        SELECT 1 FROM dbo.MedicalRecords r
        WHERE r.RecordID=i.RecordID AND r.PatientID=i.PatientID
    )
)
    THROW 51002, 'Review mismatched invoice and medical record patients before migration.', 1;

IF OBJECT_ID(N'dbo.UQ_MedicalRecords_RecordPatient', N'UQ') IS NULL
    ALTER TABLE dbo.MedicalRecords ADD CONSTRAINT UQ_MedicalRecords_RecordPatient
        UNIQUE (RecordID, PatientID);

IF OBJECT_ID(N'dbo.FK_Invoices_RecordPatient', N'F') IS NULL
    ALTER TABLE dbo.Invoices WITH CHECK ADD CONSTRAINT FK_Invoices_RecordPatient
        FOREIGN KEY (RecordID, PatientID) REFERENCES dbo.MedicalRecords (RecordID, PatientID);
ELSE
    ALTER TABLE dbo.Invoices WITH CHECK CHECK CONSTRAINT FK_Invoices_RecordPatient;

IF NOT EXISTS (
    SELECT 1
    FROM sys.foreign_keys fk
    JOIN sys.foreign_key_columns c ON c.constraint_object_id=fk.object_id
    WHERE fk.object_id=OBJECT_ID(N'dbo.FK_Invoices_RecordPatient')
      AND fk.parent_object_id=OBJECT_ID('dbo.Invoices')
      AND fk.referenced_object_id=OBJECT_ID('dbo.MedicalRecords')
      AND fk.is_disabled=0 AND fk.is_not_trusted=0 AND fk.is_not_for_replication=0
      AND fk.update_referential_action=0 AND fk.delete_referential_action=0
    GROUP BY fk.object_id
    HAVING COUNT(*)=2 AND SUM(CASE WHEN COL_NAME(c.parent_object_id,c.parent_column_id)
        =COL_NAME(c.referenced_object_id,c.referenced_column_id)
        AND COL_NAME(c.parent_object_id,c.parent_column_id) IN ('RecordID','PatientID')
        THEN 1 ELSE 0 END)=2
)
    THROW 51003, 'Expected a trusted non-cascading foreign key on RecordID and PatientID.', 1;
COMMIT TRANSACTION;
