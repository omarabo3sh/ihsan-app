import SwiftUI

struct ContentView: View {
    var body: some View {
        NavigationStack {
            VStack(spacing: 24) {
                Image(systemName: "hands.sparkles")
                    .font(.system(size: 80))
                    .foregroundStyle(.tint)

                Text("إحسان")
                    .font(.largeTitle)
                    .fontWeight(.bold)

                Text("Ihsan")
                    .font(.title2)
                    .foregroundStyle(.secondary)

                Text("Charity Management System")
                    .font(.subheadline)
                    .foregroundStyle(.tertiary)
            }
            .padding()
        }
    }
}

#Preview {
    ContentView()
}
