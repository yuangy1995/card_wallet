<template>
  <div class="secure-field">
    <el-tooltip
      placement="top"
      :disabled="!visible || !canCopy"
      effect="dark"
      popper-class="copy-tooltip-popper"
    >
      <template #content>
        <span style="color: #ffffff !important; font-weight: 600; font-size: 12px; letter-spacing: 0.5px;">
          {{ type === 'cvv' ? '点击安全码一键复制（60秒后自动清空）' : '点击卡号一键复制（60秒后自动清空）' }}
        </span>
      </template>
      <span 
        :class="['secure-text', type, { 'is-clickable': visible && canCopy }]"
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

const AUTO_HIDE_MS = 5000
const CLIPBOARD_CLEAR_MS = 60000
let clipboardClearTimer = null
let lastCopiedSensitiveValue = ''

const scheduleClipboardClear = (copiedValue) => {
  if (clipboardClearTimer) {
    clearTimeout(clipboardClearTimer)
    clipboardClearTimer = null
  }
  lastCopiedSensitiveValue = copiedValue
  clipboardClearTimer = setTimeout(async () => {
    clipboardClearTimer = null
    if (!lastCopiedSensitiveValue || typeof navigator === 'undefined' || !navigator.clipboard?.writeText) return
    try {
      if (navigator.clipboard.readText) {
        const current = await navigator.clipboard.readText()
        if (current !== lastCopiedSensitiveValue) return
      }
      await navigator.clipboard.writeText('')
    } catch {
      // 浏览器未授予剪贴板读取或后台焦点受限时静默忽略
    } finally {
      lastCopiedSensitiveValue = ''
    }
  }, CLIPBOARD_CLEAR_MS)
}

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
    const canCopy = computed(() => props.type === 'cardNumber' || props.type === 'cvv')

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
        // 5 秒后自动重新隐藏，与原生端防窥时长对齐
        timer = setTimeout(() => {
          visible.value = false
          timer = null
          emit('visibility-change', { 
            id: props.id,
            type: props.type,
            isVisible: false 
          })
        }, AUTO_HIDE_MS)
      }
    }

    // 仅在卡号或安全码展开时允许点击复制，并在 60 秒后尝试自动清空剪贴板
    const copyValue = () => {
      if (!visible.value || !canCopy.value) return
      
      const cleanNum = props.type === 'cardNumber'
        ? props.value.replace(/\D/g, '')
        : String(props.value || '').trim()
      if (!cleanNum) return
      const successMsg = props.type === 'cvv' ? '安全码已复制（60秒后自动清空）' : '卡号已复制（60秒后自动清空）'

      const fallbackCopy = () => {
        const input = document.createElement('input')
        input.value = cleanNum
        document.body.appendChild(input)
        input.select()
        try {
          if (document.execCommand('copy')) {
            scheduleClipboardClear(cleanNum)
            ElMessage.success(successMsg)
          } else {
            throw new Error('copy failed')
          }
        } catch {
          ElNotification.error({
            title: '复制失败',
            message: '请手动复制敏感信息'
          })
        }
        document.body.removeChild(input)
      }

      if (navigator.clipboard?.writeText) {
        navigator.clipboard.writeText(cleanNum).then(() => {
          scheduleClipboardClear(cleanNum)
          ElMessage.success(successMsg)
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
      canCopy,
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
  background: #ecf0f5;
  border-radius: 6px;
  border: 1px solid #d7e0ea;
  transition: all 0.2s ease;
}

.secure-field:hover {
  background: #e5ebf2;
  border-color: #c2cedb;
}

.secure-text {
  font-family: 'JetBrains Mono', 'Fira Code', 'SF Mono', Monaco, Consolas, monospace;
  font-size: 14px;
  font-weight: 600;
  color: #1f2937;
  letter-spacing: 0.08em;
  display: inline-block;
  transition: all 0.2s ease;
}

.secure-text.cardNumber {
  min-width: 150px;
  user-select: none;
}

.secure-text.cardNumber.is-clickable,
.secure-text.cvv.is-clickable {
  cursor: copy; /* 可点击复制样式 */
}

.secure-text.cardNumber.is-clickable:hover,
.secure-text.cvv.is-clickable:hover {
  color: var(--el-color-primary) !important;
  text-shadow: none;
  transform: scale(1.01);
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
