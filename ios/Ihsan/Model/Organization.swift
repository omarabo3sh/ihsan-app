import Foundation

/// Organization entity — mirrors Android OrganizationEntity
struct Organization: Codable, Identifiable {
    let id: String          // orgId
    let name: String
    let ownerUid: String
    let tier: SubscriptionTier
    let status: OrgStatus
    let createdAt: String
    let trialEndsAt: String?
    let limits: OrgLimits
}

enum SubscriptionTier: String, Codable {
    case basic
    case pro
    case enterprise
}

enum OrgStatus: String, Codable {
    case active
    case suspended
    case trial
}

struct OrgLimits: Codable {
    let maxBranches: Int
    let maxBeneficiaries: Int
    let maxStaff: Int
}
