package com.benhvien.htttbenhvien.repository;

/** Biểu thức dùng chung cho lịch trực và danh sách ca có thể đặt. */
public final class ScheduleSql {
    private ScheduleSql() {}

    // Half-hour slots finish at 11:30, 17:30 and 21:00 respectively.
    public static final String ENDED = """
            (s.WorkDate < CONVERT(date,GETDATE()) OR
             (s.WorkDate = CONVERT(date,GETDATE()) AND CONVERT(time,GETDATE()) >=
               CASE s.ShiftType WHEN N'Sáng' THEN '11:30' WHEN N'Chiều' THEN '17:30'
                    WHEN N'Tối' THEN '21:00' ELSE '23:59:59' END))
            """;
    // Older online appointments were saved without ScheduleID. Count those by doctor, day and shift.
    public static final String BOOKED = """
            (SELECT COUNT(*) FROM dbo.Appointments ap
             WHERE (ap.Status IS NULL OR ap.Status NOT IN ('Cancelled','Canceled','Huy','DaHuy',N'Đã hủy'))
               AND (ap.ScheduleID=s.ScheduleID OR (ap.ScheduleID IS NULL AND ap.DoctorID=s.DoctorID
                   AND ap.AppDate>=s.WorkDate AND ap.AppDate<DATEADD(day,1,s.WorkDate)
                   AND ((s.ShiftType=N'Sáng' AND ap.TimeSlot BETWEEN '07:00' AND '11:00')
                     OR (s.ShiftType=N'Chiều' AND ap.TimeSlot BETWEEN '13:00' AND '17:00')
                     OR (s.ShiftType=N'Tối' AND ap.TimeSlot BETWEEN '18:00' AND '20:30')))))
            """;
}
