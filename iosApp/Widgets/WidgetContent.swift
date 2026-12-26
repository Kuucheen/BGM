import SwiftUI

// What the app writes for its widgets. The types are explained in `WidgetContent.kt` in the shared code.

/// Colors and icons can be missing in names this version of the widgets doesn't know yet, which must not hide everything else.
struct WidgetRow: Decodable {
    let icon: String
    let tone: String
    let title: String
    let detail: String
    let url: String
    let time: Int?
    let status: String?
    let statusTone: String?
}

struct WidgetTile: Decodable {
    let icon: String
    let tone: String
    let title: String
    let url: String
    let value: String?
}

struct WidgetContributions: Decodable {
    let total: Int
    let today: Int
    let streak: Int
    let longestStreak: Int
    let weeks: [String]
}

struct WidgetContent: Decodable {
    let loadedAt: Int
    let count: String?
    let description: String?
    let rows: [WidgetRow]?
    let tiles: [WidgetTile]?
    let contributions: WidgetContributions?
    let problem: String?
}

struct WidgetPalette: Decodable {
    let background: Int32
    let tile: Int32
    let tones: [String: Int32]
    let contributions: [Int32]
}

struct WidgetSetup: Decodable {
    let accountId: String?
    let webUrl: String
    let light: WidgetPalette
    let dark: WidgetPalette
}

extension Color {
    /// `0xAARRGGBB`
    init(argb: Int32) {
        let bits = UInt32(bitPattern: argb)
        func part(_ shift: UInt32) -> Double { Double(bits >> shift & 0xFF) / 255 }
        self.init(.sRGB, red: part(16), green: part(8), blue: part(0), opacity: part(24))
    }
}
