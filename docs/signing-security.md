# CI、签名安全与正式发布

## 五个工作流

| 工作流 | 用途与触发 |
| --- | --- |
| `platform-quality.yml` | PR、主线变更及手动检查；PR 按改动路径精准触发受影响端（共享契约、脚本、工作流变动或主线推送/手动触发时全量运行），覆盖 Web 构建与三套浏览器回归、Android 测试/Lint/设备密钥测试、iOS/macOS 原生测试与 macOS 更新校验脚本测试；PR 与手动运行附带独立包名（`com.applist.cardwallet.preview`）的 Android 预览 APK。 |
| `signing-security.yml` | PR、主线推送及手动检查；阻止签名材料进入源码，校验四端离线品牌资源零漂移，并验证证书、发布地址和标签安全逻辑，不读取发布私钥。 |
| `web-pages.yml` | 推送 `main`（改动 `apps/web/**` 或共享契约）自动触发，亦支持手动触发；运行单测与生产构建后发布到 GitHub Pages，仅使用 `pages: write` / `id-token: write`，不读取任何签名私钥。 |
| `android-release.yml` | 仅维护者从 `main` 手动发布 Android 正式版（`publish=false` 可演练）。 |
| `macos-release.yml` | 仅维护者从 `main` 手动发布 macOS 正式版（`publish=false` 可演练）。 |

## 信任边界

源码和安装包统一位于 `yuangy1995/card_wallet`。私钥、签名密码不进入 Git；Actions 只在正式签名步骤从 Secrets 读取。发布本仓库使用临时 `GITHUB_TOKEN`，普通 PR、推送和 Debug 构建不取得发布密钥。

- Android：移除旧 keystore 与明文配置并拒绝旧证书，公开证书指纹见 `apps/android/signing-certificate.sha256`。
- macOS：更新公钥保存在 `apps/macos/Resources/Info.plist`，CI 在构建前校验私钥与公钥一致；保留原有 Ad-Hoc 签名。
- macOS 本地应用数据密钥属于应用本地存储约定（见 [AGENTS.md](../AGENTS.md) 与 [macOS 说明](../apps/macos/README.md)），与发布签名 Secrets 分开管理。

## 配置发布 Secrets

私有签名备份（`release.p12`、`signing.json`、`sparkle-private-key.txt`）必须存放在本仓库之外的加密位置，严禁提交到源码、Release 或 Actions 附件。

在已登录 GitHub CLI 且安装 JDK 17、OpenSSL 的维护者电脑上运行：

```bash
python3 scripts/upload-release-secrets.py --directory /仓库之外/私有签名目录
```

脚本验证本地签名材料与仓库公开信任基准一致后，通过标准输入上传六项 Secrets：`ANDROID_KEYSTORE_BASE64`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD`、`ANDROID_SIGNING_CERT_SHA256`、`SPARKLE_PRIVATE_KEY`。

## 发布说明与标签固定规则

- 两端使用同一并发组串行发布。Android Releases 保持 `--latest=false`，不抢占 macOS 的 `Latest` 及 `appcast.xml` 更新入口。
- 正式发布从 `main` 手动触发 `android-release.yml` 或 `macos-release.yml`，递增版本/构建号并提交对应发布说明；关闭 `publish` 可演练构建（公开仓库 Actions 附件不具备私密性）。
- 编译前通过 `scripts/release-tag.py pin` 将版本标签固定到实际检出的 `GITHUB_SHA`；仅允许在尚未移动的 `main` 创建新标签，同 SHA 重跑可复用，不同提交或不同类型已有标签一律拒绝覆盖。
- 上传使用 `gh release create --verify-tag`，上传前与公开前两次校验远端标签与构建源码一致；仅需仓库自带 `GITHUB_TOKEN` 的 `contents: write` 权限。
- 标签固定后构建失败可重跑同一提交；修改源码必须递增版本/构建号，不得自动移动已固定标签。`publish=false` 不创建标签或 Release。
- 旧 Android 签名版本不可直接覆盖新签名安装，需先备份数据再卸载重装；旧 macOS 更新公钥版本需手动替换一次应用。

## 历史清理备案

2026-09-18 已从 `main` 可达历史移除泄漏的旧 Android keystore 及明文签名密码（`git-filter-repo` 保留提交与合并关系，不改变源码树）。不要合并或推送历史清理前的旧克隆。GitHub PR 1–8 缓存清理申请所需映射：

```text
82a9eb302585db983b199d5a0934b90d7ec127dd 72ac78d959c028bd56f0c25aed3e42afacfe2fd8
```

## 安全回归检查

```bash
python3 scripts/check-signing-secrets.py
python3 scripts/sync-wallet-brand-assets.py --check
python3 -m unittest discover -s scripts -p 'test_*.py'
python3 -m unittest discover -s apps/android/scripts -p 'test_*.py'
```
