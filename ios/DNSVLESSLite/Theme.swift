import SwiftUI

/// Dark theme tokens matching the Android app.
enum Theme {
    static let bg       = Color(red: 0x0b/255, green: 0x12/255, blue: 0x20/255)
    static let card     = Color(red: 0x14/255, green: 0x1f/255, blue: 0x30/255)
    static let edge     = Color(red: 0x26/255, green: 0x34/255, blue: 0x49/255)
    static let text     = Color(red: 0xed/255, green: 0xf3/255, blue: 0xfa/255)
    static let muted    = Color(red: 0x9b/255, green: 0xab/255, blue: 0xbe/255)
    static let mint     = Color(red: 0x73/255, green: 0xef/255, blue: 0xd0/255)
    static let amber    = Color(red: 0xff/255, green: 0xcb/255, blue: 0x87/255)
    static let red      = Color(red: 0xff/255, green: 0x9a/255, blue: 0xab/255)
    static let blue     = Color(red: 0x8f/255, green: 0xc7/255, blue: 0xff/255)
    /// Selection highlight for operator DNS rows.
    static let select   = Color(red: 0x2a/255, green: 0x5d/255, blue: 0x8a/255)
}

/// Shared reusable primitives mirroring the Android helpers.
struct Card: View {
    var body: some View {
        VStack(alignment: .leading) {
            if let content = content { content }
        }
        .padding(18)
        .background(Theme.card)
        .cornerRadius(22)
    }
}

struct PrimaryButton: View {
    let title: String
    let action: () -> Void
    var primary: Bool = false

    var body: some View {
        Button(action: action) {
            Text(title)
                .font(.system(size: 13, weight: .semibold))
                .foregroundColor(primary ? Theme.bg : Theme.text)
                .frame(maxWidth: .infinity)
                .frame(minHeight: 48)
                .background(primary ? Theme.mint : Theme.edge)
                .cornerRadius(13)
        }
        .buttonStyle(.plain)
    }
}

struct SectionHeader: View {
    let title: String
    let subtitle: String
    var body: some View {
        Text(title).font(.system(size: 24, weight: .bold)).foregroundColor(Theme.text)
        Text(subtitle).font(.system(size: 13)).foregroundColor(Theme.muted).padding(.top, 5).padding(.bottom, 16)
    }
}

struct Caption: View {
    let value: String
    var body: some View {
        Text(value).font(.system(size: 12, weight: .semibold)).foregroundColor(Theme.muted).padding(.top, 14).padding(.bottom, 7)
    }
}
