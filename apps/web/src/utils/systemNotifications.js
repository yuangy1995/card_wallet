import { getAllCardReminderSummary } from '@/utils/cardReminderRules'
import { readReminderPreferences } from '@/utils/reminderPreferences'

const NOTIFICATION_KEY = 'card_reminder_system_notification_v1'

export const isSystemNotificationSupported = () => {
  return typeof window !== 'undefined' && 'Notification' in window
}

export const requestSystemNotificationPermission = async () => {
  if (!isSystemNotificationSupported()) {
    return 'unsupported'
  }
  if (Notification.permission === 'granted') {
    return 'granted'
  }
  if (Notification.permission === 'denied') {
    return 'denied'
  }
  return Notification.requestPermission()
}

const localDateString = (date = new Date()) => {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

export const notifySystem = (title, body, options = {}) => {
  if (!isSystemNotificationSupported() || Notification.permission !== 'granted') {
    return false
  }
  try {
    new Notification(title, {
      body,
      tag: options.tag || 'credit-card-reminder',
      renotify: false
    })
    return true
  } catch {
    return false
  }
}

export const maybeNotifyDailyCardReminders = (cards, options = {}) => {
  if (!isSystemNotificationSupported() || Notification.permission !== 'granted') {
    return false
  }
  const prefs = options.preferences || readReminderPreferences()
  const rawSummary = getAllCardReminderSummary(cards)
  const summary = {
    repaymentCount: prefs.bill ? rawSummary.repaymentCount : 0,
    billCount: prefs.bill ? rawSummary.billCount : 0,
    annualCount: prefs.annual ? rawSummary.annualCount : 0,
    expiryCount: prefs.expiry ? rawSummary.expiryCount : 0
  }
  summary.totalCount = summary.repaymentCount + summary.billCount + summary.annualCount + summary.expiryCount
  if (summary.totalCount <= 0) return false

  const today = localDateString()
  const fingerprint = [
    today,
    summary.repaymentCount,
    summary.billCount,
    summary.annualCount,
    summary.expiryCount
  ].join('|')

  try {
    if (!options.force && localStorage.getItem(NOTIFICATION_KEY) === fingerprint) {
      return false
    }
  } catch {
    // 忽略本地存储读取异常
  }

  const body = [
    summary.repaymentCount > 0 ? `还款 ${summary.repaymentCount} 项` : '',
    summary.billCount > 0 ? `账单 ${summary.billCount} 项` : '',
    summary.annualCount > 0 ? `年费 ${summary.annualCount} 项` : '',
    summary.expiryCount > 0 ? `有效期 ${summary.expiryCount} 项` : ''
  ].filter(Boolean).join(' / ')

  const sent = notifySystem('卡片提醒', body, { tag: 'credit-card-reminder-daily' })
  if (sent) {
    try {
      localStorage.setItem(NOTIFICATION_KEY, fingerprint)
    } catch {
      // 忽略本地存储写入异常
    }
  }
  return sent
}
