<template>
  <div class="detail-block">
    <div class="detail-title">{{ title }}</div>
    <div v-if="changes.length === 0" class="empty-change">无</div>
    <div
      v-for="(change, idx) in changes"
      :key="`${change.cardId || idx}-${change.kind || ''}-${idx}`"
      class="change-card"
    >
      <div class="change-card-title">
        <span class="change-kind">{{ kindText(change.kind) }}</span>
        <strong>{{ change.cardName }}</strong>
        <span class="change-field-count">{{ change.fields?.length || 0 }} 项明细</span>
      </div>
      <div v-if="!change.fields?.length" class="empty-change">该旧记录未保存字段明细</div>
      <div
        v-for="(field, fieldIdx) in change.fields || []"
        :key="`${field.label || fieldIdx}-${fieldIdx}`"
        class="field-row"
      >
        <span class="field-label">{{ field.label }}</span>
        <span class="field-value">{{ field.oldValue || '空' }}</span>
        <span class="field-arrow">→</span>
        <span class="field-value is-new">{{ field.newValue || '空' }}</span>
      </div>
    </div>
  </div>
</template>

<script setup>
defineProps({
  title: { type: String, required: true },
  changes: { type: Array, default: () => [] }
})

const kindText = (kind) => ({
  added: '新增',
  modified: '修改',
  deleted: '删除'
}[kind] || kind || '变更')
</script>

<style scoped>
.detail-block {
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--el-fill-color-light);
}

.detail-title {
  margin-bottom: 8px;
  font-size: 12px;
  font-weight: 700;
  color: var(--el-text-color-secondary);
}

.change-card {
  padding: 8px 0;
  border-top: 1px solid var(--el-border-color-lighter);
}

.change-card:first-of-type {
  border-top: 0;
}

.change-card-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 12px;
}

.change-kind {
  padding: 2px 6px;
  border-radius: 4px;
  color: #fff;
  background: var(--el-color-primary);
}

.change-field-count {
  margin-left: auto;
  color: var(--el-text-color-placeholder);
  font-size: 11px;
  font-weight: 500;
}

.field-row {
  display: grid;
  grid-template-columns: 70px minmax(0, 1fr) 16px minmax(0, 1fr);
  align-items: center;
  gap: 8px;
  min-width: 0;
  margin-top: 4px;
  font-size: 12px;
}

.field-label {
  color: var(--el-text-color-secondary);
}

.field-value {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.field-value.is-new {
  color: var(--el-color-primary);
  font-weight: 600;
}

.field-arrow,
.empty-change {
  color: var(--el-text-color-placeholder);
}
</style>
