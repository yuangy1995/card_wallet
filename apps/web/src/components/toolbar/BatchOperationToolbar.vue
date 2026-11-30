<template>
  <div class="batch-operation-toolbar" v-if="selectedCount > 0">
    <div class="toolbar-content">
      <div class="selection-info">
        <el-icon><Select /></el-icon>
        <span>已选择 {{ selectedCount }} 项</span>
        <el-button link type="primary" @click="$emit('clear-selection')">
          取消选择
        </el-button>
      </div>
      
      <div class="operation-buttons">
        <el-button 
          type="danger" 
          :icon="Delete" 
          @click="handleBatchDelete"
          :disabled="selectedCount === 0"
        >
          批量删除
        </el-button>
        
        <el-dropdown @command="handleBatchCommand" trigger="click">
          <el-button type="primary" :icon="Setting">
            批量操作
            <el-icon class="el-icon--right"><ArrowDown /></el-icon>
          </el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="mark-qualified">
                <el-icon><CircleCheck /></el-icon>
                确认本周期达标
              </el-dropdown-item>
              <el-dropdown-item command="mark-unqualified">
                <el-icon><CircleClose /></el-icon>
                标记为未达标
              </el-dropdown-item>
              <el-dropdown-item command="update-annual-fee" divided>
                <el-icon><Money /></el-icon>
                批量更新年费
              </el-dropdown-item>
              <el-dropdown-item command="update-validity" >
                <el-icon><Calendar /></el-icon>
                批量更新有效期
              </el-dropdown-item>
              <el-dropdown-item command="mark-credit" divided>
                <el-icon><CreditCard /></el-icon>
                改为信用卡
              </el-dropdown-item>
              <el-dropdown-item command="mark-debit">
                <el-icon><Wallet /></el-icon>
                改为储蓄卡
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        
        <el-button 
          :icon="Select" 
          @click="$emit('toggle-select-all')"
        >
          {{ isAllSelected ? '取消全选' : '全选' }}
        </el-button>
      </div>
    </div>
  </div>
</template>

<script>
import { computed } from 'vue'
import { 
  Delete, 
  Setting, 
  ArrowDown, 
  CircleCheck, 
  Calendar,
  Select,
  CircleClose,
  Money,
  CreditCard,
  Wallet
} from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { isCreditCard } from '@/utils/cardReminderRules'

export default {
  name: 'BatchOperationToolbar',
  components: {
    Delete,
    Setting,
    ArrowDown,
    CircleCheck,
    Calendar,
    Select,
    CircleClose,
    Money,
    CreditCard,
    Wallet
  },
  props: {
    selectedRows: {
      type: Array,
      default: () => []
    },
    totalCount: {
      type: Number,
      default: 0
    }
  },
  emits: [
    'batch-delete', 
    'batch-update-status',
    'batch-update-annual-fee',
    'batch-update-validity',
    'batch-update-category',
    'clear-selection',
    'toggle-select-all'
  ],
  setup(props, { emit }) {
    const selectedCount = computed(() => props.selectedRows.length)
    
    const isAllSelected = computed(() => {
      return props.totalCount > 0 && selectedCount.value === props.totalCount
    })

    const handleBatchDelete = async () => {
      try {
        await ElMessageBox.confirm(
              `确定要删除选中的 ${selectedCount.value} 张卡片吗？此操作不可撤销。`,
          '批量删除确认',
          {
            confirmButtonText: '删除',
            cancelButtonText: '取消',
            type: 'warning',
            confirmButtonClass: 'el-button--danger'
          }
        )
        
        emit('batch-delete', props.selectedRows)
      } catch {
        // 用户取消删除
      }
    }

    const handleBatchCommand = async (command) => {
      const count = selectedCount.value
      const creditCount = props.selectedRows.filter(isCreditCard).length
      
      switch (command) {
        case 'mark-qualified':
          if (creditCount === 0) {
            ElMessage.warning('请选择信用卡执行年费状态操作')
            return
          }
          try {
            await ElMessageBox.confirm(
              `确定选中的 ${creditCount} 张信用卡本周期均已达标吗？确认后年费日期将分别顺延一年。`,
              '批量确认本周期达标',
              { type: 'info' }
            )
            emit('batch-update-status', { rows: props.selectedRows, status: '1' })
          } catch {
            // 用户取消
          }
          break
          
        case 'mark-unqualified':
          if (creditCount === 0) {
            ElMessage.warning('请选择信用卡执行年费状态操作')
            return
          }
          try {
            await ElMessageBox.confirm(
              `确定要将选中的 ${creditCount} 张信用卡标记为未达标吗？`,
              '批量标记未达标',
              { type: 'info' }
            )
            emit('batch-update-status', { rows: props.selectedRows, status: '2' })
          } catch {
            // 用户取消
          }
          break
          
        case 'update-annual-fee':
          // 这里可以打开一个对话框来批量更新年费
          emit('batch-update-annual-fee', props.selectedRows)
          break
          
        case 'update-validity':
          // 这里可以打开一个对话框来批量更新有效期
          emit('batch-update-validity', props.selectedRows)
          break

        case 'mark-credit':
        case 'mark-debit':
          try {
            const category = command === 'mark-credit' ? 'credit' : 'debit'
            const label = category === 'credit' ? '信用卡' : '储蓄卡'
            await ElMessageBox.confirm(
              `确定要将选中的 ${count} 张卡片改为${label}吗？`,
              '批量修改卡类别',
              { type: 'info' }
            )
            emit('batch-update-category', { rows: props.selectedRows, category })
          } catch {
            // 用户取消
          }
          break
      }
    }

    return {
      selectedCount,
      isAllSelected,
      handleBatchDelete,
      handleBatchCommand,
      Delete,
      Setting,
      Select
    }
  }
}
</script>

<style lang="scss" scoped>
.batch-operation-toolbar {
  background: #f8f9fa;
  border: 1px solid #e9ecef;
  border-radius: 8px;
  padding: 16px;
  margin-bottom: 16px;
  box-shadow: 0 2px 4px rgba(0, 0, 0, 0.1);
  transition: all 0.3s ease;

  .toolbar-content {
    display: flex;
    justify-content: space-between;
    align-items: center;
    flex-wrap: wrap;
    gap: 12px;
  }

  .selection-info {
    display: flex;
    align-items: center;
    gap: 8px;
    color: #606266;
    font-size: 14px;

    .el-icon {
      color: #409eff;
    }
  }

  .operation-buttons {
    display: flex;
    gap: 12px;
    flex-wrap: wrap;
  }
}

// 响应式设计
@media (max-width: 768px) {
  .batch-operation-toolbar {
    padding: 12px;
    
    .toolbar-content {
      flex-direction: column;
      align-items: stretch;
      gap: 12px;
    }
    
    .selection-info {
      justify-content: center;
    }
    
    .operation-buttons {
      justify-content: center;
      
      .el-button {
        flex: 1;
        min-width: 0;
      }
    }
  }
}

</style>

<style lang="scss">
html.dark .batch-operation-toolbar {
  background: rgba(15, 23, 42, 0.85);
  border-color: rgba(0, 242, 254, 0.22);
  color: #e2e8f0;

  .selection-info {
    color: #cbd5e1;
  }
}
</style>
