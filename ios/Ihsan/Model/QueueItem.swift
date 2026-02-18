import Foundation

/// Queue item — mirrors Android QueueEntity/QueueFirebaseModel
struct QueueItem: Codable, Identifiable {
    let id: String              // fullCode
    let orgId: String
    let branchId: String
    let fullCode: String
    let name: String
    let status: QueueStatus
    let loginTime: String?
    let consumeTime: String?
    let staffId: String?
    let date: String            // targetDate (yyyy-MM-dd)
    let syncedToSheets: Bool
}

enum QueueStatus: String, Codable {
    case waiting
    case served
    case absent
}
