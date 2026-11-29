import SwiftUI

struct StatDetailListView: View {
    @EnvironmentObject private var syncCoordinator: SyncCoordinator
    let type: StatDetailType
    let cards: [SharedCard]

    @State private var cardToEdit: SharedCard? = nil
    @State private var selectedCard: SharedCard? = nil

    enum StatDetailType {
        case bank
        case country
        case expiry

        var title: String {
            switch self {
            case .bank: return "发卡行详情"
            case .country: return "发卡国家详情"
            case .expiry: return "即将到期卡片"
            }
        }
    }

    private var groupedByBank: [(key: String, title: String, count: Int)] {
        let grouped = Dictionary(grouping: cards) { BankNameNormalizer.normalizedKey($0.bank) }
        return grouped.map { key, items in
            let title = key.isEmpty ? "未填写银行" : BankNameNormalizer.groupDisplayName(items.map(\.bank))
            return (key: key, title: title, count: items.count)
        }
        .sorted { $0.count != $1.count ? $0.count > $1.count : $0.title < $1.title }
    }

    private var groupedByCountry: [String: [SharedCard]] {
        Dictionary(grouping: cards, by: { $0.country })
    }

    private var filteredExpiryCards: [SharedCard] {
        cards.filter { card in
            guard let status = DateCalculator.cardExpiryStatus(valid: card.valid) else { return false }
            return status == .expired || status == .soonExpiring
        }
    }

    var body: some View {
        List {
            switch type {
            case .bank:
                ForEach(groupedByBank, id: \.key) { group in
                    StatSummaryRow(
                        title: group.title,
                        count: group.count,
                        iconName: "building.columns.fill",
                        iconColor: .purple
                    )
                }
            case .country:
                ForEach(groupedByCountry.keys.sorted(), id: \.self) { country in
                    StatSummaryRow(
                        title: country.isEmpty ? "未填写国家或地区" : country,
                        count: groupedByCountry[country]?.count ?? 0,
                        iconName: "globe",
                        iconColor: .green
                    )
                }
            case .expiry:
                if filteredExpiryCards.isEmpty {
                    Text("暂无即将到期卡片")
                        .foregroundColor(.secondary)
                        .listRowBackground(Color.clear)
                } else {
                    ForEach(filteredExpiryCards) { card in
                        cardRow(card)
                    }
                }
            }
        }
        .navigationTitle(type.title)
        .navigationBarTitleDisplayMode(.inline)
        .navigationDestination(item: $selectedCard) { card in
            CardDetailView(
                card: card,
                onEdit: { cardToEdit = $0 },
                onDelete: { cardToDelete in
                    syncCoordinator.enqueueEdit(deletedCardIDs: [cardToDelete.id]) {
                        $0.filter { $0.id != cardToDelete.id }
                    }
                }
            )
        }
        .sheet(item: $cardToEdit) { card in
            NavigationStack {
                CardEditView(
                    mode: "edit",
                    cardToEdit: card,
                    initialCardCategory: card.cardCategory,
                    existingCards: syncCoordinator.cards
                ) { updatedCard in
                    _ = try await syncCoordinator.mutateCards { latest in
                        CardEditing.applySubmission(updatedCard, previous: card, to: latest)
                    }
                }
            }
        }
    }

    private func cardRow(_ card: SharedCard) -> some View {
        Button {
            selectedCard = card
        } label: {
            CreditCardMiniView(card: card)
        }
        .buttonStyle(.plain)
    }
}

// MARK: - 统计分析聚合行
struct StatSummaryRow: View {
    let title: String
    let count: Int
    let iconName: String
    let iconColor: Color

    var body: some View {
        HStack(spacing: 16) {
            ZStack {
                Circle()
                    .fill(iconColor.opacity(0.12))
                    .frame(width: 38, height: 38)
                Image(systemName: iconName)
                    .font(.system(size: 16, weight: .bold))
                    .foregroundColor(iconColor)
            }

            Text(title)
                .font(.system(.body, weight: .semibold))
                .foregroundColor(.primary)

            Spacer()

            Text("\(count)张")
                .font(.system(size: 13, weight: .medium))
                .foregroundColor(.secondary)
                .padding(.horizontal, 10)
                .padding(.vertical, 4)
                .background(Color(.systemGray6), in: Capsule())
        }
        .padding(.vertical, 4)
    }
}
