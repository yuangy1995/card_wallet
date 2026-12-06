<template>
  <el-dialog
    v-model="dialogVisible"
    width="620px"
    top="8vh"
    :close-on-click-modal="false"
    draggable
    class="mobile-dialog annual-fee-confirm-dialog"
    @closed="handleClosed"
  >
    <template #header>
      <div class="dialog-header-row">
        <span class="header-badge">
          <el-icon><Calendar /></el-icon>
        </span>
        <div class="header-text">
          <h3 class="dialog-title">年费周期达标确认</h3>
          <p class="dialog-subtitle">
            共检测到 {{ sortedCards.length }} 张卡片临近年费收取日（不足 {{ warningDays }} 天）
          </p>
        </div>
      </div>
    </template>

    <div class="confirm-body">
      <div class="summary-banner">
        <el-icon class="banner-icon"><InfoFilled /></el-icon>
        <p class="banner-text">
          勾选本周期已达标的卡片，确认后将各自的下次年费日期顺延一年；未勾选的卡片将保留当前日期并继续提醒。
        </p>
      </div>

      <div class="list-toolbar">
        <el-checkbox
          :model-value="isAllSelected"
          :indeterminate="isIndeterminate"
          @change="handleToggleAll"
        >
          全选（已选 {{ selectedIds.length }} / {{ sortedCards.length }} 张）
        </el-checkbox>
        <span class="toolbar-hint">按距离收取时间由近到远排序</span>
      </div>

      <el-scrollbar max-height="46vh" class="card-list-scroll">
        <div class="card-list">
          <div
            v-for="item in sortedCards"
            :key="item.card.id"
            class="card-row"
            :class="{
              'is-selected': selectedSet.has(item.card.id),
              'is-urgent': item.remainingDays <= 15
            }"
            role="checkbox"
            :aria-checked="selectedSet.has(item.card.id)"
            tabindex="0"
            @click="toggleCard(item.card.id)"
            @keydown.space.prevent="toggleCard(item.card.id)"
            @keydown.enter.prevent="toggleCard(item.card.id)"
          >
            <el-checkbox
              :model-value="selectedSet.has(item.card.id)"
              @click.stop
              @change="toggleCard(item.card.id)"
            />

            <WalletBrandMark
              :bank="item.card.bank"
              :country="item.card.country"
              class="row-brand-mark"
            />

            <div class="row-main">
              <div class="row-title-line">
                <span class="row-title" :title="cardDisplayTitle(item.card)">
                  {{ cardDisplayTitle(item.card) }}
                </span>
                <el-tag
                  size="small"
                  :type="item.card.isQualified === '2' ? 'danger' : 'success'"
                >
                  {{ item.card.isQualified === '2' ? '未达标' : '已达标' }}
                </el-tag>
              </div>
              <div class="row-meta">
                <span>下次收取：{{ formatShortDate(item.card.nextAnnualFeeCollectionTime) }}</span>
                <span v-if="formatFeeText(item.card)" class="meta-dot">·</span>
                <span v-if="formatFeeText(item.card)">年费 {{ formatFeeText(item.card) }}</span>
              </div>
            </div>

            <div
              class="countdown-pill"
              :class="item.remainingDays <= 15 ? 'is-urgent' : 'is-warning'"
            >
              <span class="countdown-number">{{ item.remainingDays <= 0 ? '今日' : `${item.remainingDays} 天` }}</span>
              <span class="countdown-label">{{ item.remainingDays <= 0 ? '待收取' : '后收取' }}</span>
            </div>
          </div>
        </div>
      </el-scrollbar>
    </div>

    <template #footer>
      <div class="confirm-footer">
        <el-checkbox v-model="dontShowAgain">以后不再弹出</el-checkbox>
        <div class="footer-actions">
          <el-button @click="handleCancel">稍后处理</el-button>
          <el-button
            type="primary"
            :disabled="selectedIds.length === 0"
            @click="handleConfirm"
          >
            {{ confirmButtonLabel }}
          </el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { computed, inject, ref, watch } from 'vue'
import { Calendar, InfoFilled } from '@element-plus/icons-vue'
import WalletBrandMark from '@/components/common/WalletBrandMark.vue'
import { useAutoLock } from '@/composables/useAutoLock'
import { getAnnualFeeRemainingDays } from '@/utils/cardReminderRules'
import { toCardTimestamp } from '@/utils/cardTimestamp'

const props = defineProps({
  visible: {
    type: Boolean,
    default: false
  },
  cards: {
    type: Array,
    default: () => []
  },
  warningDays: {
    type: Number,
    default: 60
  }
})

const emit = defineEmits(['update:visible', 'confirm', 'cancel', 'disable-startup-popup'])

const providedAutoLock = inject('autoLock', null)
const { isLocked } = providedAutoLock || useAutoLock()

const selectedIds = ref([])
const dontShowAgain = ref(false)
let settled = false

const dialogVisible = computed({
  get: () => props.visible,
  set: (value) => emit('update:visible', value)
})

const sortedCards = computed(() => {
  const now = new Date()
  return props.cards
    .map(card => ({
      card,
      remainingDays: Math.max(0, getAnnualFeeRemainingDays(card.nextAnnualFeeCollectionTime, now) ?? 0)
    }))
    .sort((left, right) => {
      if (left.remainingDays !== right.remainingDays) {
        return left.remainingDays - right.remainingDays
      }
      return String(left.card.id || '').localeCompare(String(right.card.id || ''))
    })
})

const selectedSet = computed(() => new Set(selectedIds.value))

const isAllSelected = computed(() =>
  sortedCards.value.length > 0 && selectedIds.value.length === sortedCards.value.length
)

const isIndeterminate = computed(() =>
  selectedIds.value.length > 0 && selectedIds.value.length < sortedCards.value.length
)

const confirmButtonLabel = computed(() => {
  if (selectedIds.value.length === 0) return '请选择已达标卡片'
  if (isAllSelected.value) return `全部确认已达标（${selectedIds.value.length} 张）`
  return `确认所选已达标（${selectedIds.value.length} 张）`
})

watch(
  () => [props.visible, props.cards],
  ([isOpen]) => {
    if (isOpen) {
      settled = false
      dontShowAgain.value = false
      selectedIds.value = sortedCards.value.map(item => item.card.id)
    }
  },
  { immediate: true }
)

watch(isLocked, (locked) => {
  if (locked && dialogVisible.value) {
    handleCancel()
  }
})

const toggleCard = (cardId) => {
  if (selectedSet.value.has(cardId)) {
    selectedIds.value = selectedIds.value.filter(id => id !== cardId)
  } else {
    selectedIds.value = [...selectedIds.value, cardId]
  }
}

const handleToggleAll = (checked) => {
  selectedIds.value = checked ? sortedCards.value.map(item => item.card.id) : []
}

const cardDisplayTitle = (card) => {
  const bank = String(card?.bank || '').trim()
  const alias = String(card?.alias || '').trim()
  if (bank && alias) {
    return alias.startsWith(bank) ? alias : `${bank} · ${alias}`
  }
  return alias || bank || '未命名信用卡'
}

const formatShortDate = (value) => {
  const ts = toCardTimestamp(value)
  if (!ts) return '-'
  const date = new Date(ts)
  const y = date.getFullYear()
  const m = String(date.getMonth() + 1).padStart(2, '0')
  const d = String(date.getDate()).padStart(2, '0')
  return `${y}/${m}/${d}`
}

const formatFeeText = (card) => {
  const fee = Number(card?.annualFee)
  if (!Number.isFinite(fee) || fee <= 0) return ''
  return card?.type ? `${fee} ${card.type}` : `${fee}`
}

const applyStartupPopupPreference = () => {
  if (dontShowAgain.value) {
    emit('disable-startup-popup')
  }
}

const handleConfirm = () => {
  if (selectedIds.value.length === 0 || settled) return
  settled = true
  applyStartupPopupPreference()
  emit('confirm', [...selectedIds.value])
  dialogVisible.value = false
}

const handleCancel = () => {
  if (!settled) {
    settled = true
    applyStartupPopupPreference()
    emit('cancel')
  }
  dialogVisible.value = false
}

const handleClosed = () => {
  if (!settled) {
    settled = true
    applyStartupPopupPreference()
    emit('cancel')
  }
}
</script>

<style scoped lang="scss">
.dialog-header-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-right: 24px;
}

.header-badge {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  font-size: 18px;
  color: #8f5c1e;
  background: #f3ece0;
  border: 1px solid #dfcca9;
}

.header-text {
  min-width: 0;
}

.dialog-title {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  line-height: 1.3;
  color: var(--el-text-color-primary);
}

.dialog-subtitle {
  margin: 4px 0 0;
  font-size: 12.5px;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}

.confirm-body {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.summary-banner {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 11px 14px;
  border-radius: 10px;
  background: #f3eee4;
  border: 1px solid #e0d1b8;
}

.banner-icon {
  margin-top: 2px;
  font-size: 16px;
  color: #8f5c1e;
  flex-shrink: 0;
}

.banner-text {
  margin: 0;
  font-size: 13px;
  line-height: 1.55;
  color: var(--el-text-color-regular);
}

.list-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 0 2px;
}

.toolbar-hint {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.card-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 2px 4px 2px 2px;
}

.card-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border-radius: 12px;
  border: 1px solid #dae2eb;
  background: #eff2f6;
  cursor: pointer;
  transition: border-color 0.2s ease, background-color 0.2s ease, transform 0.2s ease;

  &:hover {
    border-color: #9ec0c7;
    background: #e7eff1;
  }

  &.is-selected {
    border-color: #8eb6be;
    background: #e6eff1;
  }

  &:focus-visible {
    outline: 2px solid var(--el-color-primary);
    outline-offset: 1px;
  }
}

.row-brand-mark {
  width: 30px;
  height: 24px;
}

.row-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.row-title-line {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.row-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--el-text-color-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 12.5px;
  color: var(--el-text-color-secondary);
  font-variant-numeric: tabular-nums;
}

.meta-dot {
  opacity: 0.6;
}

.countdown-pill {
  flex-shrink: 0;
  min-width: 72px;
  padding: 6px 10px;
  border-radius: 10px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  line-height: 1.2;
  font-variant-numeric: tabular-nums;

  &.is-warning {
    color: #8a581c;
    background: #f4eee2;
    border: 1px solid #dfcaa5;
  }

  &.is-urgent {
    color: #9c3b3b;
    background: #f4e8e8;
    border: 1px solid #dfbfbf;
  }
}

.countdown-number {
  font-size: 14px;
  font-weight: 700;
}

.countdown-label {
  margin-top: 2px;
  font-size: 11px;
  opacity: 0.85;
}

.confirm-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.footer-note {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

.footer-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

@media (max-width: 640px) {
  .list-toolbar,
  .confirm-footer {
    flex-direction: column;
    align-items: stretch;
  }

  .footer-actions {
    justify-content: flex-end;
  }

  .card-row {
    padding: 10px 12px;
    gap: 10px;
  }

  .countdown-pill {
    min-width: 64px;
    padding: 5px 8px;
  }
}
</style>

<style lang="scss">
html.dark .annual-fee-confirm-dialog {
  .header-badge {
    color: #fbbf24;
    background: rgba(241, 196, 15, 0.12);
    border-color: rgba(241, 196, 15, 0.3);
    box-shadow: 0 0 12px rgba(241, 196, 15, 0.14);
  }

  .dialog-title {
    color: #f1f5f9;
  }

  .summary-banner {
    background: rgba(241, 196, 15, 0.08);
    border-color: rgba(241, 196, 15, 0.22);
  }

  .banner-icon {
    color: #f1c40f;
  }

  .card-row {
    background: rgba(255, 255, 255, 0.03);
    border-color: rgba(255, 255, 255, 0.08);

    &:hover {
      border-color: rgba(0, 242, 254, 0.35);
      background: rgba(0, 242, 254, 0.06);
    }

    &.is-selected {
      border-color: rgba(0, 242, 254, 0.32);
      background: rgba(0, 242, 254, 0.05);
    }
  }

  .countdown-pill {
    &.is-warning {
      color: #f1c40f;
      background: rgba(241, 196, 15, 0.12);
      border-color: rgba(241, 196, 15, 0.3);
    }

    &.is-urgent {
      color: #ff4d6d;
      background: rgba(255, 8, 68, 0.12);
      border-color: rgba(255, 8, 68, 0.32);
    }
  }
}
</style>
