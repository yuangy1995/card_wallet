<template>
  <el-dialog
    v-model="visible"
    width="860px"
    top="6vh"
    class="mobile-dialog help-guide-dialog"
    modal-class="help-dialog-modal"
    draggable
    :close-on-click-modal="true"
    :close-on-press-escape="true"
    :show-close="true"
  >
    <template #header>
      <div class="guide-header">
        <span class="guide-header-badge">
          <el-icon><Reading /></el-icon>
        </span>
        <div class="guide-header-text">
          <h3 class="guide-title">卡包使用指南</h3>
          <p class="guide-subtitle">快速掌握卡片管理、筛选统计、隐私安全与多端云同步</p>
        </div>
      </div>
    </template>

    <div class="guide-shell">
      <nav class="guide-sidebar" aria-label="使用指南导航">
        <button
          v-for="tab in sections"
          :key="tab.id"
          type="button"
          class="guide-nav-item"
          :class="{ 'is-active': activeSection === tab.id }"
          @click="selectSection(tab.id)"
        >
          <el-icon class="nav-icon"><component :is="tab.icon" /></el-icon>
          <span class="nav-label">{{ tab.label }}</span>
        </button>

        <div class="sidebar-tip">
          <span class="sidebar-tip-title">快捷呼出</span>
          <div class="sidebar-tip-keys">
            <kbd>Ctrl</kbd><span>+</span><kbd>H</kbd>
            <span class="tip-or">或</span>
            <kbd>F1</kbd>
          </div>
        </div>
      </nav>

      <el-scrollbar ref="contentScrollRef" class="guide-main-scroll">
        <div class="guide-main">
          <!-- 快速开始 -->
          <section v-if="activeSection === 'start'" class="guide-panel">
            <div class="panel-heading">
              <h4>快速开始</h4>
              <p>从录入第一张卡片开始，按自己的习惯切换视图管理所有银行卡。</p>
            </div>

            <div class="guide-card">
              <div class="card-head">
                <span class="step-pill">01</span>
                <h5>添加与维护卡片</h5>
              </div>
              <p class="card-lead">
                点击顶栏的 <strong>新增卡片</strong>，填写地区、发卡行、卡号、有效期、币种、权益、备注和卡片图片等信息。
              </p>
              <ul class="bullet-list">
                <li>卡号和 CVV 默认掩码隐藏，点击眼睛图标可临时查看，展示后会自动重新隐藏。</li>
                <li>有效期统一使用 <code>MM/YY</code> 格式保存，清晰直观。</li>
                <li>信用卡支持同银行共享额度、账单日、还款日、年费追踪与免息期计算。</li>
                <li>储蓄卡专注于地区、银行与币种归类，不计入信用额度、年费和免息期统计。</li>
              </ul>
            </div>

            <div class="card-grid two-cols">
              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><Grid /></el-icon>
                  <h5>表格视图</h5>
                </div>
                <ul class="bullet-list compact">
                  <li>信息密集，适合批量浏览、勾选与核对额度及时间字段。</li>
                  <li>支持行右键菜单快速编辑、删除、查看详情和标记年费达标。</li>
                  <li>支持在 <strong>更多 → 自定义列</strong> 中按需显示或隐藏列。</li>
                </ul>
              </div>

              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><CreditCard /></el-icon>
                  <h5>卡片视图</h5>
                </div>
                <ul class="bullet-list compact">
                  <li>拟物卡面展示，点击可翻转查看背面年费、免息期与备注。</li>
                  <li>支持按发卡行、地区、卡组织分组，以及按额度、年费与修改时间排序。</li>
                  <li>切换表格与卡片视图时会自动清空当前勾选，避免跨视图误操作。</li>
                </ul>
              </div>
            </div>
          </section>

          <!-- 搜索与筛选 -->
          <section v-else-if="activeSection === 'search'" class="guide-panel">
            <div class="panel-heading">
              <h4>搜索与筛选</h4>
              <p>卡片数量较多时，可通过关键词快搜、多条件筛选和收藏开关迅速定位目标卡片。</p>
            </div>

            <div class="card-grid two-cols">
              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><Search /></el-icon>
                  <h5>任意内容检索</h5>
                </div>
                <p class="card-lead">在顶部搜索框直接输入关键词，实时匹配以下信息：</p>
                <div class="chip-group">
                  <span class="info-chip">卡类别</span>
                  <span class="info-chip">别名</span>
                  <span class="info-chip">发卡行</span>
                  <span class="info-chip">卡号</span>
                  <span class="info-chip">卡片等级</span>
                  <span class="info-chip">币种</span>
                  <span class="info-chip">国家/地区</span>
                  <span class="info-chip">卡组织</span>
                  <span class="info-chip">权益与备注</span>
                  <span class="info-chip">额度</span>
                </div>
              </div>

              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><Filter /></el-icon>
                  <h5>高级组合筛选</h5>
                </div>
                <p class="card-lead">点击顶栏 <strong>展开筛选</strong>，按维度精准组合过滤：</p>
                <ul class="bullet-list compact">
                  <li>支持按卡类别、国家/地区、银行、卡号、等级、额度、年费状态、权益与备注筛选。</li>
                  <li>支持使用卡片列表上方的 <strong>只看收藏</strong> 开关与排序下拉快速整理常用卡。</li>
                  <li>点击 <strong>重置</strong> 即可一键清空所有筛选条件并恢复完整列表。</li>
                </ul>
              </div>
            </div>

            <div class="callout-box is-info">
              <el-icon class="callout-icon"><InfoFilled /></el-icon>
              <div class="callout-body">
                <strong>检索互斥说明</strong>
                <p>顶部“任意内容检索”与“展开筛选”中的高级条件互斥：输入其中一种条件时，系统会自动清空另一种，避免条件叠加导致遗漏卡片。</p>
              </div>
            </div>
          </section>

          <!-- 安全与同步 -->
          <section v-else-if="activeSection === 'security'" class="guide-panel">
            <div class="panel-heading">
              <h4>安全与加密云同步</h4>
              <p>本地数据与云端同步文件全程加密保护，兼顾隐私安全与多设备协作。</p>
            </div>

            <div class="guide-card">
              <div class="card-head">
                <el-icon class="card-icon"><Lock /></el-icon>
                <h5>本地密码与隐私保护</h5>
              </div>
              <ul class="bullet-list">
                <li>在 <strong>更多 → 安全设置</strong> 中设置或修改本地应用密码，支持开启本机生物识别快捷解锁。</li>
                <li>点击右上角锁头图标可立即锁定应用，锁定时会自动关闭当前已打开的业务弹窗。</li>
                <li>卡号和 CVV 默认掩码展示，云同步文件使用独立的同步密钥加密保存。</li>
              </ul>
            </div>

            <div class="callout-box is-warning">
              <el-icon class="callout-icon"><WarningFilled /></el-icon>
              <div class="callout-body">
                <strong>请妥善保存本地密码与同步密钥</strong>
                <p>本地密码无法通过已保存的卡片信息找回。如果忘记本地密码，需清除本机数据并重新设置密码，随后通过 WebDAV 云同步与原同步密钥恢复全部卡片。</p>
              </div>
            </div>

            <div class="guide-card webdav-card">
              <div class="card-head">
                <el-icon class="card-icon"><Connection /></el-icon>
                <h5>WebDAV 加密云同步</h5>
              </div>
              <ol class="step-list">
                <li>在 <strong>更多 → 云同步设置</strong> 中填写协议、地址、端口、路径、账号、密码与同步密钥。</li>
                <li>保存后会自动检测云端状态；顶部状态胶囊会展示同步结果、最近更新时间和下次自动同步倒计时。</li>
                <li>首次初始化时，使用数据最完整的一端点击 <strong>立即同步</strong> 发布初始加密文件。</li>
                <li>多端同步请使用同一个同步密钥，且仅新版加密同步文件会参与自动合并。</li>
              </ol>
              <div class="webdav-action-row">
                <span class="webdav-hint">需要自建 WebDAV 服务或配置 Nginx 跨域代理？</span>
                <el-button type="primary" size="small" @click="openWebDAVDocs">
                  查看 WebDAV 完整配置说明
                </el-button>
              </div>
            </div>
          </section>

          <!-- 年费与工具 -->
          <section v-else-if="activeSection === 'tools'" class="guide-panel">
            <div class="panel-heading">
              <h4>年费提醒与效率工具</h4>
              <p>围绕年费周期、批量维护、免息期优选和资产统计提供一站式辅助。</p>
            </div>

            <div class="card-grid two-cols">
              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><Bell /></el-icon>
                  <h5>年费与到期提醒</h5>
                </div>
                <ul class="bullet-list compact">
                  <li>自动检查未达标、60 天内临近收取以及已过期 60 天内的信用卡年费，并兼顾卡片有效期预警。</li>
                  <li>解锁进入应用时自动弹出达标确认，支持逐卡勾选将已达标卡片的下次年费日期顺延一年。</li>
                  <li>表格右键、卡片右键或卡片背面标签均可随时快捷标记达标。</li>
                </ul>
              </div>

              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><Finished /></el-icon>
                  <h5>批量操作</h5>
                </div>
                <ul class="bullet-list compact">
                  <li>在表格或卡片视图勾选多张卡片后，顶部会自动浮现批量操作栏。</li>
                  <li>支持批量删除、标记达标/未达标、批量更新年费、更新有效期和修改卡类别。</li>
                  <li>选择“终免年费”会自动清空下次年费收取时间，所有变更自动同步保存。</li>
                </ul>
              </div>

              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><Calendar /></el-icon>
                  <h5>免息期与优惠用卡</h5>
                </div>
                <ul class="bullet-list compact">
                  <li>为信用卡配置账单日、还款日与“账单日消费计入”规则后自动计算当前可用免息期。</li>
                  <li>在 <strong>更多 → 优惠用卡</strong> 中可按今日刷卡免息期从长到短排行，快速选出最划算的一张卡。</li>
                </ul>
              </div>

              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><PieChart /></el-icon>
                  <h5>统计分析与个性化</h5>
                </div>
                <ul class="bullet-list compact">
                  <li><strong>统计分析</strong> 汇总信用卡总额度、共享/独立额度、年费状态及储蓄卡地区与币种分布，并支持导出。</li>
                  <li>支持右上角一键切换 <strong>浅色护眼模式</strong> 与 <strong>深色太空模式</strong>，以及自定义表格显示列。</li>
                </ul>
              </div>
            </div>
          </section>

          <!-- 快捷键与技巧 -->
          <section v-else class="guide-panel">
            <div class="panel-heading">
              <h4>快捷键与实用技巧</h4>
              <p>借助键盘快捷键、右键菜单和多端小贴士，让日常管理更顺手。</p>
            </div>

            <div class="guide-card">
              <div class="card-head">
                <el-icon class="card-icon"><Pointer /></el-icon>
                <h5>全局键盘快捷键</h5>
              </div>
              <div class="shortcut-grid">
                <div v-for="item in shortcuts" :key="item.desc" class="shortcut-row">
                  <div class="shortcut-keys">
                    <template v-for="(key, index) in item.keys" :key="`${item.desc}-${index}`">
                      <span v-if="index > 0" class="key-sep">{{ item.separator || '+' }}</span>
                      <kbd>{{ key }}</kbd>
                    </template>
                  </div>
                  <span class="shortcut-desc">{{ item.desc }}</span>
                </div>
              </div>
              <p class="card-footnote">
                提示：光标位于输入框或文本编辑区域时，除 <kbd>Esc</kbd> 外不会触发全局快捷键，避免误触影响输入。
              </p>
            </div>

            <div class="card-grid two-cols">
              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><Operation /></el-icon>
                  <h5>右键与小屏适配</h5>
                </div>
                <ul class="bullet-list compact">
                  <li>表格行右键：快捷确认年费达标、编辑、删除或查看卡片详情。</li>
                  <li>卡片右键：支持快速翻转卡面、编辑、删除、查看详情与标记年费达标。</li>
                  <li>窄屏或手机访问时，次要入口会自动收纳进“更多”菜单，界面保持清爽不拥挤。</li>
                </ul>
              </div>

              <div class="guide-card">
                <div class="card-head">
                  <el-icon class="card-icon"><MostlyCloudy /></el-icon>
                  <h5>多端同步小贴士</h5>
                </div>
                <ul class="bullet-list compact">
                  <li>更换设备或升级版本前，建议先确认当前设备已完成一次云同步。</li>
                  <li>各端使用同一份 WebDAV 地址与同步密钥，才能正常加解密并合并卡片数据。</li>
                  <li>关键的加载、保存、删除与同步操作均会在顶部提供明确的状态反馈。</li>
                </ul>
              </div>
            </div>
          </section>
        </div>
      </el-scrollbar>
    </div>

    <template #footer>
      <div class="guide-footer">
        <span class="footer-meta">可随时在「更多 → 使用帮助」或按 F1 重新打开</span>
        <el-button type="primary" @click="visible = false">知道了</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup>
import { ref, watch, inject, nextTick, onUnmounted } from 'vue'
import {
  Bell,
  Calendar,
  Connection,
  CreditCard,
  Filter,
  Finished,
  Grid,
  InfoFilled,
  Lock,
  MostlyCloudy,
  Operation,
  PieChart,
  Pointer,
  Reading,
  Search,
  WarningFilled
} from '@element-plus/icons-vue'
import { useAutoLock } from '@/composables/useAutoLock'

const visible = ref(false)
const activeSection = ref('start')
const contentScrollRef = ref(null)
const providedAutoLock = inject('autoLock', null)
const { isLocked } = providedAutoLock || useAutoLock()
const pendingRevokeTimers = new Set()

const sections = [
  { id: 'start', label: '快速开始', icon: CreditCard },
  { id: 'search', label: '搜索与筛选', icon: Search },
  { id: 'security', label: '安全与同步', icon: Lock },
  { id: 'tools', label: '年费与工具', icon: Bell },
  { id: 'tips', label: '快捷键与技巧', icon: Pointer }
]

const shortcuts = [
  { keys: ['Ctrl', 'N'], desc: '新增卡片' },
  { keys: ['Ctrl', 'H'], desc: '打开使用指南（或按 F1）' },
  { keys: ['Ctrl', 'T'], desc: '自定义表格列' },
  { keys: ['Ctrl', 'S'], desc: '打开统计分析' },
  { keys: ['Ctrl', 'Shift', 'W'], desc: '打开云同步设置' },
  { keys: ['Ctrl', 'Shift', 'C'], desc: '清除所有数据' },
  { keys: ['Esc'], desc: '关闭当前主要弹窗' }
]

const selectSection = (sectionId) => {
  activeSection.value = sectionId
  nextTick(() => {
    contentScrollRef.value?.setScrollTop?.(0)
  })
}

// 监听对话框显示状态，当显示时禁用 body 滚动
watch(visible, (val) => {
  if (val) {
    document.body.style.overflow = 'hidden'
  } else {
    document.body.style.overflow = ''
  }
})

watch(isLocked, (locked) => {
  if (locked && visible.value) {
    visible.value = false
  }
})

onUnmounted(() => {
  document.body.style.overflow = ''
  pendingRevokeTimers.forEach(({ timerId, url }) => {
    clearTimeout(timerId)
    window.URL.revokeObjectURL(url)
  })
  pendingRevokeTimers.clear()
})

const openWebDAVDocs = () => {
  const webdavContent = `<!DOCTYPE html>
<html lang="zh-CN">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>WebDAV 配置说明</title>
    <style>
        body {
            font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif;
            line-height: 1.6;
            color: #1f2937;
            background: #f5f7f9;
            max-width: 900px;
            margin: 0 auto;
            padding: 24px 20px;
        }
        pre {
            background-color: #ebeff4;
            border: 1px solid #d3dce6;
            border-radius: 8px;
            padding: 16px;
            overflow: auto;
        }
        code {
            font-family: SFMono-Regular, Consolas, 'Liberation Mono', Menlo, monospace;
            font-size: 14px;
        }
        :is(h1), :is(h2), :is(h3) {
            border-bottom: 1px solid #d8e0ea;
            padding-bottom: .3em;
            color: #225861;
        }
    </style>
</head>
<body>
<h1>卡包 WebDAV 版本完整配置</h1>

<p>一个安全的部署方案是应用使用 HTTPS，并且 WebDAV 服务/服务商也使用 HTTPS。</p>

<h2>部署卡包</h2>

<p>nginx 加入以下区块：</p>

<pre><code>location /card {
    alias /var/www/card;  # 替换为你的实际打包后的 dist 目录路径
    try_files $uri $uri/ /card/index.html;  # 支持 Vue 路由的 history 模式
    index index.html;
}</code></pre>

<p>此时，可以使用浏览器 https://example.com/card 访问应用了。</p>

<h2>使用服务商托管的 WebDAV</h2>

<p>登录你的 WebDAV 配置页面：</p>
<ul>
    <li>开启 HTTPS</li>
    <li>将托管的域名填入 CORS 允许跨源里，比如 https://example.com</li>
</ul>

<h2>使用自托管的 WebDAV</h2>

<h3>nginx 配置</h3>

<p>同源配置：</p>

<pre><code>location /webdav {
    proxy_pass http://127.0.0.1:8082;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header REMOTE-HOST $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header Host $host;
    proxy_redirect off;
}</code></pre>

<p>不同源配置：</p>

<pre><code>location ^~ /webdav/ {
    if ($request_method = 'OPTIONS') {
        add_header 'Access-Control-Allow-Origin' $http_origin always;
        add_header 'Access-Control-Allow-Methods' 'PROPFIND,OPTIONS,GET,POST,PUT,DELETE,MKCOL,COPY,MOVE' always;
        add_header 'Access-Control-Allow-Headers' 'Authorization,Depth,Content-Type' always;
        add_header 'Access-Control-Allow-Credentials' 'true' always;
        add_header 'Access-Control-Max-Age' '3600' always;
        return 204;
    }

    # 非 OPTIONS 请求的 CORS 头
    add_header 'Access-Control-Allow-Origin' $http_origin always;
    add_header 'Access-Control-Allow-Credentials' 'true' always;

    proxy_pass http://127.0.0.1:8082;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header REMOTE-HOST $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header Host $host;
    proxy_redirect off;
}</code></pre>

<h3>WebDAV 服务</h3>

<p>使用这个服务：<a href="https://github.com/hacdias/webdav" target="_blank">https://github.com/hacdias/webdav</a></p>

<p>启动命令：webdav -c config.yaml</p>

<p>yaml 内容参考：</p>

<pre><code>address: 127.0.0.1
port: 8082

prefix: /webdav

debug: false
noSniff: false
behindProxy: true

directory: /data/webdav/cards

permissions: CRUD

rules: []

log:
  format: console
  colors: true
  outputs:
  - stderr

cors:
  enabled: true
  credentials: true
  allowed_headers:
    - Depth
  allowed_hosts:
    - https://example.com
  allowed_methods:
    - GET
  exposed_headers:
    - Content-Length
    - Content-Range

users:
  - username: 'your-username'
    password: 'your-strong-password'
    directory: '/data/webdav/cards/user'
    permissions: CRUD</code></pre>

<h3>配置说明：</h3>
<ul>
    <li>端口：需要与 nginx 指向的端口保持一致</li>
    <li>prefix：需要与 nginx 配置的 location 保持一致</li>
    <li>directory 和 user 下的 location：分别是默认路径和用户指定的路径，都需要确保存在，否则会返回 404</li>
    <li>allowed_hosts：允许的跨源来源域名，需要添加部署应用的域名</li>
</ul>
</body>
</html>`

  const blob = new Blob([webdavContent], { type: 'text/html;charset=utf-8' })
  const url = window.URL.createObjectURL(blob)

  window.open(url, '_blank')

  const entry = { timerId: null, url }
  entry.timerId = setTimeout(() => {
    window.URL.revokeObjectURL(url)
    pendingRevokeTimers.delete(entry)
  }, 60_000)
  pendingRevokeTimers.add(entry)
}

const showHelp = () => {
  activeSection.value = 'start'
  visible.value = true
}

const hideHelp = () => {
  visible.value = false
}

defineExpose({
  showHelp,
  hideHelp
})
</script>

<style lang="scss" scoped>
.guide-header {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-right: 28px;
}

.guide-header-badge {
  width: 38px;
  height: 38px;
  border-radius: 10px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  font-size: 18px;
  color: #2b6e78;
  background: #e4eff1;
  border: 1px solid #bfd4d8;
}

.guide-header-text {
  min-width: 0;
}

.guide-title {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  line-height: 1.3;
  color: var(--el-text-color-primary);
}

.guide-subtitle {
  margin: 3px 0 0;
  font-size: 12.5px;
  line-height: 1.4;
  color: var(--el-text-color-secondary);
}

.guide-shell {
  display: grid;
  grid-template-columns: 196px minmax(0, 1fr);
  height: min(64vh, 560px);
  border-radius: 12px;
  border: 1px solid #dae2eb;
  background: #eef2f6;
  overflow: hidden;
}

.guide-sidebar {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 12px;
  border-right: 1px solid #dae2eb;
  background: #e9eef4;
}

.guide-nav-item {
  appearance: none;
  border: 1px solid transparent;
  background: transparent;
  border-radius: 9px;
  padding: 10px 12px;
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 13.5px;
  font-weight: 600;
  color: #4b5563;
  cursor: pointer;
  text-align: left;
  transition: background-color 0.2s ease, border-color 0.2s ease, color 0.2s ease;

  &:hover {
    background: #dfe6ef;
    color: #1f2937;
  }

  &.is-active {
    background: #dde9ec;
    border-color: #b4ced3;
    color: #1d5159;
  }

  &:focus-visible {
    outline: 2px solid var(--el-color-primary);
    outline-offset: 1px;
  }
}

.nav-icon {
  font-size: 16px;
  flex-shrink: 0;
}

.nav-label {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sidebar-tip {
  margin-top: auto;
  padding: 10px 12px;
  border-radius: 9px;
  background: #f4f6f9;
  border: 1px solid #d5dde7;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.sidebar-tip-title {
  font-size: 11.5px;
  font-weight: 600;
  color: #5c6675;
}

.sidebar-tip-keys {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  font-size: 11.5px;
  color: #5c6675;
}

.tip-or {
  margin: 0 2px;
}

.guide-main-scroll {
  height: 100%;
  background: #f5f7f9;

  :deep(.el-scrollbar__wrap) {
    overflow-x: hidden;
    overscroll-behavior: contain;
  }
}

.guide-main {
  padding: 20px 22px 24px;
}

.guide-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.panel-heading {
  h4 {
    margin: 0;
    font-size: 16px;
    font-weight: 700;
    color: #1f2937;
  }

  p {
    margin: 5px 0 0;
    font-size: 13px;
    line-height: 1.55;
    color: #5c6675;
  }
}

.card-grid {
  display: grid;
  gap: 12px;

  &.two-cols {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.guide-card {
  padding: 15px 16px;
  border-radius: 12px;
  border: 1px solid #dae2eb;
  background: #eff3f7;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.card-head {
  display: flex;
  align-items: center;
  gap: 8px;

  h5 {
    margin: 0;
    font-size: 14px;
    font-weight: 700;
    color: #1f2937;
  }
}

.card-icon {
  font-size: 16px;
  color: #2b6e78;
  flex-shrink: 0;
}

.step-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 22px;
  padding: 0 8px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: #1f565f;
  background: #dce9ec;
  border: 1px solid #b5cfd4;
}

.card-lead {
  margin: 0;
  font-size: 13px;
  line-height: 1.6;
  color: #374151;

  strong {
    color: #1f2937;
    font-weight: 600;
  }
}

.bullet-list,
.step-list {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 7px;
  font-size: 13px;
  line-height: 1.55;
  color: #374151;

  &.compact {
    gap: 6px;
    font-size: 12.5px;
  }

  strong {
    color: #1f2937;
    font-weight: 600;
  }

  code {
    padding: 1px 6px;
    border-radius: 4px;
    font-size: 12px;
    font-family: SFMono-Regular, Consolas, monospace;
    background: #e2e8f0;
    color: #1f565f;
  }
}

.chip-group {
  display: flex;
  flex-wrap: wrap;
  gap: 7px;
}

.info-chip {
  padding: 3px 9px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
  color: #255d66;
  background: #e3eef0;
  border: 1px solid #c2d7db;
}

.callout-box {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px 14px;
  border-radius: 10px;
  border: 1px solid transparent;

  &.is-info {
    background: #e8f0f2;
    border-color: #c2d6db;

    .callout-icon {
      color: #2b6e78;
    }
  }

  &.is-warning {
    background: #f4eee2;
    border-color: #dfcca8;

    .callout-icon {
      color: #8f5c1e;
    }
  }
}

.callout-icon {
  margin-top: 2px;
  font-size: 16px;
  flex-shrink: 0;
}

.callout-body {
  min-width: 0;

  strong {
    display: block;
    font-size: 13px;
    font-weight: 700;
    color: #1f2937;
    margin-bottom: 3px;
  }

  p {
    margin: 0;
    font-size: 12.5px;
    line-height: 1.55;
    color: #4b5563;
  }
}

.webdav-action-row {
  margin-top: 4px;
  padding-top: 12px;
  border-top: 1px solid #d5dde7;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.webdav-hint {
  font-size: 12.5px;
  color: #5c6675;
}

.shortcut-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 12px;
}

.shortcut-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 8px 11px;
  border-radius: 8px;
  background: #f5f7f9;
  border: 1px solid #d8e1eb;
}

.shortcut-keys {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}

.key-sep {
  font-size: 11px;
  color: #6b7280;
}

.shortcut-desc {
  font-size: 12.5px;
  color: #374151;
  text-align: right;
}

kbd {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 22px;
  height: 22px;
  padding: 0 6px;
  border-radius: 5px;
  font-family: SFMono-Regular, Menlo, Consolas, monospace;
  font-size: 11px;
  font-weight: 600;
  line-height: 1;
  color: #1f2937;
  background: #f7f9fb;
  border: 1px solid #c4d0de;
  box-shadow: 0 1px 0 #c4d0de;
}

.card-footnote {
  margin: 2px 0 0;
  font-size: 12px;
  line-height: 1.5;
  color: #5c6675;
}

.guide-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.footer-meta {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}

@media (max-width: 760px) {
  .guide-shell {
    grid-template-columns: 1fr;
    grid-template-rows: auto minmax(0, 1fr);
    height: min(68vh, 560px);
  }

  .guide-sidebar {
    flex-direction: row;
    overflow-x: auto;
    border-right: none;
    border-bottom: 1px solid #dae2eb;
    padding: 8px 10px;
    gap: 6px;
  }

  .guide-nav-item {
    flex-shrink: 0;
    padding: 7px 10px;
    font-size: 12.5px;
  }

  .sidebar-tip {
    display: none;
  }

  .guide-main {
    padding: 16px;
  }

  .card-grid.two-cols,
  .shortcut-grid {
    grid-template-columns: 1fr;
  }

  .guide-footer {
    flex-direction: column;
    align-items: stretch;
  }
}
</style>

<style lang="scss">
.help-dialog-modal {
  overflow: hidden;
}

.el-dialog.help-guide-dialog {
  max-width: 94vw;

  .el-dialog__header {
    padding-bottom: 12px !important;
  }

  .el-dialog__body {
    padding-top: 8px !important;
    padding-bottom: 12px !important;
  }
}

html.dark .el-dialog.help-guide-dialog {
  .guide-header-badge {
    color: #00f2fe;
    background: rgba(0, 242, 254, 0.12);
    border-color: rgba(0, 242, 254, 0.28);
    box-shadow: 0 0 12px rgba(0, 242, 254, 0.14);
  }

  .guide-title {
    color: #f1f5f9;
  }

  .guide-shell {
    border-color: rgba(0, 242, 254, 0.16);
    background: rgba(13, 20, 41, 0.72);
  }

  .guide-sidebar {
    border-color: rgba(0, 242, 254, 0.14);
    background: rgba(8, 13, 30, 0.72);
  }

  .guide-nav-item {
    color: #9aa5b1;

    &:hover {
      background: rgba(255, 255, 255, 0.05);
      color: #f1f5f9;
    }

    &.is-active {
      background: rgba(0, 242, 254, 0.12);
      border-color: rgba(0, 242, 254, 0.32);
      color: #00f2fe;
    }
  }

  .sidebar-tip {
    background: rgba(255, 255, 255, 0.03);
    border-color: rgba(0, 242, 254, 0.16);
  }

  .sidebar-tip-title,
  .sidebar-tip-keys {
    color: #9aa5b1;
  }

  .guide-main-scroll {
    background: rgba(13, 20, 41, 0.42);
  }

  .panel-heading {
    h4 {
      color: #f1f5f9;
    }

    p {
      color: #9aa5b1;
    }
  }

  .guide-card {
    background: rgba(255, 255, 255, 0.03);
    border-color: rgba(255, 255, 255, 0.08);
  }

  .card-head h5 {
    color: #f1f5f9;
  }

  .card-icon {
    color: #00f2fe;
  }

  .step-pill {
    color: #00f2fe;
    background: rgba(0, 242, 254, 0.12);
    border-color: rgba(0, 242, 254, 0.3);
  }

  .card-lead,
  .bullet-list,
  .step-list,
  .shortcut-desc {
    color: #cbd5e1;

    strong {
      color: #f1f5f9;
    }

    code {
      background: rgba(0, 242, 254, 0.1);
      color: #7eeeff;
    }
  }

  .info-chip {
    color: #7eeeff;
    background: rgba(0, 242, 254, 0.08);
    border-color: rgba(0, 242, 254, 0.22);
  }

  .callout-box {
    &.is-info {
      background: rgba(0, 242, 254, 0.07);
      border-color: rgba(0, 242, 254, 0.22);

      .callout-icon {
        color: #00f2fe;
      }
    }

    &.is-warning {
      background: rgba(241, 196, 15, 0.08);
      border-color: rgba(241, 196, 15, 0.25);

      .callout-icon {
        color: #f1c40f;
      }
    }
  }

  .callout-body {
    strong {
      color: #f1f5f9;
    }

    p {
      color: #cbd5e1;
    }
  }

  .webdav-action-row {
    border-top-color: rgba(255, 255, 255, 0.08);
  }

  .webdav-hint,
  .card-footnote,
  .key-sep {
    color: #9aa5b1;
  }

  .shortcut-row {
    background: rgba(8, 13, 30, 0.52);
    border-color: rgba(255, 255, 255, 0.08);
  }

  kbd {
    color: #e2e8f0;
    background: rgba(255, 255, 255, 0.07);
    border-color: rgba(0, 242, 254, 0.24);
    box-shadow: 0 1px 0 rgba(0, 242, 254, 0.2);
  }
}
</style>
