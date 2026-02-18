import Foundation

/// Staff entity — mirrors Android StaffEntity
struct Staff: Codable, Identifiable {
    let id: String
    let orgId: String
    let uid: String          // Firebase Auth UID
    let email: String
    let name: String
    let role: StaffRole
    let branchId: String?
    let isActive: Bool
    let createdAt: String
}

enum StaffRole: String, Codable {
    case owner
    case admin
    case staff
}
