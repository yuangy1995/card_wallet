<template>
  <div class="wallet-stats-dashboard" v-loading="loading" element-loading-text="正在分析数据...">
    <template v-if="isReady">
      <!-- 顶部筛选与快捷导出栏 -->
      <div class="stats-topbar">
        <div class="stats-segmented" role="tablist" aria-label="统计维度筛选">
          <button
            type="button"
            role="tab"
            class="segment-btn"
            :class="{ 'is-active': selectedCategory === 'all' }"
            :aria-selected="selectedCategory === 'all'"
            @click="selectedCategory = 'all'"
          >
            <el-icon><Grid /></el-icon>
            <span>全部卡片</span>
            <span class="segment-badge">{{ props.cardData.length }}</span>
          </button>
          <button
            type="button"
            role="tab"
            class="segment-btn"
            :class="{ 'is-active': selectedCategory === 'credit' }"
            :aria-selected="selectedCategory === 'credit'"
            @click="selectedCategory = 'credit'"
          >
            <el-icon><CreditCard /></el-icon>
            <span>仅信用卡</span>
            <span class="segment-badge">{{ creditCountAll }}</span>
          </button>
          <button
            type="button"
            role="tab"
            class="segment-btn"
            :class="{ 'is-active': selectedCategory === 'debit' }"
            :aria-selected="selectedCategory === 'debit'"
            @click="selectedCategory = 'debit'"
          >
            <el-icon><Wallet /></el-icon>
            <span>仅储蓄卡</span>
            <span class="segment-badge">{{ debitCountAll }}</span>
          </button>
        </div>

        <div class="stats-topbar-right">
          <div class="scope-summary">
            <span>{{ totalBanks }} 家银行</span>
            <span class="scope-dot">·</span>
            <span>{{ totalCountries }} 个地区</span>
            <span class="scope-dot">·</span>
            <span>{{ totalCurrencies }} 种币种</span>
          </div>
          <el-button
            type="primary"
            size="small"
            class="export-btn"
            :disabled="detailedStats.length === 0"
            @click="exportData"
          >
            <el-icon><Download /></el-icon>
            <span>导出 CSV</span>
          </el-button>
        </div>
      </div>

      <!-- 空数据兜底 -->
      <div v-if="totalCards === 0" class="stats-empty-canvas">
        <el-icon class="empty-canvas-icon"><DataAnalysis /></el-icon>
        <div class="empty-canvas-title">当前筛选维度暂无卡片数据</div>
        <div class="empty-canvas-sub">可切换上方「全部卡片」或新增卡片后查看统计分析</div>
      </div>

      <template v-else>
        <!-- 第一层：4 列精致 KPI 指标带 -->
        <section class="stats-kpi-grid" aria-label="核心指标概览">
          <div class="kpi-card kpi-total">
            <div class="kpi-top">
              <span class="kpi-label">银行卡总数</span>
              <span class="kpi-icon-badge tone-primary">
                <el-icon><Collection /></el-icon>
              </span>
            </div>
            <div class="kpi-value">{{ totalCards }}</div>
            <div class="kpi-meta">
              <div class="kpi-ratio-bar" aria-hidden="true">
                <span class="ratio-credit" :style="{ width: creditRatio + '%' }"></span>
                <span class="ratio-debit" :style="{ width: debitRatio + '%' }"></span>
              </div>
              <span class="kpi-sub">信用 {{ creditRatio }}% · 储蓄 {{ debitRatio }}%</span>
            </div>
          </div>

          <div class="kpi-card kpi-credit">
            <div class="kpi-top">
              <span class="kpi-label">信用卡</span>
              <span class="kpi-icon-badge tone-cyan">
                <el-icon><CreditCard /></el-icon>
              </span>
            </div>
            <div class="kpi-value">{{ creditCardCount }}</div>
            <div class="kpi-meta">
              <span class="kpi-sub">
                {{ creditCardCount > 0 ? `${Object.keys(currencyTotals).length} 种额度币种 · ${sharedLimitStats.length} 组共享` : '当前筛选无信用卡' }}
              </span>
            </div>
          </div>

          <div class="kpi-card kpi-debit">
            <div class="kpi-top">
              <span class="kpi-label">储蓄卡</span>
              <span class="kpi-icon-badge tone-amber">
                <el-icon><Wallet /></el-icon>
              </span>
            </div>
            <div class="kpi-value">{{ debitCardCount }}</div>
            <div class="kpi-meta">
              <span class="kpi-sub">
                {{ debitCardCount > 0 ? `${debitCountryCount} 地区 · ${debitBankCount} 银行 · ${debitCurrencyCount} 币种` : '当前筛选无储蓄卡' }}
              </span>
            </div>
          </div>

          <div class="kpi-card kpi-banks">
            <div class="kpi-top">
              <span class="kpi-label">发卡银行</span>
              <span class="kpi-icon-badge tone-indigo">
                <el-icon><OfficeBuilding /></el-icon>
              </span>
            </div>
            <div class="kpi-value">{{ totalBanks }}</div>
            <div class="kpi-meta">
              <span class="kpi-sub">覆盖 {{ totalCountries }} 个国家/地区 · {{ totalCurrencies }} 币种</span>
            </div>
          </div>
        </section>

        <!-- 第二层：核心资产与风险健康双栏 Bento -->
        <section class="stats-hero-bento" :class="{ 'is-single': !hasHeroRightPanel }">
          <!-- 左栏：信用卡总额度汇总 或 储蓄卡分布概览 -->
          <div v-if="creditCardCount > 0" class="stats-panel hero-main-panel">
            <div class="panel-header is-collapsible" @click="collapsedPanels.creditTotals = !collapsedPanels.creditTotals">
              <div class="panel-title-wrap">
                <span class="panel-icon tone-primary"><el-icon><Coin /></el-icon></span>
                <div>
                  <h4 class="panel-title">信用卡总额度汇总</h4>
                  <p class="panel-desc">按币种自动去重合并共享额度</p>
                </div>
              </div>
              <div class="panel-actions">
                <span class="count-pill">{{ currencyTotalEntries.length }} 种币种</span>
                <el-icon class="fold-arrow" :class="{ 'is-collapsed': collapsedPanels.creditTotals }"><ArrowDown /></el-icon>
              </div>
            </div>

            <div v-show="!collapsedPanels.creditTotals" class="panel-body">
              <div class="currency-grid">
                <div v-for="item in currencyTotalEntries" :key="item.currency" class="currency-tile">
                  <div class="currency-tile-top">
                    <span class="currency-code">{{ item.currency }}</span>
                    <span class="currency-share">{{ item.cardCount }} 张</span>
                  </div>
                  <div class="currency-tile-amount">{{ formatCurrency(item.amount, item.currency) }}</div>
                </div>
              </div>

              <div v-if="debitCardCount > 0 && selectedCategory === 'all'" class="debit-inline-strip">
                <span class="strip-label">
                  <el-icon><Wallet /></el-icon>
                  储蓄卡覆盖
                </span>
                <div class="strip-chips">
                  <span><strong>{{ debitCountryCount }}</strong> 地区</span>
                  <span><strong>{{ debitBankCount }}</strong> 银行</span>
                  <span><strong>{{ debitCurrencyCount }}</strong> 币种</span>
                </div>
              </div>
            </div>
          </div>

          <div v-else-if="debitCardCount > 0" class="stats-panel hero-main-panel">
            <div class="panel-header is-collapsible" @click="collapsedPanels.debitDistribution = !collapsedPanels.debitDistribution">
              <div class="panel-title-wrap">
                <span class="panel-icon tone-amber"><el-icon><Wallet /></el-icon></span>
                <div>
                  <h4 class="panel-title">储蓄卡分布概览</h4>
                  <p class="panel-desc">储蓄卡不参与信用额度与年费统计</p>
                </div>
              </div>
              <div class="panel-actions">
                <el-icon class="fold-arrow" :class="{ 'is-collapsed': collapsedPanels.debitDistribution }"><ArrowDown /></el-icon>
              </div>
            </div>
            <div v-show="!collapsedPanels.debitDistribution" class="panel-body">
              <div class="debit-metrics-grid">
                <div class="debit-metric-tile">
                  <span class="metric-label">覆盖国家/地区</span>
                  <strong class="metric-num">{{ debitCountryCount }}</strong>
                </div>
                <div class="debit-metric-tile">
                  <span class="metric-label">发卡银行</span>
                  <strong class="metric-num">{{ debitBankCount }}</strong>
                </div>
                <div class="debit-metric-tile">
                  <span class="metric-label">账户币种</span>
                  <strong class="metric-num">{{ debitCurrencyCount }}</strong>
                </div>
              </div>
            </div>
          </div>

          <!-- 右栏：卡片健康状态（有效期 + 年费状态） -->
          <div v-if="hasHeroRightPanel" class="stats-panel hero-health-panel">
            <div class="panel-header">
              <div class="panel-title-wrap">
                <span class="panel-icon tone-emerald"><el-icon><CircleCheck /></el-icon></span>
                <div>
                  <h4 class="panel-title">卡片状态健康度</h4>
                  <p class="panel-desc">有效期追踪与年费达标情况</p>
                </div>
              </div>
            </div>

            <div class="panel-body health-stack">
              <!-- 有效期健康 -->
              <div v-if="hasExpiryStats" class="health-block">
                <div class="health-block-head">
                  <span class="health-block-title">有效期状态</span>
                  <span class="health-block-total">共 {{ expiryTotal }} 张已填有效期</span>
                </div>
                <div class="health-progress-track" aria-hidden="true">
                  <span
                    v-if="expiryStats.expiredCards > 0"
                    class="track-seg is-danger"
                    :style="{ width: expiryPercent(expiryStats.expiredCards) + '%' }"
                  ></span>
                  <span
                    v-if="expiryStats.soonExpiring > 0"
                    class="track-seg is-warning"
                    :style="{ width: expiryPercent(expiryStats.soonExpiring) + '%' }"
                  ></span>
                  <span
                    v-if="expiryStats.normalCards > 0"
                    class="track-seg is-success"
                    :style="{ width: expiryPercent(expiryStats.normalCards) + '%' }"
                  ></span>
                </div>
                <div class="expiry-chips">
                  <div class="expiry-chip is-danger" :class="{ 'is-muted': expiryStats.expiredCards === 0 }">
                    <el-icon><WarningFilled /></el-icon>
                    <span class="chip-label">已过期</span>
                    <strong class="chip-num">{{ expiryStats.expiredCards }}</strong>
                  </div>
                  <div class="expiry-chip is-warning" :class="{ 'is-muted': expiryStats.soonExpiring === 0 }">
                    <el-icon><Clock /></el-icon>
                    <span class="chip-label">6个月内</span>
                    <strong class="chip-num">{{ expiryStats.soonExpiring }}</strong>
                  </div>
                  <div class="expiry-chip is-success">
                    <el-icon><Check /></el-icon>
                    <span class="chip-label">状态正常</span>
                    <strong class="chip-num">{{ expiryStats.normalCards }}</strong>
                  </div>
                </div>
              </div>

              <!-- 年费状态分布 -->
              <div v-if="creditCardCount > 0" class="health-block">
                <div class="health-block-head">
                  <span class="health-block-title">年费达标状态</span>
                  <span class="health-block-total">{{ creditCardCount }} 张信用卡</span>
                </div>
                <div class="annual-status-grid">
                  <div class="status-pill is-normal">
                    <span class="pill-dot"></span>
                    <span class="pill-label">已达标</span>
                    <strong class="pill-val">{{ annualFeeStats.qualified }}</strong>
                  </div>
                  <div class="status-pill is-warning">
                    <span class="pill-dot"></span>
                    <span class="pill-label">未达标</span>
                    <strong class="pill-val">{{ annualFeeStats.unqualified }}</strong>
                  </div>
                  <div class="status-pill is-danger">
                    <span class="pill-dot"></span>
                    <span class="pill-label">即将到期</span>
                    <strong class="pill-val">{{ annualFeeStats.warning }}</strong>
                  </div>
                  <div class="status-pill is-success">
                    <span class="pill-dot"></span>
                    <span class="pill-label">终身免费</span>
                    <strong class="pill-val">{{ annualFeeStats.lifetime }}</strong>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </section>

        <!-- 第三层：分布可视化双栏（Donut 环形图 + 联动排行榜） -->
        <section class="stats-charts-grid">
          <div class="stats-panel chart-panel">
            <div class="panel-header is-collapsible" @click="toggleBankChart">
              <div class="panel-title-wrap">
                <span class="panel-icon tone-indigo"><el-icon><OfficeBuilding /></el-icon></span>
                <div>
                  <h4 class="panel-title">发卡银行分布</h4>
                  <p class="panel-desc">共 {{ bankDistribution.length }} 家银行</p>
                </div>
              </div>
              <div class="panel-actions">
                <span class="fold-text">{{ collapsedPanels.bankChart ? '展开' : '收起' }}</span>
                <el-icon class="fold-arrow" :class="{ 'is-collapsed': collapsedPanels.bankChart }"><ArrowDown /></el-icon>
              </div>
            </div>

            <div v-show="!collapsedPanels.bankChart" class="panel-body chart-split-body">
              <div ref="bankChart" class="donut-canvas"></div>
              <div class="chart-legend-list">
                <div
                  v-for="(item, idx) in bankLegendItems"
                  :key="item.name"
                  class="legend-row"
                  @mouseenter="highlightChart('bank', item.name)"
                  @mouseleave="downplayChart('bank', item.name)"
                >
                  <span class="legend-dot" :style="{ backgroundColor: chartColor(idx) }"></span>
                  <WalletBrandMark v-if="!item.isOther" :bank="item.name" class="legend-brand-mark" />
                  <span class="legend-name" :title="item.name">{{ item.name }}</span>
                  <span class="legend-count">{{ item.value }} 张</span>
                  <span class="legend-pct">{{ item.percentage }}%</span>
                </div>
              </div>
            </div>
          </div>

          <div class="stats-panel chart-panel">
            <div class="panel-header is-collapsible" @click="toggleCountryChart">
              <div class="panel-title-wrap">
                <span class="panel-icon tone-cyan"><el-icon><Location /></el-icon></span>
                <div>
                  <h4 class="panel-title">国家 / 地区分布</h4>
                  <p class="panel-desc">共 {{ countryDistribution.length }} 个地区</p>
                </div>
              </div>
              <div class="panel-actions">
                <span class="fold-text">{{ collapsedPanels.countryChart ? '展开' : '收起' }}</span>
                <el-icon class="fold-arrow" :class="{ 'is-collapsed': collapsedPanels.countryChart }"><ArrowDown /></el-icon>
              </div>
            </div>

            <div v-show="!collapsedPanels.countryChart" class="panel-body chart-split-body">
              <div ref="countryChart" class="donut-canvas"></div>
              <div class="chart-legend-list">
                <div
                  v-for="(item, idx) in countryLegendItems"
                  :key="item.name"
                  class="legend-row"
                  @mouseenter="highlightChart('country', item.name)"
                  @mouseleave="downplayChart('country', item.name)"
                >
                  <span class="legend-dot" :style="{ backgroundColor: chartColor(idx) }"></span>
                  <span class="legend-name" :title="item.name">{{ item.name }}</span>
                  <span class="legend-count">{{ item.value }} 张</span>
                  <span class="legend-pct">{{ item.percentage }}%</span>
                </div>
              </div>
            </div>
          </div>
        </section>

        <!-- 第四层：信用卡深度分析三栏 Bento -->
        <section v-if="creditCardCount > 0" class="stats-insights-grid">
          <!-- 卡片等级分布 -->
          <div class="stats-panel insight-panel">
            <div class="panel-header">
              <div class="panel-title-wrap">
                <span class="panel-icon tone-amber"><el-icon><Medal /></el-icon></span>
                <div>
                  <h4 class="panel-title">卡片等级分布</h4>
                  <p class="panel-desc">共 {{ levelStats.length }} 个等级</p>
                </div>
              </div>
            </div>
            <div class="panel-body insight-scroll-body">
              <div class="level-list">
                <div v-for="item in levelStats" :key="item.level" class="level-row">
                  <div class="level-row-head">
                    <span class="level-name" :title="item.level">{{ item.level }}</span>
                    <span class="level-meta">{{ item.count }} 张 · {{ item.percentage }}%</span>
                  </div>
                  <div class="level-track">
                    <div class="level-fill" :style="{ width: Math.max(item.percentage, 3) + '%' }"></div>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- 年费费用分析 -->
          <div class="stats-panel insight-panel">
            <div class="panel-header">
              <div class="panel-title-wrap">
                <span class="panel-icon tone-primary"><el-icon><Tickets /></el-icon></span>
                <div>
                  <h4 class="panel-title">年费费用分析</h4>
                  <p class="panel-desc">按币种分别统计</p>
                </div>
              </div>
            </div>
            <div class="panel-body">
              <div class="fee-highlight-banner">
                <div class="fee-banner-left">
                  <span class="fee-banner-label">免年费卡（含终免）</span>
                  <span class="fee-banner-sub">占全部信用卡 {{ freeFeeRatio }}%</span>
                </div>
                <strong class="fee-banner-num">{{ freeAnnualFeeCards }} <small>张</small></strong>
              </div>

              <div v-if="annualFeeByCurrency.length === 0" class="compact-empty">暂无年费记录</div>
              <div v-else class="fee-currency-table">
                <div class="fee-table-head">
                  <span>币种</span>
                  <span>总年费</span>
                  <span>卡均年费</span>
                </div>
                <div class="fee-table-body">
                  <div v-for="item in annualFeeByCurrency" :key="item.currency" class="fee-table-row">
                    <span class="fee-curr-tag">{{ item.currency || '未设' }}</span>
                    <span class="fee-num-strong">{{ formatCurrency(item.total, item.currency) }}</span>
                    <span class="fee-num-muted">{{ formatCurrency(item.avg, item.currency) }}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>

          <!-- 提额活跃度 -->
          <div class="stats-panel insight-panel">
            <div class="panel-header">
              <div class="panel-title-wrap">
                <span class="panel-icon tone-emerald"><el-icon><TrendCharts /></el-icon></span>
                <div>
                  <h4 class="panel-title">提额周期活跃度</h4>
                  <p class="panel-desc">基于最近提额日期统计</p>
                </div>
              </div>
            </div>
            <div class="panel-body">
              <div class="raise-list">
                <div class="raise-row">
                  <div class="raise-row-head">
                    <span class="raise-label">近 6 个月提额</span>
                    <strong class="raise-val tone-text-emerald">{{ raiseLimitStats.recent6Months }} 张</strong>
                  </div>
                  <div class="level-track">
                    <div class="level-fill is-emerald" :style="{ width: raisePercent(raiseLimitStats.recent6Months) + '%' }"></div>
                  </div>
                </div>
                <div class="raise-row">
                  <div class="raise-row-head">
                    <span class="raise-label">6 个月 ~ 1 年内提额</span>
                    <strong class="raise-val tone-text-primary">{{ raiseLimitStats.recent1Year }} 张</strong>
                  </div>
                  <div class="level-track">
                    <div class="level-fill" :style="{ width: raisePercent(raiseLimitStats.recent1Year) + '%' }"></div>
                  </div>
                </div>
                <div class="raise-row">
                  <div class="raise-row-head">
                    <span class="raise-label">从未记录提额</span>
                    <strong class="raise-val tone-text-muted">{{ raiseLimitStats.never }} 张</strong>
                  </div>
                  <div class="level-track">
                    <div class="level-fill is-neutral" :style="{ width: raisePercent(raiseLimitStats.never) + '%' }"></div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </section>

        <!-- 第五层：信用卡额度明细双栏（共享额度 vs 独立额度） -->
        <section v-if="creditCardCount > 0" class="stats-panel limits-panel">
          <div class="panel-header is-collapsible" @click="collapsedPanels.limitStats = !collapsedPanels.limitStats">
            <div class="panel-title-wrap">
              <span class="panel-icon tone-cyan"><el-icon><DataLine /></el-icon></span>
              <div class="panel-title-inline">
                <h4 class="panel-title">信用卡额度明细</h4>
                <el-tooltip content="同地区、同银行、同币种的共享额度卡片自动合并计算">
                  <el-icon class="info-tip-icon" @click.stop><QuestionFilled /></el-icon>
                </el-tooltip>
              </div>
            </div>
            <div class="panel-actions">
              <span class="fold-text">{{ collapsedPanels.limitStats ? '展开' : '收起' }}</span>
              <el-icon class="fold-arrow" :class="{ 'is-collapsed': collapsedPanels.limitStats }"><ArrowDown /></el-icon>
            </div>
          </div>

          <div v-show="!collapsedPanels.limitStats" class="panel-body limits-split-grid">
            <!-- 共享额度银行 -->
            <div class="limit-column">
              <div class="limit-col-head">
                <span class="col-title">
                  <span class="col-dot is-shared"></span>
                  共享额度银行
                </span>
                <span class="count-pill">{{ sharedLimitStats.length }} 组</span>
              </div>
              <el-pagination
                v-if="sharedLimitStats.length > 50"
                v-model:current-page="sharedLimitStatsPage"
                :page-size="50"
                :total="sharedLimitStats.length"
                layout="prev, pager, next"
                small
                class="wallet-pagination"
              />
              <div v-if="sharedLimitStats.length === 0" class="compact-empty">暂无共享额度的银行</div>
              <div v-else class="limit-list-scroll">
                <div v-for="item in sharedLimitStatsRows" :key="item.key" class="limit-row is-shared">
                  <WalletBrandMark :bank="item.bank" :country="item.country" class="limit-brand-mark" />
                  <div class="limit-row-info">
                    <div class="limit-bank-line">
                      <span class="limit-bank-name">{{ item.bank }}</span>
                      <span v-if="item.country" class="limit-country-tag">{{ item.country }}</span>
                    </div>
                    <div class="limit-sub">{{ item.cardCount }} 张卡片共享额度</div>
                  </div>
                  <div class="limit-amount-wrap">
                    <span class="limit-amount">{{ formatCurrency(item.totalLimit, item.currency) }}</span>
                  </div>
                </div>
              </div>
            </div>

            <!-- 独立额度卡片 -->
            <div class="limit-column">
              <div class="limit-col-head">
                <span class="col-title">
                  <span class="col-dot is-independent"></span>
                  独立额度卡片
                </span>
                <span class="count-pill">{{ independentLimitStats.length }} 张</span>
              </div>
              <el-pagination
                v-if="independentLimitStats.length > 50"
                v-model:current-page="independentLimitStatsPage"
                :page-size="50"
                :total="independentLimitStats.length"
                layout="prev, pager, next"
                small
                class="wallet-pagination"
              />
              <div v-if="independentLimitStats.length === 0" class="compact-empty">暂无独立额度的卡片</div>
              <div v-else class="limit-list-scroll">
                <div v-for="item in independentLimitStatsRows" :key="item.key" class="limit-row is-independent">
                  <WalletBrandMark :bank="item.bank" :country="item.country" class="limit-brand-mark" />
                  <div class="limit-row-info">
                    <div class="limit-bank-line">
                      <span class="limit-bank-name">{{ item.bank }}</span>
                      <span v-if="item.country" class="limit-country-tag">{{ item.country }}</span>
                    </div>
                    <div class="limit-sub" :title="item.alias">{{ item.alias || '未命名卡片' }}</div>
                  </div>
                  <div class="limit-amount-wrap">
                    <span class="limit-amount">{{ formatCurrency(item.limit, item.currency) }}</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </section>

        <!-- 第六层：详细数据分析表格 -->
        <section v-if="detailedStats.length > 0" class="stats-panel table-panel">
          <div class="panel-header is-collapsible" @click="collapsedPanels.detailedTable = !collapsedPanels.detailedTable">
            <div class="panel-title-wrap">
              <span class="panel-icon tone-primary"><el-icon><List /></el-icon></span>
              <div>
                <h4 class="panel-title">详细数据分析</h4>
                <p class="panel-desc">按地区、银行、币种与额度类型汇总（共 {{ detailedStats.length }} 行）</p>
              </div>
            </div>
            <div class="panel-actions">
              <el-button type="primary" plain size="small" @click.stop="exportData">
                <el-icon><Download /></el-icon>
                导出数据
              </el-button>
              <span class="fold-text">{{ collapsedPanels.detailedTable ? '展开' : '收起' }}</span>
              <el-icon class="fold-arrow" :class="{ 'is-collapsed': collapsedPanels.detailedTable }"><ArrowDown /></el-icon>
            </div>
          </div>

          <div v-show="!collapsedPanels.detailedTable" class="panel-body table-body">
            <el-table :data="detailedStatsRows" stripe class="stats-data-table">
              <el-table-column prop="country" label="国家 / 地区" min-width="110" show-overflow-tooltip />
              <el-table-column prop="bank" label="银行" min-width="180" show-overflow-tooltip>
                <template #default="{ row }">
                  <div class="table-bank-cell">
                    <WalletBrandMark :bank="row.bank" :country="row.country" class="table-brand-mark" />
                    <span class="table-bank-text">{{ row.bank }}</span>
                  </div>
                </template>
              </el-table-column>
              <el-table-column prop="currency" label="币种" width="90" align="center">
                <template #default="{ row }">
                  <span class="table-curr-badge">{{ row.currency || '—' }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="cardCount" label="卡片数" width="84" align="right">
                <template #default="{ row }">
                  <span class="tabular-num">{{ row.cardCount }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="sharedType" label="额度类型" width="96" align="center">
                <template #default="{ row }">
                  <span class="type-pill" :class="row.isShared ? 'is-shared' : 'is-independent'">
                    {{ row.isShared ? '共享' : '独立' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column prop="totalLimit" label="总额度" min-width="130" align="right">
                <template #default="{ row }">
                  <span class="tabular-num amount-cell">{{ formatCurrency(row.totalLimit, row.currency) }}</span>
                </template>
              </el-table-column>
              <el-table-column prop="avgLimit" label="平均额度" min-width="130" align="right">
                <template #default="{ row }">
                  <span class="tabular-num muted-num">{{ formatCurrency(row.avgLimit, row.currency) }}</span>
                </template>
              </el-table-column>
            </el-table>
            <el-pagination
              v-if="detailedStats.length > 50"
              v-model:current-page="detailedStatsPage"
              :page-size="50"
              :total="detailedStats.length"
              layout="prev, pager, next"
              class="wallet-pagination"
            />
          </div>
        </section>
      </template>
    </template>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick, watch, inject } from 'vue'
import { ElMessage } from 'element-plus'
import {
  QuestionFilled,
  Download,
  WarningFilled,
  Clock,
  Check,
  ArrowDown,
  Grid,
  CreditCard,
  Wallet,
  Collection,
  OfficeBuilding,
  Coin,
  CircleCheck,
  Location,
  Medal,
  Tickets,
  TrendCharts,
  DataLine,
  List,
  DataAnalysis
} from '@element-plus/icons-vue'
import * as echarts from 'echarts/core'
import { PieChart } from 'echarts/charts'
import { TooltipComponent, TitleComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import WalletBrandMark from '@/components/common/WalletBrandMark.vue'
import { cardCurrency, creditLimitMetrics, formatCreditAmount, roundCurrencyAmount, sharedLimitKey } from '@/utils/cardMetrics'
import { toCSV } from '@/utils/safeExport'
import { usePagedCards } from '@/composables/usePagedCards'
import {
  AnnualFeeReminderKind,
  getAnnualFeeDetection,
  getCardExpiryStats
} from '@/utils/cardReminderRules'

echarts.use([PieChart, TooltipComponent, TitleComponent, CanvasRenderer])

// Props
const props = defineProps({
  cardData: {
    type: Array,
    required: true,
    default: () => []
  }
})

// 响应式状态
const isReady = ref(false)
const loading = ref(true)
const bankChart = ref(null)
const countryChart = ref(null)

const collapsedPanels = ref({
  debitDistribution: false,
  creditTotals: false,
  limitStats: false,
  bankChart: false,
  countryChart: false,
  detailedTable: false
})

const normalizeCardCategory = (card) => card?.cardCategory === 'debit' ? 'debit' : 'credit'

// 选择过滤类别与过滤后的数据
const selectedCategory = ref('all')
const creditCountAll = computed(() => props.cardData.filter(card => normalizeCardCategory(card) === 'credit').length)
const debitCountAll = computed(() => props.cardData.filter(card => normalizeCardCategory(card) === 'debit').length)
const filteredCardData = computed(() => {
  if (selectedCategory.value === 'all') {
    return props.cardData
  }
  return props.cardData.filter(card => normalizeCardCategory(card) === selectedCategory.value)
})

const creditCards = computed(() => filteredCardData.value.filter(card => normalizeCardCategory(card) === 'credit'))
const debitCards = computed(() => filteredCardData.value.filter(card => normalizeCardCategory(card) === 'debit'))

// 货币格式化
const formatCurrency = formatCreditAmount

// 基础统计
const totalCards = computed(() => filteredCardData.value.length)
const creditCardCount = computed(() => creditCards.value.length)
const debitCardCount = computed(() => debitCards.value.length)

const creditRatio = computed(() => totalCards.value > 0 ? Math.round((creditCardCount.value / totalCards.value) * 100) : 0)
const debitRatio = computed(() => totalCards.value > 0 ? 100 - creditRatio.value : 0)

const totalBanks = computed(() => {
  const banks = new Set(filteredCardData.value.map(card => String(card.bank || '').trim()).filter(Boolean))
  return banks.size
})

const totalCountries = computed(() => {
  const countries = new Set(filteredCardData.value.map(card => String(card.country || '').trim()).filter(Boolean))
  return countries.size
})

const totalCurrencies = computed(() => {
  const currencies = new Set(filteredCardData.value.map(card => String(card.type || '').trim()).filter(Boolean))
  return currencies.size
})

const debitCountryCount = computed(() => new Set(debitCards.value.map(card => card.country).filter(Boolean)).size)
const debitBankCount = computed(() => new Set(debitCards.value.map(card => card.bank).filter(Boolean)).size)
const debitCurrencyCount = computed(() => new Set(debitCards.value.map(card => card.type).filter(Boolean)).size)

// 额度统计分析（考虑共享额度）
const limitMetrics = computed(() => creditLimitMetrics(creditCards.value))
const sharedLimitStats = computed(() => [...limitMetrics.value.shared].sort((a, b) => b.totalLimit - a.totalLimit))
const independentLimitStats = computed(() => [...limitMetrics.value.independent].sort((a, b) => b.limit - a.limit))
const currencyTotals = computed(() => Object.fromEntries(limitMetrics.value.totals.map(item => [item.currency || '未设置币种', item.amount])))

const currencyTotalEntries = computed(() => {
  const countsByCurrency = new Map()
  creditCards.value.forEach(card => {
    const curr = cardCurrency(card) || '未设置币种'
    countsByCurrency.set(curr, (countsByCurrency.get(curr) || 0) + 1)
  })
  return limitMetrics.value.totals.map(item => {
    const currency = item.currency || '未设置币种'
    return {
      currency,
      amount: item.amount,
      cardCount: countsByCurrency.get(currency) || 0
    }
  })
})

// 卡片有效期分析
const day = inject('calendarDay', ref(Date.now()))
const expiryStats = computed(() => {
  day.value
  return getCardExpiryStats(filteredCardData.value)
})

const expiryTotal = computed(() =>
  expiryStats.value.expiredCards + expiryStats.value.soonExpiring + expiryStats.value.normalCards
)

const hasExpiryStats = computed(() => expiryTotal.value > 0)
const hasHeroRightPanel = computed(() => hasExpiryStats.value || creditCardCount.value > 0)

const expiryPercent = (count) => expiryTotal.value > 0 ? Math.max((count / expiryTotal.value) * 100, 4) : 0

// 年费状态统计
const annualFeeStats = computed(() => {
  day.value
  let qualified = 0, unqualified = 0, warning = 0, lifetime = 0

  creditCards.value.forEach(card => {
    if (card.isQualified === '1') qualified++
    else if (card.isQualified === '2') unqualified++
    else if (card.isQualified === '3') lifetime++

    const reminder = getAnnualFeeDetection(card)
    if (reminder?.kind === AnnualFeeReminderKind.WARNING) warning++
  })

  return { qualified, unqualified, warning, lifetime }
})

// 卡片等级分布统计
const levelStats = computed(() => {
  const levelMap = new Map()

  creditCards.value.forEach(card => {
    const level = card.level || '未设置等级'
    levelMap.set(level, (levelMap.get(level) || 0) + 1)
  })

  const total = creditCards.value.length
  return Array.from(levelMap.entries())
    .map(([level, count]) => ({
      level,
      count,
      percentage: total > 0 ? Math.round((count / total) * 100) : 0
    }))
    .sort((a, b) => b.count - a.count)
})

// 年费分析统计（按币种分别汇总，避免跨币种直接相加）
const annualFeeByCurrency = computed(() => {
  const groups = new Map()
  creditCards.value.forEach(card => {
    const currency = cardCurrency(card)
    const fee = roundCurrencyAmount(card.annualFee)
    const entry = groups.get(currency) || { currency, totalCents: 0, count: 0 }
    entry.totalCents += Math.round(fee * 100)
    entry.count += 1
    groups.set(currency, entry)
  })
  return [...groups.values()]
    .sort((a, b) => a.currency.localeCompare(b.currency))
    .map(entry => ({
      currency: entry.currency,
      total: entry.totalCents / 100,
      avg: entry.count > 0 ? Math.round(entry.totalCents / entry.count) / 100 : 0
    }))
})

const freeAnnualFeeCards = computed(() => {
  return creditCards.value.filter(card =>
    parseFloat(card.annualFee) === 0 || card.isQualified === '3'
  ).length
})

const freeFeeRatio = computed(() =>
  creditCardCount.value > 0 ? Math.round((freeAnnualFeeCards.value / creditCardCount.value) * 100) : 0
)

// 提额分析统计（仅统计信用卡）
const raiseLimitStats = computed(() => {
  day.value
  const now = new Date()
  const sixMonthsAgo = new Date()
  sixMonthsAgo.setMonth(now.getMonth() - 6)
  const oneYearAgo = new Date()
  oneYearAgo.setFullYear(now.getFullYear() - 1)

  let recent6Months = 0, recent1Year = 0, never = 0

  creditCards.value.forEach(card => {
    if (card.lastTime) {
      const lastRaiseDate = new Date(card.lastTime)
      if (lastRaiseDate >= sixMonthsAgo) {
        recent6Months++
      } else if (lastRaiseDate >= oneYearAgo) {
        recent1Year++
      }
    } else {
      never++
    }
  })

  return { recent6Months, recent1Year, never }
})

const raisePercent = (count) => {
  if (creditCardCount.value <= 0 || count <= 0) return 0
  return Math.max(Math.round((count / creditCardCount.value) * 100), 4)
}

// 银行分布 & 国家分布数据
const buildDistribution = (getter) => {
  const counts = Object.create(null)
  filteredCardData.value.forEach(card => {
    const key = String(getter(card) || '').trim() || '未填写'
    counts[key] = (counts[key] || 0) + 1
  })
  const total = filteredCardData.value.length
  return Object.entries(counts)
    .sort((a, b) => b[1] - a[1])
    .map(([name, value]) => ({
      name,
      value,
      percentage: total > 0 ? Math.round((value / total) * 100) : 0
    }))
}

const bankDistribution = computed(() => buildDistribution(card => card.bank))
const countryDistribution = computed(() => buildDistribution(card => card.country))

const buildLegend = (items, limit = 7) => {
  if (items.length <= limit) return items
  const head = items.slice(0, limit - 1)
  const rest = items.slice(limit - 1)
  const restVal = rest.reduce((sum, item) => sum + item.value, 0)
  const total = filteredCardData.value.length
  return [
    ...head,
    {
      name: `其他 ${rest.length} 项`,
      value: restVal,
      percentage: total > 0 ? Math.round((restVal / total) * 100) : 0,
      isOther: true
    }
  ]
}

const bankLegendItems = computed(() => buildLegend(bankDistribution.value))
const countryLegendItems = computed(() => buildLegend(countryDistribution.value))

// 图表配色方案（浅色护眼低饱和 & 深色通透现代金融色调）
const LIGHT_PALETTE = [
  '#2b6e78', '#3b7ea1', '#4c9a84', '#d48a34', '#6f6bb8',
  '#c9646b', '#4f8db8', '#839b56', '#9a6b9e', '#7f8ea3'
]
const DARK_PALETTE = [
  '#22d3ee', '#38bdf8', '#34d399', '#fbbf24', '#818cf8',
  '#fb7185', '#60a5fa', '#a3e635', '#c084fc', '#94a3b8'
]

const theme = inject('theme', null)
const isDarkTheme = computed(() => {
  if (theme?.isDarkMode) return Boolean(theme.isDarkMode.value)
  return typeof document !== 'undefined' && document.documentElement.classList.contains('dark')
})

const chartColor = (index) => {
  const palette = isDarkTheme.value ? DARK_PALETTE : LIGHT_PALETTE
  return palette[index % palette.length]
}

// 详细数据表格
const detailedStats = computed(() => {
  const stats = []

  // 共享额度数据
  sharedLimitStats.value.forEach(item => {
    stats.push({
      country: item.country,
      bank: item.bank,
      currency: item.currency,
      cardCount: item.cardCount,
      isShared: true,
      totalLimit: item.totalLimit,
      avgLimit: item.totalLimit
    })
  })

  // 独立额度数据按银行分组
  const independentGroups = new Map()
  independentLimitStats.value.forEach(item => {
    const key = sharedLimitKey({ ...item, type: item.currency })
    if (!independentGroups.has(key)) {
      independentGroups.set(key, {
        country: item.country,
        bank: item.bank,
        currency: item.currency,
        cardCount: 0,
        totalLimit: 0,
        isShared: false
      })
    }
    const group = independentGroups.get(key)
    group.cardCount++
    group.totalLimit += item.limit
  })

  independentGroups.forEach(group => {
    group.avgLimit = group.totalLimit / group.cardCount
    stats.push(group)
  })

  return stats.sort((a, b) => {
    if (a.country !== b.country) return a.country.localeCompare(b.country)
    if (a.bank !== b.bank) return a.bank.localeCompare(b.bank)
    return b.totalLimit - a.totalLimit
  })
})

const { page: sharedLimitStatsPage, rows: sharedLimitStatsRows } = usePagedCards(sharedLimitStats, 50)
const { page: independentLimitStatsPage, rows: independentLimitStatsRows } = usePagedCards(independentLimitStats, 50)
const { page: detailedStatsPage, rows: detailedStatsRows } = usePagedCards(detailedStats, 50)

// 构建 Donut 环形图配置
const buildDonutOption = (legendItems, totalCount, isDark) => {
  const palette = isDark ? DARK_PALETTE : LIGHT_PALETTE
  const borderColor = isDark ? '#0e172c' : '#ffffff'
  const titleColor = isDark ? '#eef4fb' : '#1e293b'
  const subColor = isDark ? '#8ba0ba' : '#64748b'
  const tooltipBg = isDark ? 'rgba(13, 21, 41, 0.94)' : 'rgba(255, 255, 255, 0.96)'
  const tooltipBorder = isDark ? 'rgba(34, 211, 238, 0.28)' : '#dce3ec'
  const tooltipText = isDark ? '#eef4fb' : '#1e293b'

  return {
    color: palette,
    title: {
      text: String(totalCount),
      subtext: '总卡片',
      left: 'center',
      top: '39%',
      itemGap: 4,
      textStyle: {
        fontSize: 24,
        fontWeight: 700,
        color: titleColor,
        fontFamily: 'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace'
      },
      subtextStyle: {
        fontSize: 12,
        color: subColor
      }
    },
    tooltip: {
      trigger: 'item',
      confine: true,
      backgroundColor: tooltipBg,
      borderColor: tooltipBorder,
      borderWidth: 1,
      padding: [8, 12],
      textStyle: {
        color: tooltipText,
        fontSize: 12
      },
      formatter: '{b}: {c} 张 ({d}%)'
    },
    series: [{
      type: 'pie',
      radius: ['56%', '80%'],
      center: ['50%', '50%'],
      avoidLabelOverlap: true,
      padAngle: 2,
      itemStyle: {
        borderRadius: 6,
        borderColor,
        borderWidth: 2
      },
      label: { show: false },
      labelLine: { show: false },
      emphasis: {
        scale: true,
        scaleSize: 5,
        itemStyle: {
          shadowBlur: 12,
          shadowColor: isDark ? 'rgba(0, 0, 0, 0.45)' : 'rgba(15, 23, 42, 0.16)'
        }
      },
      data: legendItems.map(item => ({ name: item.name, value: item.value }))
    }]
  }
}

// 初始化图表
const initCharts = async () => {
  loading.value = true

  try {
    await nextTick()
    if (disposed) return

    const isDark = isDarkTheme.value

    if (bankChart.value) {
      let bankInstance = echarts.getInstanceByDom(bankChart.value)
      if (!bankInstance) {
        bankInstance = echarts.init(bankChart.value)
      }
      bankInstance.setOption(buildDonutOption(bankLegendItems.value, totalCards.value, isDark), true)
    }

    if (countryChart.value) {
      let countryInstance = echarts.getInstanceByDom(countryChart.value)
      if (!countryInstance) {
        countryInstance = echarts.init(countryChart.value)
      }
      countryInstance.setOption(buildDonutOption(countryLegendItems.value, totalCards.value, isDark), true)
    }
  } finally {
    loading.value = false
  }
}

// 图例悬停联动高亮扇区
const highlightChart = (target, name) => {
  const dom = target === 'bank' ? bankChart.value : countryChart.value
  if (!dom) return
  const instance = echarts.getInstanceByDom(dom)
  instance?.dispatchAction({ type: 'highlight', seriesIndex: 0, name })
}

const downplayChart = (target, name) => {
  const dom = target === 'bank' ? bankChart.value : countryChart.value
  if (!dom) return
  const instance = echarts.getInstanceByDom(dom)
  instance?.dispatchAction({ type: 'downplay', seriesIndex: 0, name })
}

// 展开/折叠图表时的 resize 逻辑
const toggleBankChart = () => {
  collapsedPanels.value.bankChart = !collapsedPanels.value.bankChart
  if (!collapsedPanels.value.bankChart) {
    nextTick(() => {
      if (bankChart.value) echarts.getInstanceByDom(bankChart.value)?.resize()
    })
  }
}

const toggleCountryChart = () => {
  collapsedPanels.value.countryChart = !collapsedPanels.value.countryChart
  if (!collapsedPanels.value.countryChart) {
    nextTick(() => {
      if (countryChart.value) echarts.getInstanceByDom(countryChart.value)?.resize()
    })
  }
}

// 导出数据
const exportData = () => {
  const data = detailedStats.value.map(item => ({
    国家: item.country,
    银行: item.bank,
    币种: item.currency,
    卡片数: item.cardCount,
    额度类型: item.isShared ? '共享' : '独立',
    总额度: item.totalLimit,
    平均额度: item.avgLimit
  }))

  const csv = toCSV(data, ['国家', '银行', '币种', '卡片数', '额度类型', '总额度', '平均额度'])

  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = `银行卡统计分析_${new Date().toISOString().split('T')[0]}.csv`
  link.click()
  setTimeout(() => URL.revokeObjectURL(link.href), 0)

  ElMessage.success('数据导出成功')
}

let resizeHandler = null
let readyTimer = null
let disposed = false

onMounted(() => {
  readyTimer = setTimeout(async () => {
    isReady.value = true
    await nextTick()
    if (disposed) return
    await initCharts()
  }, 80)

  resizeHandler = () => {
    if (bankChart.value) echarts.getInstanceByDom(bankChart.value)?.resize()
    if (countryChart.value) echarts.getInstanceByDom(countryChart.value)?.resize()
  }
  window.addEventListener('resize', resizeHandler)
})

onBeforeUnmount(() => {
  disposed = true
  clearTimeout(readyTimer)
  for (const element of [bankChart.value, countryChart.value]) {
    if (element) echarts.getInstanceByDom(element)?.dispose()
  }
  if (resizeHandler) {
    window.removeEventListener('resize', resizeHandler)
  }
})

if (theme) watch(theme.isDarkMode, () => initCharts())
watch([() => props.cardData.map(({ bank, country, cardCategory }) => `${bank}\0${country}\0${cardCategory}`), selectedCategory], () => {
  initCharts()
})
</script>

<style lang="scss" scoped>
.wallet-stats-dashboard {
  --st-surface: #f7f9fb;
  --st-surface-elevated: #ffffff;
  --st-surface-subtle: #edf1f5;
  --st-border: #dce3ec;
  --st-border-hover: #b8c7d8;
  --st-accent: #2b6e78;
  --st-accent-soft: rgba(43, 110, 120, 0.1);
  --st-accent-border: rgba(43, 110, 120, 0.24);
  --st-text: #1e293b;
  --st-text-secondary: #526071;
  --st-text-muted: #7c8b9c;
  --st-shadow: 0 2px 10px rgba(15, 23, 42, 0.04);
  --st-emerald: #1f8a66;
  --st-emerald-soft: rgba(31, 138, 102, 0.1);
  --st-amber: #b4690e;
  --st-amber-soft: rgba(180, 105, 14, 0.1);
  --st-danger: #c43d48;
  --st-danger-soft: rgba(196, 61, 72, 0.1);
  --st-blue: #2f66a9;
  --st-blue-soft: rgba(47, 102, 169, 0.1);
  --st-indigo: #5257a8;
  --st-indigo-soft: rgba(82, 87, 168, 0.1);

  padding: 16px 20px 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-height: 420px;
  color: var(--st-text);
}

/* 顶部工具栏 */
.stats-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
  padding-bottom: 4px;
}

.stats-segmented {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px;
  border-radius: 12px;
  background: var(--st-surface-subtle);
  border: 1px solid var(--st-border);
}

.segment-btn {
  appearance: none;
  border: 1px solid transparent;
  background: transparent;
  color: var(--st-text-secondary);
  font-size: 13px;
  font-weight: 600;
  padding: 6px 12px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  transition: background-color 0.2s ease, color 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;

  &:hover {
    color: var(--st-text);
  }

  &.is-active {
    background: var(--st-surface-elevated);
    color: var(--st-accent);
    border-color: var(--st-accent-border);
    box-shadow: 0 1px 4px rgba(15, 23, 42, 0.06);

    .segment-badge {
      background: var(--st-accent-soft);
      color: var(--st-accent);
    }
  }
}

.segment-badge {
  font-size: 11px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  padding: 1px 7px;
  border-radius: 999px;
  background: rgba(100, 116, 139, 0.12);
  color: var(--st-text-secondary);
}

.stats-topbar-right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.scope-summary {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--st-text-secondary);
  padding: 6px 12px;
  border-radius: 999px;
  background: var(--st-surface);
  border: 1px solid var(--st-border);
  font-variant-numeric: tabular-nums;
}

.scope-dot {
  opacity: 0.45;
}

.export-btn {
  border-radius: 9px;
}

/* 空状态 */
.stats-empty-canvas {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 64px 20px;
  border-radius: 16px;
  background: var(--st-surface);
  border: 1px dashed var(--st-border);
  text-align: center;
}

.empty-canvas-icon {
  font-size: 36px;
  color: var(--st-text-muted);
  margin-bottom: 4px;
}

.empty-canvas-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--st-text);
}

.empty-canvas-sub {
  font-size: 13px;
  color: var(--st-text-secondary);
}

/* 第一层：KPI 4 列卡片 */
.stats-kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.kpi-card {
  background: var(--st-surface-elevated);
  border: 1px solid var(--st-border);
  border-radius: 14px;
  padding: 14px 16px;
  box-shadow: var(--st-shadow);
  display: flex;
  flex-direction: column;
  gap: 6px;
  transition: border-color 0.2s ease, transform 0.2s ease;

  &:hover {
    border-color: var(--st-border-hover);
    transform: translateY(-1px);
  }
}

.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.kpi-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--st-text-secondary);
}

.kpi-icon-badge,
.panel-icon {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
  flex-shrink: 0;

  &.tone-primary {
    background: var(--st-accent-soft);
    color: var(--st-accent);
  }

  &.tone-cyan {
    background: var(--st-blue-soft);
    color: var(--st-blue);
  }

  &.tone-amber {
    background: var(--st-amber-soft);
    color: var(--st-amber);
  }

  &.tone-indigo {
    background: var(--st-indigo-soft);
    color: var(--st-indigo);
  }

  &.tone-emerald {
    background: var(--st-emerald-soft);
    color: var(--st-emerald);
  }
}

.kpi-value {
  font-size: 28px;
  line-height: 1.15;
  font-weight: 700;
  letter-spacing: -0.02em;
  font-variant-numeric: tabular-nums;
  color: var(--st-text);
}

.kpi-meta {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-top: 2px;
}

.kpi-ratio-bar {
  height: 4px;
  border-radius: 999px;
  background: var(--st-surface-subtle);
  overflow: hidden;
  display: flex;

  .ratio-credit {
    background: var(--st-accent);
    height: 100%;
    transition: width 0.3s ease;
  }

  .ratio-debit {
    background: var(--st-amber);
    height: 100%;
    transition: width 0.3s ease;
  }
}

.kpi-sub {
  font-size: 11.5px;
  color: var(--st-text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 通用面板卡片 */
.stats-panel {
  background: var(--st-surface-elevated);
  border: 1px solid var(--st-border);
  border-radius: 16px;
  box-shadow: var(--st-shadow);
  overflow: hidden;
  display: flex;
  flex-direction: column;
}

.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
  border-bottom: 1px solid var(--st-border);

  &.is-collapsible {
    cursor: pointer;
    user-select: none;

    &:hover {
      background: var(--st-surface);
    }
  }
}

.panel-title-wrap {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.panel-title-inline {
  display: flex;
  align-items: center;
  gap: 6px;
}

.panel-title {
  margin: 0;
  font-size: 14px;
  font-weight: 700;
  color: var(--st-text);
  line-height: 1.3;
}

.panel-desc {
  margin: 2px 0 0;
  font-size: 11.5px;
  color: var(--st-text-muted);
  line-height: 1.3;
}

.info-tip-icon {
  font-size: 14px;
  color: var(--st-text-muted);
  cursor: help;
}

.panel-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
  font-size: 12px;
  color: var(--st-text-secondary);
}

.count-pill {
  font-size: 11.5px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--st-surface-subtle);
  color: var(--st-text-secondary);
  border: 1px solid var(--st-border);
}

.fold-text {
  font-size: 12px;
  color: var(--st-text-muted);
}

.fold-arrow {
  font-size: 13px;
  color: var(--st-text-muted);
  transition: transform 0.25s ease;

  &.is-collapsed {
    transform: rotate(-90deg);
  }
}

.panel-body {
  padding: 16px 18px;
}

/* 第二层：资产 & 健康度双栏 */
.stats-hero-bento {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
  gap: 14px;

  &.is-single {
    grid-template-columns: minmax(0, 1fr);
  }
}

.currency-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(175px, 1fr));
  gap: 10px;
}

.currency-tile {
  padding: 13px 14px;
  border-radius: 12px;
  background: var(--st-surface);
  border: 1px solid var(--st-border);
  display: flex;
  flex-direction: column;
  gap: 8px;
  transition: border-color 0.2s ease;

  &:hover {
    border-color: var(--st-accent-border);
  }
}

.currency-tile-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.currency-code {
  font-size: 11.5px;
  font-weight: 700;
  letter-spacing: 0.03em;
  padding: 2px 7px;
  border-radius: 6px;
  background: var(--st-accent-soft);
  color: var(--st-accent);
}

.currency-share {
  font-size: 11.5px;
  color: var(--st-text-muted);
  font-variant-numeric: tabular-nums;
}

.currency-tile-amount {
  font-size: 20px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--st-text);
  letter-spacing: -0.01em;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.debit-inline-strip {
  margin-top: 12px;
  padding: 9px 12px;
  border-radius: 10px;
  background: var(--st-surface);
  border: 1px solid var(--st-border);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
  font-size: 12px;
}

.strip-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  color: var(--st-text-secondary);
}

.strip-chips {
  display: inline-flex;
  align-items: center;
  gap: 14px;
  color: var(--st-text-secondary);

  strong {
    color: var(--st-text);
    font-variant-numeric: tabular-nums;
    margin-right: 2px;
  }
}

.debit-metrics-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.debit-metric-tile {
  padding: 16px;
  border-radius: 12px;
  background: var(--st-surface);
  border: 1px solid var(--st-border);
  display: flex;
  flex-direction: column;
  gap: 6px;

  .metric-label {
    font-size: 12px;
    color: var(--st-text-secondary);
  }

  .metric-num {
    font-size: 26px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    color: var(--st-accent);
  }
}

/* 右栏健康状态 */
.health-stack {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.health-block {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.health-block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.health-block-title {
  font-size: 12.5px;
  font-weight: 700;
  color: var(--st-text);
}

.health-block-total {
  font-size: 11.5px;
  color: var(--st-text-muted);
  font-variant-numeric: tabular-nums;
}

.health-progress-track {
  height: 7px;
  border-radius: 999px;
  background: var(--st-surface-subtle);
  overflow: hidden;
  display: flex;
  gap: 2px;

  .track-seg {
    height: 100%;
    border-radius: 999px;
    transition: width 0.3s ease;

    &.is-danger { background: var(--st-danger); }
    &.is-warning { background: var(--st-amber); }
    &.is-success { background: var(--st-emerald); }
  }
}

.expiry-chips {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.expiry-chip {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  border-radius: 10px;
  font-size: 12px;
  border: 1px solid transparent;

  .chip-label {
    flex: 1;
    white-space: nowrap;
  }

  .chip-num {
    font-size: 14px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
  }

  &.is-danger {
    background: var(--st-danger-soft);
    color: var(--st-danger);
    border-color: rgba(196, 61, 72, 0.22);
  }

  &.is-warning {
    background: var(--st-amber-soft);
    color: var(--st-amber);
    border-color: rgba(180, 105, 14, 0.22);
  }

  &.is-success {
    background: var(--st-emerald-soft);
    color: var(--st-emerald);
    border-color: rgba(31, 138, 102, 0.22);
  }

  &.is-muted {
    opacity: 0.55;
  }
}

.annual-status-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.status-pill {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 12px;
  border-radius: 10px;
  background: var(--st-surface);
  border: 1px solid var(--st-border);

  .pill-dot {
    width: 8px;
    height: 8px;
    border-radius: 999px;
    flex-shrink: 0;
  }

  .pill-label {
    font-size: 12.5px;
    color: var(--st-text-secondary);
    flex: 1;
  }

  .pill-val {
    font-size: 16px;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
  }

  &.is-normal {
    .pill-dot { background: var(--st-blue); }
    .pill-val { color: var(--st-blue); }
  }

  &.is-warning {
    .pill-dot { background: var(--st-amber); }
    .pill-val { color: var(--st-amber); }
  }

  &.is-danger {
    .pill-dot { background: var(--st-danger); }
    .pill-val { color: var(--st-danger); }
  }

  &.is-success {
    .pill-dot { background: var(--st-emerald); }
    .pill-val { color: var(--st-emerald); }
  }
}

/* 第三层：分布图表双栏 */
.stats-charts-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.chart-split-body {
  display: grid;
  grid-template-columns: 205px minmax(0, 1fr);
  align-items: center;
  gap: 16px;
}

.donut-canvas {
  width: 205px;
  height: 205px;
  margin: 0 auto;
}

.chart-legend-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.legend-row {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 6px 8px;
  border-radius: 8px;
  cursor: default;
  transition: background-color 0.18s ease;

  &:hover {
    background: var(--st-surface);
  }
}

.legend-dot {
  width: 8px;
  height: 8px;
  border-radius: 999px;
  flex-shrink: 0;
}

.legend-brand-mark {
  width: 22px;
  height: 17px;
}

.legend-name {
  flex: 1;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--st-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.legend-count {
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--st-text);
}

.legend-pct {
  width: 36px;
  text-align: right;
  font-size: 11.5px;
  font-variant-numeric: tabular-nums;
  color: var(--st-text-muted);
}

/* 第四层：深度洞察三栏 */
.stats-insights-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.insight-scroll-body {
  max-height: 248px;
  overflow-y: auto;
}

.level-list,
.raise-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.level-row,
.raise-row {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.level-row-head,
.raise-row-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 12.5px;
}

.level-name,
.raise-label {
  color: var(--st-text);
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.level-meta {
  font-size: 11.5px;
  color: var(--st-text-secondary);
  font-variant-numeric: tabular-nums;
  flex-shrink: 0;
}

.raise-val {
  font-size: 13px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;

  &.tone-text-emerald { color: var(--st-emerald); }
  &.tone-text-primary { color: var(--st-accent); }
  &.tone-text-muted { color: var(--st-text-secondary); }
}

.level-track {
  height: 6px;
  border-radius: 999px;
  background: var(--st-surface-subtle);
  overflow: hidden;
}

.level-fill {
  height: 100%;
  border-radius: 999px;
  background: var(--st-accent);
  transition: width 0.3s ease;

  &.is-emerald { background: var(--st-emerald); }
  &.is-neutral { background: var(--st-text-muted); opacity: 0.65; }
}

.fee-highlight-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 11px 13px;
  border-radius: 11px;
  background: var(--st-emerald-soft);
  border: 1px solid rgba(31, 138, 102, 0.22);
  margin-bottom: 12px;
}

.fee-banner-left {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.fee-banner-label {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--st-emerald);
}

.fee-banner-sub {
  font-size: 11px;
  color: var(--st-text-secondary);
}

.fee-banner-num {
  font-size: 22px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--st-emerald);

  small {
    font-size: 12px;
    font-weight: 600;
  }
}

.fee-currency-table {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.fee-table-head {
  display: grid;
  grid-template-columns: 58px 1fr 1fr;
  gap: 8px;
  padding: 0 6px 4px;
  font-size: 11px;
  font-weight: 600;
  color: var(--st-text-muted);
  border-bottom: 1px solid var(--st-border);

  span:not(:first-child) {
    text-align: right;
  }
}

.fee-table-body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-height: 132px;
  overflow-y: auto;
}

.fee-table-row {
  display: grid;
  grid-template-columns: 58px 1fr 1fr;
  gap: 8px;
  align-items: center;
  padding: 5px 6px;
  border-radius: 7px;
  font-size: 12.5px;

  &:hover {
    background: var(--st-surface);
  }
}

.fee-curr-tag {
  font-size: 11px;
  font-weight: 700;
  color: var(--st-accent);
  background: var(--st-accent-soft);
  padding: 2px 6px;
  border-radius: 5px;
  text-align: center;
}

.fee-num-strong {
  text-align: right;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--st-text);
}

.fee-num-muted {
  text-align: right;
  font-variant-numeric: tabular-nums;
  color: var(--st-text-secondary);
}

/* 第五层：额度明细双栏 */
.limits-split-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 18px;
}

.limit-column {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-width: 0;
}

.limit-col-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.col-title {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 700;
  color: var(--st-text);
}

.col-dot {
  width: 8px;
  height: 8px;
  border-radius: 999px;

  &.is-shared { background: var(--st-emerald); }
  &.is-independent { background: var(--st-amber); }
}

.limit-list-scroll {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 340px;
  overflow-y: auto;
  padding-right: 4px;
}

.limit-row {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 11px 13px;
  border-radius: 11px;
  background: var(--st-surface);
  border: 1px solid var(--st-border);
  border-left-width: 3px;
  transition: border-color 0.2s ease, background-color 0.2s ease;

  &.is-shared {
    border-left-color: var(--st-emerald);
  }

  &.is-independent {
    border-left-color: var(--st-amber);
  }

  &:hover {
    border-color: var(--st-border-hover);
  }
}

.limit-brand-mark {
  width: 28px;
  height: 22px;
}

.limit-row-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.limit-bank-line {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.limit-bank-name {
  font-size: 13px;
  font-weight: 600;
  color: var(--st-text);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.limit-country-tag {
  font-size: 10.5px;
  color: var(--st-text-muted);
  background: var(--st-surface-subtle);
  padding: 1px 6px;
  border-radius: 5px;
  flex-shrink: 0;
}

.limit-sub {
  font-size: 11.5px;
  color: var(--st-text-secondary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.limit-amount-wrap {
  flex-shrink: 0;
  text-align: right;
}

.limit-amount {
  font-size: 15px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--st-accent);
}

.compact-empty {
  padding: 28px 16px;
  text-align: center;
  font-size: 12.5px;
  color: var(--st-text-muted);
  background: var(--st-surface);
  border: 1px dashed var(--st-border);
  border-radius: 10px;
}

/* 第六层：详细表格 */
.table-body {
  padding: 12px 16px 16px;
}

.table-bank-cell {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  max-width: 100%;
}

.table-brand-mark {
  width: 22px;
  height: 17px;
}

.table-bank-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.table-curr-badge {
  display: inline-block;
  font-size: 11px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  padding: 2px 7px;
  border-radius: 6px;
  background: var(--st-surface-subtle);
  color: var(--st-text-secondary);
}

.tabular-num {
  font-variant-numeric: tabular-nums;
}

.amount-cell {
  font-weight: 600;
  color: var(--st-accent);
}

.muted-num {
  color: var(--st-text-secondary);
}

.type-pill {
  display: inline-flex;
  align-items: center;
  padding: 2px 9px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 600;

  &.is-shared {
    background: var(--st-emerald-soft);
    color: var(--st-emerald);
  }

  &.is-independent {
    background: var(--st-amber-soft);
    color: var(--st-amber);
  }
}

.wallet-pagination {
  margin-top: 10px;
  justify-content: flex-end;
}

/* 响应式断点 */
@media (max-width: 1080px) {
  .stats-hero-bento,
  .stats-charts-grid,
  .limits-split-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .stats-insights-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .wallet-stats-dashboard {
    padding: 12px;
    gap: 12px;
  }

  .stats-kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .stats-insights-grid {
    grid-template-columns: minmax(0, 1fr);
  }

  .chart-split-body {
    grid-template-columns: minmax(0, 1fr);
  }

  .scope-summary {
    display: none;
  }

  .expiry-chips {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>

<!-- 独立非 scoped 样式：精确适配弹窗头部与深色主题（规避 scoped :global 截断问题） -->
<style lang="scss">
.stats-dashboard-dialog {
  .el-dialog__header {
    padding: 16px 22px 14px !important;
    margin-right: 0 !important;
    border-bottom: 1px solid #dce3ec;
  }

  .el-dialog__body {
    padding: 0 !important;
  }
}

.stats-dialog-header {
  display: flex;
  align-items: center;
  gap: 12px;
}

.stats-dialog-badge {
  width: 36px;
  height: 36px;
  border-radius: 11px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  background: rgba(43, 110, 120, 0.12);
  color: #2b6e78;
  border: 1px solid rgba(43, 110, 120, 0.22);
  flex-shrink: 0;
}

.stats-dialog-titles {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.stats-dialog-title {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: #1e293b;
  line-height: 1.25;
}

.stats-dialog-subtitle {
  margin: 0;
  font-size: 12px;
  color: #64748b;
  line-height: 1.3;
}

html.dark .stats-dashboard-dialog {
  .el-dialog__header {
    border-bottom-color: rgba(148, 163, 184, 0.14);
  }

  .stats-dialog-badge {
    background: rgba(34, 211, 238, 0.14);
    color: #22d3ee;
    border-color: rgba(34, 211, 238, 0.28);
  }

  .stats-dialog-title {
    color: #eef4fb;
  }

  .stats-dialog-subtitle {
    color: #8ba0ba;
  }
}

html.dark .wallet-stats-dashboard {
  --st-surface: rgba(15, 25, 48, 0.72);
  --st-surface-elevated: rgba(19, 31, 58, 0.84);
  --st-surface-subtle: rgba(255, 255, 255, 0.045);
  --st-border: rgba(148, 163, 184, 0.14);
  --st-border-hover: rgba(34, 211, 238, 0.34);
  --st-accent: #22d3ee;
  --st-accent-soft: rgba(34, 211, 238, 0.12);
  --st-accent-border: rgba(34, 211, 238, 0.28);
  --st-text: #eef4fb;
  --st-text-secondary: #9fb0c7;
  --st-text-muted: #70849f;
  --st-shadow: 0 6px 22px rgba(0, 0, 0, 0.28);
  --st-emerald: #34d399;
  --st-emerald-soft: rgba(52, 211, 153, 0.12);
  --st-amber: #fbbf24;
  --st-amber-soft: rgba(251, 191, 36, 0.12);
  --st-danger: #f87171;
  --st-danger-soft: rgba(248, 113, 113, 0.12);
  --st-blue: #60a5fa;
  --st-blue-soft: rgba(96, 165, 250, 0.12);
  --st-indigo: #a5b4fc;
  --st-indigo-soft: rgba(129, 140, 248, 0.14);

  .stats-data-table {
    --el-table-bg-color: transparent;
    --el-table-tr-bg-color: transparent;
    --el-table-header-bg-color: rgba(15, 25, 48, 0.85);
    --el-table-header-text-color: #9fb0c7;
    --el-table-text-color: #dbe6f4;
    --el-table-border-color: rgba(148, 163, 184, 0.12);
    --el-table-row-hover-bg-color: rgba(34, 211, 238, 0.08);
    --el-fill-color-lighter: rgba(255, 255, 255, 0.025);
  }
}

html:not(.dark) .wallet-stats-dashboard {
  .stats-data-table {
    --el-table-header-bg-color: #f0f4f8;
    --el-table-header-text-color: #475569;
    --el-table-text-color: #1e293b;
    --el-table-border-color: #e2e8f0;
    --el-table-row-hover-bg-color: rgba(43, 110, 120, 0.06);
    --el-fill-color-lighter: #f8fafc;
  }
}
</style>
