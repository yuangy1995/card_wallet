<template>
  <el-dialog
    v-model="visible"
    title="存储管理"
    width="680px"
    top="7vh"
    class="mobile-dialog storage-management-dialog"
  >
    <div v-loading="loading" class="storage-content">
      <el-alert
        :title="alertTitle"
        :description="alertDescription"
        :type="alertType"
        :closable="false"
        show-icon
      />

      <div class="metric-grid">
        <div class="metric-card">
          <span>浏览器已用空间</span>
          <strong>{{ formatBytes(usage) }}</strong>
        </div>
        <div class="metric-card">
          <span>浏览器可用配额</span>
          <strong>{{ formatBytes(quota) }}</strong>
        </div>
        <div class="metric-card">
          <span>卡片数据估算</span>
          <strong>{{ formatBytes(cardDataBytes) }}</strong>
        </div>
        <div class="metric-card">
          <span>卡片图片</span>
          <strong>{{ imageCount }} 张 · {{ formatBytes(imageBytes) }}</strong>
        </div>
      </div>

      <el-progress
        v-if="quota > 0"
        :percentage="usagePercentage"
        :status="usagePercentage > 85 ? 'exception' : undefined"
      />

      <el-descriptions :column="1" border>
        <el-descriptions-item label="本地存储">
          {{ !checked ? '检测中...' : (databaseAvailable ? '本地存储正常' : '不可用') }}
        </el-descriptions-item>
        <el-descriptions-item label="已保存项目">{{ databaseKeyCount }}</el-descriptions-item>
        <el-descriptions-item label="卡片数量">{{ cards.length }}</el-descriptions-item>
      </el-descriptions>

      <div class="actions">
        <el-button :loading="loading" @click="refresh">重新检测</el-button>
        <el-button
          v-if="checked && !persistent && canRequestPersist"
          type="primary"
          plain
          :loading="requesting"
          @click="requestPersistence"
        >
          申请持久化存储
        </el-button>
      </div>
    </div>
  </el-dialog>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { localDataStore } from '@/utils/indexedDbStorage'

const props = defineProps({
  modelValue: { type: Boolean, default: false },
  cards: { type: Array, default: () => [] }
})

const emit = defineEmits(['update:modelValue'])
const visible = computed({
  get: () => props.modelValue,
  set: value => emit('update:modelValue', value)
})

const loading = ref(false)
const requesting = ref(false)
const checked = ref(false)
const persistDenied = ref(false)
const usage = ref(0)
const quota = ref(0)
const persistent = ref(false)
const databaseAvailable = ref(false)
const databaseKeyCount = ref(0)
let refreshSeq = 0

const canRequestPersist = computed(() => typeof navigator !== 'undefined' && typeof navigator.storage?.persist === 'function')

const alertType = computed(() => {
  if (!checked.value) return 'info'
  return persistent.value ? 'success' : 'warning'
})

const alertTitle = computed(() => {
  if (!checked.value) return '正在检测浏览器本地存储状态...'
  return persistent.value
    ? '浏览器已允许持久化保存本地数据'
    : '本地数据可能受浏览器空间回收策略影响'
})

const alertDescription = computed(() => {
  if (!checked.value || persistent.value) return ''
  if (persistDenied.value) {
    return '浏览器会根据访问频率自动决定是否允许，可将本网页加入书签或添加到桌面后再试；不影响当前正常保存，建议开启 WebDAV 同步。'
  }
  return ''
})

const cardDataBytes = computed(() => new Blob([JSON.stringify(props.cards)]).size)
const allImages = computed(() => props.cards.flatMap(card => Array.isArray(card.cardImages) ? card.cardImages : []))
const imageCount = computed(() => allImages.value.length)
const imageBytes = computed(() => allImages.value.reduce((sum, image) => {
  const raw = String(image?.data || '').replace(/^data:[^,]+,/, '')
  return sum + Math.floor(raw.length * 0.75)
}, 0))
const usagePercentage = computed(() => quota.value > 0 ? Math.min(100, Math.round((usage.value / quota.value) * 100)) : 0)

const formatBytes = value => {
  const bytes = Number(value || 0)
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 ** 2) return `${(bytes / 1024).toFixed(1)} KB`
  if (bytes < 1024 ** 3) return `${(bytes / 1024 ** 2).toFixed(1)} MB`
  return `${(bytes / 1024 ** 3).toFixed(2)} GB`
}

const refresh = async () => {
  const seq = ++refreshSeq
  loading.value = true
  try {
    // 先读取本地 IndexedDB / 存储可用信息，不受浏览器 StorageManager API 异常影响
    const info = localDataStore.info()
    if (seq !== refreshSeq) return
    databaseAvailable.value = info.available
    databaseKeyCount.value = info.keys.length

    try {
      const [estimate, isPersisted] = await Promise.all([
        navigator.storage?.estimate?.(),
        navigator.storage?.persisted?.()
      ])
      if (seq !== refreshSeq) return
      usage.value = Number(estimate?.usage || 0)
      quota.value = Number(estimate?.quota || 0)
      persistent.value = Boolean(isPersisted)
      if (persistent.value) {
        persistDenied.value = false
      }
    } catch {
      if (seq !== refreshSeq) return
      usage.value = 0
      quota.value = 0
      persistent.value = false
    }
    checked.value = true
  } finally {
    if (seq === refreshSeq) {
      loading.value = false
    }
  }
}

const requestPersistence = async () => {
  if (!canRequestPersist.value) {
    ElMessage.warning('当前浏览器不支持申请持久化存储')
    return
  }
  requesting.value = true
  try {
    const granted = Boolean(await navigator.storage.persist())
    persistent.value = granted
    persistDenied.value = !granted
    ElMessage[granted ? 'success' : 'warning'](
      granted
        ? '已启用持久化存储'
        : '浏览器暂未允许，可将本网页加入书签或添加到桌面后再试'
    )
    await refresh()
  } catch {
    persistDenied.value = true
    ElMessage.warning('浏览器暂未允许，可将本网页加入书签或添加到桌面后再试')
  } finally {
    requesting.value = false
  }
}

// 兼容父组件 v-if 挂载时 modelValue 初始即为 true 的场景，确保每次打开都会执行检测
watch(visible, (open) => {
  if (open) {
    refresh()
  }
}, { immediate: true })
</script>

<style scoped>
.storage-content { display: flex; flex-direction: column; gap: 16px; }
.metric-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
.metric-card { display: flex; flex-direction: column; gap: 8px; padding: 16px; border: 1px solid var(--el-border-color-light); border-radius: 12px; background: var(--el-fill-color-lighter); }
.metric-card span { color: var(--el-text-color-secondary); font-size: 12px; }
.metric-card strong { font-size: 18px; font-variant-numeric: tabular-nums; }
.actions { display: flex; flex-wrap: wrap; gap: 10px; }
@media (max-width: 560px) { .metric-grid { grid-template-columns: 1fr; } }
</style>
