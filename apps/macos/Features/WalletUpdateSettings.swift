import SwiftUI

struct WalletUpdateSettings: View {
    @EnvironmentObject private var updater: AppUpdater
    @Environment(\.walletPalette) private var palette

    private var currentVersion: String {
        Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "—"
    }

    var body: some View {
        WalletFormSection(title: "软件更新", icon: "arrow.down.circle") {
            HStack(spacing: 14) {
                Image("WalletLogo")
                    .resizable()
                    .scaledToFit()
                    .frame(width: 44, height: 44)
                    .accessibilityHidden(true)

                VStack(alignment: .leading, spacing: 4) {
                    HStack(spacing: 8) {
                        Text("卡包 macOS 客户端")
                            .font(.system(size: 14.5, weight: .semibold))
                        Text("v\(currentVersion)")
                            .font(.system(size: 11, weight: .semibold))
                            .monospacedDigit()
                            .foregroundStyle(palette.accent)
                            .padding(.horizontal, 8)
                            .padding(.vertical, 2)
                            .background(palette.selection, in: Capsule())
                    }
                    Text("卡包会定期检查新版本，发现更新后由你确认安装。")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                }

                Spacer(minLength: 10)

                if updater.phase == .checking {
                    Button("取消") { updater.cancelCurrentOperation() }
                } else {
                    Button("检查更新") { updater.checkForUpdates(presentModal: false) }
                        .buttonStyle(.borderedProminent)
                        .disabled(!updater.canCheckForUpdates)
                }
            }

            if updater.phase != .idle {
                palette.line.frame(height: 1)
                WalletUpdatePhaseCard(inSheet: false)
            }
        }
    }
}

/// 跟随当前皮肤与深浅色主题的软件更新状态与操作视图（同时用于设置页内嵌和菜单栏触发弹窗）。
struct WalletUpdatePhaseCard: View {
    let inSheet: Bool
    @EnvironmentObject private var updater: AppUpdater
    @Environment(\.walletPalette) private var palette
    @Environment(\.openURL) private var openURL

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            switch updater.phase {
            case .idle:
                EmptyView()

            case .checking:
                HStack(spacing: 10) {
                    ProgressView().controlSize(.small)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("正在检查新版本…")
                            .font(.system(size: 13, weight: .medium))
                        Text("正在连接发布通道核对最新版本信息。")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    if inSheet {
                        Button("取消") { updater.cancelCurrentOperation() }
                    }
                }

            case .upToDate(let latest):
                HStack(spacing: 10) {
                    Image(systemName: "checkmark.seal.fill")
                        .font(.system(size: 18))
                        .foregroundStyle(palette.success)
                    VStack(alignment: .leading, spacing: 2) {
                        Text("当前已是最新版本")
                            .font(.system(size: 13, weight: .semibold))
                        if let latest, !latest.isEmpty {
                            Text("最新版本 v\(latest)，无需更新。")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }
                    Spacer()
                    if inSheet {
                        Button("好") { updater.dismissForNow() }
                            .buttonStyle(.borderedProminent)
                    }
                }

            case .updateAvailable(let version, let releaseNotes, let infoURL, let isInfoOnly):
                VStack(alignment: .leading, spacing: 10) {
                    HStack(spacing: 10) {
                        Image(systemName: "arrow.down.circle.fill")
                            .font(.system(size: 20))
                            .foregroundStyle(palette.accent)
                        VStack(alignment: .leading, spacing: 2) {
                            Text("发现新版本 v\(version)")
                                .font(.system(size: 14, weight: .semibold))
                            Text("确认后将下载并安装更新，不会影响本机卡片数据。")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                    if !releaseNotes.isEmpty {
                        ScrollView {
                            Text(releaseNotes)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                                .frame(maxWidth: .infinity, alignment: .leading)
                                .padding(10)
                                .walletTracklessScroll()
                        }
                        .scrollContentBackground(.hidden)
                        .frame(maxHeight: 130)
                        .background(palette.background.opacity(0.65), in: RoundedRectangle(cornerRadius: 9))
                        .overlay(RoundedRectangle(cornerRadius: 9).stroke(palette.line, lineWidth: 1))
                    }
                    HStack(spacing: 8) {
                        Button("跳过此版本") { updater.skipAvailableUpdate() }
                            .buttonStyle(.borderless)
                            .font(.caption)
                        Spacer()
                        Button("稍后提醒") { updater.dismissForNow() }
                        if isInfoOnly, let infoURL {
                            Button("查看详情") { openURL(infoURL); updater.dismissForNow() }
                                .buttonStyle(.borderedProminent)
                        } else {
                            Button("立即更新") { updater.installAvailableUpdate() }
                                .buttonStyle(.borderedProminent)
                        }
                    }
                }

            case .downloading(let received, let expected):
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Text("正在下载更新…").font(.system(size: 13, weight: .medium))
                        Spacer()
                        if expected > 0 {
                            Text("\(ByteCountFormatter.string(fromByteCount: received, countStyle: .file)) / \(ByteCountFormatter.string(fromByteCount: expected, countStyle: .file))")
                                .font(.caption)
                                .monospacedDigit()
                                .foregroundStyle(.secondary)
                        }
                    }
                    if expected > 0 {
                        ProgressView(value: Double(min(received, expected)), total: Double(expected))
                            .tint(palette.accent)
                    } else {
                        ProgressView().tint(palette.accent)
                    }
                    HStack {
                        Spacer()
                        Button("取消下载") { updater.cancelCurrentOperation() }
                            .controlSize(.small)
                    }
                }

            case .extracting(let progress):
                VStack(alignment: .leading, spacing: 8) {
                    Text("正在准备安装包…").font(.system(size: 13, weight: .medium))
                    ProgressView(value: progress, total: 1)
                        .tint(palette.accent)
                }

            case .readyToInstall(let version):
                HStack(spacing: 10) {
                    Image(systemName: "sparkles")
                        .font(.system(size: 18))
                        .foregroundStyle(palette.accent)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(version.map { "v\($0) 已准备就绪" } ?? "更新已准备就绪")
                            .font(.system(size: 13, weight: .semibold))
                        Text("重启应用即可完成安装。")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    Button("稍后") { updater.dismissForNow() }
                    Button("安装并重启") { updater.installAvailableUpdate() }
                        .buttonStyle(.borderedProminent)
                }

            case .installing:
                HStack(spacing: 10) {
                    ProgressView().controlSize(.small)
                    Text("正在安装更新并重启卡包…")
                        .font(.system(size: 13, weight: .medium))
                    Spacer()
                    Button("重试退出") { updater.retryTermination() }
                        .controlSize(.small)
                }

            case .permissionRequest:
                VStack(alignment: .leading, spacing: 10) {
                    Text("允许自动检查更新？")
                        .font(.system(size: 13.5, weight: .semibold))
                    Text("开启后将定期在后台检查新版本，发现新版本后由你确认再下载安装。")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    HStack {
                        Spacer()
                        Button("暂不开启") { updater.respondToPermission(automaticChecks: false) }
                        Button("自动检查") { updater.respondToPermission(automaticChecks: true) }
                            .buttonStyle(.borderedProminent)
                    }
                }

            case .error(let message):
                HStack(alignment: .top, spacing: 10) {
                    Image(systemName: "exclamationmark.triangle.fill")
                        .font(.system(size: 16))
                        .foregroundStyle(palette.warning)
                    VStack(alignment: .leading, spacing: 3) {
                        Text("未能完成更新检查")
                            .font(.system(size: 13, weight: .semibold))
                        Text(message)
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    if inSheet {
                        Button("关闭") { updater.dismissForNow() }
                    }
                    Button("重试") { updater.checkForUpdates(presentModal: inSheet) }
                        .controlSize(.small)
                }
            }
        }
        .padding(inSheet ? 0 : 12)
        .background(inSheet ? Color.clear : palette.background.opacity(0.5), in: RoundedRectangle(cornerRadius: 10))
        .overlay(RoundedRectangle(cornerRadius: 10).stroke(inSheet ? Color.clear : palette.line, lineWidth: 1))
    }
}

/// 菜单栏触发或发现新版本时呈现的主题化更新弹窗，替代 Sparkle 原生纯白弹窗。
struct WalletUpdateModalSheet: View {
    @EnvironmentObject private var updater: AppUpdater
    @Environment(\.walletPalette) private var palette

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            HStack(spacing: 12) {
                Image("WalletLogo")
                    .resizable()
                    .scaledToFit()
                    .frame(width: 40, height: 40)
                    .accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 3) {
                    Text("软件更新")
                        .font(.system(size: 17, weight: .semibold))
                    Text("当前版本 v\(Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "—")")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Button { updater.dismissForNow() } label: {
                    Image(systemName: "xmark")
                        .font(.system(size: 12, weight: .semibold))
                        .foregroundStyle(.secondary)
                        .frame(width: 24, height: 24)
                        .background(palette.background.opacity(0.6), in: Circle())
                }
                .buttonStyle(.plain)
            }

            palette.line.frame(height: 1)

            WalletUpdatePhaseCard(inSheet: true)
        }
        .padding(22)
        .frame(width: 440)
        .modifier(WalletThemeModifier())
    }
}
