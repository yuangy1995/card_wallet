<template>
  <div class="search-form-clean">
    <el-form :inline="true" :model="formData" :label-width="labelWidth" size="small">
      <div class="form-grid-layout">
        <el-form-item label="卡类别">
          <el-select v-model="formData.cardCategory" placeholder="请选择卡类别" filterable clearable multiple collapse-tags>
            <el-option
              v-for="item in options.cardCategory"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="别名">
          <el-input v-model="formData.alias" autocomplete="off" clearable />
        </el-form-item>
        <el-form-item label="国家">
          <el-select v-model="formData.country" placeholder="请选择国家" filterable allow-create clearable multiple collapse-tags>
            <el-option 
              v-for="(item, index) in options.countryData" 
              :key="index"
              :label="item.chineseName" 
              :value="item.chineseName" 
            />
          </el-select>
        </el-form-item>
        <el-form-item label="银行">
          <el-select
            v-model="formData.bank"
            placeholder="请选择银行"
            filterable
            allow-create
            clearable
            multiple
            collapse-tags
            popper-class="bank-select-popper"
          >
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
        <el-form-item label="卡号">
          <el-input v-model="formData.cardNumber" autocomplete="off" clearable />
        </el-form-item>
        <el-form-item label="等级">
          <el-select v-model="formData.level" placeholder="请选择等级" filterable clearable multiple collapse-tags>
            <el-option 
              v-for="item in options.cardLevel" 
              :key="item.name" 
              :label="item.name"
              :value="item.chineseName" 
            />
          </el-select>
        </el-form-item>
        <el-form-item label="额度">
          <el-input v-model="formData.limit" autocomplete="off" clearable />
        </el-form-item>
        <el-form-item label="币种">
          <el-select v-model="formData.type" placeholder="请选择币种" filterable clearable multiple collapse-tags>
            <el-option 
              v-for="item in options.currencyList" 
              :key="item.name" 
              :label="item.name"
              :value="item.chineseName" 
            />
          </el-select>
        </el-form-item>
        <el-form-item label="年费达标">
          <el-select v-model="formData.isQualified" placeholder="请选择" filterable clearable multiple collapse-tags>
            <el-option 
              v-for="item in options.isQualified" 
              :key="item.name" 
              :label="item.name"
              :value="item.value" 
            />
          </el-select>
        </el-form-item>
        <el-form-item label="权益">
          <el-input v-model="formData.equity" autocomplete="off" clearable />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="formData.remark" autocomplete="off" clearable />
        </el-form-item>
      </div>
    </el-form>
  </div>
</template>

<script>
import { computed, inject, unref } from 'vue'
import { matchIssuer } from '@/utils/walletLogoCatalog'

export default {
  name: 'SearchForm',
  props: {
    modelValue: {
      type: Object,
      required: true
    },
    labelWidth: {
      type: String,
      default: '70px'
    },
    options: {
      type: Object,
      required: true
    }
  },
  emits: ['update:modelValue'],
  setup(props, { emit }) {
    const formData = computed({
      get: () => props.modelValue,
      set: (value) => emit('update:modelValue', value)
    })

    const theme = inject('theme', null)
    const isDarkTheme = computed(() => Boolean(unref(theme?.isDarkMode)))

    const bankOptionItems = computed(() => {
      const dark = isDarkTheme.value
      const base = import.meta.env.BASE_URL
      return (props.options?.bankList || []).map(item => {
        const issuer = matchIssuer(item.chineseName || item.name)
        return {
          value: item.chineseName,
          label: item.name,
          logoSrc: issuer ? `${base}wallet-brands/${issuer.resource}${dark ? '_card' : ''}.webp` : ''
        }
      })
    })

    return {
      formData,
      bankOptionItems
    }
  }
}
</script>
