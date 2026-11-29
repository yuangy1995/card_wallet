# 卡包 iOS 端

SwiftUI 的 iOS 原生卡包客户端，支持本地管理信用卡和储蓄卡，并通过 WebDAV SyncV4 与 Web、macOS、Android 四端同步。

维护约定以本文件与根目录 [AGENTS.md](../../AGENTS.md) 为准，跨端业务规则见 [schema.md](../../contracts/card-wallet/schema.md)。

## 当前架构

- **平台与工程**：iOS 17+，SwiftUI，XcodeGen 管理 `CreditCardIOS.xcodeproj`（修改 `project.yml` 后执行 `xcodegen generate`）。
- **本地存储与安全**：业务数据与同步账本使用 `LocalDataCipher`（AES-GCM，密钥存放在系统 Keychain `kSecAttrAccessibleWhenUnlockedThisDeviceOnly`）加密落盘；本地读写经专用串行执行器 `WalletStorageExecutor` 后台执行。
- **锁定与会话**：支持数字密码与 Face ID / Touch ID。锁定时立即取消在途同步与通知刷新并释放内存中的卡片、账本、历史与视图状态，冷启动锁屏不读盘；钥匙串异常时保持锁定，不会静默关闭应用锁。不支持通过卡片信息找回本地密码。
- **云同步**：`SyncCoordinator` + `WebDAVClient` 实现 SyncV4 加密自动快照，支持 Wi-Fi / 移动网络策略。
- **离线品牌**：与 macOS 共享离线发卡行/卡组织图集（`Resources/WalletBranding.xcassets`），由根目录 `scripts/sync-wallet-brand-assets.py` 保持四端一致。
- **本地化**：`Resources/Localizable.xcstrings` 维护多语言文案。

## 常用命令

```bash
# 重新生成 Xcode 工程
xcodegen generate

# 模拟器构建（也可在仓库根目录运行 make ios-build / make ios-test）
xcodebuild -project CreditCardIOS.xcodeproj -scheme CreditCardIOS \
  -configuration Debug -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath build/DerivedData build CODE_SIGNING_ALLOWED=NO

# 运行模拟器单元测试
DEVICE=$(xcrun simctl list devices available --json | python3 -c 'import sys,json; d=json.load(sys.stdin); print(next(x["udid"] for devices in d["devices"].values() for x in devices if x["name"].startswith("iPhone")))')
xcodebuild -project CreditCardIOS.xcodeproj -scheme CreditCardIOS \
  -destination "platform=iOS Simulator,id=$DEVICE" \
  -parallel-testing-enabled NO -derivedDataPath build/DerivedData \
  test CODE_SIGNING_ALLOWED=NO
```

## 维护注意

- 同步与数据字段调整需对照 [schema.md](../../contracts/card-wallet/schema.md) 保持 Web、macOS、iOS、Android 四端一致。
- 真机生物识别、通知系统授权与真实 WebDAV 同步需在实际设备验证，自动化测试仅覆盖隔离存储与合成数据。
