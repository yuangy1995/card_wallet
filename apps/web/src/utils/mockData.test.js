import { describe, expect, it } from 'vitest'
import { DEFAULT_CARD_DATA } from '@/config/defaultCardData'
import { generateMockData } from './mockData'
import { normalizeCardForSync } from './syncProtocol'
import { cardOrganization } from './cardBrand'

const passesLuhn = (digits) => {
  let sum = 0
  const reversed = String(digits).split('').reverse()
  reversed.forEach((char, idx) => {
    let digit = Number(char)
    if (idx % 2 === 1) {
      digit *= 2
      if (digit > 9) digit -= 9
    }
    sum += digit
  })
  return sum % 10 === 0
}

describe('generateMockData', () => {
  it('生成的测试数据完整符合当前卡片数据结构与字段约束', () => {
    const cards = generateMockData(60)
    const defaultKeys = Object.keys(DEFAULT_CARD_DATA)

    expect(cards).toHaveLength(60)
    expect(cards.some(card => card.cardCategory === 'credit')).toBe(true)
    expect(cards.some(card => card.cardCategory === 'debit')).toBe(true)

    cards.forEach(card => {
      expect(typeof card.id).toBe('string')
      expect(card.id.length).toBeGreaterThan(0)
      defaultKeys.forEach(key => {
        expect(card).toHaveProperty(key)
      })
      expect(Array.isArray(card.cardImages)).toBe(true)
      expect(card.valid).toMatch(/^\d{2}\/\d{2}$/)
      expect(card.cardNumber).toMatch(/^\d{14,19}$/)
      expect(passesLuhn(card.cardNumber)).toBe(true)
      expect(typeof card.lastModifyTime).toBe('number')
      expect(cardOrganization(card)).not.toBe('other')

      // 确认不包含同步禁止的瞬态键
      const synced = normalizeCardForSync(card)
      expect(Object.keys(synced)).toEqual(Object.keys(card).sort())

      if (card.cardCategory === 'debit') {
        expect(card.limit).toBeNull()
        expect(card.annualFee).toBeNull()
        expect(card.isSharedLimit).toBe(false)
        expect(card.accountBillDate).toBe('')
        expect(card.dueDate).toBe('')
        expect(card.isQualified).toBe('')
        expect(card.nextAnnualFeeCollectionTime).toBeNull()
        expect(card.lastTime).toBeNull()
      } else {
        expect(typeof card.limit).toBe('number')
        expect(card.limit).toBeGreaterThan(0)
        expect(Number(card.accountBillDate)).toBeGreaterThanOrEqual(1)
        expect(Number(card.accountBillDate)).toBeLessThanOrEqual(31)
        expect(Number(card.dueDate)).toBeGreaterThanOrEqual(1)
        expect(Number(card.dueDate)).toBeLessThanOrEqual(31)
        expect(['1', '2', '3']).toContain(card.isQualified)
        if (card.isQualified === '2') {
          expect(card.annualFee).toBeGreaterThan(0)
        }
        if (card.isQualified === '3') {
          expect(card.annualFee).toBe(0)
          expect(card.nextAnnualFeeCollectionTime).toBeNull()
        }
      }
    })
  })
})
