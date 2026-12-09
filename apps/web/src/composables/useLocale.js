import { ref, computed } from 'vue'
import zhCn from 'element-plus/dist/locale/zh-cn.mjs'
import en from 'element-plus/dist/locale/en.mjs'

const LOCALE_STORAGE_KEY = 'walletLocaleV1'

const normalizeLocale = (value) => (value === 'en' ? 'en' : 'zh')

const readStoredLocale = () => {
  try {
    if (typeof localStorage === 'undefined') return 'zh'
    return normalizeLocale(localStorage.getItem(LOCALE_STORAGE_KEY))
  } catch {
    return 'zh'
  }
}

const currentLocale = ref(readStoredLocale())

export function useLocale() {
  const isEnglish = computed(() => currentLocale.value === 'en')
  const elLocale = computed(() => (currentLocale.value === 'en' ? en : zhCn))

  const setLocale = (next) => {
    const normalized = normalizeLocale(next)
    currentLocale.value = normalized
    try {
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem(LOCALE_STORAGE_KEY, normalized)
      }
    } catch {
      // 忽略受限存储环境写入异常
    }
    if (typeof document !== 'undefined') {
      document.documentElement.lang = normalized === 'en' ? 'en' : 'zh-CN'
    }
  }

  const toggleLocale = () => setLocale(currentLocale.value === 'en' ? 'zh' : 'en')

  const t = (zhText, enText) => (currentLocale.value === 'en' ? enText : zhText)

  return {
    locale: currentLocale,
    isEnglish,
    elLocale,
    setLocale,
    toggleLocale,
    t
  }
}
