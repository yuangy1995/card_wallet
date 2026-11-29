import Foundation

enum CardEditing {
    static func applySubmission(
        _ submitted: SharedCard,
        previous: SharedCard?,
        to cards: [SharedCard],
        now: Date = Date()
    ) -> [SharedCard] {
        var result = cards
        var card = submitted
        let timestamp = DateCalculator.timestamp(from: now)
        card.lastModifyTime = timestamp

        if let previous {
            guard let index = result.firstIndex(where: { $0.id == card.id }) else { return result }
            if card.cardCategory != "debit" && previous.isQualified != "1" && card.isQualified == "1" {
                card.nextAnnualFeeCollectionTime = DateCalculator.timestampByAddingOneYear(card.nextAnnualFeeCollectionTime)
            }
            if previous.bank != card.bank {
                for position in result.indices where result[position].id != card.id && BankNameNormalizer.namesReferToSameBank(result[position].bank, previous.bank) {
                    result[position].bank = card.bank
                    result[position].lastModifyTime = timestamp
                }
            }
            result[index] = card
        } else {
            result.append(card)
        }

        let cardPool = WalletCardRules.pool(card)
        if card.cardCategory != "debit",
           card.isSharedLimit,
           !cardPool.bank.isEmpty,
           !cardPool.country.isEmpty {
            let lastTimeChanged = previous?.lastTime != card.lastTime
            for index in result.indices where result[index].id != card.id && result[index].cardCategory != "debit" && result[index].isSharedLimit {
                if WalletCardRules.pool(result[index]) == cardPool {
                    result[index].limit = card.limit
                    result[index].type = card.type
                    if lastTimeChanged && (card.lastTime != nil || previous?.lastTime != nil) {
                        result[index].lastTime = card.lastTime
                    }
                    result[index].lastModifyTime = timestamp
                }
            }
        }
        return result
    }
}
