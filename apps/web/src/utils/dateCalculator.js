/**
 * 日期计算工具类
 */

/**
 * 按“今天消费”计算当前可用免息天数，用于优惠用卡实时推荐。
 * @param {object} card - 卡片数据
 * @param {Date} today - 计算基准日期
 * @returns {number} 免息天数；账单配置无效时返回 -1
 */
export function calculateCurrentInterestFreeDays(card, today = new Date()) {
  if (!card || card.cardCategory === 'debit') return -1
  const billDay = Number(card.accountBillDate)
  const dueDay = Number(card.dueDate)
  if (!Number.isInteger(billDay) || billDay < 1 || billDay > 31 ||
      !Number.isInteger(dueDay) || dueDay < 1 || dueDay > 31) {
    return -1
  }

  const base = new Date(today.getFullYear(), today.getMonth(), today.getDate(), 12)
  const spendDay = base.getDate()
  const actualBillDay = Math.min(billDay, new Date(base.getFullYear(), base.getMonth() + 1, 0).getDate())
  const movesToNextBill = card.billingDaySpendingToNextBill !== false
    ? spendDay >= actualBillDay
    : spendDay > actualBillDay

  const billMonth = base.getMonth() + (movesToNextBill ? 1 : 0)
  const billMonthStart = new Date(base.getFullYear(), billMonth, 1, 12)
  const billMonthLastDay = new Date(billMonthStart.getFullYear(), billMonthStart.getMonth() + 1, 0).getDate()
  const billDate = new Date(
    billMonthStart.getFullYear(),
    billMonthStart.getMonth(),
    Math.min(billDay, billMonthLastDay),
    12
  )

  const dueMonthOffset = dueDay <= billDay ? 1 : 0
  const dueMonthStart = new Date(billDate.getFullYear(), billDate.getMonth() + dueMonthOffset, 1, 12)
  const dueMonthLastDay = new Date(dueMonthStart.getFullYear(), dueMonthStart.getMonth() + 1, 0).getDate()
  const targetDueDate = new Date(
    dueMonthStart.getFullYear(),
    dueMonthStart.getMonth(),
    Math.min(dueDay, dueMonthLastDay),
    12
  )

  return Math.max(0, (Date.UTC(targetDueDate.getFullYear(), targetDueDate.getMonth(), targetDueDate.getDate()) - Date.UTC(base.getFullYear(), base.getMonth(), base.getDate())) / 86400000)
}

/**
 * 计算给定日期距今的天数，并返回包含天数和文本的对象
 * @param {string|number|Date} date - 给定日期
 * @returns {{ days: number, text: string }} 天数差和对应文本
 */
export function getDaysFromNow(date) {
  if (!date) return { days: 0, text: '' }
  const targetDate = new Date(date)
  if (Number.isNaN(targetDate.getTime())) return { days: 0, text: '' }
  const today = new Date()
  const todayUtc = Date.UTC(today.getFullYear(), today.getMonth(), today.getDate())
  const targetUtc = Date.UTC(targetDate.getFullYear(), targetDate.getMonth(), targetDate.getDate())
  const diffDays = Math.round((targetUtc - todayUtc) / 86400000)
  return {
    days: Math.abs(diffDays),
    text: diffDays >= 0 ? '还有' : '已过'
  }
}

/**
 * 将YYYY-MM-DD格式的日期转换为MM/YY格式
 * @param {string} date - YYYY-MM-DD格式的日期
 * @returns {string} MM/YY格式的日期
 */
export function formatValidDate(date) {
  if (!date) return ''
  try {
    const [year, month] = date.split('-')
    if (!year || !month) return date
    return `${month}/${year.slice(2)}`
  } catch {
    return date
  }
}
