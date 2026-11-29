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
          <el-select v-model="formData.bank" placeholder="请选择银行" filterable allow-create clearable multiple collapse-tags>
            <el-option 
              v-for="item in options.bankList" 
              :key="item.name" 
              :label="item.name"
              :value="item.chineseName" 
            />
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
import { computed } from 'vue'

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

    return {
      formData
    }
  }
}
</script>
