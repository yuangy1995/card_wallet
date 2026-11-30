<template>
  <div class="card-list-container">
    <!-- 顶部多选快捷控制条 (含批量与分组排序集成控制线) -->
    <div class="card-list-actions" v-if="tableData.length > 0">
      <div class="selection-status">
        <el-checkbox
          :model-value="isAllSelected"
          :indeterminate="isIndeterminate"
          @change="handleSelectAllChange"
          class="tech-checkbox"
        >
          全选当前结果 (已选择 {{ selectedRows.length }} / {{ tableData.length }})
        </el-checkbox>
        <div class="actions-tips" v-if="selectedRows.length > 0">
          <span class="pulse-dot"></span>
          已激活批量操作
        </div>
      </div>

      <!-- 分组与排序筛选器 (太空舱半透明磨砂风格) -->
      <div class="card-group-sort-filters">
        <!-- 一键折叠/展开太空舱按钮组 (分组状态下动态显示) -->
        <div class="group-collapse-actions" v-if="groupBy !== 'none'">
          <el-button
            v-if="showCollapseAll"
            type="info"
            size="small"
            @click="collapseAllGroups"
            class="collapse-action-btn"
          >
            <el-icon><ArrowUp /></el-icon>一键折叠
          </el-button>
          <el-button
            v-if="showExpandAll"
            type="primary"
            size="small"
            @click="expandAllGroups"
            class="collapse-action-btn expand-btn"
          >
            <el-icon><ArrowDown /></el-icon>一键展开
          </el-button>
        </div>

        <div class="filter-item">
          <span class="filter-label">分组：</span>
          <el-select v-model="groupBy" size="small" class="tech-select" placeholder="无分组">
            <el-option label="无分组" value="none" />
            <el-option label="按发卡行" value="bank" />
            <el-option label="按地区" value="country" />
            <el-option label="按卡等级" value="level" />
            <el-option label="按卡组织" value="organization" />
          </el-select>
        </div>
        <div class="filter-item">
          <span class="filter-label">排序：</span>
          <el-select v-model="sortBy" size="small" class="tech-select" placeholder="默认排序">
            <el-option label="默认排序" value="default" />
            <el-option label="额度：从高到低" value="limit-desc" />
            <el-option label="额度：从低到高" value="limit-asc" />
            <el-option label="下次年费时间" value="annualFee" />
            <el-option label="最近修改时间" value="modifyTime" />
            <el-option label="免息期：从长到短" value="interest-desc" />
            <el-option label="免息期：从短到长" value="interest-asc" />
          </el-select>
        </div>
      </div>
    </div>

    <!-- 粒子渐变过渡的卡片网格 -->
    <div ref="cardScrollRef" class="card-grid-scroll-wrapper">
      <div v-if="tableData.length === 0" class="empty-state">
        <div class="radar-scan">
          <div class="radar-line"></div>
        </div>
        <div class="empty-text">雷达未扫描到符合筛选条件的银行卡</div>
        <div class="empty-sub">请尝试调整上方查询条件或新增一张卡片</div>
      </div>

      <!-- 根据分组渲染卡片 -->
      <div v-else class="card-groups-wrapper">
        <div
          v-for="group in visibleGroups"
          :key="group.key"
          class="card-group-container"
        >
          <!-- 分组头部 (高档太空舱半透明磨砂药丸，支持点击折叠) -->
          <div
            class="card-group-header"
            v-if="groupBy !== 'none'"
            @click="toggleGroup(group.key)"
            :class="{ 'is-collapsed': isGroupCollapsed(group.key) }"
            style="cursor: pointer;"
          >
            <div class="group-title-wrapper">
              <el-icon class="collapse-arrow" :class="{ 'is-collapsed': isGroupCollapsed(group.key) }">
                <ArrowDown />
              </el-icon>
              <WalletBrandMark
                v-if="groupBy === 'bank'"
                :bank="group.title"
                class="group-brand-logo"
              />
              <el-icon v-else class="group-icon-lead">
                <component :is="getGroupIcon(groupBy)" />
              </el-icon>
              <span class="group-title">{{ group.title }}</span>
              <span class="group-badge">{{ group.fullCount }}张</span>
            </div>
            <div class="group-limit-pill">
              本组总额度
              <span v-for="entry in group.limits" :key="entry.currency" class="limit-value">{{ formatCreditAmount(entry.amount, entry.currency) }}</span>
              <span v-if="group.limits.length === 0">—</span>
            </div>
          </div>

          <!-- 分组内的卡片网格 (支持折叠与收缩过渡动画) -->
          <el-collapse-transition>
            <div v-if="!isGroupCollapsed(group.key)">
              <TransitionGroup
                name="card-flip-list"
                tag="div"
                class="card-grid"
              >
                <div
                  v-for="card in group.cards"
                  :key="card.id"
                  class="card-item-wrapper"
                  :class="{ 'is-selected': isCardSelected(card.id) }"
                  @contextmenu.prevent="handleContextMenu(card, $event)"
                >
                  <!-- 悬浮精细 Checkbox (用于批量操作) -->
                  <div class="card-selector-overlay">
                    <el-checkbox
                      :model-value="isCardSelected(card.id)"
                      @change="(checked) => handleCardSelect(card, checked)"
                      class="card-checkbox"
                    />
                  </div>

                  <el-button class="card-favorite-control" text circle :aria-label="favoriteIds.has(card.id) ? '取消收藏' : '收藏卡片'" :aria-pressed="favoriteIds.has(card.id)" @click.stop="$emit('toggle-favorite', card.id)">
                    <el-icon><StarFilled v-if="favoriteIds.has(card.id)" /><Star v-else /></el-icon>
                  </el-button>
                  <!-- 物理 3D 悬浮卡片 -->
                  <CreditCardPhysicsCard
                    :card="card"
                    :ref="el => setCardRef(card.id, el)"
                    @edit="(c) => $emit('edit', c)"
                    @delete="(c) => $emit('delete', c)"
                    @view-details="(c) => $emit('view-details', c)"
                    @annual-fee-qualified="(id) => $emit('annual-fee-qualified', id)"
                    @card-number-visibility="(data) => $emit('card-number-visibility', data)"
                    @cvv-visibility="(data) => $emit('cvv-visibility', data)"
                  />
                </div>
              </TransitionGroup>
            </div>
          </el-collapse-transition>
        </div>
      </div>
    </div>

    <WalletPagination v-model:page="page" v-model:page-size="pageSize" :page-sizes="pageSizes" :total="tableData.length" />

    <!-- 右键快捷菜单 (太空舱半透明磨砂) -->
    <div
      v-show="contextMenuVisible"
      class="context-menu"
      :style="{ left: contextMenuX + 'px', top: contextMenuY + 'px' }"
    >
      <el-menu>
        <el-menu-item index="flip" @click="handleContextMenuAction('flip')">
          <el-icon><Refresh /></el-icon>
          <span>3D翻转卡片 (查看背面)</span>
        </el-menu-item>
        <el-menu-item index="edit" @click="handleContextMenuAction('edit')">
          <el-icon><Edit /></el-icon>
          <span>快捷编辑卡片</span>
        </el-menu-item>
        <el-menu-item index="delete" @click="handleContextMenuAction('delete')">
          <el-icon><Delete /></el-icon>
          <span>删除此卡片</span>
        </el-menu-item>
        <el-menu-item index="details" @click="handleContextMenuAction('details')">
          <el-icon><View /></el-icon>
          <span>查看完整卡详情</span>
        </el-menu-item>
        <el-menu-item index="qualified" @click="handleContextMenuAction('qualified')" v-if="contextMenuRow && contextMenuRow.cardCategory !== 'debit' && contextMenuRow.isQualified !== '3'">
          <el-icon><Check /></el-icon>
          <span>确认本周期年费已达标</span>
        </el-menu-item>
      </el-menu>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, watch, toRef, onUnmounted, inject, nextTick } from 'vue'
import { sortCards } from '@/utils/cardCatalog'
import { normalizeBankNameForMatch } from '@/utils/bankName'
import { creditLimitMetrics, formatCreditAmount } from '@/utils/cardMetrics'
import { cardOrganization, cardOrganizationName } from '@/utils/cardBrand'
import { pageGroups } from '@/utils/cardPagination'
import { usePagedCards } from '@/composables/usePagedCards'
import WalletPagination from '../common/WalletPagination.vue'
import WalletBrandMark from '../common/WalletBrandMark.vue'
import { StorageManager } from '@/utils/storage'
import { Edit, Delete, View, Check, Refresh, OfficeBuilding, Location, CreditCard, ArrowDown, ArrowUp, Star, StarFilled, Medal } from '@element-plus/icons-vue'
import CreditCardPhysicsCard from './CreditCardPhysicsCard.vue'

const props = defineProps({
  favoriteIds: { type: Set, default: () => new Set() },
  sortMode: { type: String, default: undefined },
  tableData: {
    type: Array,
    required: true
  },
  selectedRows: {
    type: Array,
    default: () => []
  }
})

const emit = defineEmits([
  'update:sortMode', 'toggle-favorite',
  'edit',
  'delete',
  'view-details',
  'annual-fee-qualified',
  'card-number-visibility',
  'cvv-visibility',
  'selection-change'
])

const readLocalStorage = (key, fallback) => {
  try {
    return localStorage.getItem(key) || fallback
  } catch {
    return fallback
  }
}

const writeLocalStorage = (key, value) => {
  try {
    localStorage.setItem(key, value)
  } catch {
    // 忽略受限存储环境写入异常
  }
}

// 分组与排序控制状态（默认按照发卡行 bank 分组，对齐 Mac 端原生面板）
const groupBy = ref(readLocalStorage('creditCardGroupMode', 'bank'))
const localSortBy = ref(readLocalStorage('creditCardSortMode', 'default'))
const sortBy = computed({ get: () => props.sortMode ?? localSortBy.value, set: value => { localSortBy.value = value; emit('update:sortMode', value) } })

// 监听分组与排序方式，存入 localStorage
watch(groupBy, (newVal) => {
  writeLocalStorage('creditCardGroupMode', newVal)
})
watch(sortBy, (newVal) => {
  writeLocalStorage('creditCardSortMode', newVal)
})

// 分组折叠缓存持久化逻辑
const collapsedGroups = ref(StorageManager.get('creditCardCollapsedGroups', {}) || {})

const isGroupCollapsed = (groupKey) => {
  return !!collapsedGroups.value[groupKey]
}

const toggleGroup = (groupKey) => {
  collapsedGroups.value[groupKey] = !collapsedGroups.value[groupKey]
  writeLocalStorage('creditCardCollapsedGroups', JSON.stringify(collapsedGroups.value))
}

// 是否有当前视图未折叠的分组 (只要有当前未折叠的组，就显示 "一键折叠")
const showCollapseAll = computed(() => {
  if (groupBy.value === 'none' || groupedCards.value.length === 0) return false
  return groupedCards.value.some(g => !isGroupCollapsed(g.key))
})

// 是否有当前视图已折叠的分组 (只要有当前已折叠的组，就显示 "一键展开")
const showExpandAll = computed(() => {
  if (groupBy.value === 'none' || groupedCards.value.length === 0) return false
  return groupedCards.value.some(g => isGroupCollapsed(g.key))
})

// 一键折叠所有当前显示的分组
const collapseAllGroups = () => {
  groupedCards.value.forEach(g => {
    collapsedGroups.value[g.key] = true
  })
  writeLocalStorage('creditCardCollapsedGroups', JSON.stringify(collapsedGroups.value))
}

// 一键展开所有当前显示的分组
const expandAllGroups = () => {
  groupedCards.value.forEach(g => {
    collapsedGroups.value[g.key] = false
  })
  writeLocalStorage('creditCardCollapsedGroups', JSON.stringify(collapsedGroups.value))
}

// 根据分组获取图标
const getGroupIcon = (type) => {
  if (type === 'bank') return OfficeBuilding
  if (type === 'country') return Location
  if (type === 'level') return Medal
  if (type === 'organization') return CreditCard
  return null
}

const getCardOrganization = cardOrganization
const getCardOrganizationDisplayName = cardOrganizationName
const calculateLimits = cards => creditLimitMetrics(cards).totals

// 计算属性：对数据源执行多维分组与高级排序
const day = inject('calendarDay', ref(Date.now()))
const groupedCards = computed(() => {
  day.value
  const sortedData = props.sortMode === undefined ? sortCards(props.tableData, sortBy.value, new Date(day.value)) : props.tableData

  // 2. 如果不分组，直接作为单一整体返回
  if (groupBy.value === 'none') {
    return [{
      key: 'all',
      title: '所有银行卡',
      cards: sortedData,
      limits: calculateLimits(sortedData)
    }]
  }

  // 3. 执行分组聚合
  const groups = Object.create(null)
  sortedData.forEach(card => {
    let key = ''
    let title = ''

    if (groupBy.value === 'bank') {
      key = normalizeBankNameForMatch(card.bank) || '未知发卡行'
      title = card.bank || '未知发卡行'
    } else if (groupBy.value === 'country') {
      key = (card.country || '其他地区').trim()
      title = card.country || '其他地区'
    } else if (groupBy.value === 'level') {
      key = String(card.level || '未设置级别')
      title = key
    } else if (groupBy.value === 'organization') {
      key = getCardOrganization(card)
      title = getCardOrganizationDisplayName(key)
    }

    if (!groups[key]) {
      groups[key] = {
        key,
        title,
        cards: [],
        limits: []
      }
    }
    groups[key].cards.push(card)
  })

  // 4. 计算每个分组的共享后实际授信总额并转换为数组
  const groupList = Object.values(groups)
  groupList.forEach(g => {
    g.limits = calculateLimits(g.cards)
  })

  // 5. 对分组本身进行逻辑排序（卡数多的排前面，或按拼音排序）
  groupList.sort((a, b) => b.cards.length - a.cards.length || a.title.localeCompare(b.title, 'zh-CN'))

  return groupList
})

const cardScrollRef = ref(null)
const { page, pageSize, pageSizes } = usePagedCards(toRef(props, 'tableData'), 24, 'walletCardsPageSize')
const visibleGroups = computed(() => pageGroups(groupedCards.value, page.value, pageSize.value))
watch([groupBy, sortBy], () => { page.value = 1 })
watch([page, pageSize], async () => {
  await nextTick()
  if (cardScrollRef.value) cardScrollRef.value.scrollTop = 0
})

// 动态收集子卡片组件实例以支持联动操作
const cardRefs = ref({})
const setCardRef = (id, el) => {
  if (el) {
    cardRefs.value[id] = el
  } else {
    delete cardRefs.value[id]
  }
}

// 右键菜单逻辑
const contextMenuVisible = ref(false)
const contextMenuX = ref(0)
const contextMenuY = ref(0)
const contextMenuRow = ref(null)

const handleContextMenu = (card, event) => {
  contextMenuRow.value = card
  contextMenuX.value = event.clientX
  contextMenuY.value = event.clientY
  contextMenuVisible.value = true

  // 绑定全局点击事件，点击空白处自动关闭右键菜单
  document.addEventListener('click', closeContextMenu)
}

const closeContextMenu = () => {
  contextMenuVisible.value = false
  document.removeEventListener('click', closeContextMenu)
}

const handleContextMenuAction = (action) => {
  if (!contextMenuRow.value) return

  if (action === 'flip') {
    const cardInst = cardRefs.value[contextMenuRow.value.id]
    if (cardInst && cardInst.flipCard) {
      cardInst.flipCard()
    }
  } else if (action === 'edit') {
    emit('edit', contextMenuRow.value)
  } else if (action === 'delete') {
    emit('delete', contextMenuRow.value)
  } else if (action === 'details') {
    emit('view-details', contextMenuRow.value)
  } else if (action === 'qualified') {
    emit('annual-fee-qualified', contextMenuRow.value.id)
  }

  closeContextMenu()
}

// 判断单张卡片是否已勾选
const selectedIds = computed(() => new Set(props.selectedRows.map(item => item.id)))
const isCardSelected = id => selectedIds.value.has(id)

// 勾选单张卡片
const handleCardSelect = (card, checked) => {
  let newSelection = [...props.selectedRows]
  if (checked) {
    if (!isCardSelected(card.id)) {
      newSelection.push(card)
    }
  } else {
    newSelection = newSelection.filter(item => item.id !== card.id)
  }
  emit('selection-change', newSelection)
}

// 全选/半选状态计算
const isAllSelected = computed(() => {
  if (props.tableData.length === 0) return false
  return props.tableData.every(card => isCardSelected(card.id))
})

const isIndeterminate = computed(() => {
  if (props.selectedRows.length === 0) return false
  return props.selectedRows.length < props.tableData.length
})

// 快捷全选/全不选变化
const handleSelectAllChange = (checked) => {
  let newSelection = []
  if (checked) {
    newSelection = [...props.tableData]
  }
  emit('selection-change', newSelection)
}

// 监听外界数据变化（当数据在表格外被删除时，同步清理选中状态）
watch(() => props.tableData.map(card => card.id), ids => {
  const available = new Set(ids)
  const selection = props.selectedRows.filter(card => available.has(card.id))
  if (selection.length !== props.selectedRows.length) emit('selection-change', selection)
})
onUnmounted(() => { document.removeEventListener('click', closeContextMenu); contextMenuRow.value = null })

// 暴露清理勾选的方法（配合 App.vue 的 clearSelection 触发，主要用于向后兼容）
const clearSelection = () => {
  emit('selection-change', [])
}

defineExpose({
  clearSelection
})
</script>

<style lang="scss" scoped>
.card-list-container {
  --cl-surface: #f5f7f9;
  --cl-surface-hover: #eef2f6;
  --cl-border: #dce3ec;
  --cl-border-strong: #c5d2e0;
  --cl-accent: #2b6e78;
  --cl-accent-soft: rgba(43, 110, 120, 0.1);
  --cl-accent-border: rgba(43, 110, 120, 0.25);
  --cl-emerald: #1f8a66;
  --cl-emerald-soft: rgba(31, 138, 102, 0.1);
  --cl-emerald-border: rgba(31, 138, 102, 0.24);
  --cl-text: #1e293b;
  --cl-text-secondary: #526071;
  --cl-text-muted: #7c8b9c;
  --cl-shadow: 0 2px 10px rgba(15, 23, 42, 0.04);

  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  width: 100%;
  position: relative;
}

/* ================= 顶部多选快捷控制栏 ================= */
.card-list-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: var(--cl-surface);
  border: 1px solid var(--cl-border);
  border-radius: 12px;
  padding: 8px 16px;
  margin-bottom: 14px;
  box-shadow: var(--cl-shadow);
  gap: 14px;
  flex-wrap: wrap;

  .selection-status {
    display: flex;
    align-items: center;
    gap: 12px;
    flex-wrap: wrap;

    .tech-checkbox {
      :deep(.el-checkbox__label) {
        color: var(--cl-text-secondary) !important;
        font-size: 12.5px;
        font-weight: 500;
      }

      :deep(.el-checkbox__input.is-checked .el-checkbox__inner) {
        background-color: var(--cl-accent) !important;
        border-color: var(--cl-accent) !important;
      }
    }

    .actions-tips {
      display: flex;
      align-items: center;
      gap: 6px;
      font-size: 11.5px;
      color: var(--cl-accent);
      font-weight: 600;

      .pulse-dot {
        width: 6px;
        height: 6px;
        background: var(--cl-accent);
        border-radius: 50%;
        animation: pulse 1.8s infinite;
      }
    }
  }
}

/* ================= 分组与排序筛选器样式 ================= */
.card-group-sort-filters {
  display: flex;
  gap: 14px;
  align-items: center;
  margin-left: auto;
  flex-wrap: wrap;

  .group-collapse-actions {
    display: flex;
    align-items: center;
    gap: 6px;

    .collapse-action-btn {
      font-size: 12px;
      font-weight: 600;
      color: var(--cl-text-secondary) !important;
      background: transparent !important;
      border: 1px solid var(--cl-border) !important;
      border-radius: 8px;
      padding: 0 10px;
      height: 26px;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 4px;
      cursor: pointer;
      transition: all 0.2s ease;

      .el-icon {
        font-size: 11px;
      }

      &:hover {
        color: var(--cl-accent) !important;
        border-color: var(--cl-accent-border) !important;
        background: var(--cl-accent-soft) !important;
      }
    }
  }

  .filter-item {
    display: flex;
    align-items: center;
    gap: 6px;

    .filter-label {
      font-size: 12px;
      color: var(--cl-text-secondary);
      font-weight: 500;
    }

    .tech-select {
      width: 132px;
    }
  }
}

/* ================= 物理卡片分组容器与头部 ================= */
.card-groups-wrapper {
  display: flex;
  flex-direction: column;
  gap: 22px;
}

.card-group-container {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.card-group-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  background: var(--cl-surface);
  border: 1px solid var(--cl-border);
  border-left: 3px solid var(--cl-accent);
  border-radius: 12px;
  padding: 10px 16px;
  box-shadow: var(--cl-shadow);
  transition: border-color 0.2s ease, background-color 0.2s ease;
  user-select: none;

  &:hover {
    border-color: var(--cl-border-strong);
    background: var(--cl-surface-hover);

    .collapse-arrow {
      color: var(--cl-accent);
    }
  }

  &.is-collapsed {
    border-left-color: var(--cl-border-strong);
    opacity: 0.86;

    &:hover {
      opacity: 1;
    }
  }

  .collapse-arrow {
    font-size: 12px;
    color: var(--cl-text-muted);
    transition: transform 0.25s ease, color 0.2s ease;

    &.is-collapsed {
      transform: rotate(-90deg);
    }
  }

  .group-title-wrapper {
    display: flex;
    align-items: center;
    gap: 9px;
    min-width: 0;

    .group-brand-logo {
      width: 26px;
      height: 20px;
    }

    .group-icon-lead {
      color: var(--cl-accent);
      font-size: 15px;
      display: flex;
      align-items: center;
    }

    .group-title {
      font-size: 14px;
      font-weight: 700;
      color: var(--cl-text);
      letter-spacing: 0.01em;
    }

    .group-badge {
      font-size: 11px;
      background: var(--cl-accent-soft);
      color: var(--cl-accent);
      border: 1px solid var(--cl-accent-border);
      padding: 1px 8px;
      border-radius: 999px;
      font-weight: 600;
      font-variant-numeric: tabular-nums;
    }
  }

  .group-limit-pill {
    font-size: 11.5px;
    background: var(--cl-emerald-soft);
    border: 1px solid var(--cl-emerald-border);
    color: var(--cl-emerald);
    padding: 3px 12px;
    border-radius: 999px;
    font-weight: 500;
    display: flex;
    align-items: center;
    gap: 6px;
    flex-wrap: wrap;

    .limit-value {
      font-weight: 700;
      font-size: 12px;
      font-variant-numeric: tabular-nums;
    }
  }
}

/* ================= 滚动容器与自适应网格 ================= */
.card-grid-scroll-wrapper {
  flex: 1;
  overflow-y: auto;
  overscroll-behavior: contain;
  padding-right: 4px;
}

.card-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(340px, 1fr));
  gap: 18px;
  width: 100%;
  padding: 10px 8px 20px 8px;
  box-sizing: border-box;
}

@media (max-width: 768px) {
  .card-grid {
    grid-template-columns: minmax(0, 1fr);
    gap: 14px;
    padding: 8px 4px 18px 4px;
  }
}

/* ================= 单个卡片外部容器 (含多选框覆层) ================= */
.card-item-wrapper {
  position: relative;
  border-radius: 18px;
  overflow: visible;
  transition: transform 0.25s ease;

  .card-selector-overlay {
    position: absolute;
    top: -8px;
    left: -8px;
    z-index: 12;
    opacity: 0;
    transform: scale(0.85);
    pointer-events: none;
    transition: opacity 0.2s ease, transform 0.2s ease;

    .card-checkbox {
      margin-right: 0;

      :deep(.el-checkbox__inner) {
        width: 22px;
        height: 22px;
        background-color: var(--cl-surface) !important;
        border: 1.5px solid var(--cl-accent-border) !important;
        border-radius: 50% !important;
        box-shadow: 0 3px 10px rgba(15, 23, 42, 0.24);
        transition: all 0.2s ease;

        &::after {
          height: 10px;
          width: 5px;
          left: 7px;
          top: 3px;
          border-color: #ffffff !important;
          border-width: 2.2px !important;
        }
      }

      :deep(.el-checkbox__input.is-checked .el-checkbox__inner) {
        background-color: var(--cl-accent) !important;
        border-color: var(--cl-accent) !important;
      }
    }
  }

  &:hover {
    .card-selector-overlay {
      opacity: 1;
      transform: scale(1);
      pointer-events: auto;
    }
  }

  &.is-selected {
    .card-selector-overlay {
      opacity: 1;
      transform: scale(1);
      pointer-events: auto;
    }

    &::after {
      content: '';
      position: absolute;
      inset: -3px;
      border-radius: 21px;
      border: 2px solid var(--cl-accent);
      box-shadow: 0 0 0 3px var(--cl-accent-soft);
      pointer-events: none;
      z-index: 1;
    }
  }
}

/* ================= 缺省空状态 ================= */
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 320px;
  text-align: center;
  background: var(--cl-surface);
  border: 1px dashed var(--cl-border-strong);
  border-radius: 16px;
  padding: 40px;

  .radar-scan {
    width: 68px;
    height: 68px;
    border-radius: 50%;
    border: 1px solid var(--cl-accent-border);
    position: relative;
    background: var(--cl-accent-soft);
    margin-bottom: 20px;
    overflow: hidden;

    &::before {
      content: '';
      position: absolute;
      inset: 14px;
      border-radius: 50%;
      border: 1px dashed var(--cl-accent-border);
    }

    .radar-line {
      position: absolute;
      top: 50%;
      left: 50%;
      width: 50%;
      height: 2px;
      background: linear-gradient(to right, var(--cl-accent), transparent);
      transform-origin: left center;
      animation: radarRotate 3s linear infinite;
    }
  }

  .empty-text {
    font-size: 15px;
    font-weight: 700;
    color: var(--cl-text);
    margin-bottom: 6px;
  }

  .empty-sub {
    font-size: 12.5px;
    color: var(--cl-text-secondary);
  }
}

/* ================= 动画特效定义 ================= */
@keyframes pulse {
  0% { box-shadow: 0 0 0 0 rgba(43, 110, 120, 0.45); }
  70% { box-shadow: 0 0 0 6px rgba(43, 110, 120, 0); }
  100% { box-shadow: 0 0 0 0 rgba(43, 110, 120, 0); }
}

@keyframes radarRotate {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

.card-flip-list-enter-active,
.card-flip-list-leave-active {
  transition: all 0.35s cubic-bezier(0.22, 1, 0.36, 1);
}

.card-flip-list-enter-from {
  opacity: 0;
  transform: scale(0.95) translateY(14px);
}

.card-flip-list-leave-to {
  opacity: 0;
  transform: scale(0.95) translateY(-14px);
  position: absolute;
}

.card-flip-list-move {
  transition: transform 0.35s cubic-bezier(0.22, 1, 0.36, 1);
}

/* 右键快捷菜单 */
.context-menu {
  position: fixed;
  z-index: 1000;
  background: var(--cl-surface) !important;
  backdrop-filter: blur(14px);
  border: 1px solid var(--cl-border-strong) !important;
  border-radius: 10px !important;
  box-shadow: 0 12px 30px rgba(15, 23, 42, 0.18) !important;
  overflow: hidden;

  :deep(.el-menu) {
    background: transparent !important;
    border: none !important;
  }

  :deep(.el-menu-item) {
    color: var(--cl-text) !important;
    height: 36px !important;
    line-height: 36px !important;
    font-size: 13px !important;
    display: flex;
    align-items: center;
    gap: 8px;
    padding: 0 14px !important;
    transition: background-color 0.18s ease, color 0.18s ease !important;

    &:hover {
      background: var(--cl-accent-soft) !important;
      color: var(--cl-accent) !important;

      .el-icon {
        color: var(--cl-accent) !important;
      }
    }

    .el-icon {
      color: var(--cl-text-secondary) !important;
      margin-right: 0 !important;
      font-size: 14px;
    }
  }
}
</style>

<!-- 独立非 scoped 深色主题变量适配 -->
<style lang="scss">
html.dark .card-list-container {
  --cl-surface: rgba(15, 25, 48, 0.68);
  --cl-surface-hover: rgba(20, 33, 62, 0.8);
  --cl-border: rgba(148, 163, 184, 0.14);
  --cl-border-strong: rgba(34, 211, 238, 0.28);
  --cl-accent: #22d3ee;
  --cl-accent-soft: rgba(34, 211, 238, 0.12);
  --cl-accent-border: rgba(34, 211, 238, 0.28);
  --cl-emerald: #34d399;
  --cl-emerald-soft: rgba(52, 211, 153, 0.12);
  --cl-emerald-border: rgba(52, 211, 153, 0.26);
  --cl-text: #eef4fb;
  --cl-text-secondary: #9fb0c7;
  --cl-text-muted: #70849f;
  --cl-shadow: 0 4px 16px rgba(0, 0, 0, 0.25);

  .card-item-wrapper .card-checkbox .el-checkbox__input.is-checked .el-checkbox__inner::after {
    border-color: #0b1120 !important;
  }

  .context-menu {
    background: rgba(12, 20, 39, 0.96) !important;
    box-shadow: 0 14px 36px rgba(0, 0, 0, 0.5) !important;
  }
}
</style>
