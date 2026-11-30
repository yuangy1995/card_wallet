<template>
  <div
    class="perspective-container"
    ref="cardContainerRef"
    @mousemove="handleMouseMove"
    @mouseleave="handleMouseLeave"
    @dblclick.stop="flipCard"
  >
    <div
      class="physics-card-wrapper"
      :class="{ 'is-flipped': isFlipped, 'is-hovering': isHovering }"
      :style="cardStyle"
    >
      <!-- 正面：高端私银金属质感卡面 -->
      <div class="physics-card-face physics-card-front" :class="themeClass">
        <!-- 微妙顶部材质纹理与光晕层 -->
        <div class="card-ambient-glow" aria-hidden="true"></div>
        <div class="card-mesh-grain" aria-hidden="true"></div>

        <!-- 顶部：发卡行标识 + 国家/类型 + 卡组织（右侧为外层收藏星标留出安全区） -->
        <div class="card-header">
          <div class="bank-identity">
            <div class="bank-brand-badge">
              <WalletBrandMark :bank="card.bank" :country="card.country" on-card class="bank-logo-mark" />
            </div>
            <div class="bank-text-col">
              <div class="bank-name" :title="card.bank || ''">{{ card.bank || '未设置银行' }}</div>
              <div class="bank-meta-line">
                <span>{{ card.country || '中国' }}</span>
                <span class="meta-dot">·</span>
                <span class="category-text">{{ isDebitCard ? '储蓄卡' : '信用卡' }}</span>
              </div>
            </div>
          </div>

          <div class="network-zone">
            <WalletBrandMark :network="cardOrganization" on-card class="network-logo-mark" />
          </div>
        </div>

        <!-- 中部：微缩芯片 + 别名 & 等级徽章 + 舒展等宽卡号 -->
        <div class="card-body">
          <div class="card-identity-row">
            <span class="emv-chip" aria-hidden="true">
              <svg viewBox="0 0 36 26" fill="none" xmlns="http://www.w3.org/2000/svg" class="emv-chip-svg">
                <defs>
                  <linearGradient :id="chipGradId" x1="0" y1="0" x2="36" y2="26" gradientUnits="userSpaceOnUse">
                    <stop offset="0%" stop-color="var(--chip-c1)" />
                    <stop offset="48%" stop-color="var(--chip-c2)" />
                    <stop offset="100%" stop-color="var(--chip-c3)" />
                  </linearGradient>
                </defs>
                <rect x="0.75" y="0.75" width="34.5" height="24.5" rx="4.5" :fill="`url(#${chipGradId})`" stroke="var(--chip-border)" stroke-width="1" />
                <!-- 真实 EMV 六触点绝缘刻线 -->
                <path d="M12.5 1V25M23.5 1V25M1 9.2H12.5M1 16.8H12.5M23.5 9.2H35M23.5 16.8H35" stroke="var(--chip-line)" stroke-width="0.95" />
                <rect x="12.5" y="7.5" width="11" height="11" rx="2.2" fill="none" stroke="var(--chip-line)" stroke-width="0.95" />
                <path d="M18 7.5V1M18 25V18.5" stroke="var(--chip-line)" stroke-width="0.85" />
              </svg>
            </span>
            <span class="card-alias" :title="card.alias || '未命名卡片'">{{ card.alias || '未命名卡片' }}</span>
            <span v-if="displayLevel" class="card-level-pill" :title="displayLevel">{{ displayLevel }}</span>
          </div>

          <div class="card-number-row">
            <el-tooltip
              placement="top"
              :disabled="!cardNumberVisible"
              effect="dark"
              popper-class="copy-tooltip-popper"
            >
              <template #content>
                <span style="color: #ffffff !important; font-weight: 600; font-size: 12px; letter-spacing: 0.4px;">
                  点击卡号一键复制
                </span>
              </template>
              <div
                class="number-segments-wrapper"
                :class="{ 'is-clickable': cardNumberVisible, 'is-long-number': isLongCardNumber }"
                @click.stop="copyCardNumber"
              >
                <span class="number-segment" v-for="(seg, idx) in formattedCardNumber" :key="idx">
                  {{ seg }}
                </span>
              </div>
            </el-tooltip>

            <button
              type="button"
              class="visibility-icon-btn"
              :aria-label="cardNumberVisible ? '隐藏卡号' : '显示卡号'"
              @click.stop="toggleCardNumber"
            >
              <el-icon><View v-if="cardNumberVisible" /><Hide v-else /></el-icon>
            </button>
          </div>
        </div>

        <!-- 底部：细腻磨砂底带（左：额度/账户币种，右：有效期 & CVV） -->
        <div class="card-footer">
          <div class="card-limit-block">
            <template v-if="isDebitCard">
              <span class="footer-label">账户币种</span>
              <div class="limit-value-row">
                <span class="debit-currency-value">{{ card.type || '未设置币种' }}</span>
                <span class="debit-pill">借记账户</span>
              </div>
            </template>
            <template v-else>
              <div class="footer-label-row">
                <span class="footer-label">信用额度</span>
                <span class="currency-inline">{{ card.type || '未设币种' }}</span>
                <span v-if="card.isSharedLimit" class="shared-pill">共享</span>
              </div>
              <div class="limit-value-row">
                <span class="limit-value">{{ formatLimit(card.limit) }}</span>
              </div>
            </template>
          </div>

          <div class="card-meta-right">
            <div class="meta-cell">
              <span class="footer-label">有效期</span>
              <span class="meta-mono">{{ formatValid(card.valid) }}</span>
            </div>
            <div class="meta-cell">
              <span class="footer-label">CVV</span>
              <button
                type="button"
                class="cvv-pill-btn"
                :aria-label="cvvVisible ? '隐藏 CVV' : '显示 CVV'"
                @click.stop="toggleCvv"
              >
                {{ cvvVisible ? (card.cvv || '—') : '•••' }}
              </button>
            </div>
          </div>
        </div>

        <!-- 柔和动态高光层 -->
        <div class="shine-overlay" aria-hidden="true"></div>
      </div>

      <!-- 背面：精致账目与年费信息面板 -->
      <div class="physics-card-face physics-card-back">
        <div class="back-header">
          <div class="back-title-group">
            <span class="back-bank-sub">{{ card.bank || '银行卡' }}</span>
            <span class="back-title-sep">·</span>
            <span class="title">{{ isDebitCard ? '储蓄卡信息' : '账单与年费' }}</span>
          </div>
          <button
            type="button"
            class="back-flip-btn"
            aria-label="翻回正面"
            @click.stop="flipCard"
          >
            <el-icon><Refresh /></el-icon>
          </button>
        </div>

        <div class="back-content">
          <!-- 账单与还款信息 -->
          <div v-if="!isDebitCard" class="info-grid">
            <div class="info-item">
              <span class="label">账单日 / 还款日</span>
              <span class="value tabular-num">
                {{ card.accountBillDate ? `${card.accountBillDate}日` : '-' }}
                <span class="info-sep">/</span>
                {{ card.dueDate ? `${card.dueDate}日` : '-' }}
              </span>
            </div>
            <div class="info-item">
              <span class="label">当前免息期</span>
              <span class="value highlight-text tabular-num">{{ calculateInterestFree() }} 天</span>
            </div>
            <div class="info-item">
              <span class="label">下次年费时间</span>
              <span class="value warning-text tabular-num" v-if="card.isQualified !== '3'">{{ formatCardTimestamp(card.nextAnnualFeeCollectionTime) }}</span>
              <span class="value info-text" v-else>终免年费</span>
            </div>
            <div class="info-item">
              <span class="label">上次提额时间</span>
              <span class="value muted-val tabular-num">{{ card.lastTime ? formatCardTimestamp(card.lastTime) : '暂无记录' }}</span>
            </div>
          </div>
          <div v-else class="info-grid">
            <div class="info-item">
              <span class="label">国家 / 地区</span>
              <span class="value">{{ card.country || '-' }}</span>
            </div>
            <div class="info-item">
              <span class="label">发卡银行</span>
              <span class="value">{{ card.bank || '-' }}</span>
            </div>
            <div class="info-item">
              <span class="label">卡组织 / 等级</span>
              <span class="value highlight-text">{{ card.level || cardOrganization || '-' }}</span>
            </div>
            <div class="info-item">
              <span class="label">账户币种</span>
              <span class="value">{{ card.type || '未设置币种' }}</span>
            </div>
          </div>

          <!-- 年费状态快捷条 -->
          <div v-if="!isDebitCard" class="annual-fee-status">
            <span class="status-label">年费状态</span>
            <span v-if="card.isQualified === '1'" class="fee-tag is-success">已达标</span>
            <button
              v-else-if="card.isQualified === '2'"
              type="button"
              class="fee-tag is-danger is-clickable"
              @click.stop="setAnnualFeeQualified"
            >
              未达标 · 点击达标
            </button>
            <span v-else-if="card.isQualified === '3'" class="fee-tag is-neutral">终免年费</span>

            <span class="days-remaining" v-if="card.nextAnnualFeeCollectionTime && card.isQualified !== '3'">
              {{ annualFeeDaysInfo.text }} <strong class="days-count">{{ annualFeeDaysInfo.days }}</strong> 天
            </span>
          </div>

          <!-- 权益与备注简述 -->
          <div v-if="card.equity || card.remark" class="memo-section">
            <div class="memo-item" v-if="card.equity">
              <span class="memo-title"><el-icon><Star /></el-icon> 权益</span>
              <span class="memo-desc">{{ card.equity }}</span>
            </div>
            <div class="memo-item" v-if="card.remark">
              <span class="memo-title"><el-icon><Notebook /></el-icon> 备注</span>
              <span class="memo-desc">{{ card.remark }}</span>
            </div>
          </div>
        </div>

        <div class="back-footer">
          <span class="back-updated-time">{{ formatCardTimestamp(card.lastModifyTime) }}</span>
          <div class="back-footer-actions">
            <el-button size="small" class="back-detail-btn" @click.stop="$emit('view-details', card)">
              <el-icon><View /></el-icon> 详情
            </el-button>
            <el-button type="danger" plain size="small" class="back-delete-btn" @click.stop="$emit('delete', card)">
              <el-icon><Delete /></el-icon> 删除
            </el-button>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup>
import WalletBrandMark from '../common/WalletBrandMark.vue'
import { ref, computed, inject, onUnmounted } from 'vue'
import { cardOrganization as detectOrganization } from '@/utils/cardBrand'
import { calculateCurrentInterestFreeDays, getDaysFromNow } from '@/utils/dateCalculator'
import { View, Hide, Refresh, Star, Notebook, Delete } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { formatCardTimestamp } from '@/utils/cardTimestamp'

const props = defineProps({
  card: {
    type: Object,
    required: true
  }
})

const emit = defineEmits([
  'edit',
  'delete',
  'view-details',
  'annual-fee-qualified',
  'card-number-visibility',
  'cvv-visibility'
])

// 状态控制
const isFlipped = ref(false)
const cardNumberVisible = ref(false)
const cvvVisible = ref(false)
const isDebitCard = computed(() => props.card.cardCategory === 'debit')

// 悬浮交互与微光跟踪
const cardContainerRef = ref(null)
const isHovering = ref(false)
let pendingPointerEvent = null
let sheenFrameId = null

const flipCard = () => {
  isFlipped.value = !isFlipped.value
}

const AUTO_HIDE_DELAY_MS = 30000
let cardNumberHideTimer = null
let cvvHideTimer = null

const clearCardNumberTimer = () => {
  if (cardNumberHideTimer) {
    clearTimeout(cardNumberHideTimer)
    cardNumberHideTimer = null
  }
}

const clearCvvTimer = () => {
  if (cvvHideTimer) {
    clearTimeout(cvvHideTimer)
    cvvHideTimer = null
  }
}

// 切换卡号防窥（展示 30 秒后自动隐藏）
const toggleCardNumber = () => {
  cardNumberVisible.value = !cardNumberVisible.value
  emit('card-number-visibility', { id: props.card.id, isVisible: cardNumberVisible.value })
  clearCardNumberTimer()
  if (cardNumberVisible.value) {
    cardNumberHideTimer = setTimeout(() => {
      cardNumberVisible.value = false
      cardNumberHideTimer = null
      emit('card-number-visibility', { id: props.card.id, isVisible: false })
    }, AUTO_HIDE_DELAY_MS)
  }
}

// 复制卡号逻辑
const copyCardNumber = () => {
  if (!cardNumberVisible.value) return

  const num = props.card.cardNumber || ''
  if (!num) return

  const cleanNum = num.replace(/\s/g, '')

  const fallbackCopy = () => {
    const input = document.createElement('input')
    input.value = cleanNum
    document.body.appendChild(input)
    input.select()
    try {
      if (document.execCommand('copy')) {
        ElMessage.success('卡号复制成功')
      } else {
        throw new Error('copy failed')
      }
    } catch {
      ElMessage.error('复制失败，请手动复制卡号')
    }
    document.body.removeChild(input)
  }

  if (navigator.clipboard?.writeText) {
    navigator.clipboard.writeText(cleanNum).then(() => {
      ElMessage.success('卡号复制成功')
    }).catch(fallbackCopy)
  } else {
    fallbackCopy()
  }
}

// 切换 CVV 防窥（展示 30 秒后自动隐藏）
const toggleCvv = () => {
  cvvVisible.value = !cvvVisible.value
  emit('cvv-visibility', { id: props.card.id, isVisible: cvvVisible.value })
  clearCvvTimer()
  if (cvvVisible.value) {
    cvvHideTimer = setTimeout(() => {
      cvvVisible.value = false
      cvvHideTimer = null
      emit('cvv-visibility', { id: props.card.id, isVisible: false })
    }, AUTO_HIDE_DELAY_MS)
  }
}

const setAnnualFeeQualified = () => {
  emit('annual-fee-qualified', props.card.id)
}

const handleMouseMove = (e) => {
  if (!cardContainerRef.value || isFlipped.value) return
  isHovering.value = true
  pendingPointerEvent = {
    clientX: e.clientX,
    clientY: e.clientY
  }

  if (sheenFrameId) return

  sheenFrameId = window.requestAnimationFrame(() => {
    sheenFrameId = null
    const currentEvent = pendingPointerEvent
    const container = cardContainerRef.value
    if (!container || !currentEvent) return

    const rect = container.getBoundingClientRect()
    const width = rect.width
    const height = rect.height
    const mouseX = currentEvent.clientX - rect.left - width / 2
    const mouseY = currentEvent.clientY - rect.top - height / 2

    container.style.setProperty('--sheen-x', `${(mouseX / (width / 2)) * 85}px`)
    container.style.setProperty('--sheen-y', `${(mouseY / (height / 2)) * 85}px`)
  })
}

const handleMouseLeave = () => {
  isHovering.value = false
  pendingPointerEvent = null
  if (sheenFrameId) {
    window.cancelAnimationFrame(sheenFrameId)
    sheenFrameId = null
  }
  if (cardContainerRef.value) {
    cardContainerRef.value.style.removeProperty('--sheen-x')
    cardContainerRef.value.style.removeProperty('--sheen-y')
  }
}

const cardStyle = computed(() => {
  if (!isHovering.value || isFlipped.value) {
    return {
      transform: isFlipped.value ? 'rotateY(180deg)' : 'translateY(0px)',
      transition: 'transform 0.48s cubic-bezier(0.22, 1, 0.36, 1)'
    }
  }
  return {
    transform: 'translateY(-3px)',
    transition: 'transform 0.25s cubic-bezier(0.22, 1, 0.36, 1)'
  }
})

onUnmounted(() => {
  clearCardNumberTimer()
  clearCvvTimer()
  if (sheenFrameId) {
    window.cancelAnimationFrame(sheenFrameId)
  }
})

defineExpose({
  flipCard
})

// 按卡类型与等级映射克制沉稳的高级私银卡面材质色系
const themeClass = computed(() => {
  if (isDebitCard.value) return 'theme-debit'
  const level = (props.card.level || '').toLowerCase()
  if (
    level.includes('黑钻') || level.includes('黑金') || level.includes('世界之极') ||
    level.includes('无限') || level.includes('钻石') || level.includes('diamond') ||
    level.includes('infinite') || level.includes('centurion') || level.includes('black')
  ) {
    return 'theme-obsidian'
  }
  if (
    level.includes('白金') || level.includes('御玺') || level.includes('御尊') ||
    level.includes('世界卡') || level.includes('platinum') || level.includes('signature')
  ) {
    return 'theme-platinum'
  }
  if (level.includes('金卡') || level.includes('钛金') || level.includes('gold') || level.includes('titanium')) {
    return 'theme-gold'
  }
  return 'theme-classic'
})

// 芯片渐变唯一 ID（避免多张卡片同屏时 SVG defs id 冲突）
const chipGradId = computed(() => `emv-chip-grad-${String(props.card.id || 'card').replace(/[^a-zA-Z0-9_-]/g, '')}`)

// 精简等级文案（避免卡组织图标与文字重复堆砌，同时保留完整识别度）
const displayLevel = computed(() => {
  const raw = String(props.card.level || '').trim()
  if (!raw) return ''
  return raw
})

const cardOrganization = computed(() => detectOrganization(props.card))

const cleanCardNumber = computed(() => String(props.card.cardNumber || '').replace(/\s/g, ''))
const isLongCardNumber = computed(() => cleanCardNumber.value.length > 16)

const formattedCardNumber = computed(() => {
  const clean = cleanCardNumber.value
  if (!clean) return ['••••', '••••', '••••', '••••']

  let displayed = clean
  if (!cardNumberVisible.value) {
    if (clean.length > 8) {
      const start = clean.slice(0, 4)
      const end = clean.slice(-4)
      const middle = '•'.repeat(Math.max(0, clean.length - 8))
      displayed = start + middle + end
    } else {
      displayed = '•'.repeat(clean.length)
    }
  }

  const segments = []
  for (let i = 0; i < displayed.length; i += 4) {
    segments.push(displayed.slice(i, i + 4))
  }
  return segments
})

const formatLimit = (limit) => {
  if (!limit) return '0.00'
  const num = parseFloat(limit)
  return isNaN(num) ? limit : num.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

const formatValid = (valid) => {
  if (!valid) return 'MM/YY'
  const parts = valid.split('-')
  if (parts.length === 2) {
    return `${parts[1]}/${parts[0].slice(2)}`
  }
  return valid
}

const day = inject('calendarDay', ref(Date.now()))
const annualFeeDaysInfo = computed(() => {
  day.value
  if (!props.card.nextAnnualFeeCollectionTime) return { days: 0, text: '还有' }
  return getDaysFromNow(props.card.nextAnnualFeeCollectionTime)
})

const calculateInterestFree = () => {
  const days = calculateCurrentInterestFreeDays(props.card, new Date(day.value))
  return days < 0 ? '-' : days
}
</script>

<style lang="scss" scoped>
.perspective-container {
  perspective: 1200px;
  width: 100%;
  height: 224px;
  position: relative;
  isolation: isolate;
}

.physics-card-wrapper {
  width: 100%;
  height: 224px;
  position: relative;
  transform-style: preserve-3d;
  transform-origin: center center;
  cursor: pointer;
}

.physics-card-wrapper.is-hovering,
.physics-card-wrapper.is-flipped {
  will-change: transform;
}

.physics-card-face {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  border-radius: 18px;
  box-sizing: border-box;
  backface-visibility: hidden;
  -webkit-backface-visibility: hidden;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  overflow: hidden;
  transition: border-color 0.25s ease, box-shadow 0.3s cubic-bezier(0.22, 1, 0.36, 1);
  transform-style: flat;
}

/* ================= 正面高端金属材质配色体系 ================= */
.physics-card-front {
  position: relative;
  z-index: 5;
  pointer-events: auto;
  border: 1px solid rgba(255, 255, 255, 0.13);
  box-shadow:
    0 10px 26px rgba(15, 23, 42, 0.24),
    inset 0 1px 0 rgba(255, 255, 255, 0.14);

  &:hover {
    border-color: rgba(255, 255, 255, 0.26);
    box-shadow:
      0 18px 36px rgba(15, 23, 42, 0.34),
      inset 0 1px 0 rgba(255, 255, 255, 0.22);
  }

  /* 顶级曜石黑金（黑钻 / 无限 / 世界之极 / 钻石） */
  &.theme-obsidian {
    background: linear-gradient(148deg, #1b1f29 0%, #10131a 52%, #1d212b 100%);
    --card-glow: rgba(217, 179, 108, 0.16);
    --card-pill-bg: rgba(217, 179, 108, 0.14);
    --card-pill-text: #ebd09b;
    --card-pill-border: rgba(217, 179, 108, 0.3);
    --chip-c1: #e5cb94;
    --chip-c2: #b9995a;
    --chip-c3: #dcc084;
    --chip-border: rgba(246, 228, 185, 0.45);
    --chip-line: rgba(58, 44, 18, 0.42);
  }

  /* 沉静翡翠黛青（白金 / 御玺 / 世界卡） */
  &.theme-platinum {
    background: linear-gradient(148deg, #142c30 0%, #0e2025 54%, #183a3e 100%);
    --card-glow: rgba(74, 211, 198, 0.16);
    --card-pill-bg: rgba(74, 211, 198, 0.14);
    --card-pill-text: #95ebe1;
    --card-pill-border: rgba(74, 211, 198, 0.28);
    --chip-c1: #d4dfe4;
    --chip-c2: #9eb0b8;
    --chip-c3: #c7d5dc;
    --chip-border: rgba(235, 245, 248, 0.42);
    --chip-line: rgba(24, 42, 48, 0.4);
  }

  /* 温润香槟古铜（金卡 / 钛金） */
  &.theme-gold {
    background: linear-gradient(148deg, #2d251d 0%, #1e1813 55%, #372c20 100%);
    --card-glow: rgba(230, 188, 114, 0.17);
    --card-pill-bg: rgba(230, 188, 114, 0.14);
    --card-pill-text: #f0cc8b;
    --card-pill-border: rgba(230, 188, 114, 0.3);
    --chip-c1: #ead19d;
    --chip-c2: #bf9d5e;
    --chip-c3: #e0c388;
    --chip-border: rgba(250, 232, 192, 0.45);
    --chip-line: rgba(66, 48, 20, 0.42);
  }

  /* 沉稳午夜深蓝（普卡 / 经典卡） */
  &.theme-classic {
    background: linear-gradient(148deg, #172742 0%, #101b30 55%, #1d3354 100%);
    --card-glow: rgba(96, 165, 250, 0.18);
    --card-pill-bg: rgba(96, 165, 250, 0.15);
    --card-pill-text: #a5cdfc;
    --card-pill-border: rgba(96, 165, 250, 0.3);
    --chip-c1: #d6e0ec;
    --chip-c2: #9fb1c6;
    --chip-c3: #cad6e4;
    --chip-border: rgba(234, 242, 252, 0.42);
    --chip-line: rgba(26, 40, 62, 0.42);
  }

  /* 优雅岩青灰蓝（储蓄卡专属） */
  &.theme-debit {
    background: linear-gradient(148deg, #1f2a3a 0%, #161f2c 55%, #243448 100%);
    --card-glow: rgba(148, 184, 218, 0.15);
    --card-pill-bg: rgba(148, 184, 218, 0.14);
    --card-pill-text: #cbdcf0;
    --card-pill-border: rgba(148, 184, 218, 0.26);
    --chip-c1: #d5dde7;
    --chip-c2: #a0aebf;
    --chip-c3: #c8d2de;
    --chip-border: rgba(236, 242, 249, 0.4);
    --chip-line: rgba(30, 42, 58, 0.42);
  }
}

.card-ambient-glow {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(ellipse 68% 58% at 92% 6%, var(--card-glow, rgba(255, 255, 255, 0.12)), transparent 68%),
    radial-gradient(ellipse 52% 45% at 8% 100%, rgba(255, 255, 255, 0.04), transparent 70%);
  pointer-events: none;
  z-index: 1;
}

.card-mesh-grain {
  position: absolute;
  inset: 0;
  background-image: linear-gradient(115deg, rgba(255, 255, 255, 0.03) 0%, transparent 40%, rgba(255, 255, 255, 0.02) 70%, transparent 100%);
  pointer-events: none;
  z-index: 1;
}

.shine-overlay {
  position: absolute;
  top: -65%;
  left: -65%;
  width: 230%;
  height: 230%;
  background: radial-gradient(circle, rgba(255, 255, 255, 0.09) 0%, rgba(255, 255, 255, 0) 56%);
  pointer-events: none;
  transform: translate(var(--sheen-x, 0px), var(--sheen-y, 0px));
  z-index: 2;
}

/* ================= 顶部栏 ================= */
.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 15px 48px 0 18px; /* 右侧为外层收藏星标留出专属安全间距 */
  z-index: 3;
}

.bank-identity {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex: 1;
}

.bank-brand-badge {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.09);
  border: 1px solid rgba(255, 255, 255, 0.12);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  padding: 4px;
}

.bank-logo-mark {
  width: 26px;
  height: 22px;
}

.bank-text-col {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.bank-name {
  font-size: 14.5px;
  font-weight: 700;
  color: #f8fafc;
  letter-spacing: 0.01em;
  line-height: 1.25;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.bank-meta-line {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 11px;
  color: rgba(226, 232, 240, 0.66);
  line-height: 1.2;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;

  .meta-dot {
    opacity: 0.5;
  }
}

.network-zone {
  display: inline-flex;
  align-items: center;
  justify-content: flex-end;
  flex-shrink: 0;
}

.network-logo-mark {
  width: 38px;
  height: 24px;
}

/* ================= 中部主体：芯片 + 别名等级 + 卡号 ================= */
.card-body {
  padding: 8px 18px 4px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  z-index: 3;
}

.card-identity-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

/* 真实 6 触点金属 EMV 芯片 SVG */
.emv-chip {
  width: 30px;
  height: 22px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  filter: drop-shadow(0 1px 2px rgba(0, 0, 0, 0.35));
}

.emv-chip-svg {
  width: 100%;
  height: 100%;
  display: block;
}

.card-alias {
  flex: 1;
  min-width: 0;
  font-size: 12.5px;
  font-weight: 500;
  color: rgba(241, 245, 249, 0.8);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.card-level-pill {
  flex-shrink: 0;
  max-width: 126px;
  font-size: 10.5px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--card-pill-bg, rgba(255, 255, 255, 0.12));
  color: var(--card-pill-text, #f1f5f9);
  border: 1px solid var(--card-pill-border, rgba(255, 255, 255, 0.2));
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.card-number-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.number-segments-wrapper {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 17.5px;
  font-weight: 600;
  letter-spacing: 0.08em;
  color: #f8fafc;
  text-shadow: 0 1px 3px rgba(0, 0, 0, 0.45);
  user-select: none;
  cursor: default;
  transition: color 0.2s ease;

  &.is-long-number {
    font-size: 15.5px;
    gap: 7px;
    letter-spacing: 0.05em;
  }

  &.is-clickable {
    cursor: copy;

    &:hover {
      color: #7dd3fc;
    }
  }
}

.visibility-icon-btn {
  appearance: none;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  border: 1px solid rgba(255, 255, 255, 0.12);
  background: rgba(255, 255, 255, 0.06);
  color: rgba(226, 232, 240, 0.72);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
  transition: background-color 0.2s ease, color 0.2s ease, border-color 0.2s ease;

  &:hover {
    color: #ffffff;
    background: rgba(255, 255, 255, 0.14);
    border-color: rgba(255, 255, 255, 0.26);
  }
}

/* ================= 底部磨砂信息栏 ================= */
.card-footer {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  padding: 11px 18px 13px;
  background: rgba(5, 10, 20, 0.26);
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  z-index: 3;
}

.footer-label {
  font-size: 10px;
  font-weight: 500;
  color: rgba(203, 213, 225, 0.62);
  letter-spacing: 0.04em;
  line-height: 1.2;
}

.card-limit-block {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.footer-label-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.currency-inline {
  font-size: 10px;
  font-weight: 700;
  color: rgba(226, 232, 240, 0.82);
  letter-spacing: 0.04em;
}

.shared-pill {
  font-size: 9.5px;
  font-weight: 600;
  padding: 0 5px;
  line-height: 15px;
  border-radius: 4px;
  background: rgba(52, 211, 153, 0.18);
  color: #6ee7b7;
  border: 1px solid rgba(52, 211, 153, 0.34);
}

.limit-value-row {
  display: inline-flex;
  align-items: baseline;
  gap: 8px;
}

.limit-value {
  font-size: 18px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  letter-spacing: -0.01em;
  color: #ffffff;
  line-height: 1.15;
}

.debit-currency-value {
  font-size: 16px;
  font-weight: 700;
  color: #f8fafc;
  letter-spacing: 0.03em;
  line-height: 1.15;
}

.debit-pill {
  font-size: 10px;
  font-weight: 600;
  padding: 1px 6px;
  border-radius: 4px;
  background: rgba(148, 184, 218, 0.16);
  color: #cbdcf0;
  border: 1px solid rgba(148, 184, 218, 0.28);
}

.card-meta-right {
  display: flex;
  align-items: flex-end;
  gap: 14px;
  flex-shrink: 0;
}

.meta-cell {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: 3px;
}

.meta-mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 13px;
  font-weight: 600;
  color: #f8fafc;
  height: 22px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.cvv-pill-btn {
  appearance: none;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12.5px;
  font-weight: 600;
  color: #f8fafc;
  background: rgba(255, 255, 255, 0.1);
  border: 1px solid rgba(255, 255, 255, 0.15);
  border-radius: 5px;
  padding: 0 8px;
  height: 22px;
  min-width: 42px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  letter-spacing: 0.08em;
  text-indent: 0.08em; /* 抵消末字符 letter-spacing 偏移，保证文字在按钮内绝对居中 */
  transition: background-color 0.2s ease, border-color 0.2s ease;

  &:hover {
    background: rgba(255, 255, 255, 0.2);
    border-color: rgba(255, 255, 255, 0.32);
  }
}

/* ================= 翻转层叠控制 ================= */
.physics-card-wrapper.is-flipped {
  .physics-card-front {
    z-index: 1 !important;
    pointer-events: none !important;
  }

  .physics-card-back {
    z-index: 10 !important;
    pointer-events: auto !important;
  }
}

/* ================= 背面详情面板 ================= */
.physics-card-back {
  background: linear-gradient(155deg, #131d33 0%, #0d1527 100%);
  transform: rotateY(180deg);
  border: 1px solid rgba(148, 163, 184, 0.2);
  box-shadow: 0 14px 32px rgba(15, 23, 42, 0.34);
  padding: 14px 16px 12px;
  z-index: 1;
  pointer-events: none;
  color: #e2e8f0;
}

.back-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  padding-bottom: 8px;
  padding-right: 34px; /* 避开外层右上角收藏星标 */
  border-bottom: 1px solid rgba(148, 163, 184, 0.14);
}

.back-title-group {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
  font-size: 12.5px;

  .back-bank-sub {
    font-weight: 700;
    color: #f8fafc;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .back-title-sep {
    opacity: 0.45;
  }

  .title {
    font-weight: 600;
    color: #7dd3fc;
    flex-shrink: 0;
  }
}

.back-flip-btn {
  appearance: none;
  width: 26px;
  height: 26px;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.08);
  border: 1px solid rgba(255, 255, 255, 0.14);
  color: #e2e8f0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
  flex-shrink: 0;
  transition: background-color 0.2s ease, border-color 0.2s ease, color 0.2s ease;

  &:hover {
    background: rgba(125, 211, 252, 0.16);
    border-color: rgba(125, 211, 252, 0.4);
    color: #7dd3fc;
  }
}

.back-content {
  flex: 1;
  margin: 10px 0 8px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  overflow-y: auto;
  scrollbar-width: none;

  &::-webkit-scrollbar {
    display: none;
  }
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 12px;
}

.info-item {
  display: flex;
  flex-direction: column;
  gap: 2px;

  .label {
    font-size: 10px;
    color: #94a3b8;
  }

  .value {
    font-size: 12px;
    font-weight: 600;
    color: #f1f5f9;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;

    &.highlight-text { color: #38bdf8; }
    &.warning-text { color: #fbbf24; }
    &.info-text { color: #34d399; }
    &.muted-val { color: #cbd5e1; font-weight: 500; }
  }

  .info-sep {
    opacity: 0.45;
    margin: 0 3px;
  }
}

.tabular-num {
  font-variant-numeric: tabular-nums;
}

.annual-fee-status {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  padding: 6px 9px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid rgba(148, 163, 184, 0.12);
  font-size: 11px;

  .status-label {
    color: #94a3b8;
  }

  .fee-tag {
    appearance: none;
    border: 1px solid transparent;
    border-radius: 999px;
    padding: 1px 8px;
    font-size: 10.5px;
    font-weight: 600;
    line-height: 16px;

    &.is-success {
      background: rgba(52, 211, 153, 0.16);
      color: #6ee7b7;
      border-color: rgba(52, 211, 153, 0.3);
    }

    &.is-danger {
      background: rgba(248, 113, 113, 0.16);
      color: #fca5a5;
      border-color: rgba(248, 113, 113, 0.32);
    }

    &.is-neutral {
      background: rgba(148, 163, 184, 0.16);
      color: #cbd5e1;
      border-color: rgba(148, 163, 184, 0.28);
    }

    &.is-clickable {
      cursor: pointer;

      &:hover {
        filter: brightness(1.15);
      }
    }
  }

  .days-remaining {
    margin-left: auto;
    color: #94a3b8;
    font-size: 10.5px;

    .days-count {
      color: #fbbf24;
      font-variant-numeric: tabular-nums;
    }
  }
}

.memo-section {
  display: flex;
  flex-direction: column;
  gap: 4px;

  .memo-item {
    font-size: 11px;
    line-height: 1.4;
    display: flex;
    align-items: flex-start;
    gap: 5px;

    .memo-title {
      color: #7dd3fc;
      font-weight: 600;
      display: inline-flex;
      align-items: center;
      gap: 3px;
      flex-shrink: 0;
    }

    .memo-desc {
      color: #cbd5e1;
      word-break: break-word;
    }
  }
}

.back-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  border-top: 1px solid rgba(148, 163, 184, 0.14);
  padding-top: 8px;
}

.back-updated-time {
  font-size: 10px;
  color: #64748b;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.back-footer-actions {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;

  :deep(.el-button) {
    height: 26px;
    padding: 0 10px;
    font-size: 11.5px;
    border-radius: 7px;
  }
}
</style>

<style lang="scss">
.el-popper.is-dark.copy-tooltip-popper {
  background: rgba(15, 23, 42, 0.94) !important;
  border: 1px solid rgba(125, 211, 252, 0.3) !important;
  box-shadow: 0 6px 18px rgba(0, 0, 0, 0.3) !important;
  backdrop-filter: blur(8px) !important;

  .el-popper__arrow::before {
    background: rgba(15, 23, 42, 0.94) !important;
    border-right-color: rgba(125, 211, 252, 0.3) !important;
    border-bottom-color: rgba(125, 211, 252, 0.3) !important;
  }
}
</style>
