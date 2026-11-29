import { describe, expect, it } from 'vitest'
import {
  AnnualFeeReminderKind,
  CardExpiryStatus,
  analyzeCardDataIssues,
  getAnnualFeeDetection,
  getAnnualFeeRemainingDays,
  getBillingCycleDetection,
  getCardExpiryStatus
} from './cardReminderRules'

describe('cardReminderRules', () => {
  it('computes cross-month repayment reminders for the previous bill cycle', () => {
    const card = { id: 'c1', cardCategory: 'credit', accountBillDate: '20', dueDate: '10' }
    const sep5 = new Date(2026, 8, 5, 10, 0)
    const reminders = getBillingCycleDetection(card, sep5)
    expect(reminders).toContainEqual(expect.objectContaining({
      kind: 'repayment',
      days: 5
    }))

    // After Sep 10, next due date moves to Oct 10 (29 days away -> outside 7-day warning window)
    const sep11 = new Date(2026, 8, 11, 10, 0)
    expect(getBillingCycleDetection(card, sep11).find(r => r.kind === 'repayment')).toBeUndefined()
  })

  it('treats dueDay === billDay as due in the following month', () => {
    const card = { id: 'c2', cardCategory: 'credit', accountBillDate: '10', dueDate: '10' }
    const sep5 = new Date(2026, 8, 5, 10, 0)
    const reminders = getBillingCycleDetection(card, sep5)
    expect(reminders).toContainEqual(expect.objectContaining({ kind: 'repayment', days: 5 }))

    const sep10 = new Date(2026, 8, 10, 23, 0)
    const sameDay = getBillingCycleDetection(card, sep10)
    expect(sameDay).toContainEqual(expect.objectContaining({ kind: 'bill', days: 0 }))
    expect(sameDay).toContainEqual(expect.objectContaining({ kind: 'repayment', days: 0 }))
  })

  it('keeps MM/YY cards valid through the last day of the expiry month', () => {
    expect(getCardExpiryStatus('09/26', new Date(2026, 8, 1, 9, 0))).toBe(CardExpiryStatus.SOON_EXPIRING)
    expect(getCardExpiryStatus('09/26', new Date(2026, 8, 30, 23, 30))).toBe(CardExpiryStatus.SOON_EXPIRING)
    expect(getCardExpiryStatus('09/26', new Date(2026, 9, 1, 0, 5))).toBe(CardExpiryStatus.EXPIRED)
    expect(getCardExpiryStatus('2026-09', new Date(2026, 8, 30, 12, 0))).toBe(CardExpiryStatus.SOON_EXPIRING)
    expect(getCardExpiryStatus('2026-09', new Date(2026, 9, 1, 12, 0))).toBe(CardExpiryStatus.EXPIRED)
    // Clamps 6-month warning window cleanly on month-end (Aug 31 + 6m -> Feb 28)
    expect(getCardExpiryStatus('03/27', new Date(2026, 7, 31, 12, 0))).toBe(CardExpiryStatus.NORMAL)
  })

  it('does not mark annual fee due-day as overdue 0 days later in the same calendar day', () => {
    const dueMidnight = new Date(2026, 5, 15, 0, 0, 0).getTime()
    const dueEvening = new Date(2026, 5, 15, 22, 30, 0)
    expect(getAnnualFeeRemainingDays(dueMidnight, dueEvening)).toBe(0)

    const card = {
      id: 'fee-1',
      cardCategory: 'credit',
      isQualified: '2',
      nextAnnualFeeCollectionTime: dueMidnight
    }
    expect(getAnnualFeeDetection(card, 60, dueEvening)).toEqual({
      kind: AnnualFeeReminderKind.UNQUALIFIED,
      days: 0,
      diffDays: 0
    })

    const nextMorning = new Date(2026, 5, 16, 0, 5, 0)
    expect(getAnnualFeeDetection(card, 60, nextMorning)).toEqual({
      kind: AnnualFeeReminderKind.OVERDUE,
      days: 1,
      diffDays: -1
    })
  })

  it('normalizes bank, currency, and trimmed country in shared-limit diagnostics and skips empty banks', () => {
    const cards = [
      { id: '1', cardCategory: 'credit', country: ' US ', bank: 'Chase (US)', type: 'usd', limit: 5000, isSharedLimit: true, cardNumber: '4111', accountBillDate: '1', dueDate: '20', isQualified: '3' },
      { id: '2', cardCategory: 'credit', country: 'US', bank: 'Chase', type: 'USD', limit: 8000, isSharedLimit: true, cardNumber: '4222', accountBillDate: '1', dueDate: '20', isQualified: '3' },
      { id: '3', cardCategory: 'credit', country: 'US', bank: '', type: 'USD', limit: 1000, isSharedLimit: true, cardNumber: '4333', accountBillDate: '1', dueDate: '20', isQualified: '3' },
      { id: '4', cardCategory: 'credit', country: 'US', bank: '   ', type: 'USD', limit: 9000, isSharedLimit: true, cardNumber: '4444', accountBillDate: '1', dueDate: '20', isQualified: '3' }
    ]
    const sharedIssues = analyzeCardDataIssues(cards).filter(item => item.title === '共享额度不一致')
    expect(sharedIssues).toHaveLength(1)
    expect(sharedIssues[0].description).toContain('5000')
    expect(sharedIssues[0].description).toContain('8000')
  })
})
