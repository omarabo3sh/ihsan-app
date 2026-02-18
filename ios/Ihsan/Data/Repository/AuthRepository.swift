import Foundation
import FirebaseAuth

/// Authentication repository — handles Firebase Auth operations
@MainActor
class AuthRepository: ObservableObject {
    @Published var currentUser: User?
    @Published var isAuthenticated = false

    private let auth = Auth.auth()

    init() {
        // Listen for auth state changes
        auth.addStateDidChangeListener { [weak self] _, user in
            Task { @MainActor in
                self?.currentUser = user
                self?.isAuthenticated = user != nil
            }
        }
    }

    func signUp(email: String, password: String) async throws -> User {
        let result = try await auth.createUser(withEmail: email, password: password)
        return result.user
    }

    func signIn(email: String, password: String) async throws -> User {
        let result = try await auth.signIn(withEmail: email, password: password)
        return result.user
    }

    func signOut() throws {
        try auth.signOut()
    }

    func getCurrentUser() -> User? {
        return auth.currentUser
    }
}
