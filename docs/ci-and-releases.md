# CI 与正式发布

## 四个工作流

| 工作流 | 用途与触发 |
| --- | --- |
| `platform-quality.yml` | PR、主线变更及手动检查；运行品牌一致性检查、Web 构建与三套浏览器回归、Android 测试/Lint/设备密钥测试、iOS/macOS 原生测试；PR 与手动运行附带独立包名（`com.applist.cardwallet.preview`）的 Android 预览 APK。 |
| `signing-security.yml` | PR、主线推送及手动检查；阻止签名材料进入源码，并验证证书、发布地址和标签安全逻辑，不读取发布私钥。 |
| `android-release.yml` | 仅维护者从 `main` 手动发布 Android 正式版（`publish=false` 可演练）。 |
| `macos-release.yml` | 仅维护者从 `main` 手动发布 macOS 正式版（`publish=false` 可演练）。 |

## 发布提交固定规则

- 两端使用同一并发组串行发布。Android 保持 `--latest=false`，macOS 保持 `Latest` 和 `appcast.xml` 更新入口。
- 正式发布在编译前通过 `scripts/release-tag.py pin` 将版本标签固定到实际检出的 `GITHUB_SHA`；仅允许在尚未移动的 `main` 创建新标签，同 SHA 重跑可复用，不同提交或不同类型已有标签一律拒绝覆盖。
- 上传使用 `gh release create --verify-tag`，上传前与公开前两次校验远端标签与构建源码一致；仅需仓库自带 `GITHUB_TOKEN` 的 `contents: write` 权限。
- 标签固定后构建失败可重跑同一提交；修改源码必须递增版本/构建号，不得自动移动已固定标签。`publish=false` 不创建标签或 Release。

参考：[GitHub Release 工作流权限规则](https://github.blog/changelog/2023-11-02-github-actions-enforcing-workflow-scope-when-creating-a-release/)、[Release API](https://docs.github.com/en/rest/releases/releases)、[gh release create](https://cli.github.com/manual/gh_release_create)。
