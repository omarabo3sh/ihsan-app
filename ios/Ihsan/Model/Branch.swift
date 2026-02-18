import Foundation

/// Branch entity — mirrors Android BranchEntity
struct Branch: Codable, Identifiable {
    let id: String
    let orgId: String
    let name: String
    let prefix: String
    let isActive: Bool
    let createdAt: String
}
