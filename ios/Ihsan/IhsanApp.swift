import SwiftUI
import FirebaseCore

@main
struct IhsanApp: App {

    init() {
        FirebaseApp.configure()
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
