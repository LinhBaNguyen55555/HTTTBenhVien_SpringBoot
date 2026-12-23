-- Chỉ chạy thủ công trên CSDL demo bằng sqlcmd -b -I -f 65001.
-- Chọn đúng CSDL demo và đổi tên bên dưới nếu bản sao dùng tên khác.
-- Mỗi bác sĩ có tài khoản Doctor đang hoạt động nhận một ca mỗi ngày trong 7 ngày.
-- Bỏ qua ngày bác sĩ đã có ca hoặc lịch hẹn. Không sửa dữ liệu cũ.
SET NOCOUNT ON;
SET XACT_ABORT ON;
SET LOCK_TIMEOUT 10000;
DECLARE @demoDb sysname = N'HTTTBENHVIEN_TEAM_B0EE859';
IF DB_NAME() <> @demoDb
    THROW 51000, 'Select the intended demo database before running this script.', 1;

DECLARE @today date = CONVERT(date, GETDATE());
DECLARE @created TABLE (doctor int, workDay date, PRIMARY KEY (doctor, workDay));

BEGIN TRANSACTION;
;WITH doctors AS (
    SELECT e.EmpID, ROW_NUMBER() OVER (ORDER BY e.EmpID) - 1 AS pos
    FROM dbo.Employees e
    WHERE e.JobTitle LIKE N'%Bác sĩ%'
      AND EXISTS (
          SELECT 1 FROM dbo.Accounts a
          WHERE a.EmpID=e.EmpID AND a.RoleName=N'Doctor' AND a.IsActive=1
      )
), rotation AS (
    SELECT EmpID, DATEADD(day, k.n, @today) AS workDay, (pos + k.n) % 3 AS period
    FROM doctors CROSS JOIN (VALUES (0),(1),(2),(3),(4),(5),(6)) k(n)
)
INSERT dbo.DoctorSchedules(DoctorID, WorkDate, ShiftType, MaxAppointments, IsAvailable, Notes)
OUTPUT inserted.DoctorID, inserted.WorkDate INTO @created
SELECT r.EmpID, r.workDay,
       CASE r.period WHEN 0 THEN N'Sáng' WHEN 1 THEN N'Chiều' ELSE N'Tối' END,
       CASE r.period WHEN 2 THEN 10 ELSE 20 END, 1, N'Lịch trực demo 8082'
FROM rotation r
WHERE NOT EXISTS (
    SELECT 1 FROM dbo.DoctorSchedules s WITH (UPDLOCK,HOLDLOCK)
    WHERE s.DoctorID=r.EmpID AND s.WorkDate=r.workDay
)
AND NOT EXISTS (
    SELECT 1 FROM dbo.Appointments a WITH (UPDLOCK,HOLDLOCK)
    WHERE a.DoctorID=r.EmpID AND a.AppDate>=r.workDay AND a.AppDate<DATEADD(day,1,r.workDay)
)
ORDER BY r.workDay, r.EmpID;
COMMIT TRANSACTION;

SELECT COUNT(*) AS newShifts, COUNT(DISTINCT doctor) AS doctors,
       MIN(workDay) AS starts, MAX(workDay) AS ends
FROM @created;
