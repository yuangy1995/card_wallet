<template>
  <div class="app-container">
    <div class="main_body">
      <!-- 一体式控制中心 (Unified Control Center) -->
      <div class="control-center-panel">
        <!-- 第一行：工具与操作控制栏 -->
        <div class="toolbar-row">

          <!-- 左侧区：表格模式切换、展开筛选 -->
          <div class="toolbar-left">
            <!-- 表格模式/卡片模式选择器 -->
            <el-radio-group v-model="viewMode" size="small" class="view-mode-selector mobile-responsive">
              <el-radio-button value="table">
                <el-icon><Menu /></el-icon>表格
              </el-radio-button>
              <el-radio-button value="card">
                <el-icon><CreditCard /></el-icon>卡片
              </el-radio-button>
            </el-radio-group>

            <el-radio-group v-model="cardCategoryFilter" size="small" class="view-mode-selector mobile-responsive">
              <el-radio-button value="all">全部 {{ categoryCounts.all }}</el-radio-button>
              <el-radio-button value="credit">信用卡 {{ categoryCounts.credit }}</el-radio-button>
              <el-radio-button value="debit">储蓄卡 {{ categoryCounts.debit }}</el-radio-button>
            </el-radio-group>

            <div class="divider-line"></div>

            <!-- 筛选开关与重置 -->
            <el-button-group class="filter-btn-group mobile-responsive">
              <el-button
                type="primary"
                :plain="isSearchCollapsed"
                size="small"
                @click="isSearchCollapsed = !isSearchCollapsed"
              >
                <el-icon><Filter v-if="isSearchCollapsed" /><ArrowUp v-else /></el-icon>
                {{ isSearchCollapsed ? '展开筛选' : '收起筛选' }}
              </el-button>
              <el-button type="danger" plain size="small" @click="resetSearchForm">
                重置
              </el-button>
            </el-button-group>

            <div class="divider-line"></div>

            <!-- 全局万能搜索框 -->
            <div class="omni-search-box mobile-responsive">
              <el-input
                v-model="quickSearchQuery"
                placeholder="任意内容检索 (别名/银行/卡号/备注...)"
                size="small"
                clearable
                class="omni-search-input"
              >
                <template #prefix>
                  <el-icon class="search-icon"><Search /></el-icon>
                </template>
              </el-input>
            </div>
          </div>

          <!-- 中间区：云同步小药丸胶囊 -->
          <div class="toolbar-center">
            <el-tooltip placement="bottom" effect="dark" :show-after="100" popper-class="sync-status-tooltip-popper">
              <template #content>
                <div class="sync-tooltip-content" style="font-size: 12px; line-height: 1.6; padding: 4px; color: #ffffff !important;">
                  <div style="font-weight: bold; margin-bottom: 6px; display: flex; align-items: center; gap: 6px; color: #ffffff !important;">
                    <span class="sync-status-dot-tooltip" :class="`is-${syncStatus.type || 'info'}`" style="display: inline-block; width: 8px; height: 8px; border-radius: 50%; background-color: currentColor;"></span>
                    <span style="color: #ffffff !important;">云同步状态：{{ syncStateText }}</span>
                  </div>
                  <div v-if="syncLastTimeText" style="margin-bottom: 2px; color: rgba(255, 255, 255, 0.95) !important;">{{ syncLastTimeText }}</div>
                  <div v-if="syncDurationText" style="margin-bottom: 2px; color: rgba(255, 255, 255, 0.95) !important;">{{ syncDurationText }}</div>
                  <div v-if="syncByteProgressText" style="margin-bottom: 2px; color: rgba(255, 255, 255, 0.95) !important;">{{ syncByteProgressText }}</div>
                  <div v-if="syncCountdownText" style="margin-bottom: 2px; color: rgba(255, 255, 255, 0.95) !important;">{{ syncCountdownText }}</div>
                  <div v-if="syncStatus.message" style="margin-top: 6px; border-top: 1px solid rgba(255,255,255,0.15); padding-top: 4px; color: rgba(255, 255, 255, 0.75) !important; max-width: 280px; word-break: break-all;">
                    {{ syncStatus.message }}
                  </div>
                </div>
              </template>
              <div class="sync-status-pill" :class="`is-${syncStatus.type || 'info'}`">
                <span class="sync-status-dot"></span>
                <span class="sync-state">{{ syncStateText }}</span>
              </div>
            </el-tooltip>
            <el-button
              class="sync-now-button"
              type="primary"
              plain
              size="small"
              :loading="syncStatus.isSyncing"
              @click="handleImmediateSync"
            >
              立即同步
            </el-button>
            <el-button
              class="sync-history-button"
              type="primary"
              plain
              size="small"
              @click="showSyncHistoryDialog = true"
            >
              同步记录
            </el-button>
          </div>

          <!-- 右侧区：常用操作按钮组、主题与安全锁胶囊 -->
          <div class="toolbar-right">
            <el-button-group class="button-group mobile-responsive">
              <el-button type="primary" size="small" @click="addCard">
                <el-icon><Plus /></el-icon>新增卡片
              </el-button>
              <el-button type="primary" size="small" @click="showStatistics">
                <el-icon><TrendCharts /></el-icon>统计分析
              </el-button>
              <el-button type="warning" size="small" @click="manualCheckAnnualFees">
                <el-icon><Calendar /></el-icon>卡片提醒
              </el-button>
            </el-button-group>

            <el-dropdown
              class="more-actions"
              trigger="click"
              popper-class="main-more-dropdown"
              @command="handleMoreAction"
            >
              <el-button size="small">
                更多<el-icon class="el-icon--right"><ArrowDown /></el-icon>
              </el-button>
              <template #dropdown>
                <el-dropdown-menu>
                  <!-- 移动端与小屏专属收纳操作项 (常态隐藏，小屏下自动显现) -->
                  <el-dropdown-item command="statistics" class="mobile-only-menu-item">
                    <el-icon><TrendCharts /></el-icon>统计分析
                  </el-dropdown-item>
                  <el-dropdown-item command="annualFeeRemind" class="mobile-only-menu-item">
                    <el-icon><Calendar /></el-icon>卡片提醒
                  </el-dropdown-item>

                  <el-dropdown-item command="cloudSettings">
                    <el-icon><Connection /></el-icon>云同步设置
                  </el-dropdown-item>
                  <el-dropdown-item command="securitySettings">
                    <el-icon><Lock /></el-icon>安全设置
                  </el-dropdown-item>
                  <el-dropdown-item command="tableCustom">
                    <el-icon><Setting /></el-icon>自定义列
                  </el-dropdown-item>
                  <el-dropdown-item command="systemNotification">
                    <el-icon><Bell /></el-icon>系统通知
                  </el-dropdown-item>
                  <el-dropdown-item command="toggleStartupReminderPopup">
                    <el-icon><Calendar /></el-icon>启动提醒弹窗：{{ startupReminderPopupEnabled ? '已开启' : '已关闭' }}
                  </el-dropdown-item>
                  <el-dropdown-item command="dataDiagnostics">
                    <el-icon><WarningFilled /></el-icon>数据异常检测
                  </el-dropdown-item>
                  <el-dropdown-item command="bestUsage">
                    <el-icon><Star /></el-icon>优惠用卡
                  </el-dropdown-item>
                  <el-dropdown-item command="storageManagement">
                    <el-icon><Wallet /></el-icon>存储管理
                  </el-dropdown-item>
                  <el-dropdown-item command="help">
                    <el-icon><QuestionFilled /></el-icon>使用帮助
                  </el-dropdown-item>
                  <el-dropdown-item command="clearData" divided class="danger-dropdown-item">
                    <el-icon><Delete /></el-icon>清除所有数据
                  </el-dropdown-item>
                  <el-dropdown-item v-if="isDev" command="generateTestData">
                    <el-icon><Star /></el-icon>生成测试数据
                  </el-dropdown-item>
                  <el-dropdown-item v-if="isDev" command="exportDesensitizedData">
                    <el-icon><CopyDocument /></el-icon>导出脱敏数据
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>

            <!-- 主题与安全锁控制集成胶囊 -->
            <div class="theme-toggle-container">
              <FloatingLockButton
                @lock-app="handleLockApp"
              />
              <el-button circle size="small" @click="toggleTheme" class="theme-toggle-btn" :title="isDarkMode ? '切换到浅色极光模式' : '切换到深色太空模式'">
                <el-icon v-if="isDarkMode"><Sunny /></el-icon>
                <el-icon v-else><Moon /></el-icon>
              </el-button>
            </div>
          </div>

        </div>

        <!-- 第二行：可折叠展示的纯无边界筛选表单 -->
        <el-collapse-transition>
          <div v-show="!isSearchCollapsed" class="filter-form-drawer">
            <SearchForm
              v-model="searchForm"
              :options="creditCardOptions"
              class="search-form-clean"
            />
          </div>
        </el-collapse-transition>
      </div>

      <div class="wallet-list-controls">
        <div class="wallet-favorites-filter" :class="{ 'is-active': onlyFavorites }">
          <el-checkbox v-model="onlyFavorites">只看收藏</el-checkbox>
          <span class="wallet-favorite-count" aria-label="已收藏卡片数量">{{ favoriteIDs.size }}</span>
        </div>
        <div v-if="viewMode === 'table'" class="wallet-table-sort">
          <span>排序：</span>
          <el-select v-model="cardSortMode" size="small" aria-label="卡片排序">
            <el-option v-for="[key, label] in sortOptions" :key="key" :label="label" :value="key" />
          </el-select>
        </div>
      </div>
      <!-- 批量操作工具栏 -->
      <BatchOperationToolbar
        :selected-rows="selectedRows"
        :total-count="tableData.length"
        @batch-delete="handleBatchDelete"
        @batch-update-status="handleBatchUpdateStatus"
        @batch-update-annual-fee="handleBatchUpdateAnnualFee"
        @batch-update-validity="handleBatchUpdateValidity"
        @batch-update-category="handleBatchUpdateCategory"
        @clear-selection="clearSelection"
        @toggle-select-all="toggleSelectAll"
      />

      <Transition name="view-fade" mode="out-in">
        <CreditCardTable
          v-if="viewMode === 'table'"
          :table-data="tableData"
          :visible-columns="visibleColumns"
          :selected-rows="selectedRows"
          :favorite-ids="favoriteIDs"
          @toggle-favorite="toggleFavorite"
          @edit="editCreditCard"
          @delete="deleteCard"
          @card-number-visibility="handleCardNumberVisibility"
          @cvv-visibility="handleCvvVisibility"
          @view-details="viewDetails"
          @annual-fee-qualified="setAnnualFeeQualified"
          @selection-change="handleSelectionChange"
          :row-class-name="getRowClassName"
          ref="creditCardTableRef"
        />
        <CreditCardCardList
          v-else
          v-model:sort-mode="cardSortMode"
          :table-data="tableData"
          :selected-rows="selectedRows"
          :favorite-ids="favoriteIDs"
          @toggle-favorite="toggleFavorite"
          @edit="editCreditCard"
          @delete="deleteCard"
          @view-details="viewDetails"
          @annual-fee-qualified="setAnnualFeeQualified"
          @card-number-visibility="handleCardNumberVisibility"
          @cvv-visibility="handleCvvVisibility"
          @selection-change="handleSelectionChange"
          ref="creditCardCardListRef"
        />
      </Transition>

      <CreditCardDialog v-if="creditCardData.dialogFormVisible" v-model:visible="creditCardData.dialogFormVisible" :mode="status"
        :initial-data="creditCardData.data" :existing-cards="cardData" @submit="confirmAdd" @cancel="handleDialogCancel" class="mobile-dialog mobile-form" />

      <DeleteConfirmDialog v-if="deleteDialogVisible" v-model:visible="deleteDialogVisible" :card-info="cardToDelete" @confirm="confirmDelete" class="mobile-dialog" />
      <AnnualFeeConfirmDialog
        v-if="annualFeeConfirmVisible"
        v-model:visible="annualFeeConfirmVisible"
        :cards="annualFeeConfirmCards"
        :warning-days="BACKUP_CONSTANTS.ANNUAL_FEE_CHECK_DAYS"
        @confirm="handleAnnualFeeConfirmSubmit"
        @cancel="handleAnnualFeeConfirmCancel"
        @disable-startup-popup="disableStartupReminderPopup"
      />

      <!-- 表格自定义框 -->
      <TableCustomDialog v-if="showTableCustomDialog" v-model:visible="showTableCustomDialog" :columns="tableCustomColumns"
        @confirm="handleTableCustomConfirm" class="mobile-dialog" />
      <!-- 查看详情弹窗 -->
      <CardDetailsDialog v-if="detailsVisible" v-model:visible="detailsVisible" :card-info="currentCard" class="mobile-dialog" />
      <!-- 统计分析弹窗 -->
      <el-dialog
        v-model="statisticsVisible"
        align-center
        width="min(1180px, 92vw)"
        :destroy-on-close="true"
        modal-class="stats-dashboard-modal"
        class="mobile-dialog stats-dashboard-dialog"
      >
        <template #header>
          <div class="stats-dialog-header">
            <span class="stats-dialog-badge">
              <el-icon><TrendCharts /></el-icon>
            </span>
            <div class="stats-dialog-titles">
              <h3 class="stats-dialog-title">银行卡统计分析</h3>
              <p class="stats-dialog-subtitle">额度汇总、发卡分布与年费有效期全景看板</p>
            </div>
          </div>
        </template>
        <el-scrollbar class="stats-dialog-scroll">
          <Statistics v-if="statisticsVisible" :card-data="cardData" />
        </el-scrollbar>
      </el-dialog>
      <HelpPage v-if="helpRequested" ref="helpPage" />
      <BestUsageDialog v-if="bestUsageVisible"
        v-model="bestUsageVisible"
        :cards="cardData"
        @edit-card="editCreditCard"
      />
      <StorageManagementDialog v-if="storageManagementVisible"
        v-model="storageManagementVisible"
        :cards="cardData"
      />
      <WebDAVConfigDialog v-if="webDAVRequested" ref="webDAVConfig" @saved="handleWebDAVConfigSaved" />
      <SyncHistoryDialog v-if="showSyncHistoryDialog"
        v-model:visible="showSyncHistoryDialog"
        :history="syncHistory"
        :sync-status="syncStatus"
        :sync-countdown-now="syncCountdownNow"
        @retry="handleImmediateSync"
      />

      <!-- 批量年费更新弹窗 -->
      <el-dialog
        v-model="batchAnnualFeeDialogVisible"
        title="批量更新年费"
        width="520px"
        draggable
        class="mobile-dialog batch-update-dialog"
      >
        <div class="batch-update-form">
          <el-alert
            :title="`将更新已选中的 ${batchAnnualFeeTargetCount} 张信用卡`"
            type="info"
            :closable="false"
            show-icon
          />

          <el-form label-width="130px">
            <el-form-item label="年费金额">
              <div class="batch-field-row">
                <el-checkbox v-model="batchAnnualFeeForm.updateAnnualFee">更新</el-checkbox>
                <el-input-number
                  v-model="batchAnnualFeeForm.annualFee"
                  :min="0"
                  :precision="2"
                  :step="100"
                  :disabled="!batchAnnualFeeForm.updateAnnualFee"
                  controls-position="right"
                  class="batch-input-number"
                />
              </div>
            </el-form-item>

            <el-form-item label="年费状态">
              <div class="batch-field-column">
                <el-checkbox v-model="batchAnnualFeeForm.updateStatus">更新</el-checkbox>
                <el-radio-group
                  v-model="batchAnnualFeeForm.isQualified"
                  :disabled="!batchAnnualFeeForm.updateStatus"
                >
                  <el-radio :value="'2'">未达标</el-radio>
                  <el-radio :value="'1'">已达标</el-radio>
                  <el-radio :value="'3'">终免年费</el-radio>
                </el-radio-group>
              </div>
            </el-form-item>

            <el-form-item label="下次年费时间">
              <div class="batch-field-row">
                <el-checkbox
                  v-model="batchAnnualFeeForm.updateNextAnnualFee"
                  :disabled="batchAnnualFeeForm.updateStatus && batchAnnualFeeForm.isQualified === '3'"
                >
                  更新
                </el-checkbox>
                <el-date-picker
                  v-model="batchAnnualFeeForm.nextAnnualFeeCollectionTime"
                  type="date"
                  format="YYYY-MM-DD"
                  value-format="YYYY-MM-DD"
                  placeholder="选择下次年费收取时间"
                  :disabled="!batchAnnualFeeForm.updateNextAnnualFee || (batchAnnualFeeForm.updateStatus && batchAnnualFeeForm.isQualified === '3')"
                  :disabled-date="disablePastDates"
                  style="width: 100%"
                />
              </div>
            </el-form-item>
          </el-form>

          <el-alert
            v-if="batchAnnualFeeForm.updateStatus && batchAnnualFeeForm.isQualified === '3'"
            title="选择终免年费时，将清空所选卡片的下次年费收取时间。"
            type="warning"
            :closable="false"
            show-icon
          />
        </div>
        <template #footer>
          <span class="dialog-footer">
            <el-button @click="batchAnnualFeeDialogVisible = false">取消</el-button>
            <el-button type="primary" @click="confirmBatchAnnualFeeUpdate">确定更新</el-button>
          </span>
        </template>
      </el-dialog>

      <!-- 批量有效期更新弹窗 -->
      <el-dialog
        v-model="batchValidityDialogVisible"
        title="批量更新有效期"
        width="420px"
        draggable
        class="mobile-dialog batch-update-dialog"
      >
        <div class="batch-update-form">
          <el-alert
            :title="`将更新已选中的 ${batchValidityTargetCount} 张银行卡`"
            type="info"
            :closable="false"
            show-icon
          />
          <el-form label-width="90px">
            <el-form-item label="有效期">
              <el-date-picker
                v-model="batchValidityForm.valid"
                type="month"
                format="MM/YY"
                value-format="MM/YY"
                placeholder="选择新的有效期"
                :disabled-date="disablePastMonths"
                style="width: 100%"
              />
            </el-form-item>
          </el-form>
        </div>
        <template #footer>
          <span class="dialog-footer">
            <el-button @click="batchValidityDialogVisible = false">取消</el-button>
            <el-button type="primary" @click="confirmBatchValidityUpdate">确定更新</el-button>
          </span>
        </template>
      </el-dialog>

      <!-- 全局加载覆盖层 -->
      <LoadingOverlay
        :visible="loadingState.visible"
        :text="loadingState.text"
        :progress="loadingState.progress"
        full-screen
      />
    </div>
        <!-- 安全功能组件 -->
        <PasswordSetup v-if="showPasswordSetup"
      v-model="showPasswordSetup"
      @password-set="handlePasswordSet"
    />




  </div>
</template>

<script setup>
import { ref, computed, onMounted, nextTick, defineAsyncComponent, watch, onUnmounted, provide, inject } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Delete,
  Setting,
  Bell,
  Plus,
  TrendCharts,
  Calendar,
  Star,
  QuestionFilled,
  WarningFilled,
  Connection,
  CopyDocument,
  Menu,
  CreditCard,
  Sunny,
  Moon,
  ArrowDown,
  ArrowUp,
  Filter,
  Lock,
  Search,
  Wallet
} from '@element-plus/icons-vue'
import { cardSearchText, matchesCard, sortCards, sortOptions } from '@/utils/cardCatalog'
import CreditCardTable from '@/components/table/CreditCardTable.vue'
import BatchOperationToolbar from '@/components/toolbar/BatchOperationToolbar.vue'
// 懒加载组件
const CreditCardCardList = defineAsyncComponent(() => import('@/components/card/CreditCardCardList.vue'))
const CreditCardDialog = defineAsyncComponent(() => import('@/components/dialog/CreditCardDialog.vue'))
const DeleteConfirmDialog = defineAsyncComponent(() => import('@/components/dialog/DeleteConfirmDialog.vue'))
const AnnualFeeConfirmDialog = defineAsyncComponent(() => import('@/components/dialog/AnnualFeeConfirmDialog.vue'))
const TableCustomDialog = defineAsyncComponent(() => import('@/components/dialog/TableCustomDialog.vue'))
const CardDetailsDialog = defineAsyncComponent(() => import('@/components/dialog/CardDetailsDialog.vue'))
const Statistics = defineAsyncComponent(() => import('@/components/Statistics.vue'))
const HelpPage = defineAsyncComponent(() => import('@/components/help/HelpPage.vue'))
const WebDAVConfigDialog = defineAsyncComponent(() => import('@/components/dialog/WebDAVConfigDialog.vue'))
const SyncHistoryDialog = defineAsyncComponent(() => import('@/components/dialog/SyncHistoryDialog.vue'))
const BestUsageDialog = defineAsyncComponent(() => import('@/components/tools/BestUsageDialog.vue'))
const StorageManagementDialog = defineAsyncComponent(() => import('@/components/tools/StorageManagementDialog.vue'))

// 安全功能组件导入
const PasswordSetup = defineAsyncComponent(() => import('@/components/security/PasswordSetup.vue'))
import FloatingLockButton from '@/components/security/FloatingLockButton.vue'

import { creditCardOptions } from '@/config/creditCardOptions'
import SearchForm from '@/components/search/SearchForm.vue'
import { getCurrentTimestamp } from '@/utils/dateFormatter'
import { BACKUP_CONSTANTS } from '@/config/constants'
import { FAVORITES_KEY, readFavoriteIDs } from '@/utils/localFavorites'
import { saveCardData, saveTableColumns, getTableColumns, CardDataStorage, initializeLocalDatabase } from '@/utils/storage'
import { useDebouncedRef } from '@/composables/useDebounce'
import { useKeyboardShortcuts } from '@/composables/useKeyboardShortcuts'
import { useTheme } from '@/composables/useTheme'
import { useAutoLock } from '@/composables/useAutoLock'
import { PasswordManager } from '@/utils/passwordManager'
import { escapeHTML } from '@/utils/safeExport'
import { localDataStore } from '@/utils/indexedDbStorage'
import { webdavSyncService } from '@/utils/webdavSyncService'
import { formatCardTimestamp, normalizeCardTimeFields, timestampFromDateInput } from '@/utils/cardTimestamp'
import { bankNamesReferToSameBank } from '@/utils/bankName'
import {
  AnnualFeeReminderKind,
  analyzeCardDataIssues,
  CardExpiryStatus,
  getAnnualFeeDetection,
  timestampByAddingOneYear,
  settingAnnualStatus,
  getAnnualFeeReminderGroups,
  getBillingCycleReminderGroups,
  getCardExpiryReminderCards,
  getCardExpiryStatus,
  isCreditCard,
  normalizeCardCategory
} from '@/utils/cardReminderRules'
import {
  maybeNotifyDailyCardReminders,
  requestSystemNotificationPermission
} from '@/utils/systemNotifications'

// 主题控制
const { isDarkMode, toggleTheme } = inject('theme') || useTheme()

const readLocalPref = (key, fallback = null) => {
  try {
    const value = localStorage.getItem(key)
    return value === null ? fallback : value
  } catch {
    return fallback
  }
}

const writeLocalPref = (key, value) => {
  try {
    localStorage.setItem(key, String(value))
  } catch {
    // 忽略受限存储环境写入异常
  }
}

// 状态管理
let disposed = false
const cardData = ref([])
const STARTUP_REMINDER_POPUP_KEY = 'walletStartupReminderPopupV1'
const startupReminderPopupEnabled = ref(readLocalPref(STARTUP_REMINDER_POPUP_KEY) !== 'false')
watch(startupReminderPopupEnabled, value => writeLocalPref(STARTUP_REMINDER_POPUP_KEY, value))
const onlyFavorites = ref(readLocalPref('walletOnlyFavoritesV1') === 'true')
watch(onlyFavorites, value => writeLocalPref('walletOnlyFavoritesV1', value))
const favoriteIDs = computed(() => new Set(cardData.value.filter(card => card?.isFavorite === true).map(card => card.id)))

let favoriteUpdateQueue = Promise.resolve()
const toggleFavorite = (id) => {
  if (!id) return Promise.resolve()
  const job = favoriteUpdateQueue.then(async () => {
    if (disposed || !localDataStore.isUnlocked) return
    const target = cardData.value.find(card => card.id === id)
    if (!target) return
    target.isFavorite = target.isFavorite !== true
    target.lastModifyTime = getCurrentTimestamp()
    if (currentCard.value && currentCard.value.id === id) {
      currentCard.value = { ...currentCard.value, isFavorite: target.isFavorite }
    }
    await persistSyncedMutation()
  })
  favoriteUpdateQueue = job.catch(() => {
    if (!disposed) ElMessage.error('收藏未能保存，请重试')
  })
  return favoriteUpdateQueue
}

const disableStartupReminderPopup = () => {
  startupReminderPopupEnabled.value = false
  ElMessage.info('已关闭启动提醒弹窗，可在“更多”菜单中重新开启')
}

const syncStatus = ref({
  message: '正在准备云同步...',
  type: 'info',
  pending: false,
  isSyncing: false,
  nextSyncAt: null,
  lastSuccessfulSyncAt: null,
  lastFailedSyncAt: null,
  syncStartedAt: null,
  elapsedMs: 0,
  lastDurationMs: null,
  intervalMs: 5 * 60 * 1000,
  syncProgress: {
    phase: '空闲',
    step: 0,
    total: 0,
    detail: '',
    totalBytes: 0,
    transferredBytes: 0
  }
})
const syncHistory = ref([])
const syncCountdownNow = ref(Date.now())
let syncCountdownTimer = null
const selectedRows = ref([])
const creditCardTableRef = ref(null)
const creditCardCardListRef = ref(null)

const calendarDay = inject('calendarDay', ref(Date.now()))
const savedSort = readLocalPref('creditCardSortMode')
const cardSortMode = ref(sortOptions.some(([key]) => key === savedSort) ? savedSort : 'default')
watch(cardSortMode, value => writeLocalPref('creditCardSortMode', value))
const searchIndex = computed(() => new Map(cardData.value.map(card => [card.id, cardSearchText(card)])))

const viewMode = ref(readLocalPref('creditCardViewMode', 'table'))
watch(viewMode, (newValue) => {
  writeLocalPref('creditCardViewMode', newValue)
  // 视图切换时，自动清除所有批量勾选状态，防范多视图数据和渲染不同步的 Bug
  clearSelection()
})

const cardCategoryFilter = ref(readLocalPref('cardCategoryFilter', 'all'))
watch(cardCategoryFilter, (newValue) => {
  writeLocalPref('cardCategoryFilter', newValue)
  clearSelection()
})

const searchFilteredCards = computed(() => {
  const query = debouncedQuickSearchQuery.value ? debouncedQuickSearchQuery.value.trim().toLowerCase() : ''

  if (query) {
    return cardData.value.filter(card => matchesCard(card, query, searchIndex.value.get(card.id)))
  } else {
    // 否则，使用高级搜索逻辑（排除类别筛选，以便进行独立计数统计）
    const form = debouncedSearchForm.value
    return cardData.value.filter(card => {
      // 币种匹配
      const matchType = !form.type ||
                       (card.type && (form.type.includes(card.type) ||
                       card.type.includes(form.type)));

      // 银行匹配
      const matchBank = !form.bank ||
                       (card.bank && (form.bank.includes(card.bank) ||
                       card.bank.includes(form.bank)));

      // 卡片等级匹配
      const matchLevel = !form.level ||
                        (card.level && (form.level.includes(card.level) ||
                        card.level.includes(form.level)));

      // 年费达标状态匹配
      const matchStatus = !form.isQualified ||
                         form.isQualified.length === 0 ||
                         form.isQualified.includes(card.isQualified);

      // 别名搜索
      const matchAlias = !form.alias ||
                        (card.alias && card.alias.toLowerCase().includes(form.alias.toLowerCase()));

      // 国家匹配
      const matchCountry = !form.country ||
                          (card.country && (form.country.includes(card.country) ||
                          card.country.includes(form.country)));

      // 卡号匹配 - 去除空格和其他格式字符进行匹配
      const matchCardNumber = !form.cardNumber ||
                             (card.cardNumber &&
                              form.cardNumber.replace(/[\s-]/g, '').length > 0 && card.cardNumber.replace(/[\s-]/g, '').includes(form.cardNumber.replace(/[\s-]/g, '')));

      // 额度匹配
      const matchLimit = !form.limit ||
                        (card.limit && card.limit.toString().includes(form.limit));

      // 权益匹配
      const matchEquity = !form.equity ||
                         (card.equity && card.equity.toLowerCase().includes(form.equity.toLowerCase()));

      // 备注匹配
      const matchRemark = !form.remark ||
                         (card.remark && card.remark.toLowerCase().includes(form.remark.toLowerCase()));

      return matchType && matchBank && matchLevel && matchStatus && matchAlias &&
             matchCountry && matchCardNumber && matchLimit && matchEquity && matchRemark;
    });
  }
})

const categoryCounts = computed(() => {
  const credit = searchFilteredCards.value.filter(card => normalizeCardCategory(card) === 'credit').length
  const debit = searchFilteredCards.value.filter(card => normalizeCardCategory(card) === 'debit').length
  return {
    all: credit + debit,
    credit,
    debit
  }
})

const formatDuration = (milliseconds) => {
  const totalSeconds = Math.max(0, Math.ceil(milliseconds / 1000))
  const hours = Math.floor(totalSeconds / 3600)
  const minutes = Math.floor((totalSeconds % 3600) / 60)
  const seconds = totalSeconds % 60

  if (hours > 0) {
    return `${hours}小时${String(minutes).padStart(2, '0')}分`
  }
  if (minutes > 0) {
    return `${minutes}分${String(seconds).padStart(2, '0')}秒`
  }
  return `${seconds}秒`
}

const formatBytes = (bytes) => {
  const normalized = Math.max(0, Number(bytes || 0))
  if (normalized < 1024) return `${normalized} B`
  const units = ['KB', 'MB', 'GB']
  let value = normalized / 1024
  let unitIndex = 0
  while (value >= 1024 && unitIndex < units.length - 1) {
    value /= 1024
    unitIndex += 1
  }
  return `${value.toFixed(1)} ${units[unitIndex]}`
}

const syncElapsedMs = computed(() => {
  if (syncStatus.value.isSyncing) {
    if (syncStatus.value.syncStartedAt) {
      return Math.max(0, syncCountdownNow.value - syncStatus.value.syncStartedAt)
    }
    return syncStatus.value.elapsedMs || 0
  }
  return 0
})

const syncStateText = computed(() => {
  if (syncStatus.value.isSyncing) return `正在同步 ${formatDuration(syncElapsedMs.value)}`
  if (syncStatus.value.type === 'success') return '更新成功'
  if (syncStatus.value.lastFailedSyncAt && ['warning', 'danger'].includes(syncStatus.value.type)) return '更新失败'
  if ((syncStatus.value.message || '').includes('设置')) return '未设置云同步'
  if (['warning', 'danger'].includes(syncStatus.value.type)) return '需要处理'
  if (syncStatus.value.pending) return '等待同步'
  return '云同步待命'
})

const syncLastTimeText = computed(() => {
  const isFailureState = syncStatus.value.lastFailedSyncAt && ['warning', 'danger'].includes(syncStatus.value.type)
  const time = isFailureState
    ? syncStatus.value.lastFailedSyncAt
    : (syncStatus.value.lastSuccessfulSyncAt || syncStatus.value.lastFailedSyncAt)
  if (!time) return '尚未同步'
  const label = isFailureState || !syncStatus.value.lastSuccessfulSyncAt ? '最近失败' : '最近更新'
  return `${label}：${formatCardTimestamp(time)}`
})

const syncCountdownText = computed(() => {
  if (syncStatus.value.isSyncing) return ''
  if (!syncStatus.value.nextSyncAt) return ''
  const remaining = syncStatus.value.nextSyncAt - syncCountdownNow.value
  return `下次自动同步：${formatDuration(remaining)}后`
})

const syncDurationText = computed(() => {
  if (syncStatus.value.isSyncing) {
    return `已用时：${formatDuration(syncElapsedMs.value)}`
  }
  if (syncStatus.value.lastDurationMs) {
    return `上次耗时：${formatDuration(syncStatus.value.lastDurationMs)}`
  }
  return ''
})

const syncByteProgressText = computed(() => {
  const progress = syncStatus.value.syncProgress || {}
  const total = Number(progress.totalBytes || 0)
  const transferred = Number(progress.transferredBytes || 0)
  if (!syncStatus.value.isSyncing || total <= 0) return ''
  const prefix = String(progress.phase || '').includes('上传') ? '已上传' : '已下载'
  return `${prefix} ${formatBytes(transferred)} / ${formatBytes(total)}`
})

const showTableCustomDialog = ref(false)
const tableCustomColumns = ref(JSON.parse(JSON.stringify(creditCardOptions.tableCustomData)))
const deleteDialogVisible = ref(false)
const cardToDelete = ref({
  cardName: '',
  bankName: '',
  country: '',
  level: '',
  limit: '',
  id: ''
})
const detailsVisible = ref(false)
const currentCard = ref({
  cardCategory: 'credit',
  country: '',
  bank: '',
  alias: '',
  level: '',
  type: '',
  limit: '',
  cardNumber: '',
  valid: '',
  cvv: '',
  accountBillDate: '',
  dueDate: '',
  annualFee: '',
  isQualified: '',
  nextAnnualFeeCollectionTime: '',
  lastTime: '',
  lastModifyTime: '',
  equity: '',
  remark: ''
})
const statisticsVisible = ref(false)
const bestUsageVisible = ref(false)
const storageManagementVisible = ref(false)
const creditCardData = ref({
  dialogFormVisible: false,
  data: {},
  options: creditCardOptions,
})
const searchForm = ref({
  cardCategory: '',
  type: '',  // 币种字段
  bank: '',
  cardNumber: '',
  level: '',
  limit: '',
  isQualified: '',
  equity: '',
  remark: '',
  country: ''  // 保留country字段
})
const status = ref('add')

const batchAnnualFeeDialogVisible = ref(false)
const batchAnnualFeeTargetIds = ref([])
const batchAnnualFeeForm = ref({
  updateAnnualFee: true,
  annualFee: 0,
  updateStatus: false,
  isQualified: '2',
  updateNextAnnualFee: false,
  nextAnnualFeeCollectionTime: ''
})

const batchValidityDialogVisible = ref(false)
const batchValidityTargetIds = ref([])
const batchValidityForm = ref({
  valid: ''
})

const batchAnnualFeeTargetCount = computed(() => batchAnnualFeeTargetIds.value.length)
const batchValidityTargetCount = computed(() => batchValidityTargetIds.value.length)

const disablePastDates = (time) => {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return time.getTime() < today.getTime()
}

const disablePastMonths = (time) => {
  const today = new Date()
  const firstDayOfCurrentMonth = new Date(today.getFullYear(), today.getMonth(), 1)
  return time.getTime() < firstDayOfCurrentMonth.getTime()
}

// The same pure operation is exercised by the four-platform annual-fee fixtures.
const confirmAnnualFeeQualifiedForCard = card => Object.assign(card, settingAnnualStatus(card, '1'))

const resetBatchAnnualFeeForm = () => {
  batchAnnualFeeForm.value = {
    updateAnnualFee: true,
    annualFee: 0,
    updateStatus: false,
    isQualified: '2',
    updateNextAnnualFee: false,
    nextAnnualFeeCollectionTime: ''
  }
}

const resetBatchValidityForm = () => {
  batchValidityForm.value = {
    valid: ''
  }
}

const isSearchCollapsed = ref(true)

// 万能检索与高级筛选状态
const quickSearchQuery = ref('')
const debouncedQuickSearchQuery = useDebouncedRef(quickSearchQuery, 300)

const resetSearchForm = (showToast = true) => {
  searchForm.value = {
    cardCategory: '',
    type: '',
    bank: '',
    cardNumber: '',
    level: '',
    limit: '',
    isQualified: '',
    equity: '',
    remark: '',
    country: '',
    alias: ''
  }
  if (showToast) {
    ElMessage.success('筛选条件已重置')
  }
}

// 判断高级筛选是否包含任何非空过滤条件
const hasAdvancedSearchConditions = computed(() => {
  const form = searchForm.value
  return !!(
    form.type ||
    form.cardCategory ||
    form.bank ||
    form.cardNumber ||
    form.level ||
    form.limit ||
    form.isQualified ||
    form.equity ||
    form.remark ||
    form.country ||
    form.alias
  )
})

// 监听高级搜索条件：只要高级搜索中有输入，就自动清空万能搜索框
watch(
  searchForm,
  () => {
    if (hasAdvancedSearchConditions.value && quickSearchQuery.value !== '') {
      quickSearchQuery.value = ''
    }
  },
  { deep: true }
)

// 监听展开高级搜索：一旦用户点开折叠的高级搜索面板，默认清空万能搜索框
watch(isSearchCollapsed, (isCollapsed) => {
  if (!isCollapsed) {
    quickSearchQuery.value = ''
  }
})

// 监听万能搜索输入：一旦有内容，就默认清空高级搜索的各项条件（不弹提示，保留当前面板折叠状态）
watch(quickSearchQuery, (newVal) => {
  if (newVal && newVal.trim() !== '') {
    resetSearchForm(false)
  }
})

// 加载状态管理
const loadingState = ref({
  visible: false,
  text: '加载中...',
  progress: null
})

// 开发环境标识
const isDev = import.meta.env.DEV || import.meta.env.MODE === 'development'

// 组件引用
const helpRequested = ref(false)
const webDAVRequested = ref(false)
const helpPage = ref(null)
const webDAVConfig = ref(null)
const showSyncHistoryDialog = ref(false)

// 计算属性 - 优化缓存
const visibleColumns = computed(() => {
  return tableCustomColumns.value
    .filter(item => item.checked)
    .map(item => item.value)
})

// 防抖搜索优化
const debouncedSearchForm = useDebouncedRef(searchForm, 300)

const tableData = computed(() => {
  const query = debouncedQuickSearchQuery.value ? debouncedQuickSearchQuery.value.trim().toLowerCase() : ''
  const form = debouncedSearchForm.value

  const filtered = searchFilteredCards.value.filter(card => {
    // 顶部单选分类过滤
    const matchCategoryFilter = cardCategoryFilter.value === 'all' || normalizeCardCategory(card) === cardCategoryFilter.value

    // 高级搜索中的分类多选过滤（若无万能检索输入则生效）
    let matchFormCategory = true
    if (!query) {
      matchFormCategory = !form.cardCategory ||
                          form.cardCategory.length === 0 ||
                          form.cardCategory.includes(normalizeCardCategory(card));
    }

    return matchCategoryFilter && matchFormCategory && (!onlyFavorites.value || favoriteIDs.value.has(card.id))
  })

  return sortCards(filtered, cardSortMode.value, new Date(calendarDay.value))
})

// 显示加载状态
const showLoading = (text = '加载中...', progress = null) => {
  loadingState.value = {
    visible: true,
    text,
    progress
  }
}

// 隐藏加载状态
const hideLoading = () => {
  loadingState.value.visible = false
}

const mergeTableColumnsWithDefaults = (storedColumns = []) => {
  if (!Array.isArray(storedColumns) || storedColumns.length === 0) {
    return JSON.parse(JSON.stringify(creditCardOptions.tableCustomData))
  }
  const storedByValue = new Map(storedColumns.map(column => [column.value, column]))
  const merged = creditCardOptions.tableCustomData.map(defaultColumn => ({
    ...defaultColumn,
    ...(storedByValue.get(defaultColumn.value) || {})
  }))
  const defaultValues = new Set(creditCardOptions.tableCustomData.map(column => column.value))
  const customColumns = storedColumns.filter(column => column?.value && !defaultValues.has(column.value))
  return merged.concat(customColumns)
}

const persistSyncedMutation = async (options = {}) => {
  if (disposed || !localDataStore.isUnlocked) throw new Error('应用已锁定，请重新解锁。')
  try { await webdavSyncService.commitCards(cardData.value, options) }
  catch (error) {
    if (!disposed && localDataStore.isUnlocked) {
      // 保存失败时还原已提交账本，不能让未落盘的修改继续伪装成成功。
      cardData.value = CardDataStorage.getCardData().map(normalizeSyncedCard)
      selectedRows.value = []
    }
    throw error
  }
}


const publishCurrentV4Snapshot = async (afterPublish) => {
  try {
    await webdavSyncService.synchronize(true)
  } finally {
    if (typeof afterPublish === 'function') {
      await afterPublish()
    }
  }
}

const handleImmediateSync = () => {
  publishCurrentV4Snapshot()
}

const normalizeSyncedCard = (card) => ({
  ...normalizeCardTimeFields(card, { fillLastModifyTime: true }),
  cardCategory: normalizeCardCategory(card),
  isFavorite: card?.isFavorite === true
})

const applySyncedCards = (syncedCards) => {
  if (disposed || !localDataStore.isUnlocked) return
  cardData.value = syncedCards.map(normalizeSyncedCard)
}

const handleSyncStatusChanged = (newStatus) => {
  if (disposed || !localDataStore.isUnlocked) return
  syncStatus.value = {
    ...syncStatus.value,
    ...newStatus,
    syncProgress: {
      ...(syncStatus.value.syncProgress || {}),
      ...(newStatus?.syncProgress || {})
    }
  }
}

const handleSyncHistoryChanged = (newHistory) => {
  if (disposed || !localDataStore.isUnlocked) return
  syncHistory.value = Array.isArray(newHistory) ? newHistory : []
}

// 初始化数据
onMounted(async () => {
  syncCountdownTimer = window.setInterval(() => {
    syncCountdownNow.value = Date.now()
  }, 1000)

  showLoading('正在初始化应用...')

  try {
    showLoading('正在打开本地数据库...')
    await initializeLocalDatabase()
    if (disposed || !localDataStore.isUnlocked) return

    // 加载列配置
    const storedColumns = getTableColumns()
    tableCustomColumns.value = mergeTableColumnsWithDefaults(storedColumns)

    // 加载卡片数据（带迁移信息）
    showLoading('正在加载数据...')
    const result = CardDataStorage.getCardData(true)
    const migrationInfo = result.migrationInfo
    cardData.value = result.data.map(normalizeSyncedCard)

    // 检查并为没有 ID 的卡片生成唯一 ID
    let hasChanges = false
    cardData.value.forEach(card => {
      if (!card.id) {
        card.id = crypto.randomUUID()
        hasChanges = true
      }
    })

    // 如果有卡片被添加了 ID，更新本地存储
    if (hasChanges) {
      await saveCardData(cardData.value)
    }

    await webdavSyncService.start(cardData.value, applySyncedCards, handleSyncStatusChanged, handleSyncHistoryChanged)
    if (disposed || !localDataStore.isUnlocked) return

    // 将旧版本地收藏一次性迁入同步卡片字段，避免升级后丢失收藏
    const legacyFavorites = readFavoriteIDs(localDataStore.get(FAVORITES_KEY))
    if (legacyFavorites.size > 0) {
      let migratedFavoriteCount = 0
      cardData.value.forEach(card => {
        if (legacyFavorites.has(card.id) && card.isFavorite !== true) {
          card.isFavorite = true
          card.lastModifyTime = getCurrentTimestamp()
          migratedFavoriteCount += 1
        }
      })
      if (migratedFavoriteCount > 0) {
        await persistSyncedMutation()
      }
      await localDataStore.set(FAVORITES_KEY, [])
    }

    // 判断应用是否处于锁定状态，锁定时跳过弹窗类检测
    const appIsLocked = PasswordManager.hasPassword() &&
      (PasswordManager.isAppLocked() || PasswordManager.shouldAutoLock())

    hideLoading()
    if (!appIsLocked) {
      if (cardData.value && cardData.value.length > 0) {
        if (startupReminderPopupEnabled.value) {
          // 检查年费达标状态
          await checkAnnualFeeQualified()
        }

        if (startupReminderPopupEnabled.value) {
          // 自动检查年费情况
          await manualCheckAnnualFees({ isAuto: true })
        }
        maybeNotifyDailyCardReminders(cardData.value)
      }

      // 显示迁移报告（需要在所有loading完成后）
      await nextTick()
      await showMigrationReport(migrationInfo)
    }
  } catch (error) {
    syncStatus.value = {
      ...syncStatus.value,
      message: error.message,
      type: 'error',
      pending: false,
      isSyncing: false
    }
    ElMessage.error(error.message)
  } finally {
    hideLoading()
  }
})

// 年费周期达标确认弹窗状态
const annualFeeConfirmVisible = ref(false)
const annualFeeConfirmCards = ref([])
let annualFeeConfirmResolver = null

const settleAnnualFeeConfirm = (selectedIds = null) => {
  const resolver = annualFeeConfirmResolver
  annualFeeConfirmResolver = null
  annualFeeConfirmVisible.value = false
  if (resolver) {
    resolver(selectedIds)
  }
}

const handleAnnualFeeConfirmSubmit = (selectedIds) => {
  settleAnnualFeeConfirm(selectedIds)
}

const handleAnnualFeeConfirmCancel = () => {
  settleAnnualFeeConfirm(null)
}

// 检查年费达标状态
const checkAnnualFeeQualified = async () => {
  if (disposed || !localDataStore.isUnlocked) return
  const now = new Date()
  const warningCards = cardData.value.filter(card => {
    const reminder = getAnnualFeeDetection(card, BACKUP_CONSTANTS.ANNUAL_FEE_CHECK_DAYS, now)
    return reminder?.kind === AnnualFeeReminderKind.WARNING ||
      reminder?.kind === AnnualFeeReminderKind.UNQUALIFIED
  })

  if (warningCards.length === 0) return

  annualFeeConfirmCards.value = warningCards
  annualFeeConfirmVisible.value = true

  const selectedIds = await new Promise(resolve => {
    annualFeeConfirmResolver = resolve
  })

  if (!Array.isArray(selectedIds) || selectedIds.length === 0 || disposed) return

  const selectedIdSet = new Set(selectedIds)
  let updatedCount = 0
  warningCards.forEach(card => {
    if (!selectedIdSet.has(card.id)) return
    const index = cardData.value.findIndex(c => c.id === card.id)
    if (index !== -1) {
      confirmAnnualFeeQualifiedForCard(cardData.value[index])
      updatedCount += 1
    }
  })

  if (updatedCount > 0) {
    await persistSyncedMutation()
    ElMessage.success(`已确认 ${updatedCount} 张卡片本周期达标，并将下次年费日期顺延一年`)
  }
}

// 方法
const handleTableCustomConfirm = (columns) => {
  tableCustomColumns.value = columns
  saveTableColumns(columns)
  showTableCustomDialog.value = false
  ElMessage.success('列配置已保存')
}

const openTableCustom = () => {
  showTableCustomDialog.value = true
}

const confirmDelete = async () => {
  if (!cardToDelete.value.id) return

  showLoading('正在删除卡片...')

  try {
    const index = cardData.value.findIndex(item => item.id === cardToDelete.value.id)
    if (index > -1) {
      const cardName = cardToDelete.value.cardName
      cardData.value.splice(index, 1)
      await persistSyncedMutation({ deletedCardIds: [cardToDelete.value.id] })

      deleteDialogVisible.value = false

      // 更好的删除反馈
      ElMessage({
        message: `卡片 "${cardName}" 已删除`,
        type: 'success',
        duration: 2000,
        showClose: true
      })
    }
  } catch (error) {
    ElMessage.error(error?.message || '删除卡片失败，请重试')
  } finally {
    hideLoading()
  }
}

const addCard = () => {
  status.value = 'add'
  creditCardData.value.dialogFormVisible = true
  creditCardData.value.data = {
    cardCategory: 'credit'
  }
}

const editCreditCard = (row) => {
  status.value = 'edit'
  creditCardData.value.dialogFormVisible = true
  creditCardData.value.data = Object.assign({}, row)
}

const confirmAdd = async (data) => {
  const categoryText = data.cardCategory === 'debit' ? '储蓄卡' : '信用卡'
  showLoading(status.value === 'add' ? `正在添加${categoryText}...` : '正在保存修改...')

  try {
    // 添加最后修改时间
    data.cardCategory = data.cardCategory === 'debit' ? 'debit' : 'credit'
    data.lastModifyTime = getCurrentTimestamp()
    const previousCard = status.value === 'edit'
      ? cardData.value.find(item => item.id === data.id)
      : null

    // 编辑时首次切换为已达标，需要同时完成当前周期并顺延年费日期。
    if (previousCard && previousCard.isQualified !== '1' && data.isQualified === '1') {
      data.nextAnnualFeeCollectionTime = timestampByAddingOneYear(data.nextAnnualFeeCollectionTime)
    }

    if (status.value === 'add') {
      cardData.value.push(data)
    } else {
      const index = cardData.value.findIndex(item => item.id === data.id)
      if (index !== -1) {
        cardData.value[index] = data
      }
    }

    // 如果是共享额度，同步更新所有同银行共享额度的卡片
    if (isCreditCard(data) && data.isSharedLimit && data.bank && data.country) {
      const currentBank = data.bank || ''
      const currentType = String(data.type || '').trim().toUpperCase()
      cardData.value.forEach((card, idx) => {
        const cardType = String(card.type || '').trim().toUpperCase()
        if (card.id !== data.id &&
            card.isSharedLimit === true &&
            isCreditCard(card) &&
            card.country === data.country &&
            cardType === currentType &&
            bankNamesReferToSameBank(card.bank, currentBank)) {
          cardData.value[idx].limit = data.limit
          cardData.value[idx].type = data.type
          cardData.value[idx].lastTime = data.lastTime
          cardData.value[idx].lastModifyTime = getCurrentTimestamp()
        }
      })
    }

    await persistSyncedMutation()
    creditCardData.value.dialogFormVisible = false

    // 更好的成功反馈
    ElMessage({
      message: status.value === 'add'
        ? `${categoryText}添加成功！`
        : `${categoryText}信息更新成功！`,
      type: 'success',
      duration: 2000,
      showClose: true
    })
  } catch (error) {
    ElMessage.error(error?.message || '保存卡片失败，请重试')
  } finally {
    hideLoading()
  }
}

const deleteCard = (row) => {
  const categoryText = row.cardCategory === 'debit' ? '储蓄卡' : '信用卡'
  cardToDelete.value = {
    cardName: row.alias || `未命名${categoryText}`,
    bankName: row.bank || '',
    country: row.country || '',
    level: row.level || '',
    limit: isCreditCard(row) && row.limit ? `${row.limit} ${row.type}` : '',
    id: row.id
  }
  deleteDialogVisible.value = true
}

const handleMoreAction = async (command) => {
  switch (command) {
    case 'cloudSettings':
      showWebDAVConfig()
      break
    case 'securitySettings':
      showPasswordSetup.value = true
      break
    case 'tableCustom':
      openTableCustom()
      break
    case 'systemNotification':
      await enableSystemNotifications()
      break
    case 'toggleStartupReminderPopup':
      startupReminderPopupEnabled.value = !startupReminderPopupEnabled.value
      ElMessage.success(startupReminderPopupEnabled.value ? '已开启启动提醒弹窗' : '已关闭启动提醒弹窗')
      break
    case 'dataDiagnostics':
      await showDataDiagnostics()
      break
    case 'bestUsage':
      bestUsageVisible.value = true
      break
    case 'storageManagement':
      storageManagementVisible.value = true
      break
    case 'help':
      showHelp()
      break
    case 'clearData':
      confirmClearData()
      break
    case 'generateTestData':
      await generateRandomData()
      break
    case 'exportDesensitizedData':
      exportDesensitizedData()
      break
    // 移动端/小屏专属命令路由
    case 'statistics':
      showStatistics()
      break
    case 'annualFeeRemind':
      manualCheckAnnualFees()
      break
  }
}

const viewDetails = (row) => {
  currentCard.value = { ...row }
  detailsVisible.value = true
}

const showStatistics = () => {
  statisticsVisible.value = true
}

const manualCheckAnnualFees = async ({ isAuto = false } = {}) => {
  if (disposed || !localDataStore.isUnlocked) return
  const now = new Date()
  const {
    unqualified: unqualifiedCards,
    warning: warningCards,
    overdue: overdueCards
  } = getAnnualFeeReminderGroups(cardData.value, BACKUP_CONSTANTS.ANNUAL_FEE_CHECK_DAYS, now)
  const {
    bill: billReminderCards,
    repayment: repaymentReminderCards
  } = getBillingCycleReminderGroups(cardData.value, now)
  const expiryReminderCards = getCardExpiryReminderCards(cardData.value, now)
  const expiredCards = expiryReminderCards.filter(card => card.expiryStatus === CardExpiryStatus.EXPIRED)
  const soonExpiringCards = expiryReminderCards.filter(card => card.expiryStatus === CardExpiryStatus.SOON_EXPIRING)

  if (
    billReminderCards.length > 0 ||
    repaymentReminderCards.length > 0 ||
    warningCards.length > 0 ||
    overdueCards.length > 0 ||
    unqualifiedCards.length > 0 ||
    expiryReminderCards.length > 0
  ) {
    let message = '<div class="manual-check-container" style="max-height: 400px; overflow-y: auto;">'

    if (repaymentReminderCards.length > 0) {
      message += '<div style="margin-bottom: 16px;">'
      message += '<h3 class="manual-check-section-title overdue" style="margin-bottom: 8px;">还款日提醒</h3>'
      message += '<ul style="list-style-type: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 16px;">'
      repaymentReminderCards.forEach(card => {
        message += `<li class="manual-check-card-item overdue">
          <div class="manual-check-card-title">${escapeHTML(card.bank || '')} - ${escapeHTML(card.alias || '未命名卡片')}</div>
          <div class="manual-check-card-desc">${escapeHTML(card.reminder.title)}，请核对本期账单是否已还款</div>
        </li>`
      })
      message += '</ul></div>'
    }

    if (billReminderCards.length > 0) {
      message += '<div style="margin-bottom: 16px;">'
      message += '<h3 class="manual-check-section-title warning" style="margin-bottom: 8px;">账单日提醒</h3>'
      message += '<ul style="list-style-type: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 16px;">'
      billReminderCards.forEach(card => {
        message += `<li class="manual-check-card-item warning">
          <div class="manual-check-card-title">${escapeHTML(card.bank || '')} - ${escapeHTML(card.alias || '未命名卡片')}</div>
          <div class="manual-check-card-desc">${escapeHTML(card.reminder.title)}，请关注本期出账</div>
        </li>`
      })
      message += '</ul></div>'
    }

    if (unqualifiedCards.length > 0) {
      message += '<div style="margin-bottom: 16px;">'
      message += '<h3 class="manual-check-section-title unqualified" style="margin-bottom: 8px;">年费尚未达标</h3>'
      message += '<ul style="list-style-type: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 16px;">'
      unqualifiedCards.forEach(card => {
        message += `<li class="manual-check-card-item unqualified">
          <div class="manual-check-card-title">${escapeHTML(card.bank || '')} - ${escapeHTML(card.alias)}</div>
          <div class="manual-check-card-desc">距离年费收取还有 ${card.reminder.days} 天</div>
        </li>`
      })
      message += '</ul></div>'
    }

    if (warningCards.length > 0) {
      message += '<div style="margin-bottom: 16px;">'
      message += '<h3 class="manual-check-section-title warning" style="margin-bottom: 8px;">即将到期年费提醒</h3>'
      message += '<ul style="list-style-type: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 16px;">'
      warningCards.forEach(card => {
        message += `<li class="manual-check-card-item warning">
          <div class="manual-check-card-title">${escapeHTML(card.bank || '')} - ${escapeHTML(card.alias)}</div>
          <div class="manual-check-card-desc">将在 ${card.reminder.days} 天后收取年费</div>
        </li>`
      })
      message += '</ul></div>'
    }

    if (overdueCards.length > 0) {
      message += '<div>'
      message += '<h3 class="manual-check-section-title overdue" style="margin-bottom: 8px;">已过期年费提醒</h3>'
      message += '<ul style="list-style-type: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 16px;">'
      overdueCards.forEach(card => {
        message += `<li class="manual-check-card-item overdue">
          <div class="manual-check-card-title">${escapeHTML(card.bank || '')} - ${escapeHTML(card.alias)}</div>
          <div class="manual-check-card-desc">已过期 ${card.reminder.days} 天</div>
        </li>`
      })
      message += '</ul></div>'
    }

    if (expiredCards.length > 0) {
      message += '<div style="margin-bottom: 16px;">'
      message += '<h3 class="manual-check-section-title overdue" style="margin-bottom: 8px;">卡片有效期已过期</h3>'
      message += '<ul style="list-style-type: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 16px;">'
      expiredCards.forEach(card => {
        message += `<li class="manual-check-card-item overdue">
          <div class="manual-check-card-title">${escapeHTML(card.bank || '')} - ${escapeHTML(card.alias || '未命名卡片')}</div>
          <div class="manual-check-card-desc">有效期：${escapeHTML(card.valid || '--/--')}，请确认是否已换发新卡</div>
        </li>`
      })
      message += '</ul></div>'
    }

    if (soonExpiringCards.length > 0) {
      message += '<div>'
      message += '<h3 class="manual-check-section-title warning" style="margin-bottom: 8px;">6个月内到期卡片</h3>'
      message += '<ul style="list-style-type: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 16px;">'
      soonExpiringCards.forEach(card => {
        message += `<li class="manual-check-card-item warning">
          <div class="manual-check-card-title">${escapeHTML(card.bank || '')} - ${escapeHTML(card.alias || '未命名卡片')}</div>
          <div class="manual-check-card-desc">有效期：${escapeHTML(card.valid || '--/--')}，请留意银行换卡进度</div>
        </li>`
      })
      message += '</ul></div>'
    }

    message += '</div>'

    try {
      if (isAuto) {
        await ElMessageBox.confirm(
          message,
          '卡片提醒',
          {
            confirmButtonText: '知道了',
            cancelButtonText: '以后不再弹出',
            distinguishCancelAndClose: true,
            dangerouslyUseHTMLString: true,
            customClass: 'annual-fee-dialog',
            showClose: true
          }
        )
      } else {
        await ElMessageBox.alert(
          message,
          '卡片提醒',
          {
            confirmButtonText: '知道了',
            dangerouslyUseHTMLString: true,
            customClass: 'annual-fee-dialog',
            showClose: false
          }
        )
      }
    } catch (action) {
      if (isAuto && action === 'cancel') {
        disableStartupReminderPopup()
      }
    }
  } else if (!isAuto) {
    ElMessage({
      type: 'success',
      message: '太好了！目前没有需要处理的账单、还款、年费或有效期问题',
      duration: 3000
    })
  }
}

const enableSystemNotifications = async () => {
  const permission = await requestSystemNotificationPermission()
  if (permission === 'granted') {
    const sent = maybeNotifyDailyCardReminders(cardData.value, { force: true })
    ElMessage.success(sent ? '系统通知已开启，并已发送本次卡片提醒' : '系统通知已开启，目前没有待提醒事项')
  } else if (permission === 'denied') {
    ElMessage.warning('系统通知权限被拒绝，请在浏览器站点设置中重新允许通知')
  } else if (permission === 'default') {
    ElMessage.info('已取消开启系统通知，可稍后再次开启')
  } else {
    ElMessage.info('当前浏览器不支持系统通知')
  }
}

const showDataDiagnostics = async () => {
  const issues = analyzeCardDataIssues(cardData.value)
  if (issues.length === 0) {
    ElMessage.success('未发现明显数据异常')
    return
  }

  const labelMap = { error: '严重', warning: '警告', info: '提示' }
  const classMap = { error: 'overdue', warning: 'warning', info: 'unqualified' }
  const message = `
    <div class="manual-check-container" style="max-height: 460px; overflow-y: auto;">
      <div style="margin-bottom: 12px; color: var(--el-text-color-secondary);">共发现 ${issues.length} 项数据问题，建议按严重程度逐项修正。</div>
      <ul style="list-style-type: none; padding: 0; margin: 0; display: flex; flex-wrap: wrap; gap: 16px;">
        ${issues.map(item => `
          <li class="manual-check-card-item ${classMap[item.severity] || 'warning'}">
            <div class="manual-check-card-title">${labelMap[item.severity] || '提示'} · ${escapeHTML(item.title)}</div>
            <div class="manual-check-card-desc">${item.cardName ? `${escapeHTML(item.cardName)}：` : ''}${escapeHTML(item.description)}</div>
          </li>
        `).join('')}
      </ul>
    </div>
  `
  await ElMessageBox.alert(message, '数据异常检测', {
    confirmButtonText: '知道了',
    dangerouslyUseHTMLString: true,
    customClass: 'annual-fee-dialog',
    showClose: true
  })
}

const generateRandomData = async () => {
  if (!import.meta.env.DEV) return
  try {
    await ElMessageBox.confirm(
      '生成测试数据将覆盖当前所有卡片数据，是否继续？',
      '确认生成测试数据',
      {
        confirmButtonText: '确定生成',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
  } catch {
    return
  }

  const previousData = [...cardData.value]
  try {
    const { generateMockData } = await import('@/utils/mockData')
    const mockData = generateMockData(50)
    cardData.value = mockData
    cardCategoryFilter.value = 'all'
    resetSearchForm(false)
    quickSearchQuery.value = ''
    clearSelection()
    await persistSyncedMutation({ replace: true })
    ElMessage.success('成功生成 50 条银行卡测试数据（含信用卡和储蓄卡）')
  } catch (error) {
    cardData.value = previousData
    ElMessage.error(`生成测试数据失败：${error.message}`)
  }
}

// 批量操作相关函数
const handleSelectionChange = (selection) => {
  selectedRows.value = selection
}

const clearSelection = () => {
  selectedRows.value = []
  if (creditCardTableRef.value && creditCardTableRef.value.clearSelection) {
    creditCardTableRef.value.clearSelection()
  }
  if (creditCardCardListRef.value && creditCardCardListRef.value.clearSelection) {
    creditCardCardListRef.value.clearSelection()
  }
}

const toggleSelectAll = () => {
  if (viewMode.value === 'table') {
    if (creditCardTableRef.value && creditCardTableRef.value.toggleSelectAll) {
      creditCardTableRef.value.toggleSelectAll()
    }
  } else {
    if (selectedRows.value.length === tableData.value.length) {
      selectedRows.value = []
    } else {
      selectedRows.value = [...tableData.value]
    }
  }
}

const handleBatchDelete = async (rows) => {
  try {
    const idsToDelete = rows.map(row => row.id)
    const deleteIds = new Set(idsToDelete)
    cardData.value = cardData.value.filter(card => !deleteIds.has(card.id))
    await persistSyncedMutation({ deletedCardIds: idsToDelete })
    clearSelection()
    ElMessage.success(`成功删除 ${rows.length} 张卡片`)
  } catch (error) {
    ElMessage.error('批量删除失败')
  }
}

const handleBatchUpdateStatus = async ({ rows, status }) => {
  try {
    const idsToUpdate = rows.filter(isCreditCard).map(row => row.id)
    const updateIds = new Set(idsToUpdate)
    if (idsToUpdate.length === 0) {
      ElMessage.warning('请选择信用卡执行年费状态操作')
      return
    }
    cardData.value.forEach(card => {
      if (updateIds.has(card.id)) {
        if (status === '1') {
          confirmAnnualFeeQualifiedForCard(card)
        } else {
          card.isQualified = status
          card.lastModifyTime = getCurrentTimestamp()
        }
      }
    })
    await persistSyncedMutation()
    clearSelection()
    const statusText = status === '1' ? '确认本周期达标' : '标记为未达标'
    ElMessage.success(`已将 ${idsToUpdate.length} 张信用卡${statusText}`)
  } catch (error) {
    ElMessage.error('批量更新状态失败')
  }
}

const handleBatchUpdateCategory = async ({ rows, category }) => {
  try {
    const normalizedCategory = category === 'debit' ? 'debit' : 'credit'
    const idsToUpdate = rows.map(row => row.id)
    const updateIds = new Set(idsToUpdate)
    let updatedCount = 0
    cardData.value.forEach(card => {
      if (updateIds.has(card.id)) {
        card.cardCategory = normalizedCategory
        if (normalizedCategory === 'debit') {
          card.limit = null
          card.isSharedLimit = false
          card.accountBillDate = ''
          card.dueDate = ''
          card.annualFee = null
          card.isQualified = ''
          card.nextAnnualFeeCollectionTime = null
          card.lastTime = null
        }
        card.lastModifyTime = getCurrentTimestamp()
        updatedCount += 1
      }
    })
    await persistSyncedMutation()
    clearSelection()
    const label = normalizedCategory === 'debit' ? '储蓄卡' : '信用卡'
    ElMessage.success(`已将 ${updatedCount} 张卡片改为${label}`)
  } catch (error) {
    ElMessage.error('批量修改卡类别失败')
  }
}

const handleBatchUpdateAnnualFee = (rows) => {
  const creditRows = (rows || []).filter(isCreditCard)
  if (creditRows.length === 0) {
    ElMessage.warning('请先选择要更新的信用卡')
    return
  }
  batchAnnualFeeTargetIds.value = creditRows.map(row => row.id).filter(Boolean)
  resetBatchAnnualFeeForm()
  batchAnnualFeeDialogVisible.value = true
}

const handleBatchUpdateValidity = (rows) => {
  if (!rows || rows.length === 0) {
    ElMessage.warning('请先选择要更新的银行卡')
    return
  }
  batchValidityTargetIds.value = rows.map(row => row.id).filter(Boolean)
  resetBatchValidityForm()
  batchValidityDialogVisible.value = true
}

const confirmBatchAnnualFeeUpdate = async () => {
  const form = batchAnnualFeeForm.value
  const shouldUpdateNextAnnualFee = form.updateNextAnnualFee && !(form.updateStatus && form.isQualified === '3')
  const hasAnyUpdate = form.updateAnnualFee || form.updateStatus || shouldUpdateNextAnnualFee

  if (!hasAnyUpdate) {
    ElMessage.warning('请至少选择一项年费信息')
    return
  }

  if (form.updateAnnualFee) {
    const fee = Number(form.annualFee)
    if (!Number.isFinite(fee) || fee < 0) {
      ElMessage.warning('请输入有效的年费金额')
      return
    }
  }

  if (shouldUpdateNextAnnualFee && !form.nextAnnualFeeCollectionTime) {
    ElMessage.warning('请选择下次年费收取时间')
    return
  }

  const targetIds = new Set(batchAnnualFeeTargetIds.value)
  if (targetIds.size === 0) {
    ElMessage.warning('没有可更新的信用卡')
    batchAnnualFeeDialogVisible.value = false
    return
  }

  try {
    let updatedCount = 0
    const nextAnnualFeeTimestamp = shouldUpdateNextAnnualFee
      ? timestampFromDateInput(form.nextAnnualFeeCollectionTime)
      : null

    cardData.value.forEach(card => {
      if (!targetIds.has(card.id)) return

      if (form.updateAnnualFee) {
        card.annualFee = Number(form.annualFee)
      }
      if (form.updateStatus) {
        if (form.isQualified === '1' && !shouldUpdateNextAnnualFee) {
          confirmAnnualFeeQualifiedForCard(card)
        } else {
          card.isQualified = form.isQualified
        }
        if (form.isQualified === '3') {
          card.nextAnnualFeeCollectionTime = null
        }
      }
      if (shouldUpdateNextAnnualFee) {
        card.nextAnnualFeeCollectionTime = nextAnnualFeeTimestamp
      }
      card.lastModifyTime = getCurrentTimestamp()
      updatedCount += 1
    })

    if (updatedCount === 0) {
      ElMessage.warning('没有匹配到可更新的信用卡')
      batchAnnualFeeDialogVisible.value = false
      return
    }

    await persistSyncedMutation()
    batchAnnualFeeDialogVisible.value = false
    batchAnnualFeeTargetIds.value = []
    clearSelection()
    ElMessage.success(`已批量更新 ${updatedCount} 张信用卡的年费信息`)
  } catch (error) {
    ElMessage.error('批量更新年费失败：' + error.message)
  }
}

const confirmBatchValidityUpdate = async () => {
  const valid = batchValidityForm.value.valid
  if (!valid) {
    ElMessage.warning('请选择新的有效期')
    return
  }

  const targetIds = new Set(batchValidityTargetIds.value)
  if (targetIds.size === 0) {
    ElMessage.warning('没有可更新的银行卡')
    batchValidityDialogVisible.value = false
    return
  }

  try {
    let updatedCount = 0
    cardData.value.forEach(card => {
      if (!targetIds.has(card.id)) return
      card.valid = valid
      card.lastModifyTime = getCurrentTimestamp()
      updatedCount += 1
    })

    if (updatedCount === 0) {
      ElMessage.warning('没有匹配到可更新的银行卡')
      batchValidityDialogVisible.value = false
      return
    }

    await persistSyncedMutation()
    batchValidityDialogVisible.value = false
    batchValidityTargetIds.value = []
    clearSelection()
    ElMessage.success(`已批量更新 ${updatedCount} 张银行卡的有效期`)
  } catch (error) {
    ElMessage.error('批量更新有效期失败：' + error.message)
  }
}

const confirmClearData = async () => {
  try {
    await ElMessageBox.confirm(
      '此操作将清除所有银行卡数据，是否继续？',
      '警告',
      {
        confirmButtonText: '确定',
        cancelButtonText: '取消',
        type: 'warning',
      }
    )
  } catch {
    return
  }

  try {
    const deletedCardIds = cardData.value.map(card => card.id)
    cardData.value = []
    await persistSyncedMutation({ deletedCardIds, replace: true })
    clearSelection()
    ElMessage.success('所有数据已清除')
  } catch (error) {
    ElMessage.error(error?.message || '清除数据失败，请重试')
  }
}

const handleCardNumberVisibility = ({ id, isVisible }) => {
  const card = cardData.value.find(item => item.id === id)
  if (card) card.showCardNumber = isVisible
}

const handleCvvVisibility = ({ id, isVisible }) => {
  const card = cardData.value.find(item => item.id === id)
  if (card) card.showCVV = isVisible
}

const setAnnualFeeQualified = async (cardId) => {
  const card = cardData.value.find(c => c.id === cardId)
  if (card && isCreditCard(card)) {
    try {
      confirmAnnualFeeQualifiedForCard(card)
      await persistSyncedMutation()
      ElMessage.success(`已确认本周期达标，下次年费日期为 ${formatCardTimestamp(card.nextAnnualFeeCollectionTime)}`)
    } catch (error) {
      ElMessage.error(error?.message || '更新年费状态失败，请重试')
    }
  }
}

const getRowClassName = ({ row }) => {
  const reminder = isCreditCard(row)
    ? getAnnualFeeDetection(row, BACKUP_CONSTANTS.ANNUAL_FEE_CHECK_DAYS)
    : null
  const expiryStatus = getCardExpiryStatus(row.valid)
  if (reminder?.kind === AnnualFeeReminderKind.OVERDUE) {
    return 'danger-row'
  }
  if (expiryStatus === CardExpiryStatus.EXPIRED) {
    return 'danger-row'
  }
  // 如果未达标，显示警告样式（橙色）
  if (isCreditCard(row) && row.isQualified === '2') {
    return 'warning-row'
  }
  if (reminder?.kind === AnnualFeeReminderKind.WARNING || expiryStatus === CardExpiryStatus.SOON_EXPIRING) {
    return 'reminder-row'
  }

  return ''
}

const handleDialogCancel = () => {
  creditCardData.value.dialogFormVisible = false
  creditCardData.value.data = {}
}

watch(helpPage, instance => { instance?.showHelp() })
const showHelp = () => {
  helpRequested.value = true
  helpPage.value?.showHelp()
}

watch(webDAVConfig, instance => { instance?.showDialog() })
const showWebDAVConfig = () => {
  webDAVRequested.value = true
  webDAVConfig.value?.showDialog()
}

const handleWebDAVConfigSaved = async () => {
  try {
    await webdavSyncService.start(cardData.value, applySyncedCards, handleSyncStatusChanged, handleSyncHistoryChanged)
    if (disposed || !localDataStore.isUnlocked) return
  } catch (error) {
    syncStatus.value = {
      ...syncStatus.value,
      message: `云同步设置已保存，但启动同步失败：${error.message}`,
      type: 'warning',
      pending: true,
      isSyncing: false
    }
  }
}

// 显示数据迁移报告
const showMigrationReport = async (migrationInfo) => {
  if (disposed || !localDataStore.isUnlocked) return
  if (!migrationInfo) return

  const isTestEnv = isDev

  // 如果没有迁移，只在测试环境下提示
  if (!migrationInfo.migrated) {
    if (isTestEnv) {
      ElMessage({
        type: 'success',
        message: '✅ 数据已经是最新状态，无需处理',
        duration: 3000,
        showClose: true
      })
    }
    return
  }

  // 有迁移，显示详细弹窗
  const summary = migrationInfo.summary
  const details = migrationInfo.details || []
  const hasErrors = (summary?.errors || 0) > 0

  // 成功迁移属于后台兼容升级，不用打断用户；只有失败时才需要弹窗处理。
  if (!hasErrors) {
    if (isTestEnv) {
      ElMessage({
        type: 'success',
        message: `数据已自动整理完成，共处理 ${summary?.success || 0} 张卡片`,
        duration: 3000,
        showClose: true
      })
    }
    return
  }

  // 构建详细的HTML内容
  let htmlContent = '<div style="max-height: 70vh; overflow-y: auto;">'

  // 概览部分
  htmlContent += '<div style="margin-bottom: 20px; padding: 15px; background: #f0f9ff; border-radius: 8px; border-left: 4px solid #3b82f6;">'
  htmlContent += '<h3 style="margin: 0 0 10px 0; color: #1e40af;">📊 整理结果</h3>'
  htmlContent += `<p style="margin: 5px 0;"><strong>总卡片数:</strong> ${summary.total}</p>`
  htmlContent += `<p style="margin: 5px 0;"><strong>需要整理:</strong> ${summary.migrated}</p>`
  htmlContent += `<p style="margin: 5px 0;"><strong>已整理:</strong> <span style="color: #16a34a;">${summary.success}</span></p>`

  if (summary.errors > 0) {
    htmlContent += `<p style="margin: 5px 0;"><strong>失败数量:</strong> <span style="color: #dc2626;">${summary.errors}</span></p>`
  }
  htmlContent += '</div>'

  // 失败的卡片
  if (summary.errors > 0 && summary.errorDetails && summary.errorDetails.length > 0) {
    htmlContent += '<div style="margin-bottom: 20px;">'
    htmlContent += '<h3 style="color: #dc2626; margin-bottom: 10px;">❌ 未能整理的卡片</h3>'

    summary.errorDetails.forEach((error, index) => {
      htmlContent += '<div style="margin-bottom: 10px; padding: 12px; background: #fef2f2; border-radius: 6px; border-left: 4px solid #dc2626;">'
      htmlContent += `<p style="margin: 0 0 5px 0; font-weight: bold;">卡片 #${index + 1}</p>`
      htmlContent += `<p style="margin: 0; color: #666;">第 ${error.index + 1} 条卡片记录</p>`
      if (error.cardId) {
        htmlContent += `<p style="margin: 5px 0 0 0; color: #666;">卡片编号: ${escapeHTML(error.cardId)}</p>`
      }
      htmlContent += `<p style="margin: 5px 0 0 0; color: #dc2626;">原因: ${escapeHTML(error.message)}</p>`
      htmlContent += '</div>'
    })
    htmlContent += '</div>'
  }

  // 成功迁移的卡片详情（仅测试环境显示）
  if (isTestEnv && details.length > 0) {
    htmlContent += '<div style="margin-bottom: 20px;">'
    htmlContent += '<h3 style="color: #16a34a; margin-bottom: 10px;">✅ 已整理的卡片详情</h3>'
    htmlContent += '<p style="color: #666; font-size: 12px; margin-bottom: 10px;">以下列出本次整理的详细信息</p>'

    details.forEach((detail, idx) => {
      const cardInfo = detail.cardInfo
      const changes = detail.changes

      htmlContent += '<div style="margin-bottom: 15px; padding: 12px; background: #f0fdf4; border-radius: 6px; border-left: 4px solid #16a34a;">'
      htmlContent += `<h4 style="margin: 0 0 10px 0; color: #15803d;">卡片 #${idx + 1}</h4>`

      // 卡片基本信息
      htmlContent += '<div style="margin-bottom: 10px; padding: 8px; background: white; border-radius: 4px;">'
      if (cardInfo.bank) {
        htmlContent += `<p style="margin: 3px 0; font-size: 13px;"><strong>银行:</strong> ${escapeHTML(cardInfo.bank)}</p>`
      }
      if (cardInfo.alias) {
        htmlContent += `<p style="margin: 3px 0; font-size: 13px;"><strong>别名:</strong> ${escapeHTML(cardInfo.alias)}</p>`
      }
      if (cardInfo.cardNumber) {
        const masked = cardInfo.cardNumber.slice(0, 4) + ' **** **** ' + cardInfo.cardNumber.slice(-4)
        htmlContent += `<p style="margin: 3px 0; font-size: 13px;"><strong>卡号:</strong> ${escapeHTML(masked)}</p>`
      }
      htmlContent += '</div>'

      // 字段变更详情
      htmlContent += '<div style="margin-top: 10px;">'
      htmlContent += `<p style="margin: 0 0 8px 0; font-weight: bold; color: #15803d;">更新内容 (${changes.length}项):</p>`

      changes.forEach((change, changeIdx) => {
        htmlContent += '<div style="margin-bottom: 8px; padding: 8px; background: #fefce8; border-radius: 4px; font-size: 12px;">'
        htmlContent += `<p style="margin: 0 0 4px 0;"><strong>信息项:</strong> <code style="background: #fef9c3; padding: 2px 6px; border-radius: 3px;">${escapeHTML(change.field)}</code></p>`

        // 显示旧值
        if (change.oldValue === undefined) {
          htmlContent += '<p style="margin: 4px 0; color: #666;">原内容: <span style="color: #999; font-style: italic;">空</span></p>'
        } else {
          htmlContent += `<p style="margin: 4px 0; color: #666;">原内容: <code>${escapeHTML(JSON.stringify(change.oldValue))}</code></p>`
        }

        // 显示新值
        if (change.newValue === undefined) {
          htmlContent += '<p style="margin: 4px 0; color: #666;">新内容: <span style="color: #999; font-style: italic;">已删除</span></p>'
        } else {
          htmlContent += `<p style="margin: 4px 0; color: #16a34a;">新内容: <code>${escapeHTML(JSON.stringify(change.newValue))}</code></p>`
        }

        htmlContent += `<p style="margin: 4px 0 0 0; color: #854d0e; font-style: italic;">原因: ${escapeHTML(change.reason)}</p>`
        htmlContent += '</div>'
      })
      htmlContent += '</div>'
      htmlContent += '</div>'
    })
    htmlContent += '</div>'
  } else if (details.length > 0) {
    // 生产环境只显示简要信息
    htmlContent += '<div style="margin-bottom: 20px;">'
    htmlContent += '<h3 style="color: #16a34a; margin-bottom: 10px;">✅ 已整理的卡片</h3>'

    details.forEach((detail, idx) => {
      const cardInfo = detail.cardInfo
      const changes = detail.changes

      htmlContent += '<div style="margin-bottom: 10px; padding: 10px; background: #f0fdf4; border-radius: 6px;">'
      htmlContent += `<p style="margin: 0; font-weight: bold;">卡片 #${idx + 1}</p>`
      if (cardInfo.bank) {
        htmlContent += `<p style="margin: 5px 0 0 0; font-size: 13px; color: #666;">${escapeHTML(cardInfo.bank)}`
        if (cardInfo.alias) htmlContent += ` - ${escapeHTML(cardInfo.alias)}`
        htmlContent += '</p>'
      }
      htmlContent += `<p style="margin: 5px 0 0 0; font-size: 13px; color: #16a34a;">${changes.length} 项内容已更新</p>`
      htmlContent += '</div>'
    })
    htmlContent += '</div>'
  }

  htmlContent += '</div>'

  // 显示弹窗
  try {
    await ElMessageBox.alert(
      htmlContent,
      '数据已整理完成',
      {
        confirmButtonText: '我知道了',
        dangerouslyUseHTMLString: true,
        customClass: 'migration-report-dialog',
        showClose: true,
        closeOnClickModal: false,
        closeOnPressEscape: false,
        distinguishCancelAndClose: true
      }
    )
  } catch (error) {
    // 用户关闭弹窗，无需额外处理
  }
}

// 键盘快捷键配置
const shortcuts = {
  'ctrl+n': addCard,
  ...(isDev ? { 'ctrl+shift+n': generateRandomData } : {}),
  'ctrl+h': showHelp,
  'ctrl+t': () => showTableCustomDialog.value = true,
  'ctrl+s': showStatistics,
  'ctrl+shift+c': confirmClearData,
  'ctrl+shift+w': showWebDAVConfig,
  'f1': showHelp,
  'escape': () => {
    // 关闭所有弹窗
    creditCardData.value.dialogFormVisible = false
    deleteDialogVisible.value = false
    showTableCustomDialog.value = false
    detailsVisible.value = false
    statisticsVisible.value = false
  }
}

// 初始化快捷键
useKeyboardShortcuts(shortcuts)

watch(
  () => [batchAnnualFeeForm.value.updateStatus, batchAnnualFeeForm.value.isQualified],
  ([updateStatus, isQualified]) => {
    if (updateStatus && isQualified === '3') {
      batchAnnualFeeForm.value.updateNextAnnualFee = false
      batchAnnualFeeForm.value.nextAnnualFeeCollectionTime = ''
    }
  }
)

onUnmounted(() => {
  disposed = true
  closeAllDialogsForLock()
  cardData.value = []
  selectedRows.value = []
  currentCard.value = {}
  creditCardData.value.data = {}
  syncHistory.value = []
  if (syncCountdownTimer) {
    clearInterval(syncCountdownTimer)
  }
  webdavSyncService.stop()
})

// 安全功能状态
const showPasswordSetup = ref(false)

// 自动锁定功能
const { isLocked, remainingTime, hasPassword, unlockApp, lockApp, initAfterPasswordSet, updateActivity, resetLockTimer } = useAutoLock()
provide('autoLock', { isLocked, remainingTime, hasPassword, unlockApp, lockApp, initAfterPasswordSet, updateActivity, resetLockTimer })

// 密码设置完成
const handlePasswordSet = () => {
  initAfterPasswordSet()
}

const closeAllDialogsForLock = () => {
  creditCardData.value.dialogFormVisible = false
  deleteDialogVisible.value = false
  settleAnnualFeeConfirm(null)
  showTableCustomDialog.value = false
  detailsVisible.value = false
  statisticsVisible.value = false
  bestUsageVisible.value = false
  storageManagementVisible.value = false
  showSyncHistoryDialog.value = false
  batchAnnualFeeDialogVisible.value = false
  batchValidityDialogVisible.value = false
  showPasswordSetup.value = false

  helpPage.value?.hideHelp?.()
  webDAVConfig.value?.closeDialog?.()
}

// 手动锁定应用
const handleLockApp = () => {
  lockApp()
  closeAllDialogsForLock()
}

// 监听锁定状态
watch(() => isLocked.value, (locked) => {
  if (locked) {
    closeAllDialogsForLock()
    }
})

/**
 * 🔧 开发测试：导出脱敏数据
 * 将卡号、有效期、CVV随机化处理后复制到剪贴板
 */
const exportDesensitizedData = async () => {
  try {
    if (cardData.value.length === 0) {
      ElMessage.warning('没有数据可导出')
      return
    }

    // 生成随机卡号（16位数字）
    const generateRandomCardNumber = () => {
      const groups = []
      for (let i = 0; i < 4; i++) {
        groups.push(Math.floor(1000 + Math.random() * 9000).toString())
      }
      return groups.join(' ')
    }

    // 生成随机有效期（MM/YY格式，未来1-5年）
    const generateRandomValid = () => {
      const month = String(Math.floor(1 + Math.random() * 12)).padStart(2, '0')
      const year = String(new Date().getFullYear() % 100 + Math.floor(1 + Math.random() * 5)).padStart(2, '0')
      return `${month}/${year}`
    }

    // 生成随机CVV（3位数字）
    const generateRandomCVV = () => {
      return String(Math.floor(100 + Math.random() * 900))
    }

    // 处理数据，脱敏敏感字段并移除卡片图片
    const desensitizedData = cardData.value.map(card => ({
      ...card,
      cardNumber: generateRandomCardNumber(),  // 随机卡号
      valid: generateRandomValid(),            // 随机有效期
      cvv: generateRandomCVV(),                // 随机CVV
      cardImages: []
    }))

    // 构建导出数据
    const exportPayload = {
      version: '1.2.0',
      timestamp: new Date().toISOString().slice(0, 19).replace('T', ' '),
      totalCards: desensitizedData.length,
      note: '⚠️ 此数据已脱敏处理：卡号、有效期、CVV已随机化，已移除卡片图片',
      cards: desensitizedData
    }

    const jsonStr = JSON.stringify(exportPayload, null, 2)

    // 复制到剪贴板
    if (!navigator.clipboard?.writeText) {
      throw new Error('当前环境不支持剪贴板 API')
    }
    await navigator.clipboard.writeText(jsonStr)

    ElMessage.success(`已复制 ${desensitizedData.length} 张卡片的脱敏数据到剪贴板`)
  } catch (error) {
    console.error('导出脱敏数据失败:', error)
    ElMessage.error('复制失败，请手动复制')
  }
}


</script>

<style lang="scss">
@use './styles/app.scss';
@use './styles/responsive.scss';

// 全局弹窗样式
.el-message-box.annual-fee-dialog {
  --el-messagebox-width: 720px;
  width: 720px !important;
  max-width: 95vw !important;

  .el-message-box__message {
    flex: 1;
    width: 100%;
  }
}

// 删除确认框特殊样式
.delete-confirm-dialog {
  width: auto !important;
  min-width: 420px !important;

  .el-message-box__header {
    display: none !important;
  }

  .el-message-box__content {
    padding: 20px !important;
  }

  .el-message-box__btns {
    border-top: 1px solid #ebeef5;
    padding: 12px 20px !important;
    display: flex !important;
    justify-content: center !important;
    gap: 12px !important;

    button {
      margin-left: 0 !important;
      min-width: 100px !important;
    }

    .el-button--primary {
      background-color: #f56c6c !important;
      border-color: #f56c6c !important;

      &:hover {
        background-color: #f78989 !important;
        border-color: #f78989 !important;
      }
    }
  }
}

.batch-update-form {
  display: flex;
  flex-direction: column;
  gap: 16px;

  .el-alert {
    margin-bottom: 2px;
  }

  .batch-field-row {
    display: flex;
    width: 100%;
    align-items: center;
    gap: 12px;
  }

  .batch-field-column {
    display: flex;
    flex-direction: column;
    gap: 8px;
  }

  .batch-input-number {
    width: 100%;
  }
}

/* 主题与安全集成顶栏胶囊舱样式 */
.theme-toggle-container {
  display: flex;
  align-items: center;
  margin-top: 12px;
  justify-content: center;
  padding: 4px 8px;
  border-radius: 30px;
  transition: all 0.3s cubic-bezier(0.25, 0.8, 0.25, 1);

  /* 默认亮色模式：洁白轻透太空舱质感 */
  background: rgba(255, 255, 255, 0.88) !important;
  border: 1px solid rgba(86, 114, 190, 0.22) !important;
  box-shadow: 0 4px 16px rgba(86, 114, 190, 0.08), inset 0 1px 0 rgba(255, 255, 255, 0.7) !important;

  @media (min-width: 768px) {
    margin-top: 0;
    margin-left: 16px;
  }
}

/* 顶栏控制按钮-主题切换 */
.theme-toggle-btn {
  width: 32px !important;
  height: 32px !important;
  padding: 0 !important;
  display: inline-flex !important;
  align-items: center !important;
  justify-content: center !important;
  transition: all 0.25s cubic-bezier(0.25, 0.8, 0.25, 1) !important;
  border: none !important;
  background-color: rgba(0, 168, 180, 0.12) !important;
  color: #007780 !important;
  box-shadow: 0 2px 6px rgba(0, 0, 0, 0.05) !important;
  cursor: pointer !important;

  .el-icon {
    font-size: 14px !important;
  }

  &:hover {
    background-color: #007780 !important;
    color: #ffffff !important;
    transform: translateY(-1px) scale(1.05) !important;
    box-shadow: 0 4px 12px rgba(0, 168, 180, 0.3) !important;
  }
}



@media (max-width: 768px) {
  .theme-toggle-btn {
    width: 28px !important;
    height: 28px !important;

    .el-icon {
      font-size: 12px !important;
    }
  }
}

.button-container {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr) auto;
  align-items: center;
  gap: 10px 14px;
  position: relative;
}

.toolbar-actions {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  min-width: 0;
  justify-self: center;
}

.view-mode-selector {
  justify-self: start;
}

.theme-toggle-container {
  justify-self: end;
}

.button-group {
  min-width: 0;
}

.more-actions {
  flex: 0 0 auto;
}

.sync-status-bar {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  max-width: 860px;
  padding: 0;
  line-height: 1;

  .sync-status-pill {
    display: inline-flex;
    align-items: center;
    gap: 10px;
    max-width: min(720px, 58vw);
    min-width: 0;
    padding: 5px 12px;
    border: 1px solid rgba(64, 158, 255, 0.28);
    border-radius: 999px;
    background: rgba(64, 158, 255, 0.08);
    color: var(--el-color-primary);
    overflow: hidden;
    white-space: nowrap;
  }

  .sync-state {
    flex: 0 0 auto;
    font-size: 13px;
    font-weight: 700;
  }

  .sync-meta {
    min-width: 0;
    overflow: hidden;
    text-overflow: ellipsis;
    font-size: 12px;
    color: var(--el-text-color-secondary);
  }

  .sync-status-pill.is-success {
    background: rgba(103, 194, 58, 0.10);
    border-color: rgba(103, 194, 58, 0.32);
    color: var(--el-color-success);
  }

  .sync-status-pill.is-warning {
    background: rgba(230, 162, 60, 0.10);
    border-color: rgba(230, 162, 60, 0.34);
    color: var(--el-color-warning);
  }

  .sync-status-pill.is-danger {
    background: rgba(245, 108, 108, 0.10);
    border-color: rgba(245, 108, 108, 0.34);
    color: var(--el-color-danger);
  }

  .el-button {
    flex: 0 0 auto;
  }
}

@media (max-width: 1200px) {
  .button-container {
    grid-template-columns: 1fr;
  }

  .toolbar-actions,
  .view-mode-selector,
  .theme-toggle-container {
    justify-content: center;
    justify-self: center;
    margin-left: 0;
  }
}

@media (max-width: 900px) {
  .sync-status-bar {
    max-width: 100%;

    .sync-status-pill {
      max-width: calc(100vw - 170px);
    }
  }

  .toolbar-actions {
    flex-wrap: wrap;
  }
}

html.dark .sync-status-bar {
  .sync-status-pill {
    background: rgba(0, 242, 254, 0.08);
    border-color: rgba(0, 242, 254, 0.24);
    color: rgba(114, 236, 255, 0.92);
  }

  .sync-status-pill.is-success {
    background: rgba(103, 194, 58, 0.10);
    border-color: rgba(103, 194, 58, 0.26);
    color: rgba(149, 221, 119, 0.94);
  }

  .sync-status-pill.is-warning {
    background: rgba(230, 162, 60, 0.10);
    border-color: rgba(230, 162, 60, 0.28);
    color: rgba(239, 190, 104, 0.94);
  }

  .sync-status-pill.is-danger {
    background: rgba(245, 108, 108, 0.10);
    border-color: rgba(245, 108, 108, 0.28);
    color: rgba(248, 139, 139, 0.94);
  }

  .sync-meta {
    color: rgba(226, 232, 240, 0.72);
  }
}

.main-more-dropdown .el-dropdown-menu__item {
  display: flex;
  align-items: center;
  gap: 6px;
}

.main-more-dropdown .danger-dropdown-item {
  color: var(--el-color-danger);
}

/* 迁移报告弹窗样式 */
.migration-report-dialog {
  max-width: 900px;

  .el-message-box__header {
    padding: 20px 20px 15px;
  }

  .el-message-box__title {
    font-size: 20px;
    font-weight: 600;
  }

  .el-message-box__content {
    padding: 10px 20px;
    max-height: calc(80vh - 120px);
    overflow-y: auto;
  }

  code {
    background: #f1f5f9;
    padding: 2px 6px;
    border-radius: 3px;
    font-family: 'Courier New', monospace;
    font-size: 12px;
  }
}
</style>
