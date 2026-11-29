# 卡包 Android 端

Kotlin + Jetpack Compose 的原生 Android 卡包客户端，用于本地管理信用卡和储蓄卡，并通过 WebDAV SyncV4 与 Web、macOS、iOS 四端同步。

仓库总览见根目录 [README](../../README.md)，签名安全与 CI 规则见 [签名与公开发布](../../docs/signing-security.md) 和 [CI 与正式发布](../../docs/ci-and-releases.md)，跨端数据契约见 [schema.md](../../contracts/card-wallet/schema.md)。

## 当前架构

- **平台与界面**：`minSdk 23`，`targetSdk 36`，JDK 17，Jetpack Compose + Material 3（暖白/石墨黑主题，卡片与列表双视图、筛选排序、本机星标与浮动提醒徽标）。
- **本地数据与安全**：SQLite（`card_wallet.db`，包含 `cards`、`sync_records`、`encrypted_payload_chunks`），每块通过 AndroidKeyStore 密钥执行 AES-GCM 加密；`DatabaseHelper` 实现 `Closeable` 以兼容 API 23–28。
- **PIN 与锁定**：PIN 校验采用 BouncyCastle `PBKDF2-HMAC-SHA256`（60 万次迭代 + 随机盐），旧版 SHA-256 记录在正确输入旧 PIN 后自动原子升级；支持生物识别。锁定立即取消加载并清空内存卡片，解锁先读本机卡片再加载历史与云配置，读取失败保留原库并提供重试。不支持通过卡片信息找回本地 PIN。
- **云同步与硬件**：`SyncCoordinator` + `WebDAVClient` 负责 SyncV4 快照同步（含 BouncyCastle PBKDF2 兼容 API 23–25）；NFC 仅在读卡页面启用前台调度；相机扫描使用 CameraX + ML Kit。
- **在线更新**：客户端读取本仓库 Releases，按 Android `versionCode` 筛选正式版（忽略 Mac/草稿/预发布），校验 HTTPS 域名、SHA-256、包名、版本与安装签名指纹（`signing-certificate.sha256`）。

## 常用命令

```bash
# Debug 构建与单元测试
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest :app:lintDebug

# 构建隔离预览包（应用名「卡包预览」，包名 com.applist.cardwallet.preview，独立本地数据）
./gradlew :app:assembleDebug -PwalletPreview=true

# 本地手动 Release 打包（需配置签名环境变量，产物在 releases/）
./build_release.sh

# 准备 GitHub Releases 更新包（不自动上传）
bash prepare-update.sh <版本> <构建号>
```

> 预览包仅隔离本机数据，不隔离云端目录；测试同步时请使用独立 WebDAV 目录。

## 正式发布

- 递增 `app/build.gradle.kts` 中的默认版本名与 `versionCode`，新增 `release-notes/<版本>.md` 并提交到 `main`。
- 手动触发发布工作流（Android 保持 `--latest=false`，不抢占 macOS 的 `Latest`）：

```bash
gh workflow run android-release.yml --repo yuangy1995/card_wallet --ref main \
  -f version=<版本> -f version_code=<构建号> -f publish=true
```

- 标签格式为 `android-v<版本>-<构建号>`，附件为 `CardWallet-Android-<构建号>.apk`；关闭 `publish` 可演练构建。

## 维护注意

- 卡片、图片、同步账本、WebDAV 配置、安全锁和主题设置不属于一键清理范围。
- R8、资源压缩和 locale 过滤用于控制安装包体积，新增依赖需关注体积与 ProGuard 规则。
- Web、Android、iOS、macOS 四端共用 SyncV4 数据语义，字段与规则变更需同步检查四端。
