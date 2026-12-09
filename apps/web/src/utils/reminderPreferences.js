// 三个独立提醒偏好（本机展示偏好，不参与 SyncV4 同步，不更新卡片时间戳）
export const LEGACY_STARTUP_REMINDER_KEY = 'walletStartupReminderPopupV1'
export const REMINDER_PREF_KEYS = {
  bill: 'walletReminderBillV1',
  annual: 'walletReminderAnnualV1',
  expiry: 'walletReminderExpiryV1'
}

export const DEFAULT_REMINDER_PREFERENCES = {
  bill: false,
  annual: true,
  expiry: true
}

const safeGet = (key) => {
  try {
    return typeof localStorage !== 'undefined' ? localStorage.getItem(key) : null
  } catch {
    return null
  }
}

const safeSet = (key, value) => {
  try {
    if (typeof localStorage !== 'undefined') localStorage.setItem(key, String(value))
  } catch {
    // 忽略受限存储环境写入异常
  }
}

export const readReminderPreferences = () => {
  const rawBill = safeGet(REMINDER_PREF_KEYS.bill)
  const rawAnnual = safeGet(REMINDER_PREF_KEYS.annual)
  const rawExpiry = safeGet(REMINDER_PREF_KEYS.expiry)
  const hasAnyNew = rawBill !== null || rawAnnual !== null || rawExpiry !== null
  if (!hasAnyNew && safeGet(LEGACY_STARTUP_REMINDER_KEY) === 'false') {
    return { bill: false, annual: false, expiry: false }
  }
  return {
    bill: rawBill !== null ? rawBill === 'true' : DEFAULT_REMINDER_PREFERENCES.bill,
    annual: rawAnnual !== null ? rawAnnual !== 'false' : DEFAULT_REMINDER_PREFERENCES.annual,
    expiry: rawExpiry !== null ? rawExpiry !== 'false' : DEFAULT_REMINDER_PREFERENCES.expiry
  }
}

export const writeReminderPreference = (kind, enabled) => {
  const key = REMINDER_PREF_KEYS[kind]
  if (!key) return
  safeSet(key, Boolean(enabled))
}

export const writeAllReminderPreferences = (prefs = {}) => {
  for (const kind of ['bill', 'annual', 'expiry']) {
    if (typeof prefs[kind] === 'boolean') {
      writeReminderPreference(kind, prefs[kind])
    }
  }
}
