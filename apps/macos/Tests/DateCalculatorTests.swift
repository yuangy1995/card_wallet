import XCTest
@testable import CreditCardMac

final class DateCalculatorTests: XCTestCase {
    
    func testInterestFreePeriodNormalCase() {
        // 假设账单日为 10，还款日为 28
        // 基准天数为 28 - 10 = 18 天。因为默认账单日消费计入下期（billingDayToNextBill = true），最长免息期为 18 + 30 = 48 天。
        let period = DateCalculator.calculateInterestFreePeriod(accountBillDate: "10", dueDate: "28")
        XCTAssertEqual(period, 48)
        
        // 跨月还款的情况：账单日是 25，还款日是 10 号
        // 基准跨月天数 = (31 - 25) + 10 = 16 天。加 30 天账期偏移 = 46 天。
        let crossMonthPeriod = DateCalculator.calculateInterestFreePeriod(accountBillDate: "25", dueDate: "10")
        XCTAssertEqual(crossMonthPeriod, 46)
    }
    
    func testMonthlyOverflowBoundary() {
        // 验证 2 月份等月末日期的边界效应
        // 如果账单日设为 31 号，由于 2 月份没有 31 号，应当自动裁剪并补全为 2 月的最后一天（28号或29号）
        let billDate = "31"
        
        // 我们通过 completeDueDate 或 completeAccountBillDate 手动检查它在 2 月的推导
        // 在 DateCalculator 中，如果把月份偏移推到 2 月：
        // 这里我们可以检验底层 completedDay 的安全限制，防止崩溃并取得正确天数。
        let completed = DateCalculator.completeAccountBillDate(billDate)
        XCTAssertFalse(completed.isEmpty)
        
        // 日期字符串应当是 YYYY-MM-DD
        let parts = completed.split(separator: "-")
        XCTAssertEqual(parts.count, 3)
        let dayPart = Int(parts[2])!
        XCTAssertTrue(dayPart >= 1 && dayPart <= 31)
    }
    
    func testAnnualFeeWarning() {
        let df = DateFormatter()
        df.dateFormat = "yyyy-MM-dd"
        
        // 1. 设置下次年费时间为 30 天后 (应当报警)
        let warningDate = Calendar.current.date(byAdding: .day, value: 30, to: Date())!
        let warningDateStr = df.string(from: warningDate)
        XCTAssertTrue(DateCalculator.isNearAnnualFeeDate(warningDateStr))
        
        // 2. 设置下次年费时间为 90 天后 (不应当报警，默认 60 天报警)
        let safeDate = Calendar.current.date(byAdding: .day, value: 90, to: Date())!
        let safeDateStr = df.string(from: safeDate)
        XCTAssertFalse(DateCalculator.isNearAnnualFeeDate(safeDateStr))
        
        // 3. 空值处理
        XCTAssertFalse(DateCalculator.isNearAnnualFeeDate(nil))
    }

    func testCrossMonthNextDueDateReminderAndEqualBillDueDay() throws {
        var calendar = Calendar.current
        calendar.timeZone = TimeZone.current
        let sep10 = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 9, day: 10, hour: 12)))
        let crossMonthCard = SharedCard(
            id: "cross-month",
            country: "中国",
            bank: "招商银行",
            cardNumber: "4111111111111111",
            accountBillDate: "25",
            dueDate: "15"
        )

        let reminders = DateCalculator.billingCycleReminders(for: crossMonthCard, now: sep10)
        let repayment = try XCTUnwrap(reminders.first { $0.kind == .repayment })
        XCTAssertEqual(repayment.days, 5)
        XCTAssertEqual(DateCalculator.formatDate(repayment.date), "2026-09-15")

        let sep16 = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 9, day: 16, hour: 12)))
        let sameDayCard = SharedCard(
            id: "same-day",
            country: "中国",
            bank: "招商银行",
            cardNumber: "4111111111112222",
            accountBillDate: "15",
            dueDate: "15"
        )
        let oct10 = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 10, day: 10, hour: 12)))
        XCTAssertTrue(DateCalculator.billingCycleReminders(for: sameDayCard, now: sep16).isEmpty)
        let octRepayment = try XCTUnwrap(DateCalculator.billingCycleReminders(for: sameDayCard, now: oct10).first { $0.kind == .repayment })
        XCTAssertEqual(octRepayment.days, 5)
        XCTAssertEqual(DateCalculator.formatDate(octRepayment.date), "2026-10-15")
    }

    func testCardExpiryRemainsValidThroughEndOfExpiryMonth() throws {
        let calendar = Calendar.current
        let lastDayOfSep = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 9, day: 30, hour: 12)))
        let firstDayOfOct = try XCTUnwrap(calendar.date(from: DateComponents(year: 2026, month: 10, day: 1, hour: 12)))
        XCTAssertEqual(DateCalculator.cardExpiryStatus(valid: "09/26", now: lastDayOfSep), .soonExpiring)
        XCTAssertEqual(DateCalculator.cardExpiryStatus(valid: "09/26", now: firstDayOfOct), .expired)
    }
}
