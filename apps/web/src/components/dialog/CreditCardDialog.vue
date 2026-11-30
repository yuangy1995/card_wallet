<template>
  <el-dialog
    v-model="dialogVisible"
    :show-close="false"
    top="5vh"
    width="860px"
    class="cc-editor-dialog"
    :close-on-click-modal="false"
    draggable
  >
    <template #header="{ close }">
      <div class="cc-editor-header">
        <div class="cc-editor-header-left">
          <div class="cc-editor-header-icon">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
              <rect x="2.5" y="5" width="19" height="14" rx="2.5" />
              <path d="M2.5 10h19M6.5 15h4.5" />
            </svg>
          </div>
          <div class="cc-editor-header-text">
            <h3 class="cc-editor-title">{{ mode === 'edit' ? '编辑卡片' : '添加卡片' }}</h3>
            <p class="cc-editor-subtitle">左侧实时预览卡面，按右侧分类快速录入。</p>
          </div>
        </div>
        <button type="button" class="cc-editor-close" aria-label="关闭" @click="close">
          <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.8" aria-hidden="true">
            <path d="M5 5l10 10M15 5L5 15" stroke-linecap="round" />
          </svg>
        </button>
      </div>
    </template>

    <el-form ref="formRef" :model="formData" :rules="rules" class="cc-editor-form" @submit.prevent>
      <!-- 彻底拦截并隔离浏览器自动填充的隐藏输入框 -->
      <input type="text" tabindex="-1" aria-hidden="true" class="cc-autofill-trap" />
      <input type="password" tabindex="-1" aria-hidden="true" class="cc-autofill-trap" />

      <div class="cc-editor-body">
        <!-- 左侧实时卡面预览与分类导航栏 -->
        <aside class="cc-editor-rail">
          <div class="cc-preview-card" :class="{ 'is-debit': !isCreditCard }">
            <div class="cc-preview-rings" aria-hidden="true">
              <span class="ring-a"></span>
              <span class="ring-b"></span>
            </div>
            <div class="cc-preview-top">
              <div class="cc-preview-bank-wrap">
                <WalletBrandMark
                  :bank="formData.bank"
                  :country="formData.country"
                  on-card
                  class="cc-preview-bank-logo"
                />
                <div class="cc-preview-bank-info">
                  <div class="cc-preview-bank-name">{{ formData.bank || '选择发卡银行' }}</div>
                  <div class="cc-preview-card-level">
                    {{ formData.level || (isCreditCard ? '信用卡' : '储蓄卡') }}
                  </div>
                </div>
              </div>
              <svg class="cc-preview-wave" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                <path d="M6.5 7.5a3.5 3.5 0 010 5M9.5 5.2a6.8 6.8 0 010 9.6M12.5 3a10 10 0 010 14" stroke-linecap="round" />
              </svg>
            </div>

            <div class="cc-preview-number">{{ previewMaskedNumber }}</div>

            <div class="cc-preview-bottom">
              <span class="cc-preview-valid">{{ formData.valid || 'MM/YY' }}</span>
              <WalletBrandMark
                v-if="detectedNetwork !== 'other'"
                :network="detectedNetwork"
                on-card
                class="cc-preview-network"
              />
              <span v-else class="cc-preview-network-fallback">
                <svg viewBox="0 0 32 24" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                  <rect x="2" y="3" width="28" height="18" rx="3" />
                  <path d="M2 9h28M6 16h7" />
                </svg>
              </span>
            </div>
          </div>

          <!-- 卡类别双胶囊切换 -->
          <div class="cc-category-switch" role="tablist" aria-label="卡类别">
            <button
              type="button"
              class="cc-category-btn"
              :class="{ active: isCreditCard }"
              @click="formData.cardCategory = 'credit'"
            >
              <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                <rect x="2.5" y="4.5" width="15" height="11" rx="2" />
                <path d="M2.5 8.5h15" />
              </svg>
              <span>信用卡</span>
            </button>
            <button
              type="button"
              class="cc-category-btn"
              :class="{ active: !isCreditCard }"
              @click="formData.cardCategory = 'debit'"
            >
              <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                <rect x="2.5" y="5" width="15" height="10" rx="2" />
                <circle cx="10" cy="10" r="2.2" />
              </svg>
              <span>储蓄卡</span>
            </button>
          </div>

          <div class="cc-rail-divider"></div>

          <!-- 分区步骤导航 -->
          <nav class="cc-section-nav" aria-label="录入分类">
            <button
              v-for="sec in visibleSections"
              :key="sec.id"
              type="button"
              class="cc-section-nav-item"
              :class="{ active: activeSection === sec.id }"
              @click="activeSection = sec.id"
            >
              <span class="cc-nav-icon">
                <svg v-if="sec.id === 'basic'" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                  <rect x="2.5" y="4.5" width="15" height="11" rx="2" />
                  <path d="M2.5 8.5h15M6 12.5h4" />
                </svg>
                <svg v-else-if="sec.id === 'finance'" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                  <circle cx="10" cy="10" r="7.5" />
                  <path d="M7.5 7l2.5 3.5L12.5 7M7 11.2h6M7 13.5h6M10 10.5V15" stroke-linecap="round" />
                </svg>
                <svg v-else viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                  <path d="M4 5.5h12M4 10h12M4 14.5h8" stroke-linecap="round" />
                </svg>
              </span>
              <span class="cc-nav-copy">
                <span class="cc-nav-title">{{ sec.title }}</span>
                <span class="cc-nav-sub">{{ sec.subtitle }}</span>
              </span>
              <span
                v-if="sec.id === 'basic'"
                class="cc-nav-status"
                :class="missingRequiredItems.length === 0 ? 'is-ready' : 'is-pending'"
              >
                <svg v-if="missingRequiredItems.length === 0" viewBox="0 0 16 16" fill="currentColor" aria-hidden="true">
                  <path d="M8 1.5a6.5 6.5 0 100 13 6.5 6.5 0 000-13zm2.97 4.72a.75.75 0 01.06 1.06l-3.5 3.75a.75.75 0 01-1.08.02L4.97 9.57a.75.75 0 111.06-1.06l.93.93 2.95-3.16a.75.75 0 011.06-.06z" />
                </svg>
                <span v-else class="cc-nav-dot"></span>
              </span>
            </button>
          </nav>

          <!-- 底部必填进度卡片 -->
          <div class="cc-progress-box" :class="{ 'is-ready': missingRequiredItems.length === 0 }">
            <div class="cc-progress-title">
              <span class="cc-progress-dot"></span>
              <span v-if="missingRequiredItems.length === 0">必填信息已完善</span>
              <span v-else>还需填写 {{ missingRequiredItems.length }} 项必填</span>
            </div>
            <p class="cc-progress-desc">
              {{ missingRequiredItems.length === 0 ? '可直接点击右下角“保存卡片”，或继续补充账单与权益。' : missingRequiredItems.join('、') }}
            </p>
          </div>
        </aside>

        <!-- 右侧分类表单区 -->
        <div class="cc-editor-content">
          <!-- 分栏 1：基本信息 -->
          <div v-show="activeSection === 'basic'" class="cc-section-stack">
            <section class="cc-card-panel">
              <div class="cc-panel-title">
                <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                  <rect x="2.5" y="4.5" width="15" height="11" rx="2" />
                  <path d="M2.5 8.5h15" />
                </svg>
                <span>归属与卡号</span>
              </div>

              <div class="cc-grid cc-grid-2">
                <el-form-item prop="country" class="cc-field">
                  <label class="cc-label">国家/地区 <span class="cc-req">*</span></label>
                  <el-select
                    v-model="formData.country"
                    placeholder="搜索或输入国家/地区"
                    filterable
                    allow-create
                    default-first-option
                    clearable
                  >
                    <el-option
                      v-for="item in countryOptions"
                      :key="item"
                      :label="item"
                      :value="item"
                    />
                  </el-select>
                </el-form-item>

                <el-form-item prop="bank" class="cc-field">
                  <label class="cc-label">发卡银行 <span class="cc-req">*</span></label>
                  <el-select
                    v-model="formData.bank"
                    placeholder="搜索或输入银行名称"
                    filterable
                    allow-create
                    default-first-option
                    clearable
                    popper-class="bank-select-popper"
                  >
                    <template v-if="formData.bank" #prefix>
                      <WalletBrandMark
                        :bank="formData.bank"
                        :country="formData.country"
                        class="bank-input-prefix-mark"
                      />
                    </template>
                    <el-option
                      v-for="item in bankOptionItems"
                      :key="item.value"
                      :label="item.label"
                      :value="item.value"
                    >
                      <div class="bank-select-option">
                        <span class="bank-select-option-icon">
                          <img
                            v-if="item.logoSrc"
                            :src="item.logoSrc"
                            :alt="item.label"
                            loading="lazy"
                            decoding="async"
                            draggable="false"
                          />
                          <svg v-else viewBox="0 0 32 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8">
                            <rect x="2" y="3" width="28" height="18" rx="3" /><path d="M2 9h28M6 16h7" />
                          </svg>
                        </span>
                        <span class="bank-select-option-label">{{ item.label }}</span>
                      </div>
                    </el-option>
                  </el-select>
                </el-form-item>
              </div>

              <el-form-item prop="cardNumber" class="cc-field">
                <label class="cc-label">银行卡号 <span class="cc-req">*</span></label>
                <el-input
                  v-model="formData.cardNumber"
                  placeholder="输入 13–19 位银行卡号，自动每 4 位分组"
                  maxlength="23"
                  :formatter="formatCardNumber"
                  :parser="parseCardNumber"
                  clearable
                  autocomplete="new-password"
                  :readonly="cardNumberReadOnly"
                  class="cc-mono-input"
                  @focus="cardNumberReadOnly = false"
                  @blur="cardNumberReadOnly = true"
                >
                  <template #suffix>
                    <WalletBrandMark
                      v-if="detectedNetwork !== 'other'"
                      :network="detectedNetwork"
                      class="cc-input-network-mark"
                    />
                  </template>
                </el-input>
              </el-form-item>

              <div class="cc-grid cc-grid-3-mixed">
                <el-form-item prop="alias" class="cc-field">
                  <label class="cc-label">卡片别名</label>
                  <el-input
                    v-model="formData.alias"
                    placeholder="例如：日常消费卡"
                    clearable
                    autocomplete="new-password"
                  />
                </el-form-item>

                <el-form-item prop="valid" class="cc-field">
                  <label class="cc-label">有效期 <span class="cc-req">*</span></label>
                  <el-input
                    :model-value="formData.valid"
                    placeholder="如 0829 自动转 08/29"
                    maxlength="5"
                    clearable
                    autocomplete="off"
                    class="cc-mono-input"
                    @update:model-value="handleExpiryInput"
                  />
                </el-form-item>

                <el-form-item prop="cvv" class="cc-field">
                  <label class="cc-label">CVV 安全码</label>
                  <el-input
                    v-model="formData.cvv"
                    placeholder="3–4 位"
                    maxlength="4"
                    show-password
                    autocomplete="new-password"
                    :readonly="cvvReadOnly"
                    class="cc-mono-input"
                    @focus="cvvReadOnly = false"
                    @blur="cvvReadOnly = true"
                  />
                </el-form-item>
              </div>

              <el-form-item v-if="!isCreditCard" prop="type" class="cc-field">
                <label class="cc-label">账户币种</label>
                <el-select
                  v-model="formData.type"
                  placeholder="搜索或输入币种代码"
                  filterable
                  allow-create
                  default-first-option
                  clearable
                  @change="normalizeCurrencyInput"
                >
                  <el-option
                    v-for="item in currencyOptions"
                    :key="item.value"
                    :label="item.label"
                    :value="item.value"
                  >
                    <div class="cc-currency-option">
                      <span>{{ item.value }}</span>
                      <span v-if="item.name" class="cc-currency-name">{{ item.name }}</span>
                    </div>
                  </el-option>
                </el-select>
              </el-form-item>
            </section>

            <!-- 两行左对齐胶囊式卡组织与等级选择 -->
            <section class="cc-card-panel">
              <div class="cc-panel-title">
                <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                  <circle cx="10" cy="10" r="7.5" />
                  <path d="M10 6.2l1.1 2.3 2.5.4-1.8 1.8.4 2.5L10 12l-2.2 1.2.4-2.5-1.8-1.8 2.5-.4L10 6.2z" stroke-linejoin="round" />
                </svg>
                <span>卡组织与等级</span>
              </div>

              <div class="cc-level-rows">
                <div class="cc-chip-row">
                  <span class="cc-chip-label">卡组织</span>
                  <div class="cc-chip-group">
                    <button
                      v-for="group in options.cardLevelGroups"
                      :key="group.value"
                      type="button"
                      class="cc-chip-btn"
                      :class="{ active: selectedLevelBrand === group.value }"
                      @click="toggleLevelBrand(group)"
                    >
                      {{ group.label }}
                    </button>
                  </div>
                </div>

                <div v-if="activeLevelGroup" class="cc-chip-row">
                  <span class="cc-chip-label">等级</span>
                  <div class="cc-chip-group">
                    <button
                      v-for="child in activeLevelGroup.children"
                      :key="child.value"
                      type="button"
                      class="cc-chip-pill"
                      :class="{ active: formData.level === child.value }"
                      @click="formData.level = child.value"
                    >
                      {{ child.label }}
                    </button>
                  </div>
                </div>
                <p v-else class="cc-level-hint">点击上方卡组织后可选择具体卡片等级（选填）。</p>
              </div>
            </section>
          </div>

          <!-- 分栏 2：额度与账单（仅信用卡） -->
          <div v-show="activeSection === 'finance' && isCreditCard" class="cc-section-stack">
            <section class="cc-card-panel">
              <div class="cc-panel-title">
                <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                  <circle cx="10" cy="10" r="7.5" />
                  <path d="M7.5 7l2.5 3.5L12.5 7M7 11.2h6M7 13.5h6M10 10.5V15" stroke-linecap="round" />
                </svg>
                <span>额度与年费</span>
              </div>

              <div class="cc-grid" :class="formData.isQualified === '3' ? 'cc-grid-2' : 'cc-grid-3'">
                <el-form-item prop="type" class="cc-field">
                  <label class="cc-label">币种</label>
                  <el-select
                    v-model="formData.type"
                    placeholder="例如 CNY"
                    filterable
                    allow-create
                    default-first-option
                    clearable
                    @change="normalizeCurrencyInput"
                  >
                    <el-option
                      v-for="item in currencyOptions"
                      :key="item.value"
                      :label="item.label"
                      :value="item.value"
                    >
                      <div class="cc-currency-option">
                        <span>{{ item.value }}</span>
                        <span v-if="item.name" class="cc-currency-name">{{ item.name }}</span>
                      </div>
                    </el-option>
                  </el-select>
                </el-form-item>

                <el-form-item prop="limit" class="cc-field">
                  <label class="cc-label">信用额度</label>
                  <el-input
                    :model-value="limitInputText"
                    placeholder="选填"
                    clearable
                    autocomplete="off"
                    class="cc-mono-input"
                    @update:model-value="handleLimitInput"
                  />
                </el-form-item>

                <el-form-item v-if="formData.isQualified !== '3'" prop="annualFee" class="cc-field">
                  <label class="cc-label">年费金额</label>
                  <el-input
                    :model-value="annualFeeInputText"
                    placeholder="选填"
                    clearable
                    autocomplete="off"
                    class="cc-mono-input"
                    @update:model-value="handleAnnualFeeInput"
                  />
                </el-form-item>
              </div>

              <div class="cc-shared-row">
                <el-checkbox v-model="formData.isSharedLimit" @change="handleLimitSharingChange">
                  同银行共享额度
                </el-checkbox>
                <span v-if="formData.isSharedLimit && existingSharedLimitCard" class="cc-shared-tip is-highlight">
                  保存后将同步更新同银行、地区、币种的共享卡额度
                </span>
                <span v-else class="cc-shared-tip">
                  {{ formData.isSharedLimit ? '同地区、同银行、同币种的共享卡使用同一额度' : '此卡片使用独立信用额度' }}
                </span>
              </div>

              <div class="cc-panel-divider"></div>

              <div class="cc-choice-block">
                <label class="cc-label">年费状态</label>
                <div class="cc-chip-group">
                  <button
                    v-for="st in feeStatusChoices"
                    :key="st.value"
                    type="button"
                    class="cc-chip-pill"
                    :class="{ active: (formData.isQualified || '') === st.value }"
                    @click="formData.isQualified = st.value"
                  >
                    {{ st.label }}
                  </button>
                </div>
              </div>

              <div class="cc-grid cc-grid-2">
                <div v-if="formData.isQualified !== '3'" class="cc-field">
                  <label class="cc-label">下次年费收取日</label>
                  <el-date-picker
                    v-model="formData.nextAnnualFeeCollectionTime"
                    type="date"
                    placeholder="选择日期"
                    format="YYYY-MM-DD"
                    value-format="YYYY-MM-DD"
                    clearable
                  />
                </div>
                <div class="cc-field">
                  <label class="cc-label">上次提额日期</label>
                  <el-date-picker
                    v-model="formData.lastTime"
                    type="date"
                    placeholder="选择日期"
                    format="YYYY-MM-DD"
                    value-format="YYYY-MM-DD"
                    clearable
                  />
                </div>
              </div>
            </section>

            <section class="cc-card-panel">
              <div class="cc-panel-title">
                <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                  <rect x="3" y="4" width="14" height="13" rx="2" />
                  <path d="M3 8h14M7 2.5v3M13 2.5v3" stroke-linecap="round" />
                </svg>
                <span>账单与还款</span>
              </div>

              <div class="cc-grid cc-grid-2">
                <el-form-item prop="accountBillDate" class="cc-field">
                  <label class="cc-label">账单日（每月几日）</label>
                  <el-input
                    v-model="formData.accountBillDate"
                    placeholder="1–31"
                    maxlength="2"
                    clearable
                    autocomplete="off"
                    class="cc-mono-input"
                  />
                </el-form-item>

                <el-form-item prop="dueDate" class="cc-field">
                  <label class="cc-label">还款日（每月几日）</label>
                  <el-input
                    v-model="formData.dueDate"
                    placeholder="1–31"
                    maxlength="2"
                    clearable
                    autocomplete="off"
                    class="cc-mono-input"
                  />
                </el-form-item>
              </div>

              <div class="cc-choice-block">
                <label class="cc-label">账单日当天消费计入</label>
                <div class="cc-chip-group">
                  <button
                    type="button"
                    class="cc-chip-pill"
                    :class="{ active: formData.billingDaySpendingToNextBill === true }"
                    @click="formData.billingDaySpendingToNextBill = true"
                  >
                    下一期账单（免息更长）
                  </button>
                  <button
                    type="button"
                    class="cc-chip-pill"
                    :class="{ active: formData.billingDaySpendingToNextBill === false }"
                    @click="formData.billingDaySpendingToNextBill = false"
                  >
                    当期账单
                  </button>
                </div>
              </div>
            </section>
          </div>

          <!-- 分栏 3：权益与图片 -->
          <div v-show="activeSection === 'extras'" class="cc-section-stack">
            <section class="cc-card-panel">
              <div class="cc-panel-title">
                <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                  <path d="M4 5.5h12M4 10h12M4 14.5h8" stroke-linecap="round" />
                </svg>
                <span>权益与备注</span>
              </div>

              <div class="cc-field">
                <label class="cc-label">卡片权益</label>
                <el-input
                  v-model="formData.equity"
                  type="textarea"
                  :rows="3"
                  placeholder="例如：机场贵宾厅、延误险、多倍积分…"
                  autocomplete="off"
                />
              </div>

              <div class="cc-field">
                <label class="cc-label">个人备注</label>
                <el-input
                  v-model="formData.remark"
                  type="textarea"
                  :rows="3"
                  placeholder="记录刷卡达标要求、使用习惯或注意事项"
                  autocomplete="off"
                />
              </div>
            </section>

            <section class="cc-card-panel">
              <div class="cc-panel-title-row">
                <div class="cc-panel-title">
                  <svg viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.6" aria-hidden="true">
                    <rect x="2.5" y="4" width="15" height="12" rx="2" />
                    <circle cx="7.5" cy="8.5" r="1.4" />
                    <path d="M4 14.5l3.5-3.5 2.5 2.5 2.5-2.5 3.5 3.5" stroke-linejoin="round" />
                  </svg>
                  <span>卡片图片</span>
                </div>
                <div class="cc-media-header-right">
                  <span v-if="formData.cardImages?.length" class="cc-media-count">
                    {{ formData.cardImages.length }} 张 · {{ formatFileSize(cardImagesTotalSize) }}
                  </span>
                  <el-button size="small" type="primary" plain @click="triggerImagePicker">添加图片</el-button>
                </div>
              </div>

              <input
                ref="imageInputRef"
                type="file"
                accept="image/*"
                multiple
                class="card-media-input"
                @change="handleCardImageInput"
              />

              <div v-if="formData.cardImages?.length" class="card-media-grid">
                <div
                  v-for="image in formData.cardImages"
                  :key="image.id"
                  class="card-media-item"
                >
                  <img v-if="resolveCardImageSrc(image)" :src="resolveCardImageSrc(image)" :alt="cardImageLabel(image)" />
                  <div class="card-media-meta">
                    <div class="card-media-meta-text">
                      <span>{{ cardImageLabel(image) }}</span>
                      <small>{{ formatFileSize(dataUrlByteSize(image.data)) }} · {{ formatImageUploadTime(image.createdAt) }}</small>
                    </div>
                    <el-button text type="danger" size="small" @click="removeCardImage(image.id)">移除</el-button>
                  </div>
                </div>
              </div>
              <p v-else class="cc-media-empty">可添加实体卡照片或权益截图，开启 WebDAV 同步后其他设备也可查看。</p>
            </section>
          </div>
        </div>
      </div>
    </el-form>

    <template #footer>
      <div class="cc-editor-footer">
        <div class="cc-footer-left">
          <span v-if="validationHint" class="cc-footer-error">{{ validationHint }}</span>
          <span v-else class="cc-footer-note">
            <svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.5" aria-hidden="true">
              <rect x="3.5" y="7" width="9" height="6.5" rx="1.5" />
              <path d="M5.5 7V5a2.5 2.5 0 015 0v2" />
            </svg>
            仅在保存后更新卡片
          </span>
        </div>
        <div class="cc-footer-actions">
          <el-button v-if="activeSectionIndex > 0" @click="goPrevSection">上一步</el-button>
          <el-button v-if="activeSectionIndex < visibleSections.length - 1" @click="goNextSection">下一步</el-button>
          <el-button @click="handleCancel">取消</el-button>
          <el-button type="primary" @click="handleSubmit">保存卡片</el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<script>
import { canAppendImages, importCardImage } from '@/utils/cardImageImport'
import { resolveCardImageSrc, cardImageLabel } from '@/utils/cardImageDisplay'
import { existingSharedLimitCard as findSharedLimitCard } from '@/utils/cardMetrics'
import { cardOrganization } from '@/utils/cardBrand'
import { ref, computed, watch, inject, unref } from 'vue'
import { ElMessage } from 'element-plus'
import { creditCardOptions } from '@/config/creditCardOptions'
import { useAutoLock } from '@/composables/useAutoLock'
import { formatTimestampForDateInput, timestampFromDateInput } from '@/utils/cardTimestamp'
import { normalizeCardLevel } from '@/config/referenceData'
import { matchIssuer } from '@/utils/walletLogoCatalog'
import WalletBrandMark from '@/components/common/WalletBrandMark.vue'

const validateCardNumber = (rule, value, callback) => {
  if (!value) return callback(new Error('请输入卡号'))
  const cardNumber = String(value).replace(/\D/g, '')
  if (cardNumber.length < 13 || cardNumber.length > 19) {
    return callback(new Error('卡号长度必须在13-19位之间'))
  }
  callback()
}

const validateCVV = (rule, value, callback) => {
  if (!value) return callback()
  const cvv = String(value).replace(/\D/g, '')
  if (!/^\d{3,4}$/.test(cvv)) {
    return callback(new Error('CVV必须为3-4位数字'))
  }
  callback()
}

const validateExpiry = (rule, value, callback) => {
  if (!value) return callback(new Error('请填写有效期，例如 08/29'))
  const text = String(value).trim()
  if (!/^\d{2}\/\d{2}$/.test(text)) {
    return callback(new Error('请按 MM/YY 填写，例如 08/29'))
  }
  const month = Number(text.slice(0, 2))
  if (month < 1 || month > 12) {
    return callback(new Error('月份需在 01–12 之间'))
  }
  callback()
}

function validateDateRange(rule, value, callback) {
  if (!value) return callback()
  const num = parseInt(value, 10)
  if (Number.isNaN(num) || num < 1 || num > 31) {
    callback(new Error('请输入 1–31 之间的数字'))
  } else {
    callback()
  }
}

function validateOptionalAmount(rule, value, callback) {
  if (value === '' || value === null || value === undefined) return callback()
  const amount = Number(value)
  if (Number.isNaN(amount) || amount < 0) {
    return callback(new Error('请输入大于等于 0 的数字'))
  }
  callback()
}

export default {
  name: 'CreditCardDialog',
  components: {
    WalletBrandMark
  },
  props: {
    visible: {
      type: Boolean,
      required: true
    },
    mode: {
      type: String,
      required: true,
      validator: (value) => ['add', 'edit'].includes(value)
    },
    initialData: {
      type: Object,
      default: () => ({})
    },
    existingCards: {
      type: Array,
      default: () => []
    }
  },
  emits: ['update:visible', 'submit', 'cancel'],
  setup(props, { emit }) {
    const formRef = ref(null)
    const imageInputRef = ref(null)
    const activeSection = ref('basic')
    const validationHint = ref('')
    const providedAutoLock = inject('autoLock', null)
    const { isLocked } = providedAutoLock || useAutoLock()

    const cardNumberReadOnly = ref(true)
    const cvvReadOnly = ref(true)

    const createEmptyForm = (category = 'credit') => ({
      cardCategory: category === 'debit' ? 'debit' : 'credit',
      country: '',
      bank: '',
      cardNumber: '',
      alias: '',
      level: '',
      type: '',
      limit: null,
      cvv: '',
      valid: '',
      annualFee: null,
      accountBillDate: '',
      dueDate: '',
      nextAnnualFeeCollectionTime: '',
      isQualified: '',
      lastTime: '',
      equity: '',
      remark: '',
      cardImages: [],
      isSharedLimit: true,
      billingDaySpendingToNextBill: true
    })

    const formData = ref(createEmptyForm())
    const isCreditCard = computed(() => formData.value.cardCategory !== 'debit')
    const existingSharedLimitCard = ref(null)

    const visibleSections = computed(() => {
      const base = [
        { id: 'basic', title: '基本信息', subtitle: '地区、银行、卡号与等级' },
        { id: 'finance', title: '额度与账单', subtitle: '额度、年费、账单与还款' },
        { id: 'extras', title: '权益与图片', subtitle: '权益说明、备注与照片' }
      ]
      return isCreditCard.value ? base : base.filter(item => item.id !== 'finance')
    })

    const activeSectionIndex = computed(() =>
      Math.max(0, visibleSections.value.findIndex(item => item.id === activeSection.value))
    )

    const goPrevSection = () => {
      const idx = activeSectionIndex.value
      if (idx > 0) activeSection.value = visibleSections.value[idx - 1].id
    }

    const goNextSection = () => {
      const idx = activeSectionIndex.value
      if (idx < visibleSections.value.length - 1) activeSection.value = visibleSections.value[idx + 1].id
    }

    const feeStatusChoices = [
      { value: '', label: '未选择' },
      { value: '2', label: '待确认' },
      { value: '1', label: '已达标' },
      { value: '3', label: '终免年费' }
    ]

    const rules = {
      country: [{ required: true, message: '请选择国家/地区', trigger: 'change' }],
      bank: [{ required: true, message: '请选择发卡银行', trigger: 'change' }],
      cardNumber: [
        { required: true, message: '请输入卡号', trigger: 'blur' },
        { validator: validateCardNumber, trigger: 'blur' }
      ],
      cvv: [{ validator: validateCVV, trigger: 'blur' }],
      valid: [
        { required: true, message: '请填写有效期', trigger: 'blur' },
        { validator: validateExpiry, trigger: 'blur' }
      ],
      limit: [{ validator: validateOptionalAmount, trigger: 'blur' }],
      annualFee: [{ validator: validateOptionalAmount, trigger: 'blur' }],
      accountBillDate: [{ validator: validateDateRange, trigger: 'blur' }],
      dueDate: [{ validator: validateDateRange, trigger: 'blur' }]
    }

    const formatCardNumber = (value) => {
      if (!value) return ''
      const digits = String(value).replace(/\D/g, '').slice(0, 19)
      const groups = digits.match(/\d{1,4}/g)
      return groups ? groups.join(' ') : digits
    }

    const parseCardNumber = (value) => String(value || '').replace(/\s/g, '')

    // 有效期输入 4 位数字自动格式化为 MM/YY，退格顺滑
    const handleExpiryInput = (rawValue) => {
      const prev = String(formData.value.valid || '')
      const text = String(rawValue || '')
      const digits = text.replace(/\D/g, '').slice(0, 4)
      if (digits.length <= 2) {
        if (digits.length === 2 && text.length > prev.length && !text.includes('/')) {
          formData.value.valid = `${digits}/`
        } else {
          formData.value.valid = digits
        }
      } else {
        formData.value.valid = `${digits.slice(0, 2)}/${digits.slice(2)}`
      }
      validationHint.value = ''
    }

    const filterAmountText = (input) => {
      let out = ''
      let hasDot = false
      for (const ch of String(input || '').replace(/,/g, '')) {
        if (/\d/.test(ch)) {
          out += ch
        } else if (ch === '.' && !hasDot) {
          out += '.'
          hasDot = true
        }
      }
      return out
    }

    const limitInputText = computed(() =>
      formData.value.limit === null || formData.value.limit === undefined || formData.value.limit === ''
        ? ''
        : String(formData.value.limit)
    )
    const handleLimitInput = (val) => {
      const cleaned = filterAmountText(val)
      formData.value.limit = cleaned === '' ? null : Number(cleaned)
    }

    const annualFeeInputText = computed(() =>
      formData.value.annualFee === null || formData.value.annualFee === undefined || formData.value.annualFee === ''
        ? ''
        : String(formData.value.annualFee)
    )
    const handleAnnualFeeInput = (val) => {
      const cleaned = filterAmountText(val)
      formData.value.annualFee = cleaned === '' ? null : Number(cleaned)
    }

    const detectedNetwork = computed(() =>
      cardOrganization({ cardNumber: formData.value.cardNumber, level: formData.value.level })
    )

    const previewMaskedNumber = computed(() => {
      const digits = String(formData.value.cardNumber || '').replace(/\D/g, '')
      const tail = digits.length >= 4 ? digits.slice(-4) : (digits || '0000')
      return `••••   ••••   ${tail}`
    })

    const missingRequiredItems = computed(() => {
      const list = []
      if (!String(formData.value.country || '').trim()) list.push('国家/地区')
      if (!String(formData.value.bank || '').trim()) list.push('发卡银行')
      const digits = String(formData.value.cardNumber || '').replace(/\D/g, '')
      if (digits.length < 13 || digits.length > 19) list.push('银行卡号')
      const validText = String(formData.value.valid || '').trim()
      const validOk = /^\d{2}\/\d{2}$/.test(validText) && Number(validText.slice(0, 2)) >= 1 && Number(validText.slice(0, 2)) <= 12
      if (!validOk) list.push('有效期')
      return list
    })

    const dialogVisible = computed({
      get: () => props.visible,
      set: (value) => emit('update:visible', value)
    })

    watch(isLocked, (locked) => {
      if (locked && dialogVisible.value) {
        dialogVisible.value = false
      }
    })

    const options = {
      cardCategory: creditCardOptions.cardCategory,
      countryData: creditCardOptions.countryData,
      bankList: creditCardOptions.bankList,
      cardLevel: creditCardOptions.cardLevel,
      cardLevelGroups: creditCardOptions.cardLevelGroups,
      currencyList: creditCardOptions.currencyList
    }

    // 两行胶囊卡组织与等级联动
    const selectedLevelBrand = computed(() => {
      const current = String(formData.value.level || '')
      if (!current) return ''
      const matched = options.cardLevelGroups.find(g => current.startsWith(`${g.value}-`))
      return matched ? matched.value : ''
    })

    const activeLevelGroup = computed(() =>
      options.cardLevelGroups.find(g => g.value === selectedLevelBrand.value) || null
    )

    const toggleLevelBrand = (group) => {
      if (selectedLevelBrand.value === group.value) {
        formData.value.level = ''
      } else {
        formData.value.level = group.children?.[0]?.value || ''
      }
    }

    watch(
      () => props.initialData,
      (newVal) => {
        if (props.mode === 'edit' && newVal) {
          const data = JSON.parse(JSON.stringify(newVal))
          if (data.valid && !/^\d{2}\/\d{2}$/.test(data.valid)) {
            try {
              const date = new Date(data.valid)
              if (!Number.isNaN(date.getTime())) {
                data.valid = `${String(date.getMonth() + 1).padStart(2, '0')}/${String(date.getFullYear() % 100).padStart(2, '0')}`
              }
            } catch {
              data.valid = ''
            }
          }
          data.limit = data.limit === '' || data.limit === null || data.limit === undefined ? null : Number(data.limit)
          data.annualFee = data.annualFee === '' || data.annualFee === null || data.annualFee === undefined ? null : Number(data.annualFee)
          data.type = data.type || ''
          data.level = normalizeCardLevel(data.level)
          data.cardCategory = data.cardCategory === 'debit' ? 'debit' : 'credit'
          data.isQualified = data.isQualified || ''
          data.nextAnnualFeeCollectionTime = formatTimestampForDateInput(data.nextAnnualFeeCollectionTime)
          data.lastTime = formatTimestampForDateInput(data.lastTime)
          data.accountBillDate = data.accountBillDate ? String(data.accountBillDate) : ''
          data.dueDate = data.dueDate ? String(data.dueDate) : ''
          data.cardImages = normalizeCardImages(data.cardImages)
          formData.value = data
        }
      },
      { immediate: true, deep: true }
    )

    const handleLimitSharingChange = (isShared) => {
      if (isCreditCard.value && isShared && formData.value.country && formData.value.bank) {
        checkExistingSharedLimit()
      } else {
        existingSharedLimitCard.value = null
      }
    }

    const checkExistingSharedLimit = () => {
      if (!isCreditCard.value) {
        existingSharedLimitCard.value = null
        return
      }
      if (!formData.value.country || !formData.value.bank) return
      const existingCard = findSharedLimitCard(props.existingCards, formData.value)
      if (existingCard) {
        existingSharedLimitCard.value = existingCard
        if (props.mode === 'add') {
          formData.value.limit = existingCard.limit
          formData.value.type = existingCard.type
        }
      } else {
        existingSharedLimitCard.value = null
      }
    }

    watch([() => formData.value.country, () => formData.value.bank, () => formData.value.type], () => {
      if (isCreditCard.value && formData.value.isSharedLimit) {
        checkExistingSharedLimit()
      }
    })

    watch(() => formData.value.cardCategory, (newVal) => {
      if (newVal === 'debit') {
        existingSharedLimitCard.value = null
        if (activeSection.value === 'finance') activeSection.value = 'basic'
      } else if (formData.value.isSharedLimit) {
        checkExistingSharedLimit()
      }
    })

    watch(() => formData.value.isQualified, (newVal) => {
      if (newVal === '3') {
        formData.value.nextAnnualFeeCollectionTime = ''
      }
    })

    watch(
      () => props.visible,
      (newVal) => {
        cardNumberReadOnly.value = true
        cvvReadOnly.value = true
        validationHint.value = ''

        if (newVal) {
          activeSection.value = 'basic'
          if (props.mode === 'add') {
            formData.value.cardCategory = props.initialData?.cardCategory === 'debit' ? 'debit' : 'credit'
          }
          return
        }

        formData.value = createEmptyForm(props.initialData?.cardCategory)
        existingSharedLimitCard.value = null
        if (formRef.value) {
          formRef.value.resetFields()
        }
      }
    )

    const mergeUniqueOptions = (primary, secondary) => {
      const seen = new Set()
      const merged = []
      for (const raw of [...primary, ...secondary]) {
        const value = String(raw || '').trim()
        if (!value) continue
        const key = value.toLowerCase()
        if (seen.has(key)) continue
        seen.add(key)
        merged.push(value)
      }
      return merged
    }

    const countryOptions = computed(() =>
      mergeUniqueOptions(
        options.countryData.map(item => item.chineseName),
        props.existingCards.map(card => card?.country)
      )
    )

    const theme = inject('theme', null)
    const isDarkTheme = computed(() => Boolean(unref(theme?.isDarkMode)))

    const bankOptions = computed(() =>
      mergeUniqueOptions(
        options.bankList.map(item => item.chineseName),
        props.existingCards.map(card => card?.bank)
      )
    )

    const bankOptionItems = computed(() => {
      const dark = isDarkTheme.value
      const country = formData.value.country
      const base = import.meta.env.BASE_URL
      return bankOptions.value.map(name => {
        const issuer = matchIssuer(name, country)
        return {
          value: name,
          label: name,
          logoSrc: issuer ? `${base}wallet-brands/${issuer.resource}${dark ? '_card' : ''}.webp` : ''
        }
      })
    })

    const currencyOptions = computed(() => {
      const presetMap = new Map(
        options.currencyList.map(item => [
          item.value.toUpperCase(),
          { value: item.value.toUpperCase(), name: item.name, label: `${item.value.toUpperCase()} · ${item.name}` }
        ])
      )
      const codes = mergeUniqueOptions(
        options.currencyList.map(item => item.value.toUpperCase()),
        props.existingCards.map(card => String(card?.type || '').trim().toUpperCase())
      )
      return codes.map(code => {
        const upper = code.toUpperCase()
        return presetMap.get(upper) || { value: upper, name: '', label: upper }
      })
    })

    const normalizeCurrencyInput = (value) => {
      const normalized = String(value || '').trim().toUpperCase()
      if (formData.value.type !== normalized) {
        formData.value.type = normalized
      }
    }

    const handleCancel = () => {
      dialogVisible.value = false
      emit('cancel')
    }

    function normalizeCardImages(value) {
      if (!Array.isArray(value)) return []
      return value
        .map((item, index) => {
          if (typeof item === 'string') {
            const separatorIndex = item.indexOf(';')
            return {
              id: crypto.randomUUID(),
              mimeType: item.startsWith('data:') && separatorIndex > 5 ? item.slice(5, separatorIndex) : 'image/jpeg',
              data: item,
              createdAt: Date.now(),
              source: 'legacy',
              name: `card_image_${index + 1}.jpg`
            }
          }
          return {
            ...item,
            id: item.id || crypto.randomUUID(),
            mimeType: item.mimeType || 'image/jpeg',
            data: item.data || '',
            createdAt: Number(item.createdAt) || Date.now(),
            source: item.source || 'web_upload',
            name: item.name || ''
          }
        })
        .filter(item => item.data)
    }

    const triggerImagePicker = () => {
      imageInputRef.value?.click()
    }

    const dataUrlByteSize = (value) => {
      const encoded = String(value || '').split('base64,').pop().replace(/\s/g, '')
      if (!encoded) return 0
      const padding = encoded.endsWith('==') ? 2 : encoded.endsWith('=') ? 1 : 0
      return Math.max(0, Math.floor(encoded.length * 3 / 4) - padding)
    }

    const formatFileSize = (bytes) => {
      const value = Math.max(0, Number(bytes) || 0)
      if (value < 1024) return `${value} B`
      if (value < 1024 * 1024) return `${(value / 1024).toFixed(1)} KB`
      if (value < 1024 * 1024 * 1024) return `${(value / 1024 / 1024).toFixed(1)} MB`
      return `${(value / 1024 / 1024 / 1024).toFixed(1)} GB`
    }

    const formatImageUploadTime = (timestamp) => {
      const value = Number(timestamp)
      if (!Number.isFinite(value) || value <= 0) return '未知'
      const date = new Date(value < 1e12 ? value * 1000 : value)
      if (Number.isNaN(date.getTime())) return '未知'
      return date.toLocaleString('zh-CN', {
        year: 'numeric', month: '2-digit', day: '2-digit',
        hour: '2-digit', minute: '2-digit', hour12: false
      })
    }

    const cardImagesTotalSize = computed(() => normalizeCardImages(formData.value.cardImages)
      .reduce((total, image) => total + dataUrlByteSize(image.data), 0))

    let imageImportGeneration = 0
    let importingImages = false
    watch(dialogVisible, () => { imageImportGeneration++; importingImages = false })

    const handleCardImageInput = async (event) => {
      const files = Array.from(event.target.files || [])
      if (!files.length || importingImages) return
      const generation = imageImportGeneration
      if (!canAppendImages(formData.value.cardImages.length, files.length)) {
        ElMessage.error('每张卡最多添加20张图片，原有图片不受影响')
        event.target.value = ''
        return
      }
      importingImages = true
      try {
        const images = []
        for (const file of files) {
          if (generation !== imageImportGeneration || !dialogVisible.value) return
          images.push(await importCardImage(file))
        }
        if (generation !== imageImportGeneration || !dialogVisible.value) return
        if (!canAppendImages(formData.value.cardImages.length, images.length)) throw new Error('每张卡最多添加20张图片')
        formData.value.cardImages = normalizeCardImages(formData.value.cardImages).concat(images)
        ElMessage.success(`已添加 ${images.length} 张卡片图片`)
      } catch (error) {
        if (generation === imageImportGeneration && dialogVisible.value) ElMessage.error(error.message || '图片读取失败')
      } finally {
        if (generation === imageImportGeneration) importingImages = false
        event.target.value = ''
      }
    }

    const removeCardImage = (imageId) => {
      formData.value.cardImages = normalizeCardImages(formData.value.cardImages).filter(image => image.id !== imageId)
    }

    const handleSubmit = () => {
      if (importingImages) {
        ElMessage.warning('图片正在处理，请完成后保存')
        return
      }
      validationHint.value = ''
      formRef.value.validate((valid, invalidFields) => {
        if (!valid) {
          const keys = Object.keys(invalidFields || {})
          const basicFields = ['country', 'bank', 'cardNumber', 'valid', 'cvv']
          const financeFields = ['limit', 'annualFee', 'accountBillDate', 'dueDate']
          if (keys.some(k => basicFields.includes(k))) {
            activeSection.value = 'basic'
          } else if (keys.some(k => financeFields.includes(k)) && isCreditCard.value) {
            activeSection.value = 'finance'
          }
          const firstMsg = keys.length && invalidFields[keys[0]]?.[0]?.message
          validationHint.value = firstMsg || '请先完善必填项后再保存'
          return
        }

        if (!formData.value.id) {
          formData.value.id = crypto.randomUUID()
        }
        const submitData = { ...formData.value }
        submitData.country = String(submitData.country || '').trim()
        submitData.bank = String(submitData.bank || '').trim()
        submitData.type = String(submitData.type || '').trim().toUpperCase()
        submitData.cardCategory = submitData.cardCategory === 'debit' ? 'debit' : 'credit'
        if (submitData.cardCategory === 'debit') {
          submitData.limit = null
          submitData.isSharedLimit = false
          submitData.accountBillDate = ''
          submitData.dueDate = ''
          submitData.annualFee = null
          submitData.isQualified = ''
          submitData.nextAnnualFeeCollectionTime = null
          submitData.lastTime = null
        } else {
          submitData.nextAnnualFeeCollectionTime = submitData.isQualified === '3'
            ? null
            : timestampFromDateInput(submitData.nextAnnualFeeCollectionTime)
          submitData.lastTime = timestampFromDateInput(submitData.lastTime)
        }
        submitData.cardImages = normalizeCardImages(submitData.cardImages)
        emit('submit', submitData)
      })
    }

    return {
      formRef,
      imageInputRef,
      activeSection,
      visibleSections,
      activeSectionIndex,
      goPrevSection,
      goNextSection,
      validationHint,
      dialogVisible,
      formData,
      options,
      feeStatusChoices,
      countryOptions,
      bankOptionItems,
      currencyOptions,
      normalizeCurrencyInput,
      selectedLevelBrand,
      activeLevelGroup,
      toggleLevelBrand,
      rules,
      formatCardNumber,
      parseCardNumber,
      handleExpiryInput,
      limitInputText,
      handleLimitInput,
      annualFeeInputText,
      handleAnnualFeeInput,
      detectedNetwork,
      previewMaskedNumber,
      missingRequiredItems,
      resolveCardImageSrc,
      cardImageLabel,
      handleCancel,
      handleSubmit,
      triggerImagePicker,
      handleCardImageInput,
      removeCardImage,
      dataUrlByteSize,
      formatFileSize,
      formatImageUploadTime,
      cardImagesTotalSize,
      handleLimitSharingChange,
      existingSharedLimitCard,
      cardNumberReadOnly,
      cvvReadOnly,
      isCreditCard
    }
  }
}
</script>

<style lang="scss">
/* 非 scoped 样式块：严格以 .cc-editor-dialog 为根前缀，确保浅色与暗色主题一致呈现 */
.cc-editor-dialog.el-dialog {
  --cc-accent: #3465cd;
  --cc-accent-soft: rgba(52, 101, 205, 0.11);
  --cc-accent-border: rgba(52, 101, 205, 0.36);
  --cc-bg: #eef2fa;
  --cc-rail-bg: rgba(246, 248, 255, 0.65);
  --cc-panel-bg: rgba(255, 255, 255, 0.88);
  --cc-input-bg: rgba(238, 242, 250, 0.72);
  --cc-line: rgba(52, 101, 205, 0.14);
  --cc-edge: rgba(255, 255, 255, 0.82);
  --cc-text: #1c2434;
  --cc-muted: #66738c;
  --cc-success: #28775f;
  --cc-warning: #9a6118;
  --cc-card-grad-start: #5686c1;
  --cc-card-grad-end: #1d375c;

  padding: 0;
  border-radius: 16px;
  overflow: hidden;
  background: var(--cc-bg);
  border: 1px solid var(--cc-line);
  box-shadow: 0 24px 60px rgba(15, 23, 42, 0.22);

  .el-dialog__header {
    margin: 0;
    padding: 0;
  }

  .el-dialog__body {
    padding: 0;
    color: var(--cc-text);
  }

  .el-dialog__footer {
    padding: 0;
  }

  .cc-autofill-trap {
    position: absolute;
    top: -9999px;
    left: -9999px;
    width: 0;
    height: 0;
    opacity: 0;
    pointer-events: none;
  }

  .cc-editor-header {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 16px 22px;
    border-bottom: 1px solid var(--cc-line);
    background: var(--cc-panel-bg);
  }

  .cc-editor-header-left {
    display: flex;
    align-items: center;
    gap: 12px;
  }

  .cc-editor-header-icon {
    width: 38px;
    height: 38px;
    border-radius: 11px;
    display: flex;
    align-items: center;
    justify-content: center;
    color: var(--cc-accent);
    background: var(--cc-accent-soft);
    border: 1px solid var(--cc-line);

    svg {
      width: 19px;
      height: 19px;
    }
  }

  .cc-editor-title {
    margin: 0;
    font-size: 18px;
    font-weight: 600;
    line-height: 1.25;
    color: var(--cc-text);
  }

  .cc-editor-subtitle {
    margin: 2px 0 0;
    font-size: 12px;
    color: var(--cc-muted);
  }

  .cc-editor-close {
    width: 30px;
    height: 30px;
    border: none;
    border-radius: 8px;
    background: transparent;
    color: var(--cc-muted);
    cursor: pointer;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    transition: background 0.15s ease, color 0.15s ease;

    svg {
      width: 16px;
      height: 16px;
    }

    &:hover {
      background: var(--cc-accent-soft);
      color: var(--cc-text);
    }
  }

  .cc-editor-body {
    display: grid;
    grid-template-columns: 274px minmax(0, 1fr);
    min-height: 495px;
    max-height: 68vh;
  }

  /* 左侧栏 */
  .cc-editor-rail {
    display: flex;
    flex-direction: column;
    gap: 14px;
    padding: 18px;
    background: var(--cc-rail-bg);
    border-right: 1px solid var(--cc-line);
  }

  .cc-preview-card {
    position: relative;
    height: 148px;
    border-radius: 13px;
    padding: 14px;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
    color: #fff;
    overflow: hidden;
    background: linear-gradient(135deg, var(--cc-card-grad-start), var(--cc-card-grad-end));
    border: 1px solid rgba(255, 255, 255, 0.25);
    box-shadow: 0 10px 22px rgba(29, 55, 92, 0.22);

    &.is-debit {
      background: linear-gradient(135deg, #3c7b6a, #173a32);
    }
  }

  .cc-preview-rings {
    position: absolute;
    inset: 0;
    pointer-events: none;

    .ring-a,
    .ring-b {
      position: absolute;
      width: 200px;
      height: 200px;
      border-radius: 50%;
      border: 1px solid rgba(255, 255, 255, 0.15);
    }

    .ring-a {
      top: -92px;
      right: -82px;
    }

    .ring-b {
      top: -115px;
      right: -54px;
      border-color: rgba(255, 255, 255, 0.1);
    }
  }

  .cc-preview-top {
    position: relative;
    z-index: 1;
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
  }

  .cc-preview-bank-wrap {
    display: flex;
    align-items: center;
    gap: 9px;
    min-width: 0;
  }

  .cc-preview-bank-logo {
    width: 30px;
    height: 26px;
  }

  .cc-preview-bank-info {
    min-width: 0;
  }

  .cc-preview-bank-name {
    font-size: 13px;
    font-weight: 600;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .cc-preview-card-level {
    font-size: 11px;
    opacity: 0.86;
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .cc-preview-wave {
    width: 16px;
    height: 16px;
    flex-shrink: 0;
    opacity: 0.85;
  }

  .cc-preview-number {
    position: relative;
    z-index: 1;
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    font-size: 14px;
    font-weight: 500;
    letter-spacing: 1px;
  }

  .cc-preview-bottom {
    position: relative;
    z-index: 1;
    display: flex;
    align-items: center;
    justify-content: space-between;
  }

  .cc-preview-valid {
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    font-size: 11px;
    opacity: 0.92;
  }

  .cc-preview-network {
    width: 38px;
    height: 22px;
  }

  .cc-preview-network-fallback {
    display: inline-flex;
    width: 26px;
    height: 20px;
    opacity: 0.85;

    svg {
      width: 100%;
      height: 100%;
    }
  }

  .cc-category-switch {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 6px;
    padding: 4px;
    border-radius: 10px;
    background: var(--cc-input-bg);
    border: 1px solid var(--cc-line);
  }

  .cc-category-btn {
    border: 1px solid transparent;
    border-radius: 7px;
    background: transparent;
    color: var(--cc-muted);
    font-size: 12px;
    font-weight: 500;
    padding: 6px 8px;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    gap: 5px;
    cursor: pointer;
    transition: all 0.15s ease;

    svg {
      width: 14px;
      height: 14px;
    }

    &.active {
      background: var(--cc-panel-bg);
      color: var(--cc-accent);
      font-weight: 600;
      border-color: var(--cc-accent-border);
      box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
    }
  }

  .cc-rail-divider {
    height: 1px;
    background: var(--cc-line);
  }

  .cc-section-nav {
    display: flex;
    flex-direction: column;
    gap: 6px;
  }

  .cc-section-nav-item {
    width: 100%;
    border: 1px solid transparent;
    border-radius: 10px;
    padding: 9px 10px;
    background: transparent;
    display: flex;
    align-items: center;
    gap: 10px;
    text-align: left;
    cursor: pointer;
    transition: all 0.15s ease;

    &:hover {
      background: var(--cc-accent-soft);
    }

    &.active {
      background: var(--cc-panel-bg);
      border-color: var(--cc-accent-border);
    }
  }

  .cc-nav-icon {
    width: 28px;
    height: 28px;
    border-radius: 8px;
    flex-shrink: 0;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    color: var(--cc-muted);
    background: var(--cc-input-bg);

    svg {
      width: 15px;
      height: 15px;
    }

    .cc-section-nav-item.active & {
      color: var(--cc-accent);
      background: var(--cc-accent-soft);
    }
  }

  .cc-nav-copy {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 2px;
  }

  .cc-nav-title {
    font-size: 13px;
    font-weight: 500;
    color: var(--cc-text);

    .cc-section-nav-item.active & {
      color: var(--cc-accent);
      font-weight: 600;
    }
  }

  .cc-nav-sub {
    font-size: 11px;
    color: var(--cc-muted);
    white-space: nowrap;
    overflow: hidden;
    text-overflow: ellipsis;
  }

  .cc-nav-status {
    flex-shrink: 0;
    display: inline-flex;
    align-items: center;

    &.is-ready {
      color: var(--cc-success);

      svg {
        width: 14px;
        height: 14px;
      }
    }

    &.is-pending .cc-nav-dot {
      width: 8px;
      height: 8px;
      border-radius: 50%;
      border: 1.5px dashed var(--cc-warning);
    }
  }

  .cc-progress-box {
    margin-top: auto;
    padding: 12px;
    border-radius: 10px;
    background: var(--cc-panel-bg);
    border: 1px solid var(--cc-line);
  }

  .cc-progress-title {
    display: flex;
    align-items: center;
    gap: 7px;
    font-size: 12px;
    font-weight: 600;
    color: var(--cc-warning);

    .cc-progress-box.is-ready & {
      color: var(--cc-success);
    }
  }

  .cc-progress-dot {
    width: 7px;
    height: 7px;
    border-radius: 50%;
    background: currentColor;
  }

  .cc-progress-desc {
    margin: 5px 0 0;
    font-size: 11px;
    line-height: 1.45;
    color: var(--cc-muted);
  }

  /* 右侧表单内容区 */
  .cc-editor-content {
    padding: 20px;
    overflow-y: auto;
  }

  .cc-section-stack {
    display: flex;
    flex-direction: column;
    gap: 16px;
  }

  .cc-card-panel {
    padding: 16px 18px;
    border-radius: 12px;
    background: var(--cc-panel-bg);
    border: 1px solid var(--cc-edge);
    box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
    display: flex;
    flex-direction: column;
    gap: 14px;
  }

  .cc-panel-title-row {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
  }

  .cc-panel-title {
    display: inline-flex;
    align-items: center;
    gap: 7px;
    font-size: 13px;
    font-weight: 600;
    color: var(--cc-accent);

    svg {
      width: 15px;
      height: 15px;
    }
  }

  .cc-panel-divider {
    height: 1px;
    background: var(--cc-line);
  }

  .cc-grid {
    display: grid;
    gap: 14px;
    align-items: start;
  }

  .cc-grid-2 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .cc-grid-3 {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .cc-grid-3-mixed {
    grid-template-columns: minmax(0, 1.15fr) minmax(0, 1.05fr) 118px;
  }

  .cc-field {
    margin-bottom: 0;
    display: flex;
    flex-direction: column;
    gap: 6px;

    .el-form-item__content {
      margin-left: 0 !important;
      display: flex;
      flex-direction: column;
      align-items: stretch;
      line-height: normal;
    }

    .el-select,
    .el-input,
    .el-date-editor.el-input {
      width: 100%;
    }
  }

  .cc-label {
    display: block;
    font-size: 12px;
    font-weight: 500;
    color: var(--cc-muted);
    margin-bottom: 4px;
  }

  .cc-req {
    color: #e55353;
  }

  .cc-mono-input .el-input__inner {
    font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  }

  .cc-input-network-mark {
    width: 32px;
    height: 20px;
  }

  .cc-currency-option {
    display: flex;
    justify-content: space-between;
    align-items: center;
    width: 100%;
  }

  .cc-currency-name {
    font-size: 12px;
    color: var(--el-text-color-secondary);
    margin-left: 16px;
  }

  /* 两行左对齐胶囊卡等级选择器 */
  .cc-level-rows {
    display: flex;
    flex-direction: column;
    gap: 10px;
  }

  .cc-chip-row {
    display: flex;
    align-items: center;
    gap: 10px;
  }

  .cc-chip-label {
    width: 44px;
    flex-shrink: 0;
    font-size: 12px;
    color: var(--cc-muted);
  }

  .cc-choice-block {
    display: flex;
    flex-direction: column;
    gap: 8px;
  }

  .cc-chip-group {
    display: flex;
    flex-wrap: wrap;
    gap: 7px;
  }

  .cc-chip-btn,
  .cc-chip-pill {
    border: 1px solid var(--cc-line);
    background: var(--cc-input-bg);
    color: var(--cc-muted);
    font-size: 12px;
    font-weight: 500;
    padding: 5px 12px;
    cursor: pointer;
    transition: all 0.15s ease;

    &:hover {
      border-color: var(--cc-accent-border);
      color: var(--cc-text);
    }
  }

  .cc-chip-btn {
    border-radius: 8px;

    &.active {
      background: var(--cc-accent-soft);
      border-color: var(--cc-accent-border);
      color: var(--cc-accent);
      font-weight: 600;
    }
  }

  .cc-chip-pill {
    border-radius: 999px;

    &.active {
      background: var(--cc-accent);
      border-color: var(--cc-accent);
      color: #fff;
      font-weight: 600;
    }
  }

  .cc-level-hint {
    margin: 0;
    padding-left: 54px;
    font-size: 11.5px;
    color: var(--cc-muted);
  }

  .cc-shared-row {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 10px;
  }

  .cc-shared-tip {
    font-size: 12px;
    color: var(--cc-muted);

    &.is-highlight {
      color: var(--cc-accent);
      font-weight: 500;
    }
  }

  /* 卡片媒体 */
  .cc-media-header-right {
    display: flex;
    align-items: center;
    gap: 10px;
  }

  .cc-media-count {
    font-size: 12px;
    color: var(--cc-muted);
  }

  .card-media-input {
    display: none;
  }

  .card-media-grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(156px, 1fr));
    gap: 12px;
  }

  .card-media-item {
    overflow: hidden;
    border: 1px solid var(--cc-line);
    border-radius: 9px;
    background: var(--cc-input-bg);

    img {
      display: block;
      width: 100%;
      aspect-ratio: 1.586;
      object-fit: cover;
      background: #111827;
    }
  }

  .card-media-meta {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 6px;
    padding: 6px 8px;
    font-size: 12px;
  }

  .card-media-meta-text {
    display: grid;
    min-width: 0;
    gap: 2px;

    span {
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      color: var(--cc-text);
    }

    small {
      font-size: 10.5px;
      color: var(--cc-muted);
      white-space: nowrap;
      overflow: hidden;
      text-overflow: ellipsis;
    }
  }

  .cc-media-empty {
    margin: 0;
    font-size: 12px;
    color: var(--cc-muted);
  }

  /* 底部工具栏 */
  .cc-editor-footer {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 12px;
    padding: 13px 22px;
    border-top: 1px solid var(--cc-line);
    background: var(--cc-panel-bg);
  }

  .cc-footer-left {
    min-width: 0;
  }

  .cc-footer-note {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    font-size: 12px;
    color: var(--cc-muted);

    svg {
      width: 13px;
      height: 13px;
    }
  }

  .cc-footer-error {
    font-size: 12px;
    font-weight: 500;
    color: #e55353;
  }

  .cc-footer-actions {
    display: flex;
    align-items: center;
    gap: 8px;
  }
}

/* 暗色主题完美融入现有赛博暗夜玻璃风 */
html.dark .cc-editor-dialog.el-dialog {
  --cc-accent: #38bdf8;
  --cc-accent-soft: rgba(56, 189, 248, 0.14);
  --cc-accent-border: rgba(56, 189, 248, 0.4);
  --cc-bg: #0f172a;
  --cc-rail-bg: rgba(15, 23, 42, 0.82);
  --cc-panel-bg: rgba(30, 41, 59, 0.72);
  --cc-input-bg: rgba(15, 23, 42, 0.62);
  --cc-line: rgba(148, 163, 184, 0.18);
  --cc-edge: rgba(148, 163, 184, 0.18);
  --cc-text: #f1f5f9;
  --cc-muted: #94a3b8;
  --cc-success: #4ade80;
  --cc-warning: #fbbf24;
  --cc-card-grad-start: #1e4b7a;
  --cc-card-grad-end: #0f2340;

  box-shadow: 0 28px 70px rgba(0, 0, 0, 0.55);

  .cc-chip-pill.active {
    color: #0b1220;
  }
}

@media (max-width: 760px) {
  .cc-editor-dialog.el-dialog {
    width: 94vw !important;

    .cc-editor-body {
      grid-template-columns: 1fr;
      max-height: 74vh;
      overflow-y: auto;
    }

    .cc-editor-rail {
      border-right: none;
      border-bottom: 1px solid var(--cc-line);
    }

    .cc-grid-2,
    .cc-grid-3,
    .cc-grid-3-mixed {
      grid-template-columns: 1fr;
    }
  }
}
</style>
