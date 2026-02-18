    package com.darmasr.charity.model.requests

    import com.darmasr.charity.model.AttendanceRecordModel

    data class AddAttendacneRequest(
        val attendanceRecords: List<AttendanceRecordModel>
    )