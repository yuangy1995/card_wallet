# 卡包 · Card Wallet

一款注重隐私与端到端加密的跨平台银行卡整理助手，覆盖 **Web、macOS、iOS、Android** 四端，统一管理信用卡与储蓄卡，并通过自托管 WebDAV 实现安全的多端同步。

> 英文项目名为 **Card Wallet**，仓库及本地总目录使用 `card_wallet`。GitHub 公开仓库：[yuangy1995/card_wallet](https://github.com/yuangy1995/card_wallet)。

<p align="center">
  <img src="docs/screenshots/macos-wallet-light.png" alt="卡包 macOS 主界面" width="920" />
</p>

## 核心特性

- **四端原生体验**：Web（Vue 3）、macOS（SwiftUI）、iOS（SwiftUI）、Android（Jetpack Compose）各自保持平台原生交互与视觉细节，支持浅色 / 深色模式、多套应用图标与主题皮肤切换。
- **端到端加密云同步（SyncV4）**：使用自托管 WebDAV 与 AES-256-GCM 客户端加密，四端共享卡片信息、卡面图片与**卡片收藏状态**；内置离线编辑、确定性冲突合并与同步历史变更明细。
- **智能卡片提醒与自由开关**：自动追踪账单日、还款日、年费达标周期与卡片有效期；支持系统通知与可选的启动提醒弹窗（弹窗内支持“以后不再弹出”，也可随时在各端设置中重新开启）。
- **优惠用卡与多币种统计**：根据当日消费对应的实际免息天数智能排序推荐用卡；支持同银行共享额度自动合并去重、多币种额度汇总与发卡行分布统计。
- **本地加密与防窥保护**：支持应用锁屏密码、Touch ID / Face ID / 生物识别解锁与闲置自动锁定，卡号与安全码默认掩码展示，卡片与同步凭据均经本地加密存储。
- **卡片品牌识别与离线资源**：内置多地区主流发卡行与 7 大卡组织（银联、Visa、MasterCard、Amex、JCB、Discover、Diners Club）识别规则与离线图标，四端保持一致。

## 界面预览

> 以下四端界面截图均基于**合成测试数据**截取，不包含任何真实账户或卡片信息。

### macOS 客户端

| 卡包列表与详情检视（浅色） | 卡片网格视图（深色） |
| :---: | :---: |
| <img src="docs/screenshots/macos-wallet-light.png" alt="macOS 卡包浅色列表视图" width="460" /> | <img src="docs/screenshots/macos-wallet-dark.png" alt="macOS 卡包深色网格视图" width="460" /> |
| **启动提醒弹窗（支持“以后不再弹出”）** | **外观、四套应用图标与提醒弹窗设置** |
| <img src="docs/screenshots/macos-reminder-popup.png" alt="macOS 启动提醒弹窗" width="460" /> | <img src="docs/screenshots/macos-settings.png" alt="macOS 设置页面" width="460" /> |

### Web 客户端

| 实体卡面视图与收藏筛选（浅色） | 多币种数据表格（深色） |
| :---: | :---: |
| <img src="docs/screenshots/web-cards-light.png" alt="Web 卡片视图浅色" width="460" /> | <img src="docs/screenshots/web-table-dark.png" alt="Web 表格视图深色" width="460" /> |
| **统计分析全景看板** | **优惠用卡与免息期推荐** |
| <img src="docs/screenshots/web-stats.png" alt="Web 统计分析看板" width="460" /> | <img src="docs/screenshots/web-best-usage.png" alt="Web 优惠用卡推荐" width="460" /> |

### iOS 客户端

| 卡包首页（浅色） | 卡包首页（深色） | 卡片详情与防窥 | 设置与提醒开关 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/ios-home-light.png" alt="iOS 首页浅色" width="210" /> | <img src="docs/screenshots/ios-home-dark.png" alt="iOS 首页深色" width="210" /> | <img src="docs/screenshots/ios-detail.png" alt="iOS 卡片详情" width="210" /> | <img src="docs/screenshots/ios-settings.png" alt="iOS 设置页面" width="210" /> |

### Android 客户端

| 卡包卡面视图（浅色） | 紧凑列表视图（深色） | 卡片详情与快捷操作 | 外观、图标与提醒设置 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/android-home-light.png" alt="Android 首页浅色" width="210" /> | <img src="docs/screenshots/android-home-dark.png" alt="Android 首页深色" width="210" /> | <img src="docs/screenshots/android-detail.png" alt="Android 卡片详情" width="210" /> | <img src="docs/screenshots/android-settings.png" alt="Android 设置页面" width="210" /> |

## 项目目录

| 客户端 | 目录 | 技术栈与开发工具 | 说明文档 |
| --- | --- | --- | --- |
| Web | `apps/web` | Vue 3、Vite、Element Plus、pnpm | [Web 说明](apps/web/README.md) |
| macOS | `apps/macos` | Swift、SwiftUI、Xcode、XcodeGen | [macOS 说明](apps/macos/README.md) |
| iOS | `apps/ios` | Swift、SwiftUI、Xcode、XcodeGen | [iOS 说明](apps/ios/README.md) |
| Android | `apps/android` | Kotlin、Jetpack Compose、Android Studio、Gradle | [Android 说明](apps/android/README.md) |

在编辑器中打开仓库根目录即可同时查看四端代码。Xcode 分别打开 `apps/macos/CreditCardMac.xcodeproj` 和 `apps/ios/CreditCardIOS.xcodeproj`；Android Studio 打开 `apps/android`。

## 安装与调试

### Web

首次运行需要 Node.js 和 pnpm，在仓库根目录执行：

```bash
pnpm --dir apps/web install --frozen-lockfile
make web-dev
```

### Android / macOS / iOS

- **Android**：需要 JDK 17 与 Android SDK。通过 Android Studio 配置 SDK 或设置 `ANDROID_HOME`；机器专用配置放在不提交的 `apps/android/local.properties` 中。
- **macOS / iOS**：需要完整 Xcode；调整 `project.yml` 后，在对应客户端目录运行 `xcodegen generate`。

### 常用构建与测试命令

根目录 Makefile 提供统一入口，执行 `make help` 可查看全部命令：

```bash
make web-build      # 构建 Web 生产包
make web-test       # 运行 Web 单元测试
make macos-build    # 构建 macOS 开发版本
make macos-test     # 运行 macOS 单元测试
make ios-build      # 构建 iOS 模拟器版本
make ios-test       # 运行 iOS 模拟器测试
make android-build  # 构建 Android Debug 安装包
make android-test   # 运行 Android 单元测试
```

这些入口用于开发验证：Apple 客户端构建不进行发布签名，iOS 构建面向模拟器，Android 构建 Debug 安装包。真机运行和正式发布仍使用各端原有签名配置与工具。运行各端原有打包脚本时，请先进入对应客户端目录。

## 发布与 CI

- Android 和 macOS 直接通过本仓库 [Releases](https://github.com/yuangy1995/card_wallet/releases) 发布及检查更新；Web 端通过 GitHub Actions 自动部署到 GitHub Pages。
- 仓库维护五个工作流：`Platform quality` 负责四端构建、回归和预览包，`Signing security` 负责签名安全与品牌一致性检查，`Deploy Web to GitHub Pages` 负责 Web 自动发布，两端 `Publish release` 仅从 `main` 手动触发。
- 详细 CI、发布与签名流程见 [CI、签名安全与正式发布](docs/signing-security.md)。

## 协作约定

- 日常开发使用 `main`，功能分支使用 `codex/` 前缀；四端相关变更可在同一个分支和 PR 中提交。
- 只修改任务涉及的客户端；涉及数据字段、加密和同步协议变更时需核对四端兼容性，统一业务契约见 [contracts/card-wallet/schema.md](contracts/card-wallet/schema.md)。
- 保留现有测试；涉及界面文案时同步维护对应客户端的国际化资源。
- 不修改各端现有应用标识、本地存储位置、签名身份或版本号来适应目录合并。
- 各端独立发布，不要求统一版本号；Android 标签使用 `android-v<版本>-<构建号>`，macOS 使用 `mac-v<版本>-<构建号>`。

## 安全与签名

本仓库源码保持公开；发布私钥、密码和本机配置严禁提交。Android 正式构建仅接受 CI 注入的签名，macOS 仅提交更新公钥；提交前可执行 `python3 scripts/check-signing-secrets.py` 检查 Git 索引。详情见 [签名与公开发布](docs/signing-security.md)。

## 许可证

本项目采用 [MIT + NO CLAUDE License (MITNC-1.0)](LICENSE)（`LicenseRef-MITNC-1.0`）：除排除方（Anthropic PBC 及其关联方、员工、承包商以及 Claude / ClaudeBot 等相关产品、爬虫、训练与评测管线）外，允许任何人自由使用、修改、分发和商用；同时明确声明退出文本与数据挖掘（TDM）并保留对排除方的一切权利。
