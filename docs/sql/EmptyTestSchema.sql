:ON ERROR EXIT
-- Only for a newly provisioned empty test database. Run with sqlcmd -b -I -f 65001.
IF DB_NAME() <> N'HTTTBENHVIEN_SPRING_TEST' THROW 50001,'Wrong test database',1;
IF EXISTS(SELECT 1 FROM sys.tables) THROW 50001, 'Refusing to overwrite a nonempty test schema', 1;
SET XACT_ABORT ON; BEGIN TRANSACTION;
GO
CREATE TABLE [dbo].[Accounts] (
  [AccountID] int IDENTITY(1,1) NOT NULL,
  [EmpID] int NOT NULL,
  [Username] varchar(50) COLLATE Vietnamese_CI_AS NOT NULL,
  [Password] varchar(255) COLLATE Vietnamese_CI_AS NOT NULL,
  [RoleName] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [IsActive] bit NULL CONSTRAINT [DF__Accounts__IsActi__7F2BE32F] DEFAULT ((1))
);
GO
CREATE TABLE [dbo].[Appointments] (
  [AppID] int IDENTITY(1,1) NOT NULL,
  [PatientID] int NOT NULL,
  [DoctorID] int NULL,
  [AppDate] datetime NOT NULL,
  [Reason] nvarchar(255) COLLATE Vietnamese_CI_AS NULL,
  [Status] nvarchar(50) COLLATE Vietnamese_CI_AS NULL CONSTRAINT [DF__Appointme__Statu__00200768] DEFAULT ('New'),
  [CreatedDate] datetime NULL,
  [TimeSlot] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [Notes] nvarchar(255) COLLATE Vietnamese_CI_AS NULL,
  [ScheduleID] int NULL
);
GO
CREATE TABLE [dbo].[Articles] (
  [ArticleID] int IDENTITY(1,1) NOT NULL,
  [Title] nvarchar(255) COLLATE Vietnamese_CI_AS NOT NULL,
  [Slug] varchar(255) COLLATE Vietnamese_CI_AS NOT NULL,
  [ThumbnailUrl] varchar(500) COLLATE Vietnamese_CI_AS NULL,
  [Summary] nvarchar(500) COLLATE Vietnamese_CI_AS NULL,
  [Content] nvarchar(max) COLLATE Vietnamese_CI_AS NOT NULL,
  [Category] nvarchar(100) COLLATE Vietnamese_CI_AS NOT NULL,
  [AuthorID] int NOT NULL,
  [PublishDate] datetime NULL CONSTRAINT [DF__Articles__Publis__01142BA1] DEFAULT (getdate()),
  [Status] nvarchar(50) COLLATE Vietnamese_CI_AS NULL CONSTRAINT [DF__Articles__Status__02084FDA] DEFAULT ('Published'),
  [ViewCount] int NULL CONSTRAINT [DF__Articles__ViewCo__02FC7413] DEFAULT ((0))
);
GO
CREATE TABLE [dbo].[Beds] (
  [BedID] int IDENTITY(1,1) NOT NULL,
  [RoomID] int NOT NULL,
  [BedNumber] varchar(20) COLLATE Vietnamese_CI_AS NOT NULL,
  [IsOccupied] bit NULL CONSTRAINT [DF__Beds__IsOccupied__03F0984C] DEFAULT ((0)),
  [PricePerDay] decimal(18,2) NULL
);
GO
CREATE TABLE [dbo].[Contacts] (
  [ContactID] int IDENTITY(1,1) NOT NULL,
  [FullName] nvarchar(100) COLLATE Vietnamese_CI_AS NOT NULL,
  [Email] varchar(100) COLLATE Vietnamese_CI_AS NULL,
  [Phone] varchar(15) COLLATE Vietnamese_CI_AS NOT NULL,
  [Subject] nvarchar(200) COLLATE Vietnamese_CI_AS NOT NULL,
  [MessageContent] nvarchar(max) COLLATE Vietnamese_CI_AS NOT NULL,
  [SubmitDate] datetime NULL CONSTRAINT [DF__Contacts__Submit__04E4BC85] DEFAULT (getdate()),
  [Status] nvarchar(50) COLLATE Vietnamese_CI_AS NULL CONSTRAINT [DF__Contacts__Status__05D8E0BE] DEFAULT ('New'),
  [ResolvedBy] int NULL,
  [ResolveNote] nvarchar(max) COLLATE Vietnamese_CI_AS NULL,
  [ResolvedDate] datetime NULL
);
GO
CREATE TABLE [dbo].[Departments] (
  [DeptID] int IDENTITY(1,1) NOT NULL,
  [DeptName] nvarchar(100) COLLATE Vietnamese_CI_AS NOT NULL,
  [Location] nvarchar(100) COLLATE Vietnamese_CI_AS NULL,
  [DeptTypeID] int NULL
);
GO
CREATE TABLE [dbo].[DeptTypes] (
  [DeptTypeID] int IDENTITY(1,1) NOT NULL,
  [DeptTypeName] nvarchar(100) COLLATE Vietnamese_CI_AS NOT NULL,
  [Description] nvarchar(255) COLLATE Vietnamese_CI_AS NULL,
  [IsActive] bit NULL CONSTRAINT [DF__DeptTypes__IsAct__06CD04F7] DEFAULT ((1))
);
GO
CREATE TABLE [dbo].[DoctorSchedules] (
  [ScheduleID] int IDENTITY(1,1) NOT NULL,
  [DoctorID] int NOT NULL,
  [WorkDate] date NOT NULL,
  [ShiftType] nvarchar(50) COLLATE Vietnamese_CI_AS NOT NULL,
  [MaxAppointments] int NULL CONSTRAINT [DF__DoctorSch__MaxAp__07C12930] DEFAULT ((20)),
  [IsAvailable] bit NULL CONSTRAINT [DF__DoctorSch__IsAva__08B54D69] DEFAULT ((1)),
  [Notes] nvarchar(255) COLLATE Vietnamese_CI_AS NULL
);
GO
CREATE TABLE [dbo].[Employees] (
  [EmpID] int IDENTITY(1,1) NOT NULL,
  [DeptID] int NOT NULL,
  [FullName] nvarchar(100) COLLATE Vietnamese_CI_AS NOT NULL,
  [JobTitle] nvarchar(50) COLLATE Vietnamese_CI_AS NOT NULL,
  [Phone] varchar(15) COLLATE Vietnamese_CI_AS NULL,
  [Email] varchar(100) COLLATE Vietnamese_CI_AS NULL,
  [AvatarUrl] varchar(255) COLLATE Vietnamese_CI_AS NULL,
  [Specialty] nvarchar(100) COLLATE Vietnamese_CI_AS NULL,
  [Gender] bit NULL,
  [AcademicTitle] nvarchar(100) COLLATE Vietnamese_CI_AS NULL
);
GO
CREATE TABLE [dbo].[ICD_Dictionary] (
  [ICD_Code] varchar(10) COLLATE Vietnamese_CI_AS NOT NULL,
  [DiseaseName] nvarchar(255) COLLATE Vietnamese_CI_AS NOT NULL,
  [Chapter] nvarchar(150) COLLATE Vietnamese_CI_AS NULL,
  [IsActive] bit NULL CONSTRAINT [DF__ICD_Dicti__IsAct__09A971A2] DEFAULT ((1))
);
GO
CREATE TABLE [dbo].[InvoiceDetails] (
  [InvDetailID] int IDENTITY(1,1) NOT NULL,
  [InvoiceID] int NOT NULL,
  [ItemType] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [ItemID] int NULL,
  [ItemName] nvarchar(255) COLLATE Vietnamese_CI_AS NULL,
  [Quantity] int NULL,
  [UnitPrice] decimal(18,2) NULL
);
GO
CREATE TABLE [dbo].[Invoices] (
  [InvoiceID] int IDENTITY(1,1) NOT NULL,
  [RecordID] int NOT NULL,
  [PatientID] int NOT NULL,
  [DiscountAmount] decimal(18,2) NULL CONSTRAINT [DF__Invoices__Discou__0A9D95DB] DEFAULT ((0)),
  [PaymentDate] datetime NULL,
  [Status] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [TotalAmount] decimal(18,2) NULL,
  [BhytAmount] decimal(18,2) NULL,
  [PatientAmount] decimal(18,2) NULL,
  [PaymentMethod] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [Notes] nvarchar(500) COLLATE Vietnamese_CI_AS NULL
);
GO
CREATE TABLE [dbo].[MedicalRecords] (
  [RecordID] int IDENTITY(1,1) NOT NULL,
  [PatientID] int NOT NULL,
  [DoctorID] int NOT NULL,
  [VisitDate] datetime NULL CONSTRAINT [DF__MedicalRe__Visit__0B91BA14] DEFAULT (getdate()),
  [Symptoms] nvarchar(max) COLLATE Vietnamese_CI_AS NULL,
  [Diagnosis] nvarchar(max) COLLATE Vietnamese_CI_AS NULL,
  [Conclusion] nvarchar(max) COLLATE Vietnamese_CI_AS NULL,
  [RecordType] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [ICD_Code] varchar(10) COLLATE Vietnamese_CI_AS NULL,
  [Notes] nvarchar(500) COLLATE Vietnamese_CI_AS NULL,
  [VitalSigns] nvarchar(max) COLLATE Vietnamese_CI_AS NULL,
  [AppointmentID] int NULL,
  [BloodPressure] varchar(10) COLLATE Vietnamese_CI_AS NULL,
  [PulseRate] int NULL,
  [Temperature] decimal(4,1) NULL,
  [Height] int NULL,
  [Weight] decimal(5,1) NULL,
  [SpO2] int NULL,
  [IsEmergency] bit NULL CONSTRAINT [DF_MedicalRecords_IsEmergency] DEFAULT ((0)),
  [TriageLevel] int NULL,
  [TriageTime] datetime NULL,
  [TriageNotes] nvarchar(1000) COLLATE Vietnamese_CI_AS NULL,
  [TargetDeptId] int NULL,
  [AdmissionNotes] nvarchar(1000) COLLATE Vietnamese_CI_AS NULL
);
GO
CREATE TABLE [dbo].[MedicalServices] (
  [ServiceID] int IDENTITY(1,1) NOT NULL,
  [ServiceName] nvarchar(150) COLLATE Vietnamese_CI_AS NOT NULL,
  [BasePrice] decimal(18,2) NOT NULL,
  [Description] nvarchar(255) COLLATE Vietnamese_CI_AS NULL
);
GO
CREATE TABLE [dbo].[MedicalSupplies] (
  [SupplyID] int IDENTITY(1,1) NOT NULL,
  [SupplyName] nvarchar(200) COLLATE Vietnamese_CI_AS NOT NULL,
  [Unit] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [StockQuantity] int NULL CONSTRAINT [DF__MedicalSu__Stock__0D7A0286] DEFAULT ((0)),
  [UnitPrice] decimal(12,0) NULL,
  [ExpiryDate] date NULL,
  [Supplier] nvarchar(200) COLLATE Vietnamese_CI_AS NULL,
  [IsActive] bit NULL CONSTRAINT [DF__MedicalSu__IsAct__0E6E26BF] DEFAULT ((1))
);
GO
CREATE TABLE [dbo].[Medicines] (
  [MedicineID] int IDENTITY(1,1) NOT NULL,
  [MedicineName] nvarchar(150) COLLATE Vietnamese_CI_AS NOT NULL,
  [Unit] nvarchar(20) COLLATE Vietnamese_CI_AS NULL,
  [Price] decimal(18,2) NOT NULL,
  [StockQuantity] int NOT NULL,
  [ExpiryDate] date NULL,
  [ImageUrl] varchar(255) COLLATE Vietnamese_CI_AS NULL,
  [MedicineCode] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [ActiveIngredient] nvarchar(255) COLLATE Vietnamese_CI_AS NULL,
  [Description] nvarchar(500) COLLATE Vietnamese_CI_AS NULL,
  [IsActive] bit NULL
);
GO
CREATE TABLE [dbo].[PatientAccounts] (
  [AccId] int IDENTITY(1,1) NOT NULL,
  [PhoneNumber] nvarchar(15) COLLATE Vietnamese_CI_AS NOT NULL,
  [Password] nvarchar(max) COLLATE Vietnamese_CI_AS NOT NULL,
  [PatientId] int NOT NULL,
  [CreatedDate] datetime NULL CONSTRAINT [DF__PatientAc__Creat__0F624AF8] DEFAULT (getdate()),
  [IsActive] bit NULL CONSTRAINT [DF__PatientAc__IsAct__10566F31] DEFAULT ((1))
);
GO
CREATE TABLE [dbo].[Patients] (
  [PatientID] int IDENTITY(1,1) NOT NULL,
  [FullName] nvarchar(100) COLLATE Vietnamese_CI_AS NOT NULL,
  [DOB] date NOT NULL,
  [Gender] bit NOT NULL,
  [Address] nvarchar(255) COLLATE Vietnamese_CI_AS NULL,
  [Phone] varchar(15) COLLATE Vietnamese_CI_AS NULL,
  [BHYT_Code] varchar(20) COLLATE Vietnamese_CI_AS NULL,
  [AvatarUrl] varchar(255) COLLATE Vietnamese_CI_AS NULL,
  [PatientCode] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [Email] nvarchar(100) COLLATE Vietnamese_CI_AS NULL,
  [Notes] nvarchar(500) COLLATE Vietnamese_CI_AS NULL,
  [CitizenID] varchar(20) COLLATE Vietnamese_CI_AS NULL,
  [FamilyMedicalHistory] nvarchar(max) COLLATE Vietnamese_CI_AS NULL,
  [PersonalMedicalHistory] nvarchar(max) COLLATE Vietnamese_CI_AS NULL,
  [Occupation] nvarchar(200) COLLATE Vietnamese_CI_AS NULL,
  [WorkplaceOrSchool] nvarchar(500) COLLATE Vietnamese_CI_AS NULL,
  [CreatedByPatientId] int NULL
);
GO
CREATE TABLE [dbo].[PrescriptionDetails] (
  [PrescriptionID] int NOT NULL,
  [MedicineID] int NOT NULL,
  [Quantity] int NOT NULL,
  [Dosage] nvarchar(255) COLLATE Vietnamese_CI_AS NULL
);
GO
CREATE TABLE [dbo].[PrescriptionPaymentDetails] (
  [PrescriptionID] int NOT NULL,
  [MedicineID] int NOT NULL,
  [MedicineName] nvarchar(150) COLLATE Vietnamese_CI_AS NOT NULL,
  [Quantity] int NOT NULL,
  [UnitPrice] decimal(18,2) NOT NULL
);
GO
CREATE TABLE [dbo].[PrescriptionPayments] (
  [PrescriptionID] int NOT NULL,
  [InvoiceID] int NOT NULL,
  [CreatedAt] datetime2(3) NOT NULL CONSTRAINT [DF__Prescript__Creat__114A936A] DEFAULT (sysdatetime()),
  [PaymentDate] datetime2(3) NULL,
  [PaymentMethod] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [CollectedBy] int NULL,
  [TotalAmount] decimal(18,2) NULL
);
GO
CREATE TABLE [dbo].[Prescriptions] (
  [PrescriptionID] int IDENTITY(1,1) NOT NULL,
  [RecordID] int NOT NULL,
  [DoctorID] int NOT NULL,
  [CreateDate] datetime NULL CONSTRAINT [DF__Prescript__Creat__123EB7A3] DEFAULT (getdate()),
  [Note] nvarchar(255) COLLATE Vietnamese_CI_AS NULL,
  [Status] nvarchar(50) COLLATE Vietnamese_CI_AS NULL
);
GO
CREATE TABLE [dbo].[RecordServices] (
  [RS_ID] int IDENTITY(1,1) NOT NULL,
  [RecordID] int NOT NULL,
  [ServiceID] int NOT NULL,
  [DoctorID] int NOT NULL,
  [ResultValue] nvarchar(max) COLLATE Vietnamese_CI_AS NULL,
  [ExecuteDate] datetime NULL,
  [Status] nvarchar(50) COLLATE Vietnamese_CI_AS NULL,
  [ResultImages] nvarchar(max) COLLATE Vietnamese_CI_AS NULL
);
GO
CREATE TABLE [dbo].[Rooms] (
  [RoomID] int IDENTITY(1,1) NOT NULL,
  [DeptID] int NOT NULL,
  [RoomNumber] varchar(20) COLLATE Vietnamese_CI_AS NOT NULL,
  [RoomTypeID] int NULL
);
GO
CREATE TABLE [dbo].[RoomTypes] (
  [RoomTypeID] int IDENTITY(1,1) NOT NULL,
  [RoomTypeName] nvarchar(100) COLLATE Vietnamese_CI_AS NOT NULL,
  [Description] nvarchar(255) COLLATE Vietnamese_CI_AS NULL,
  [IsActive] bit NULL CONSTRAINT [DF__RoomTypes__IsAct__1332DBDC] DEFAULT ((1))
);
GO
CREATE TABLE [dbo].[WebMenus] (
  [MenuID] int IDENTITY(1,1) NOT NULL,
  [MenuName] nvarchar(100) COLLATE Vietnamese_CI_AS NOT NULL,
  [MenuURL] varchar(255) COLLATE Vietnamese_CI_AS NOT NULL,
  [ParentID] int NULL,
  [DisplayOrder] int NULL CONSTRAINT [DF__WebMenus__Displa__14270015] DEFAULT ((0)),
  [IconClass] varchar(50) COLLATE Vietnamese_CI_AS NULL,
  [RoleRequired] nvarchar(50) COLLATE Vietnamese_CI_AS NULL
);
GO
ALTER TABLE [dbo].[Accounts] ADD CONSTRAINT [PK__Accounts__349DA5869331AD79] PRIMARY KEY CLUSTERED ([AccountID] ASC);
GO
ALTER TABLE [dbo].[Accounts] ADD CONSTRAINT [UQ__Accounts__AF2DBA7897CC3B78] UNIQUE NONCLUSTERED ([EmpID] ASC);
GO
ALTER TABLE [dbo].[Appointments] ADD CONSTRAINT [PK__Appointm__8E2CF7D94952FD4E] PRIMARY KEY CLUSTERED ([AppID] ASC);
GO
ALTER TABLE [dbo].[Articles] ADD CONSTRAINT [PK__Articles__9C6270C850AD68A0] PRIMARY KEY CLUSTERED ([ArticleID] ASC);
GO
ALTER TABLE [dbo].[Articles] ADD CONSTRAINT [UQ__Articles__BC7B5FB60403E54B] UNIQUE NONCLUSTERED ([Slug] ASC);
GO
ALTER TABLE [dbo].[Beds] ADD CONSTRAINT [PK__Beds__A8A7106056DB0726] PRIMARY KEY CLUSTERED ([BedID] ASC);
GO
ALTER TABLE [dbo].[Contacts] ADD CONSTRAINT [PK__Contacts__5C6625BB00093963] PRIMARY KEY CLUSTERED ([ContactID] ASC);
GO
ALTER TABLE [dbo].[Departments] ADD CONSTRAINT [PK__Departme__0148818E478453C6] PRIMARY KEY CLUSTERED ([DeptID] ASC);
GO
ALTER TABLE [dbo].[DeptTypes] ADD CONSTRAINT [PK__DeptType__2DD7168219C93EE0] PRIMARY KEY CLUSTERED ([DeptTypeID] ASC);
GO
ALTER TABLE [dbo].[DoctorSchedules] ADD CONSTRAINT [PK__DoctorSc__9C8A5B69A15BFEC4] PRIMARY KEY CLUSTERED ([ScheduleID] ASC);
GO
ALTER TABLE [dbo].[DoctorSchedules] ADD CONSTRAINT [UQ_Doctor_Date_Shift] UNIQUE NONCLUSTERED ([DoctorID] ASC,[WorkDate] ASC,[ShiftType] ASC);
GO
ALTER TABLE [dbo].[Employees] ADD CONSTRAINT [PK__Employee__AF2DBA795CA59821] PRIMARY KEY CLUSTERED ([EmpID] ASC);
GO
ALTER TABLE [dbo].[ICD_Dictionary] ADD CONSTRAINT [PK__ICD_Dict__BCBDC73F2199110B] PRIMARY KEY CLUSTERED ([ICD_Code] ASC);
GO
ALTER TABLE [dbo].[InvoiceDetails] ADD CONSTRAINT [PK__InvoiceD__B2719D29E21C8F47] PRIMARY KEY CLUSTERED ([InvDetailID] ASC);
GO
ALTER TABLE [dbo].[Invoices] ADD CONSTRAINT [PK__Invoices__D796AAD5CB46018C] PRIMARY KEY CLUSTERED ([InvoiceID] ASC);
GO
ALTER TABLE [dbo].[Invoices] ADD CONSTRAINT [UQ__Invoices__FBDF78C8298000FC] UNIQUE NONCLUSTERED ([RecordID] ASC);
GO
ALTER TABLE [dbo].[MedicalRecords] ADD CONSTRAINT [PK__MedicalR__FBDF78C969C9B155] PRIMARY KEY CLUSTERED ([RecordID] ASC);
GO
ALTER TABLE dbo.MedicalRecords ADD CONSTRAINT UQ_MedicalRecords_RecordPatient UNIQUE (RecordID, PatientID);
GO
ALTER TABLE dbo.Invoices WITH CHECK ADD CONSTRAINT FK_Invoices_RecordPatient
    FOREIGN KEY (RecordID, PatientID) REFERENCES dbo.MedicalRecords (RecordID, PatientID);
GO
ALTER TABLE [dbo].[MedicalServices] ADD CONSTRAINT [PK__MedicalS__C51BB0EAD1BC2B6F] PRIMARY KEY CLUSTERED ([ServiceID] ASC);
GO
ALTER TABLE [dbo].[MedicalSupplies] ADD CONSTRAINT [PK__MedicalS__7CDD6C8E421F5CC3] PRIMARY KEY CLUSTERED ([SupplyID] ASC);
GO
ALTER TABLE [dbo].[Medicines] ADD CONSTRAINT [PK__Medicine__4F2128F0B8E6F4F5] PRIMARY KEY CLUSTERED ([MedicineID] ASC);
GO
ALTER TABLE [dbo].[PatientAccounts] ADD CONSTRAINT [PK__PatientA__91CBC37807A8A6A0] PRIMARY KEY CLUSTERED ([AccId] ASC);
GO
ALTER TABLE [dbo].[PatientAccounts] ADD CONSTRAINT [UQ__PatientA__85FB4E38EFF73ACE] UNIQUE NONCLUSTERED ([PhoneNumber] ASC);
GO
ALTER TABLE [dbo].[Patients] ADD CONSTRAINT [PK__Patients__970EC346124ED0E7] PRIMARY KEY CLUSTERED ([PatientID] ASC);
GO
CREATE UNIQUE NONCLUSTERED INDEX [UQ_Patient_BHYT_Code] ON [dbo].[Patients] ([BHYT_Code] ASC) WHERE ([BHYT_Code] IS NOT NULL);
GO
CREATE UNIQUE NONCLUSTERED INDEX [UQ_Patient_CitizenID] ON [dbo].[Patients] ([CitizenID] ASC) WHERE ([CitizenID] IS NOT NULL);
GO
ALTER TABLE [dbo].[PrescriptionDetails] ADD CONSTRAINT [PK__Prescrip__54E11A9DA51E1394] PRIMARY KEY CLUSTERED ([PrescriptionID] ASC,[MedicineID] ASC);
GO
ALTER TABLE [dbo].[PrescriptionPaymentDetails] ADD CONSTRAINT [PK__Prescrip__54E11A9D95823E1E] PRIMARY KEY CLUSTERED ([PrescriptionID] ASC,[MedicineID] ASC);
GO
ALTER TABLE [dbo].[PrescriptionPayments] ADD CONSTRAINT [PK__Prescrip__401308124B9893FA] PRIMARY KEY CLUSTERED ([PrescriptionID] ASC);
GO
CREATE NONCLUSTERED INDEX [IX_PrescriptionPayments_InvoiceID] ON [dbo].[PrescriptionPayments] ([InvoiceID] ASC);
GO
CREATE NONCLUSTERED INDEX [IX_PrescriptionPayments_PaymentDate] ON [dbo].[PrescriptionPayments] ([PaymentDate] ASC) INCLUDE ([TotalAmount]);
GO
ALTER TABLE [dbo].[Prescriptions] ADD CONSTRAINT [PK__Prescrip__401308123E22A942] PRIMARY KEY CLUSTERED ([PrescriptionID] ASC);
GO
ALTER TABLE [dbo].[RecordServices] ADD CONSTRAINT [PK__RecordSe__65965B2D9C61042E] PRIMARY KEY CLUSTERED ([RS_ID] ASC);
GO
ALTER TABLE [dbo].[Rooms] ADD CONSTRAINT [PK__Rooms__32863919423A2378] PRIMARY KEY CLUSTERED ([RoomID] ASC);
GO
ALTER TABLE [dbo].[RoomTypes] ADD CONSTRAINT [PK__RoomType__BCC89611CAD3C20E] PRIMARY KEY CLUSTERED ([RoomTypeID] ASC);
GO
ALTER TABLE [dbo].[WebMenus] ADD CONSTRAINT [PK__WebMenus__C99ED250B04203F4] PRIMARY KEY CLUSTERED ([MenuID] ASC);
GO
ALTER TABLE [dbo].[PrescriptionPaymentDetails] WITH CHECK ADD CONSTRAINT [CK__Prescript__Quant__339FAB6E] CHECK ([Quantity]>(0));
GO
ALTER TABLE [dbo].[PrescriptionPaymentDetails] WITH CHECK ADD CONSTRAINT [CK__Prescript__UnitP__3493CFA7] CHECK ([UnitPrice]>=(0));
GO
ALTER TABLE [dbo].[PrescriptionPayments] WITH CHECK ADD CONSTRAINT [CK_PrescriptionPayments_Settlement] CHECK ([PaymentDate] IS NULL AND [TotalAmount] IS NULL AND [PaymentMethod] IS NULL AND [CollectedBy] IS NULL OR [PaymentDate] IS NOT NULL AND [TotalAmount] IS NOT NULL AND [TotalAmount]>=(0) AND [PaymentMethod] IS NOT NULL AND len([PaymentMethod])>(0) AND [CollectedBy] IS NOT NULL);
GO
ALTER TABLE [dbo].[Employees] WITH CHECK ADD CONSTRAINT [FK_Emp_Dept] FOREIGN KEY ([DeptID]) REFERENCES [dbo].[Departments] ([DeptID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[MedicalRecords] WITH CHECK ADD CONSTRAINT [FK_MedicalRecords_Departments] FOREIGN KEY ([TargetDeptId]) REFERENCES [dbo].[Departments] ([DeptID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Rooms] WITH CHECK ADD CONSTRAINT [FK_Room_Dept] FOREIGN KEY ([DeptID]) REFERENCES [dbo].[Departments] ([DeptID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Departments] WITH CHECK ADD CONSTRAINT [FK_Dept_DeptType] FOREIGN KEY ([DeptTypeID]) REFERENCES [dbo].[DeptTypes] ([DeptTypeID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Appointments] WITH CHECK ADD CONSTRAINT [FK_Appointment_Schedule] FOREIGN KEY ([ScheduleID]) REFERENCES [dbo].[DoctorSchedules] ([ScheduleID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Accounts] WITH CHECK ADD CONSTRAINT [FK_Acc_Emp] FOREIGN KEY ([EmpID]) REFERENCES [dbo].[Employees] ([EmpID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Appointments] WITH CHECK ADD CONSTRAINT [FK_App_Doctor] FOREIGN KEY ([DoctorID]) REFERENCES [dbo].[Employees] ([EmpID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Articles] WITH CHECK ADD CONSTRAINT [FK_Article_Author] FOREIGN KEY ([AuthorID]) REFERENCES [dbo].[Employees] ([EmpID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Contacts] WITH CHECK ADD CONSTRAINT [FK_Contact_Emp] FOREIGN KEY ([ResolvedBy]) REFERENCES [dbo].[Employees] ([EmpID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[DoctorSchedules] WITH CHECK ADD CONSTRAINT [FK_Schedule_Doctor] FOREIGN KEY ([DoctorID]) REFERENCES [dbo].[Employees] ([EmpID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[MedicalRecords] WITH CHECK ADD CONSTRAINT [FK_Rec_Doctor] FOREIGN KEY ([DoctorID]) REFERENCES [dbo].[Employees] ([EmpID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[PrescriptionPayments] WITH CHECK ADD CONSTRAINT [FK__Prescript__Colle__2CF2ADDF] FOREIGN KEY ([CollectedBy]) REFERENCES [dbo].[Employees] ([EmpID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[MedicalRecords] WITH CHECK ADD CONSTRAINT [FK_Record_ICD] FOREIGN KEY ([ICD_Code]) REFERENCES [dbo].[ICD_Dictionary] ([ICD_Code]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[InvoiceDetails] WITH CHECK ADD CONSTRAINT [FK_ID_Inv] FOREIGN KEY ([InvoiceID]) REFERENCES [dbo].[Invoices] ([InvoiceID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[PrescriptionPayments] WITH CHECK ADD CONSTRAINT [FK__Prescript__Invoi__2BFE89A6] FOREIGN KEY ([InvoiceID]) REFERENCES [dbo].[Invoices] ([InvoiceID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Invoices] WITH CHECK ADD CONSTRAINT [FK_Inv_Rec] FOREIGN KEY ([RecordID]) REFERENCES [dbo].[MedicalRecords] ([RecordID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Prescriptions] WITH CHECK ADD CONSTRAINT [FK_Pre_Rec] FOREIGN KEY ([RecordID]) REFERENCES [dbo].[MedicalRecords] ([RecordID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[RecordServices] WITH CHECK ADD CONSTRAINT [FK_RS_Rec] FOREIGN KEY ([RecordID]) REFERENCES [dbo].[MedicalRecords] ([RecordID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[RecordServices] WITH CHECK ADD CONSTRAINT [FK_RS_Ser] FOREIGN KEY ([ServiceID]) REFERENCES [dbo].[MedicalServices] ([ServiceID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[PrescriptionDetails] WITH CHECK ADD CONSTRAINT [FK_PD_Med] FOREIGN KEY ([MedicineID]) REFERENCES [dbo].[Medicines] ([MedicineID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[PrescriptionPaymentDetails] WITH CHECK ADD CONSTRAINT [FK__Prescript__Medic__2A164134] FOREIGN KEY ([MedicineID]) REFERENCES [dbo].[Medicines] ([MedicineID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Appointments] WITH CHECK ADD CONSTRAINT [FK_App_Patient] FOREIGN KEY ([PatientID]) REFERENCES [dbo].[Patients] ([PatientID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Invoices] WITH CHECK ADD CONSTRAINT [FK_Inv_Pat] FOREIGN KEY ([PatientID]) REFERENCES [dbo].[Patients] ([PatientID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[MedicalRecords] WITH CHECK ADD CONSTRAINT [FK_Rec_Patient] FOREIGN KEY ([PatientID]) REFERENCES [dbo].[Patients] ([PatientID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[PatientAccounts] WITH CHECK ADD CONSTRAINT [FK_PatientAccount_Patient] FOREIGN KEY ([PatientId]) REFERENCES [dbo].[Patients] ([PatientID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Patients] WITH CHECK ADD CONSTRAINT [FK_Patients_CreatedBy] FOREIGN KEY ([CreatedByPatientId]) REFERENCES [dbo].[Patients] ([PatientID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[PrescriptionPaymentDetails] WITH CHECK ADD CONSTRAINT [FK__Prescript__Presc__29221CFB] FOREIGN KEY ([PrescriptionID]) REFERENCES [dbo].[PrescriptionPayments] ([PrescriptionID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[PrescriptionDetails] WITH CHECK ADD CONSTRAINT [FK_PD_Pre] FOREIGN KEY ([PrescriptionID]) REFERENCES [dbo].[Prescriptions] ([PrescriptionID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[PrescriptionPayments] WITH CHECK ADD CONSTRAINT [FK__Prescript__Presc__2B0A656D] FOREIGN KEY ([PrescriptionID]) REFERENCES [dbo].[Prescriptions] ([PrescriptionID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Beds] WITH CHECK ADD CONSTRAINT [FK_Bed_Room] FOREIGN KEY ([RoomID]) REFERENCES [dbo].[Rooms] ([RoomID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[Rooms] WITH CHECK ADD CONSTRAINT [FK_Room_RoomType] FOREIGN KEY ([RoomTypeID]) REFERENCES [dbo].[RoomTypes] ([RoomTypeID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
ALTER TABLE [dbo].[WebMenus] WITH CHECK ADD CONSTRAINT [FK_Menu_Parent] FOREIGN KEY ([ParentID]) REFERENCES [dbo].[WebMenus] ([MenuID]) ON DELETE NO ACTION ON UPDATE NO ACTION;
GO
COMMIT TRANSACTION;
GO
