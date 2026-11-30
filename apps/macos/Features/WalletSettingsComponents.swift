import SwiftUI

struct WalletSettingsTabs: View {
    @Binding var selection: WalletSettingsSection
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation

    var body: some View {
        HStack(spacing: 6) {
            ForEach(WalletSettingsSection.allCases) { section in
                let isSelected = selection == section
                Button { withAnimation(animation) { selection = section } } label: {
                    Label(LocalizedStringKey(section.rawValue), systemImage: section.icon)
                        .font(.system(size: 12.5, weight: isSelected ? .semibold : .medium))
                        .foregroundStyle(isSelected ? palette.accent : Color.secondary)
                        .padding(.horizontal, 13)
                        .padding(.vertical, 8)
                        .background(isSelected ? palette.surface.opacity(0.95) : .clear, in: RoundedRectangle(cornerRadius: 8))
                        .overlay(RoundedRectangle(cornerRadius: 8).stroke(isSelected ? palette.accent.opacity(0.28) : .clear, lineWidth: 1))
                        .contentShape(RoundedRectangle(cornerRadius: 8))
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isSelected ? [.isSelected] : [])
            }
            Spacer(minLength: 0)
        }
        .padding(5)
        .background(palette.surface.opacity(0.65), in: RoundedRectangle(cornerRadius: 11))
        .overlay(RoundedRectangle(cornerRadius: 11).stroke(palette.edge, lineWidth: 1))
    }
}

struct WalletSettingsToggle: View {
    let title: LocalizedStringKey
    let detail: LocalizedStringKey
    let icon: String
    @Binding var isOn: Bool
    @Environment(\.walletPalette) private var palette

    var body: some View {
        HStack(spacing: 13) {
            Image(systemName: icon).font(.system(size: 16)).foregroundStyle(palette.accent)
                .frame(width: 36, height: 36).background(palette.selection, in: RoundedRectangle(cornerRadius: 10))
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 5) {
                Text(title).font(.system(size: 13, weight: .medium))
                Text(detail).font(.caption).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
            }
            Spacer(minLength: 16)
            Toggle(title, isOn: $isOn).labelsHidden().toggleStyle(.switch).fixedSize()
        }
        .padding(.vertical, 5)
    }
}
