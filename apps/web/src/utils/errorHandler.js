/**
 * 统一错误处理工具
 */
import { ElMessage } from 'element-plus'

export const handleStorageError = (error, context = '本地存储') => {
  const errorMessage = typeof error === 'string' ? error : error?.message || '操作失败，请重试'
  if (import.meta.env.DEV) {
    console.error(`[STORAGE] ${context}: ${errorMessage}`, error)
  }
  ElMessage({
    message: context ? `${context}失败，请检查浏览器存储权限` : '本地存储操作失败，请重试',
    type: 'error',
    duration: 3000
  })
}
