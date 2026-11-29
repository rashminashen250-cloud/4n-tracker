// language: Swift 5.9, file: ios/TrackerApp.swift
import SwiftUI

@main
struct TrackerApp: App {
    init() { LocationAgent.shared.start() }
    var body: some Scene {
        WindowGroup {
            VStack(spacing: 16) {
                Text("Tracker").font(.title)
                Text("posting location to GitHub")
            }.padding()
        }
    }
}
