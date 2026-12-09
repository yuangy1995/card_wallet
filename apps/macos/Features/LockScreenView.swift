import SwiftUI

public struct LockScreenView: View {
    @State private var passwordInput = ""
    @State private var errorText = ""
    @State private var supportsTouchID = false
    @State private var usePasswordFallback = false
    @State private var isAuthenticatingTouchID = false
    @State private var isHoveringTouchID = false
    @State private var isHoveringSwitch = false
    @State private var isHoveringQuit = false
    @State private var isHoveringReset = false
    @State private var showingResetFirstAlert = false
    @State private var showingResetFinalAlert = false
    @State private var cooldownRemaining = 0
    @State private var cooldownTask: Task<Void, Never>?
    @FocusState private var passwordFocused: Bool
    @EnvironmentObject private var appearance: WalletAppearance
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.accessibilityReduceTransparency) private var systemReduceTransparency
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation

    private var isDark: Bool { colorScheme == .dark }
    private var showTouchIDPrimary: Bool { supportsTouchID && !usePasswordFallback }

    public var body: some View {
        ZStack {
            WalletBackground(palette: palette)

            if !appearance.reduceTransparency && !systemReduceTransparency {
                RadialGradient(
                    colors: [palette.glow.opacity(isDark ? 0.28 : 0.45), .clear],
                    center: .center,
                    startRadius: 36,
                    endRadius: 340
                )
                .ignoresSafeArea()
            }

            VStack(spacing: 22) {
                headerSection

                if AutoLockManager.shared.credentialAccessFailed {
                    credentialRecoveryBanner
                }

                if showTouchIDPrimary {
                    touchIDUnlockSection
                } else {
                    passwordUnlockSection
                }

                Rectangle()
                    .fill(palette.line)
                    .frame(height: 1)
                    .padding(.top, 2)

                HStack(spacing: 12) {
                    Button { showingResetFirstAlert = true } label: {
                        Label("忘记密码", systemImage: "arrow.counterclockwise")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(isHoveringReset ? palette.warning : .secondary)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 5)
                            .background(
                                Capsule().fill(isHoveringReset ? palette.selection : .clear)
                            )
                    }
                    .buttonStyle(.plain)
                    .onHover { isHoveringReset = $0 }

                    Button { NSApplication.shared.terminate(nil) } label: {
                        Label("退出卡包", systemImage: "power")
                            .font(.caption.weight(.medium))
                            .foregroundStyle(isHoveringQuit ? .primary : .secondary)
                            .padding(.horizontal, 12)
                            .padding(.vertical, 5)
                            .background(
                                Capsule().fill(isHoveringQuit ? palette.selection : .clear)
                            )
                    }
                    .buttonStyle(.plain)
                    .onHover { isHoveringQuit = $0 }
                }
            }
            .padding(.horizontal, 30)
            .padding(.top, 30)
            .padding(.bottom, 22)
            .frame(width: 380)
            .background(cardBackground)
            .clipShape(RoundedRectangle(cornerRadius: 26, style: .continuous))
            .overlay(
                RoundedRectangle(cornerRadius: 26, style: .continuous)
                    .strokeBorder(palette.line, lineWidth: 1)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 25, style: .continuous)
                    .strokeBorder(palette.edge.opacity(isDark ? 0.55 : 0.9), lineWidth: 0.75)
                    .padding(1)
            )
            .shadow(color: Color.black.opacity(isDark ? 0.36 : 0.08), radius: 28, x: 0, y: 14)
            .shadow(color: Color.black.opacity(isDark ? 0.22 : 0.04), radius: 6, x: 0, y: 2)
        }
        .onAppear {
            supportsTouchID = AutoLockManager.shared.isTouchIDAvailable
            usePasswordFallback = !supportsTouchID
            passwordFocused = !supportsTouchID
            syncCooldownTicker()
        }
        .onDisappear { cooldownTask?.cancel() }
        .onChange(of: passwordInput) { _, _ in
            if cooldownRemaining == 0 { errorText = "" }
        }
        .alert("忘记解锁密码？", isPresented: $showingResetFirstAlert) {
            Button("取消", role: .cancel) {}
            Button("继续重置", role: .destructive) { showingResetFinalAlert = true }
        } message: {
            Text("忘记密码后无法找回本机密码，但可以清空本机加密数据并重新开始。你在 WebDAV 云盘中的加密备份不会被删除。")
        }
        .alert("确认重置本机数据？", isPresented: $showingResetFinalAlert) {
            Button("取消", role: .cancel) {}
            Button("确认清空本机数据", role: .destructive) {
                AutoLockManager.shared.resetLocalDataForForgottenPassword()
            }
        } message: {
            Text("此操作会删除本机保存的所有卡片、本地同步账本和锁屏密码，且无法撤销。重置后可通过云端同步重新恢复数据。")
        }
        .animation(animation, value: showTouchIDPrimary)
        .animation(animation, value: errorText.isEmpty)
        .animation(animation, value: isAuthenticatingTouchID)
    }

    // MARK: - 子视图

    private var headerSection: some View {
        VStack(spacing: 12) {
            if showTouchIDPrimary {
                Label("已安全锁定", systemImage: "lock.fill")
                    .font(.caption.weight(.medium))
                    .foregroundStyle(palette.accent)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 5)
                    .background(palette.selection, in: Capsule())
                    .overlay(Capsule().strokeBorder(palette.line, lineWidth: 0.8))
            } else {
                ZStack {
                    RoundedRectangle(cornerRadius: 22, style: .continuous)
                        .fill(palette.selection)
                        .frame(width: 72, height: 72)
                        .overlay(
                            RoundedRectangle(cornerRadius: 22, style: .continuous)
                                .strokeBorder(palette.line, lineWidth: 1)
                        )
                    Image(systemName: "lock.shield.fill")
                        .font(.system(size: 30, weight: .medium))
                        .foregroundStyle(palette.accent)
                }
                .padding(.bottom, 2)
            }

            VStack(spacing: 6) {
                Text("卡包已锁定")
                    .font(.system(size: 25, weight: .semibold))
                Text("每张卡，安心收好。")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private var credentialRecoveryBanner: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top, spacing: 8) {
                Image(systemName: "exclamationmark.triangle.fill")
                    .font(.caption)
                    .foregroundStyle(palette.warning)
                    .padding(.top, 1)
                Text("还未能读取已有密码。首次升级需要允许系统读取旧密码，转入本地后不再重复申请。")
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .fixedSize(horizontal: false, vertical: true)
            }
            Button("重新读取已有密码") {
                AutoLockManager.shared.retryCredentialAccess()
            }
            .controlSize(.small)
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(palette.warning.opacity(isDark ? 0.14 : 0.1), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .strokeBorder(palette.warning.opacity(0.28), lineWidth: 1)
        )
    }

    private var touchIDUnlockSection: some View {
        VStack(spacing: 16) {
            Button(action: triggerTouchID) {
                ZStack {
                    Circle()
                        .fill(palette.accent.opacity(isDark ? (isHoveringTouchID ? 0.2 : 0.13) : (isHoveringTouchID ? 0.14 : 0.08)))
                        .frame(width: 96, height: 96)
                        .overlay(
                            Circle()
                                .strokeBorder(palette.accent.opacity(isHoveringTouchID ? 0.42 : 0.24), lineWidth: 1)
                        )

                    Circle()
                        .fill(palette.surface)
                        .frame(width: 72, height: 72)
                        .overlay(
                            Circle()
                                .strokeBorder(palette.line, lineWidth: 1)
                        )
                        .shadow(color: palette.accent.opacity(isDark ? 0.22 : 0.14), radius: 10, x: 0, y: 4)

                    if isAuthenticatingTouchID {
                        ProgressView()
                            .controlSize(.regular)
                    } else {
                        Image(systemName: "touchid")
                            .font(.system(size: 34, weight: .regular))
                            .foregroundStyle(palette.accent)
                    }
                }
                .scaleEffect(isHoveringTouchID && !isAuthenticatingTouchID ? 1.03 : 1.0)
            }
            .buttonStyle(.plain)
            .disabled(isAuthenticatingTouchID)
            .onHover { isHoveringTouchID = $0 }
            .accessibilityLabel(Text("使用 Touch ID 解锁"))
            .padding(.top, 2)

            Text(isAuthenticatingTouchID ? "正在等待 Touch ID 验证…" : "轻触 Touch ID 传感器或点击下方按钮解锁")
                .font(.caption)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)

            if !errorText.isEmpty {
                errorBanner
            }

            VStack(spacing: 10) {
                Button(action: triggerTouchID) {
                    Label("使用 Touch ID 解锁", systemImage: "touchid")
                        .font(.system(size: 14, weight: .medium))
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 2)
                }
                .buttonStyle(.borderedProminent)
                .controlSize(.large)
                .disabled(isAuthenticatingTouchID)
                .keyboardShortcut(.defaultAction)

                Button {
                    errorText = ""
                    usePasswordFallback = true
                    DispatchQueue.main.async { passwordFocused = true }
                } label: {
                    Label("改用密码解锁", systemImage: "key.horizontal")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(isHoveringSwitch ? palette.accent : .secondary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 7)
                        .background(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(isHoveringSwitch ? palette.selection : .clear)
                        )
                }
                .buttonStyle(.plain)
                .onHover { isHoveringSwitch = $0 }
            }
        }
    }

    private var passwordUnlockSection: some View {
        VStack(spacing: 12) {
            HStack(spacing: 10) {
                Image(systemName: "key.fill")
                    .font(.system(size: 13, weight: .medium))
                    .foregroundStyle(passwordFocused ? palette.accent : .secondary)
                SecureField("解锁密码", text: $passwordInput)
                    .textFieldStyle(.plain)
                    .font(.system(size: 14))
                    .focused($passwordFocused)
                    .onSubmit(unlock)
            }
            .padding(.horizontal, 14)
            .padding(.vertical, 11)
            .background(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .fill(palette.background.opacity(isDark ? 0.65 : 0.72))
            )
            .overlay(
                RoundedRectangle(cornerRadius: 12, style: .continuous)
                    .strokeBorder(passwordFocused ? palette.accent : palette.line, lineWidth: passwordFocused ? 1.5 : 1)
            )

            if !errorText.isEmpty {
                errorBanner
            }

            Button(action: unlock) {
                Text(cooldownRemaining > 0 ? String(localized: "请等待 \(cooldownRemaining) 秒后重试") : String(localized: "解锁卡包"))
                    .font(.system(size: 14, weight: .medium))
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 2)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .disabled(passwordInput.isEmpty || cooldownRemaining > 0)

            if supportsTouchID {
                Button {
                    passwordInput = ""
                    errorText = ""
                    passwordFocused = false
                    usePasswordFallback = false
                } label: {
                    Label("使用 Touch ID 解锁", systemImage: "touchid")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(isHoveringSwitch ? palette.accent : .secondary)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 7)
                        .background(
                            RoundedRectangle(cornerRadius: 10, style: .continuous)
                                .fill(isHoveringSwitch ? palette.selection : .clear)
                        )
                }
                .buttonStyle(.plain)
                .onHover { isHoveringSwitch = $0 }
            }
        }
    }

    private var errorBanner: some View {
        HStack(alignment: .top, spacing: 7) {
            Image(systemName: "exclamationmark.circle.fill")
                .font(.caption)
                .foregroundStyle(.red)
                .padding(.top, 1)
            Text(errorText)
                .font(.caption)
                .foregroundStyle(.red)
                .fixedSize(horizontal: false, vertical: true)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.red.opacity(isDark ? 0.14 : 0.08), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 10, style: .continuous)
                .strokeBorder(Color.red.opacity(0.24), lineWidth: 0.8)
        )
    }

    @ViewBuilder
    private var cardBackground: some View {
        if appearance.reduceTransparency || systemReduceTransparency {
            palette.surface
        } else {
            Rectangle()
                .fill(.regularMaterial)
                .overlay(palette.surface.opacity(isDark ? 0.82 : 0.88))
        }
    }

    // MARK: - 交互逻辑

    private func triggerTouchID() {
        guard !isAuthenticatingTouchID else { return }
        errorText = ""
        isAuthenticatingTouchID = true
        AutoLockManager.shared.evaluateTouchID { success in
            isAuthenticatingTouchID = false
            if !success {
                errorText = String(localized: "验证未完成，可重试 Touch ID 或改用密码解锁。")
            }
        }
    }

    private func unlock() {
        guard !passwordInput.isEmpty, cooldownRemaining == 0 else { return }
        if AutoLockManager.shared.unlock(password: passwordInput) {
            passwordInput = ""
            errorText = ""
            cooldownTask?.cancel()
            cooldownRemaining = 0
        } else {
            let remaining = AutoLockManager.shared.cooldownRemainingSeconds
            if remaining > 0 {
                errorText = String(localized: "密码连续错误次数过多，请等待 \(remaining) 秒后再试。")
                syncCooldownTicker()
            } else {
                errorText = String(localized: "未能解锁，请检查密码，并允许系统读取已保存的密码。")
            }
            passwordFocused = true
        }
    }

    private func syncCooldownTicker() {
        cooldownTask?.cancel()
        cooldownRemaining = AutoLockManager.shared.cooldownRemainingSeconds
        guard cooldownRemaining > 0 else { return }
        cooldownTask = Task { @MainActor in
            while !Task.isCancelled {
                try? await Task.sleep(for: .seconds(1))
                let next = AutoLockManager.shared.cooldownRemainingSeconds
                cooldownRemaining = next
                if next <= 0 {
                    errorText = ""
                    break
                }
                errorText = String(localized: "密码连续错误次数过多，请等待 \(next) 秒后再试。")
            }
        }
    }
}
