# Android 离线品牌资源

实际机构和别名清单见 COVERAGE.md，机器可读目录和原始图形校验值见 catalog.json。目录包含历史名称，不是全球银行名录，也不承诺任何地区所有在营银行均已覆盖。未知或有歧义的名称使用通用银行卡图标，不冒用品牌。

## 维护

在仓库根目录运行 `python3 apps/android/branding/build_catalog.py`，需要 CairoSVG 2.8.2 和 Pillow 11.3.0。更新 Android 资源后，依次运行 `python3 apps/macos/scripts/import-android-branding.py` 与 `python3 scripts/sync-wallet-brand-assets.py` 将品牌图集同步到 macOS、iOS 和 Web，并用 `python3 scripts/sync-wallet-brand-assets.py --check` 校验四端零漂移。只有显式运行维护脚本才会下载公开素材；正常构建和应用显示 Logo 不访问第三方服务器，不上传卡号或银行名称。原始 SVG 位于 catalog_sources，转换后的资源位于 drawable-nodpi。

图形按原始宽高比缩放，去除已知的外层图标底板，不拉伸。简单卡面标识使用透明单色版本以保持对比度；复杂多色图形保留品牌色，避免内部细节变成白色实心块。列表保留品牌色。完整许可证随应用打包在 assets/licenses，商标归各自权利人所有。不同 Logo 形状会有不同占用比例，不强行填满同一个矩形。

名称匹配支持大小写、常见中英文别名、部分繁简体和公司后缀归一化；精确匹配优先、歧义回退，结果使用有界缓存。卡组织识别只根据本地号码前缀提供显示提示，不是完整 BIN 查询或卡片有效性验证。
