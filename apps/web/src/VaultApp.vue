<template>
  <el-config-provider :locale="elLocale">
    <WalletApp v-if="ready && unlocked" />
    <main v-else class="vault-entry">
      <h1>{{ t('卡包', 'Card Wallet') }}</h1>
      <p v-if="!ready && !error">{{ t('正在打开本地保险库…', 'Opening local vault…') }}</p>
      <template v-if="error">
        <p role="alert">{{ error }}</p>
        <el-button @click="boot">{{ t('重试', 'Retry') }}</el-button>
      </template>
      <p v-else-if="ready">{{ t('卡片与同步凭证使用本地密码加密。请妥善保存密码。', 'Cards and sync credentials are encrypted with your local password. Keep it safe.') }}</p>
      <PasswordVerify v-if="ready && passwordExists" :model-value="true" @verified="openWallet" @forgot-password="resetVault" />
      <PasswordSetup v-if="ready && !passwordExists" :model-value="true" @password-set="openWallet" />
    </main>
  </el-config-provider>
</template>

<script setup>
import { ref, defineAsyncComponent, onMounted, onUnmounted, provide } from 'vue'
import { ElMessage, ElMessageBox, ElNotification } from 'element-plus'
import { localDataStore } from './utils/indexedDbStorage'
import { PasswordManager } from './utils/passwordManager'
import { useTheme } from './composables/useTheme'
import { useCalendarDay } from './composables/useCalendarDay'
import { useLocale } from './composables/useLocale'
const WalletApp = defineAsyncComponent(() => import('./App.vue'))
const PasswordVerify = defineAsyncComponent(() => import('./components/security/PasswordVerify.vue'))
const PasswordSetup = defineAsyncComponent(() => import('./components/security/PasswordSetup.vue'))
const localeState = useLocale()
const { elLocale, t } = localeState
provide('locale', localeState)
provide('theme', useTheme())
provide('calendarDay', useCalendarDay())
const ready = ref(false)
const unlocked = ref(false)
const passwordExists = ref(false)
const error = ref('')
const boot = async () => {
  ready.value = false
  error.value = ''
  try {
    await localDataStore.initialize()
    passwordExists.value = PasswordManager.hasPassword()
    ready.value = true
  } catch (failure) { error.value = failure.message }
}
const openWallet = () => {
  if (!localDataStore.isUnlocked) return
  PasswordManager.unlockApp()
  passwordExists.value = true
  unlocked.value = true
}
const onLock = () => {
  unlocked.value = false
  passwordExists.value = PasswordManager.hasPassword()
  ElMessageBox.close()
  ElMessage.closeAll()
  ElNotification.closeAll()
}
const resetVault = async () => {
  try {
    await ElMessageBox.confirm(
      '本地密码无法找回。重置会删除此浏览器中的卡片、同步凭证和历史，不会删除云端备份。重置后需要重新设置本地密码，再手动填写 WebDAV 账号和原同步密钥恢复云端数据。确定重置？',
      '重置本地保险库', { type: 'warning', confirmButtonText: '删除本地数据并重置', cancelButtonText: '取消', zIndex: 200010 }
    )
    if (!(await PasswordManager.clearAllAppData())) throw new Error('本地数据未能完整清除，请重试。')
    passwordExists.value = false
    unlocked.value = false
  } catch (failure) {
    if (failure instanceof Error) ElMessage.error({ message: failure.message, zIndex: 200010 })
  }
}
const onPageHide = () => { if (unlocked.value) PasswordManager.lockApp() }
const onStorageLock = (event) => {
  if (event.key !== PasswordManager.LOCK_STATE_KEY || !event.newValue) return
  try {
    // 业务界面尚未挂载时也取消在途解锁；不要用可能已更新的当前存储值替代事件值。
    if (JSON.parse(event.newValue)?.isLocked) PasswordManager.lockApp(false)
  } catch { /* 损坏的偏好值不是解锁凭据。 */ }
}
onMounted(() => {
  window.addEventListener('wallet-vault-locked', onLock)
  window.addEventListener('pagehide', onPageHide)
  window.addEventListener('storage', onStorageLock)
  boot()
})
onUnmounted(() => {
  window.removeEventListener('wallet-vault-locked', onLock)
  window.removeEventListener('pagehide', onPageHide)
  window.removeEventListener('storage', onStorageLock)
})
</script>

<style scoped>
.vault-entry { min-height: 100vh; display: flex; flex-direction: column; align-items: center; justify-content: center; padding: 24px; color: var(--el-text-color-primary); background: var(--el-bg-color-page); }
.vault-entry p { max-width: 36rem; text-align: center; line-height: 1.8; color: var(--el-text-color-secondary); }
</style>
