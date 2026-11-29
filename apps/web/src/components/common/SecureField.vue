<template>
  <div class="secure-field">
    <el-tooltip
      placement="top"
      :disabled="!visible || type !== 'cardNumber'"
      effect="dark"
      popper-class="copy-tooltip-popper"
    >
      <template #content>
        <span style="color: #ffffff !important; font-weight: 600; font-size: 12px; letter-spacing: 0.5px;">
          点击卡号一键复制
        </span>
      </template>
      <span 
        :class="['secure-text', type, { 'is-clickable': visible && type === 'cardNumber' }]"
        @click.stop="copyValue"
      >
        {{ displayValue }}
      </span>
    </el-tooltip>
    <el-icon class="secure-icon" @click="toggleVisibility">
      <component :is="visible ? Hide : View" />
    </el-icon>
  </div>
</template>

<script>
import { ref, computed, onUnmounted } from 'vue'
import { View, Hide } from '@element-plus/icons-vue'
import { ElNotification, ElMessage } from 'element-plus'

export default {
  name: 'SecureField',
  components: {
    View,
    Hide
  },
  props: {
    // 要显示的值
    value: {
      type: String,
      required: true
    },
    // 掩码起始位置
    maskStart: {
      type: Number,
      default: 0
    },
    // 掩码结束位置
    maskEnd: {
      type: Number,
      default: 0
    },
    // 是否全部掩码
    maskAll: {
      type: Boolean,
      default: false
    },
    // 字段类型
    type: {
      type: String,
      required: true
    },
    // 记录ID
    id: {
      type: [String, Number],
      required: true
    }
  },
  emits: ['visibility-change'],
  setup(props, { emit }) {
    const visible = ref(false)
    let timer = null

    // 显示值的计算属性
    const displayValue = computed(() => {
      if (!props.value) return ''
      
      // 移除所有非数字字符
      const cleanValue = props.value.replace(/\D/g, '')
      
      if (!visible.value) {
        if (props.maskAll) {
          return '•'.repeat(cleanValue.length)
        }
        
        const start = Math.max(0, Math.min(props.maskStart, cleanValue.length))
        const rawEnd = props.maskEnd ? Math.min(props.maskEnd, cleanValue.length) : cleanValue.length
        const end = Math.max(start, rawEnd)
        const masked = '•'.repeat(Math.max(0, end - start))
        
        // 对卡号进行分组显示
        if (props.type === 'cardNumber') {
          const visibleStart = cleanValue.slice(0, start)
          const visibleEnd = cleanValue.slice(end)
          
          // 将数字分成4个一组
          return (visibleStart + masked + visibleEnd).replace(/(.{4})/g, '$1 ').trim()
        }
        
        return cleanValue.slice(0, start) + 
               masked + 
               cleanValue.slice(end)
      }
      
      // 显示完整卡号时的格式化
      if (props.type === 'cardNumber') {
        return cleanValue.replace(/(.{4})/g, '$1 ').trim()
      }
      
      return props.value
    })

    // 切换可见性
    const toggleVisibility = () => {
      visible.value = !visible.value
      emit('visibility-change', { 
        id: props.id,
        type: props.type,
        isVisible: visible.value 
      })

      if (timer) {
        clearTimeout(timer)
        timer = null
      }
      if (visible.value) {
        // 30秒后自动隐藏
        timer = setTimeout(() => {
          visible.value = false
          timer = null
          emit('visibility-change', { 
            id: props.id,
            type: props.type,
            isVisible: false 
          })
        }, 30000)
      }
    }

    // 复制卡号逻辑 (仅在卡号全部展示时允许点击复制，写入纯卡号并提示)
    const copyValue = () => {
      if (!visible.value || props.type !== 'cardNumber') return
      
      const cleanNum = props.value.replace(/\D/g, '')
      if (!cleanNum) return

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
          ElNotification.error({
            title: '复制失败',
            message: '请手动复制卡号'
          })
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

    // 组件销毁时清除定时器
    onUnmounted(() => {
      if (timer) {
        clearTimeout(timer)
        timer = null
      }
    })

    return {
      visible,
      displayValue,
      toggleVisibility,
      copyValue,
      View,
      Hide
    }
  }
}
</script>

<style scoped>
.secure-field {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 4px 8px;
  background: rgba(241, 245, 249, 0.5);
  border-radius: 6px;
  border: 1px solid rgba(226, 232, 240, 0.8);
  transition: all 0.3s cubic-bezier(0.4, 0, 0.2, 1);
}

.secure-field:hover {
  background: rgba(241, 245, 249, 0.8);
  border-color: rgba(203, 213, 225, 0.8);
}

.secure-text {
  font-family: 'JetBrains Mono', 'Fira Code', 'SF Mono', Monaco, Consolas, monospace;
  font-size: 14px;
  font-weight: 600;
  color: #334155;
  letter-spacing: 0.08em;
  display: inline-block;
  transition: all 0.2s ease;
}

.secure-text.cardNumber {
  min-width: 150px;
  user-select: none;
}

.secure-text.cardNumber.is-clickable {
  cursor: copy; /* 可点击复制样式 */
}

.secure-text.cardNumber.is-clickable:hover {
  color: var(--el-color-primary) !important;
  text-shadow: 0 0 10px rgba(0, 242, 254, 0.6) !important;
  transform: scale(1.02);
}

.secure-text.cvv {
  min-width: 30px;
}

.secure-icon {
  cursor: pointer;
  color: #94a3b8;
  transition: all 0.2s cubic-bezier(0.4, 0, 0.2, 1);
  font-size: 15px;
}

.secure-icon:hover {
  color: #475569;
  transform: scale(1.15);
}
</style>
