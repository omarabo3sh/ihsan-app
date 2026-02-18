import Foundation

/// Attendance record — mirrors Android attendance data
struct AttendanceRecord: Codable {
    let fullCode: String
    let name: String
    let branchId: String
    let loginTime: String?
    let consumeTime: String?
    let staffId: String?
    let status: String
}
