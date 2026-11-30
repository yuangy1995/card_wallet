<template>
  <Teleport to="body">
  <div class="password-overlay" v-if="show">
    <div class="password-container">
      <div class="password-form">
        <h2>应用已锁定</h2>
        <p>请输入本地密码解密卡片</p>
        
        <el-form @submit.prevent>
          <el-form-item>
            <el-input
              v-model="password"
              type="password"
              placeholder="请输入密码"
              show-password
              size="large"
              autocomplete="current-password"
              @keyup.enter="handleVerify"
              ref="passwordInput"
            />
          </el-form-item>
          
          <el-form-item>
            <el-button 
              class="unlock-btn"
              type="primary" 
              @click="handleVerify"
              :loading="loading"
              size="large"
              style="width: 100%"
            >
              解锁
            </el-button>
          </el-form-item>

          <el-form-item v-if="platformUnlockEnabled">
            <el-button
              class="platform-unlock-btn"
              @click="handlePlatformUnlock"
              :loading="platformUnlockLoading"
              :disabled="!platformUnlockAvailable || loading"
              size="large"
            >
              <el-icon><Unlock /></el-icon>
              {{ platformUnlockAvailable ? platformUnlockLabel : '系统解锁不可用' }}
            </el-button>
          </el-form-item>
        </el-form>
        
        <div class="links">
          <el-button text type="primary" @click="showForgotPassword">
            忘记密码？
          </el-button>
        </div>
        
        <div v-if="failedAttempts > 0" class="error-info">
          <el-alert
            :title="`密码错误 ${failedAttempts} 次${failedAttempts >= 5 ? '，请稍后再试' : ''}`"
            type="warning"
            :closable="false"
          />
        </div>
      </div>
    </div>
  </div>
  </Teleport>
</template>

<script setup>
import { ref, computed, nextTick, watch, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import { Unlock } from '@element-plus/icons-vue'
import { PasswordManager } from '@/utils/passwordManager'
import { PlatformAuthenticator } from '@/utils/platformAuthenticator'

const props = defineProps({
  modelValue: {
    type: Boolean,
    default: false
  }
})

const emit = defineEmits(['update:modelValue', 'verified', 'forgot-password'])

const password = ref('')
const loading = ref(false)
const platformUnlockLoading = ref(false)
const platformUnlockEnabled = ref(false)
const platformUnlockAvailable = ref(false)
const passwordInput = ref(null)

const show = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})

// 根据浏览器 UserAgent 检测当前操作系统，返回对应平台解锁文案
const platformUnlockLabel = computed(() => {
  const ua = navigator.userAgent
  if (/Mac|iPhone|iPad|iPod/i.test(ua)) return '使用 Touch ID 解锁'
  if (/Windows/i.test(ua)) return '使用 Windows Hello 解锁'
  return '使用系统生物识别解锁'
})

const failedAttempts = ref(PasswordManager.getFailedAttempts())

const refreshPlatformUnlockState = async () => {
  platformUnlockEnabled.value = PlatformAuthenticator.isStored()
  platformUnlockAvailable.value = await PlatformAuthenticator.isAvailable()
}

const getPlatformUnlockErrorMessage = (error) => {
  if (error?.name === 'NotAllowedError') {
    return '未完成本机身份验证，请使用密码解锁'
  }
  if (error?.name === 'SecurityError') {
    return '当前页面环境不支持系统解锁，请使用密码解锁'
  }
  return error?.message || '系统解锁失败，请使用密码解锁'
}

const focusPasswordInput = () => {
  nextTick(() => {
    passwordInput.value?.focus?.()
  })
}

const handleVerify = async () => {
  if (loading.value || platformUnlockLoading.value) return
  if (!password.value.trim()) {
    ElMessage.warning({
      message: '请输入密码',
      zIndex: 200010
    })
    return
  }

  if (PasswordManager.isTemporarilyLocked()) {
    ElMessage.error({
      message: '尝试次数过多，请稍后再试',
      zIndex: 200010
    })
    return
  }

  loading.value = true
  
  try {
    const isValid = await PasswordManager.verifyPassword(password.value)
    failedAttempts.value = PasswordManager.getFailedAttempts()
    
    if (isValid) {
      ElMessage.success({
        message: '解锁成功',
        zIndex: 200010
      })
      password.value = ''
      emit('verified')
    } else {
      ElMessage.error({
        message: '密码错误',
        zIndex: 200010
      })
      password.value = ''
      
      focusPasswordInput()
    }
  } catch (error) {
    ElMessage.error({
      message: error.message || '验证失败',
      zIndex: 200010
    })
    console.error('密码验证错误:', error)
  } finally {
    loading.value = false
  }
}

const handlePlatformUnlock = async () => {
  if (loading.value || platformUnlockLoading.value) return
  platformUnlockLoading.value = true
  try {
    await PlatformAuthenticator.authenticate()
    PasswordManager.resetFailedAttempts()
    failedAttempts.value = 0
    ElMessage.success({
      message: '解锁成功',
      zIndex: 200010
    })
    password.value = ''
    emit('verified')
  } catch (error) {
    ElMessage.error({
      message: getPlatformUnlockErrorMessage(error),
      zIndex: 200010
    })
  } finally {
    platformUnlockLoading.value = false
  }
}

const showForgotPassword = () => {
  emit('forgot-password')
}

watch(show, (val) => {
  if (val) {
    password.value = ''
    failedAttempts.value = PasswordManager.getFailedAttempts()
    refreshPlatformUnlockState()
    focusPasswordInput()
  }
}, { immediate: true })

onMounted(() => {
  refreshPlatformUnlockState()
  if (show.value) {
    focusPasswordInput()
  }
})
</script>

<style scoped>
.password-overlay {
  position: fixed;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  background: rgba(203, 211, 222, 0.62);
  backdrop-filter: blur(14px);
  display: flex;
  align-items: center;
  justify-content: center;
  z-index: 200000;
  transition: all 0.3s ease;
}

.password-container {
  background: #f5f7f9;
  border-radius: 16px;
  padding: 40px;
  width: min(380px, calc(100vw - 32px));
  min-width: 0;
  border: 1px solid #d3dce6;
  box-shadow: 0 20px 44px rgba(31, 41, 55, 0.12);
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
}

.password-form h2 {
  text-align: center;
  margin-bottom: 10px;
  color: #1f2937;
  font-weight: 700;
  font-size: 22px;
  letter-spacing: 0.04em;
  transition: all 0.3s ease;
}

.password-form p {
  text-align: center;
  color: #5c6675;
  margin-bottom: 28px;
  font-size: 14px;
  transition: all 0.3s ease;
}

/* 亮色模式表单表项细节 */
.password-form :deep(.el-input__wrapper) {
  background-color: #ebf0f5 !important;
  border: 1px solid #cad4e0 !important;
  box-shadow: none !important;
  border-radius: 8px !important;
  transition: background-color 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease !important;
}

.password-form :deep(.el-input__wrapper.is-focus) {
  border-color: #2b6e78 !important;
  box-shadow: 0 0 0 3px rgba(43, 110, 120, 0.14) !important;
  background-color: #f8fafb !important;
}

.password-container .password-form :deep(.el-button.unlock-btn) {
  background: #2b6e78 !important;
  border: 1px solid #2b6e78 !important;
  box-shadow: 0 4px 12px rgba(43, 110, 120, 0.18) !important;
  color: #f6f9fa !important;
  font-weight: 600;
  border-radius: 8px !important;
  transition: background-color 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease !important;
}

.password-container .password-form :deep(.el-button.unlock-btn:hover) {
  background: #225861 !important;
  border-color: #225861 !important;
  box-shadow: 0 6px 14px rgba(43, 110, 120, 0.24) !important;
  color: #ffffff !important;
  transform: none;
}

.password-container .password-form :deep(.el-button.platform-unlock-btn) {
  width: 100%;
  border: 1px solid #bfd4d8 !important;
  background: #e6eff1 !important;
  color: #225861 !important;
  box-shadow: none !important;
  font-weight: 600;
  border-radius: 8px !important;
}

.password-container .password-form :deep(.el-button.platform-unlock-btn:hover) {
  background: #dae8eb !important;
  border-color: #98bcc3 !important;
  color: #19454c !important;
}

.links {
  text-align: center;
  margin-top: 20px;
}

.links :deep(.el-button) {
  font-weight: 500;
  color: #2b6e78 !important;
  background: transparent !important;
  border: none !important;
  box-shadow: none !important;
  transition: color 0.2s ease;
}

.links :deep(.el-button:hover) {
  color: #1f535b !important;
  background: transparent !important;
}

.error-info {
  margin-top: 15px;
}

/* ==========================================
   🌌 极客霓虹暗黑科技风锁屏样式映射
   100% 忠实复刻项目原生暗色配色系统与组件定义
   ========================================== */
:global(.dark) {
  .password-overlay {
    background: rgba(7, 11, 25, 0.7) !important; /* 对应太空舱无垠深空蓝黑 #070b19 */
    backdrop-filter: blur(15px) !important;
  }

  .password-container {
    background: rgba(10, 15, 32, 0.85) !important; /* 完美复刻项目暗色 .el-dialog 背景色 */
    border: 1px solid rgba(0, 242, 254, 0.25) !important; /* 完美复刻项目暗色 .el-dialog 极光青边框 */
    box-shadow: 0 20px 50px rgba(0, 0, 0, 0.6), 0 0 1px 1px rgba(0, 242, 254, 0.2) !important; /* 复刻项目暗色对话框极光青发光阴影 */
    backdrop-filter: blur(25px) saturate(180%) !important;
  }

  .password-form h2 {
    color: #00f2fe !important; /* 对应暗色极客霓虹主色（极光青） */
    text-shadow: 0 0 10px rgba(0, 242, 254, 0.4) !important;
  }

  .password-form p {
    color: var(--el-text-color-regular) !important; /* 对应常规文字色彩 #cbd2d9 */
  }

  /* 暗色模式表单表项细节 */
  .password-form :deep(.el-input__wrapper) {
    background-color: rgba(19, 25, 48, 0.5) !important; /* 完美对应 .el-form 输入框深色底 */
    border: 1px solid rgba(255, 255, 255, 0.08) !important;
    box-shadow: none !important;
  }

  .password-form :deep(.el-input__wrapper:hover) {
    border-color: rgba(0, 242, 254, 0.4) !important;
    background-color: rgba(19, 25, 48, 0.7) !important;
  }

  .password-form :deep(.el-input__wrapper.is-focus) {
    border-color: #00f2fe !important;
    box-shadow: 0 0 8px rgba(0, 242, 254, 0.25) !important;
    background-color: rgba(19, 25, 48, 0.85) !important;
  }

  /* 完美复刻 primary 按钮极客渐变色 */
  .password-container .password-form :deep(.el-button.unlock-btn) {
    border-color: rgba(0, 242, 254, 0.45) !important;
    background: linear-gradient(135deg, rgba(0, 242, 254, 0.25) 0%, rgba(218, 34, 255, 0.1) 100%) !important;
    box-shadow: none !important;
    color: var(--el-text-color-primary) !important; /* #f1f2f6 */
    font-weight: 600;
  }

  .password-container .password-form :deep(.el-button.unlock-btn:hover) {
    border-color: var(--el-color-primary) !important; /* #00f2fe */
    background: linear-gradient(135deg, rgba(0, 242, 254, 0.4) 0%, rgba(218, 34, 255, 0.2) 100%) !important;
    box-shadow: 0 0 15px rgba(0, 242, 254, 0.4), 0 0 30px rgba(218, 34, 255, 0.15) !important;
    transform: translateY(-2px);
  }

  .password-container .password-form :deep(.el-button.platform-unlock-btn) {
    border-color: rgba(0, 242, 254, 0.24) !important;
    background: rgba(0, 242, 254, 0.08) !important;
    color: rgba(226, 232, 240, 0.88) !important;
    box-shadow: none !important;
  }

  .password-container .password-form :deep(.el-button.platform-unlock-btn:hover) {
    border-color: rgba(0, 242, 254, 0.42) !important;
    background: rgba(0, 242, 254, 0.14) !important;
    color: #9ffbff !important;
  }

  .links :deep(.el-button) {
    color: #00f2fe !important;
    background: transparent !important;
    border: none !important;
    box-shadow: none !important;
  }

  .links :deep(.el-button:hover) {
    color: #33f5ff !important;
    background: transparent !important;
  }
}
</style>
