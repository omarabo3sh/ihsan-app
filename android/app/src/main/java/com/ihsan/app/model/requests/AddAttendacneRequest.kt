    package com.ihsan.app.model.requests

    import com.ihsan.app.model.AttendanceRecordModel

    data class AddAttendacneRequest(
        val attendanceRecords: List<AttendanceRecordModel>
    )