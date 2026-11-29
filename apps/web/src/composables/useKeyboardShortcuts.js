/**
 * 键盘快捷键 Composable
 */
import { onMounted, onUnmounted } from 'vue'

export function useKeyboardShortcuts(shortcuts = {}) {
  const handleKeydown = (event) => {
    // 检查是否在输入框中
    const activeElement = document.activeElement
    const isInputActive = activeElement && (
      activeElement.tagName === 'INPUT' || 
      activeElement.tagName === 'TEXTAREA' || 
      activeElement.contentEditable === 'true'
    )

    if (!event?.key) return
    const key = event.key.toLowerCase()

    // 输入过程中不触发全局快捷键，避免 Ctrl+S/Ctrl+H 等组合键打断表单录入。
    if (isInputActive && key !== 'escape') {
      return
    }
    const ctrl = event.ctrlKey || event.metaKey
    const shift = event.shiftKey
    const alt = event.altKey

    // 构建快捷键字符串
    let shortcutKey = ''
    if (ctrl) shortcutKey += 'ctrl+'
    if (shift) shortcutKey += 'shift+'
    if (alt) shortcutKey += 'alt+'
    shortcutKey += key

    // 查找匹配的快捷键
    const handler = shortcuts[shortcutKey]
    if (handler && typeof handler === 'function') {
      event.preventDefault()
      handler()
    }
  }

  onMounted(() => {
    document.addEventListener('keydown', handleKeydown)
  })

  onUnmounted(() => {
    document.removeEventListener('keydown', handleKeydown)
  })

  return {
    handleKeydown
  }
}
