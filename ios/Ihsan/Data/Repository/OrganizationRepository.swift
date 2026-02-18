import Foundation
import FirebaseFunctions
import FirebaseFirestore

/// Organization repository — manages org CRUD via Cloud Functions
class OrganizationRepository {
    private let functions = Functions.functions()
    private let db = Firestore.firestore()

    /// Create a new organization via Cloud Function
    func createOrganization(name: String, firstBranchName: String) async throws -> (orgId: String, branchId: String) {
        let callable = functions.httpsCallable("orgCreate")

        let result = try await callable.call([
            "orgName": name,
            "firstBranchName": firstBranchName
        ])

        guard let data = result.data as? [String: Any],
              let orgId = data["orgId"] as? String,
              let branchId = data["branchId"] as? String else {
            throw NSError(domain: "Ihsan", code: -1, userInfo: [
                NSLocalizedDescriptionKey: "Invalid response from server"
            ])
        }

        return (orgId: orgId, branchId: branchId)
    }

    /// Get organization details from Firestore
    func getOrganization(orgId: String) async throws -> Organization {
        let doc = try await db.collection("organizations").document(orgId).getDocument()

        guard let data = doc.data() else {
            throw NSError(domain: "Ihsan", code: -1, userInfo: [
                NSLocalizedDescriptionKey: "Organization not found"
            ])
        }

        let limitsData = data["limits"] as? [String: Any] ?? [:]

        return Organization(
            id: doc.documentID,
            name: data["name"] as? String ?? "",
            ownerUid: data["ownerUid"] as? String ?? "",
            tier: SubscriptionTier(rawValue: data["tier"] as? String ?? "basic") ?? .basic,
            status: OrgStatus(rawValue: data["status"] as? String ?? "active") ?? .active,
            createdAt: data["createdAt"] as? String ?? "",
            trialEndsAt: data["trialEndsAt"] as? String,
            limits: OrgLimits(
                maxBranches: limitsData["maxBranches"] as? Int ?? 1,
                maxBeneficiaries: limitsData["maxBeneficiaries"] as? Int ?? 200,
                maxStaff: limitsData["maxStaff"] as? Int ?? 3
            )
        )
    }
}
