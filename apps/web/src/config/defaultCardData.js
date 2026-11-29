import { nowCardTimestamp } from '@/utils/cardTimestamp'

/**
 * 信用卡数据默认值配置
 * Web端和移动端都应使用此配置确保一致性
 */

/**
 * 默认卡片数据结构
 * 所有字段都必须在这里定义，确保数据结构完整
 */
export const DEFAULT_CARD_DATA = {
  // 基本信息
  cardCategory: 'credit', // 卡片类别：credit 信用卡，debit 储蓄卡
  country: '',
  bank: '',
  alias: '',
  level: '',
  
  // 卡片信息
  cardNumber: '',
  cvv: '',
  valid: '',  // MM/YY 格式
  
  // 额度信息
  limit: null,
  type: '',
  isSharedLimit: true,  // 默认共享额度
  
  // 账单信息
  accountBillDate: '',  // String类型，1-31
  dueDate: '',  // String类型，1-31
  billingDaySpendingToNextBill: true,  // 默认计入下期账单
  
  // 年费信息
  annualFee: null,
  isQualified: '',
  nextAnnualFeeCollectionTime: null,
  
  // 时间追踪
  lastTime: null,
  lastModifyTime: null,
  
  // 附加信息
  equity: '',
  remark: '',
  cardImages: []
}

/**
 * 创建新卡片数据（自动生成ID和时间戳）
 * @param {Object} partialData - 部分数据
 * @returns {Object} 完整的卡片数据
 */
export function createNewCardData(partialData = {}) {
  return {
    ...DEFAULT_CARD_DATA,
    id: crypto.randomUUID(),
    lastModifyTime: nowCardTimestamp(),
    ...partialData
  }
}
