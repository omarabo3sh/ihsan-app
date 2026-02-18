import Foundation

/// Beneficiary entity — mirrors Android BeneficiaryEntity
struct Beneficiary: Codable, Identifiable {
    let id: String
    let orgId: String
    let branchId: String
    let fullCode: String
    let name: String
    let phone: String?
    let nationalId: String?
    let address: String?
    let imageUrl: String?
    let isActive: Bool
    let createdAt: String
    let updatedAt: String?
}
