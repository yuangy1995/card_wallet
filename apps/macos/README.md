# 卡包 macOS 端

SwiftUI 的 macOS 原生卡包客户端，用于本地管理信用卡和储蓄卡，并通过 WebDAV SyncV4 与 Web、Android、iOS 四端同步。

维护约定以本文件与根目录 [AGENTS.md](../../AGENTS.md) 为准，跨端业务规则见 [schema.md](../../contracts/card-wallet/schema.md)。

## 当前架构

- **平台与工程**：macOS 14+，SwiftUI，XcodeGen 管理 `CreditCardMac.xcodeproj`（结构变更优先修改 `project.yml` 后执行 `xcodegen generate`）。
- **界面与交互**：侧栏、卡片列表与详情三栏布局；默认冰蓝皮肤，支持森绿、浅色/深色、紧凑列表、减少透明及系统减少动态效果设置。侧栏隐藏滚动条，保留优惠用卡、卡片统计、检查卡片入口与底部云同步入口。
- **业务与性能**：`WalletTheme` 统一外观，`CardCatalog`、`CardStatistics`、`CardEditing` 分离筛选、统计与编辑规则；附件缩略图异步缓存；本地修改 0.8 秒防抖上传，通知排程 0.4 秒防抖并在后台计算，锁屏后立即取消在途任务并释放内存明文引用。
- **本地化**：`Resources/Localizable.xcstrings` 维护界面文案。
- **云同步**：`SyncCoordinator` 仅协调本地账本与 `WebDAVBridgeService`，使用 SyncV4 自动快照（`[SyncV4][Mac][自]`），不依赖 Apple 私有云同步。
- **应用锁**：支持本地密码与 Touch ID；不支持通过卡片信息找回本地密码，忘记本地密码需重新初始化本地锁后从云端同步恢复。

## 本地安全存储（已确认的架构约定）

维护者已明确：macOS 持续使用本地加密文件存储卡片、同步账本与本机凭证，不使用系统钥匙串（Keychain）作为正常存储后端；除非维护者另行改变决定，后续审查与任务不得仅因此安排 Keychain 或密码派生保险库迁移。

- 业务数据沿用 `LocalDataCipher`（Application Support 下 `CardWallet/cards.json` 与 `local_data.key`）。
- 本机凭证沿用 `LocalCredentialStore`（`CardWallet/security_credentials.enc` 与 `security_credentials.key`），文件权限限定当前用户读写；`KeychainManager` 仅为历史兼容接口与一次性旧钥匙串单向迁入路径，不扩大为日常钥匙串读写。
- 安全边界：若主体已同时获取同目录密钥与密文，本地加密无法阻止离线解密；运行时数据与密钥严禁进入 Git、CI 附件或 Release。应用本地密钥与 Sparkle 发布私钥分开管理。

## 锁定与内存会话

锁定会清空窗口卡片、详情/编辑态、提醒队列，并释放同步协调器的账本、历史与附件缓存；冷启动锁屏不读盘，解锁后经串行存储队列恢复，读取失败保留原文件并提供重试，不把锁定空态落盘或同步为删除。

## 常用命令

```bash
# 生成工程并以固定 Ad-Hoc 临时签名打包（产物位于 dist/卡包.app）
./build.sh

# 运行原生单元测试（Release 配置可避免 Debug 下 PBKDF2 偏慢）
xcodegen generate
xcodebuild -project CreditCardMac.xcodeproj -scheme CreditCardMac \
  -configuration Release ENABLE_TESTABILITY=YES \
  -destination 'platform=macOS,arch=arm64' -parallel-testing-enabled NO \
  test CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_ENTITLEMENTS=''
```

单元测试通过 `WALLET_TEST_HOST=1` 隔离应用启动，不读取真实卡包或启动云同步。

## 发布与在线更新

源码、工作流与正式安装包统一在 `yuangy1995/card_wallet`（Sparkle 更新源为本仓库 `releases/latest/download/appcast.xml`，Android 发布保持 `--latest=false`）。

- 递增 `project.yml` 版本号与构建号，运行 `xcodegen generate`，新增 `releases/<版本>.md` 并提交至 `main`。
- 手动触发发布工作流（详情与 Secrets 配置见 [签名与公开发布](../../docs/signing-security.md) 与 [CI 与正式发布](../../docs/ci-and-releases.md)）：

```bash
gh workflow run macos-release.yml --repo yuangy1995/card_wallet --ref main -f version=<版本> -f publish=true
```

- 本地备用打包签名：`./build.sh && bash prepare-update.sh "$PWD/dist/卡包.app"`（通过环境变量 `SPARKLE_PRIVATE_KEY` 从仓库外私有备份传入，脚本经标准输入交给 Sparkle）。
- 固定使用 Ad-Hoc 临时签名和非沙盒数据路径；不向 WebDAV 旧导出格式降级；修改数据字段需核对四端兼容性。
