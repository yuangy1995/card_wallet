import SwiftUI
import LocalAuthentication

struct LockScreenView: View {
    @StateObject private var lockManager = AutoLockManager.shared
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var passwordInput = ""
    @State private var showingError = false
    @State private var errorMessage = ""
    @State private var shieldScale: CGFloat = 1.0
    @State private var shieldOffsetY: CGFloat = 0.0
    @State private var glowRotation: Double = 0.0
    @State private var ringScale: CGFloat = 1.0
    @State private var ringOpacity: Double = 0.5
    @State private var isBiometricAvailable = false
    @State private var biometricLabel = "使用 Face ID 解锁"
    @State private var biometricIconName = "faceid"
    @State private var showForgotStep1 = false
    @State private var showForgotStep2 = false

    private var passwordLength: Int {
        max(4, lockManager.passwordLength)
    }

    var body: some View {
        ZStack {
            // 1. 极深暗色毛玻璃背景
            Rectangle()
                .fill(.ultraThinMaterial)
                .ignoresSafeArea()

            Color.black.opacity(0.3)
                .ignoresSafeArea()

            // 2. 轻量径向渐变光晕（避免大半径离屏高斯模糊）
            RadialGradient(
                colors: [Color.blue.opacity(0.18), .clear],
                center: .topLeading,
                startRadius: 20,
                endRadius: 340
            )
            .ignoresSafeArea()
            RadialGradient(
                colors: [Color.purple.opacity(0.16), .clear],
                center: .bottomTrailing,
                startRadius: 20,
                endRadius: 320
            )
            .ignoresSafeArea()

            VStack(spacing: 28) {
                Spacer()

                // 3. 动效安全盾
                shieldView

                // 4. 标题
                VStack(spacing: 8) {
                    Text("应用已锁定")
                        .font(.system(.title2, weight: .bold))
                        .foregroundColor(.white)
                    Text("请验证身份以继续使用")
                        .font(.subheadline)
                        .foregroundColor(.white.opacity(0.6))
                }

                if lockManager.credentialAccessFailed {
                    VStack(spacing: 10) {
                        Text("暂时无法读取锁屏密码，请解锁设备后重试。")
                            .font(.caption)
                            .foregroundColor(.white.opacity(0.8))
                            .multilineTextAlignment(.center)
                        Button {
                            lockManager.retryCredentialAccess()
                        } label: {
                            Label("重试读取密码", systemImage: "arrow.clockwise")
                                .font(.system(.caption, weight: .semibold))
                                .foregroundColor(.white)
                                .padding(.horizontal, 18)
                                .padding(.vertical, 8)
                                .background(.white.opacity(0.16), in: Capsule())
                        }
                    }
                }

                if lockManager.cooldownRemainingSeconds > 0 {
                    Label("密码错误次数过多，请 \(lockManager.cooldownRemainingSeconds) 秒后再试", systemImage: "clock.badge.exclamationmark")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(.orange)
                        .multilineTextAlignment(.center)
                }

                // 5. 密码输入（点阵 PIN 风格）
                pinInputArea
                    .opacity(lockManager.cooldownRemainingSeconds > 0 ? 0.5 : 1.0)
                    .allowsHitTesting(lockManager.cooldownRemainingSeconds == 0)

                // 错误提示
                if showingError && lockManager.cooldownRemainingSeconds == 0 {
                    Label(errorMessage, systemImage: "xmark.circle.fill")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(.red)
                        .transition(.opacity.combined(with: .scale(scale: 0.9)))
                }

                Spacer()

                // 6. 底部操作
                VStack(spacing: 14) {
                    if isBiometricAvailable {
                        Button {
                            tryBiometricAuth()
                        } label: {
                            Label(biometricLabel, systemImage: biometricIconName)
                                .font(.system(.callout, weight: .semibold))
                                .foregroundColor(.white)
                                .padding(.horizontal, 32)
                                .padding(.vertical, 12)
                                .background(.white.opacity(0.15), in: Capsule())
                                .overlay(Capsule().stroke(Color.white.opacity(0.25), lineWidth: 1))
                        }
                    }

                    Button {
                        showForgotStep1 = true
                    } label: {
                        Text("忘记密码？重置本机数据")
                            .font(.system(size: 13, weight: .medium))
                            .foregroundColor(.white.opacity(0.68))
                    }
                    .buttonStyle(.plain)
                }
                .padding(.bottom, 32)
            }
            .padding(.horizontal, 32)
        }
        .alert("忘记锁屏密码？", isPresented: $showForgotStep1) {
            Button("取消", role: .cancel) {}
            Button("继续重置", role: .destructive) { showForgotStep2 = true }
        } message: {
            Text("忘记密码无法直接找回。你可以清空本机已保存的卡片数据与同步配置后重新开始；已备份到 WebDAV 云端的数据不会被删除。")
        }
        .alert("确认清空本机数据", isPresented: $showForgotStep2) {
            Button("取消", role: .cancel) {}
            Button("确认清空并重置", role: .destructive) {
                lockManager.resetLocalDataForForgottenPassword()
            }
        } message: {
            Text("此操作会立即清除本机全部卡片和锁屏密码且不可撤销。如果之前开启过云端同步，重置后重新配置即可恢复。")
        }
        .onAppear {
            lockManager.retryCredentialAccess()
            refreshBiometricCapabilities()
            guard lockManager.isLocked else { return }
            startAnimations()
            if !lockManager.credentialAccessFailed && isBiometricAvailable {
                DispatchQueue.main.asyncAfter(deadline: .now() + 0.5) {
                    tryBiometricAuth()
                }
            }
        }
    }

    // MARK: - 盾牌动效
    private var shieldView: some View {
        ZStack {
            // 旋转光晕环
            Circle()
                .stroke(
                    AngularGradient(
                        colors: [.blue, .purple, .blue, .blue],
                        center: .center
                    ),
                    lineWidth: 2
                )
                .frame(width: 90, height: 90)
                .rotationEffect(.degrees(glowRotation))

            // 外环脉冲
            Circle()
                .stroke(Color.white.opacity(ringOpacity), lineWidth: 1.5)
                .frame(width: 76, height: 76)
                .scaleEffect(ringScale)

            // 毛玻璃背景圆
            Circle()
                .fill(.ultraThinMaterial)
                .frame(width: 64, height: 64)
                .shadow(color: Color.blue.opacity(0.3), radius: 12, x: 0, y: 0)

            Image(systemName: "lock.shield.fill")
                .font(.system(size: 32, weight: .semibold))
                .foregroundStyle(
                    LinearGradient(
                        colors: [.blue, .white.opacity(0.9)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    )
                )
        }
        .offset(y: shieldOffsetY)
        .scaleEffect(shieldScale)
    }

    // MARK: - PIN 输入区
    private var pinInputArea: some View {
        VStack(spacing: 16) {
            // 点阵显示
            HStack(spacing: 12) {
                ForEach(0..<passwordLength, id: \.self) { index in
                    Circle()
                        .fill(index < passwordInput.count ? Color.blue : Color.white.opacity(0.3))
                        .frame(width: 12, height: 12)
                        .scaleEffect(index < passwordInput.count ? 1.2 : 1.0)
                        .animation(.spring(duration: 0.2), value: passwordInput.count)
                }
            }
            .padding(.vertical, 8)

            // 数字键盘
            VStack(spacing: 12) {
                ForEach([[1,2,3],[4,5,6],[7,8,9]], id: \.self) { row in
                    HStack(spacing: 20) {
                        ForEach(row, id: \.self) { num in
                            pinButton(String(num))
                        }
                    }
                }
                HStack(spacing: 20) {
                    // 清空
                    Button {
                        withAnimation { passwordInput = "" }
                    } label: {
                        ZStack {
                            Circle().fill(Color.white.opacity(0.1)).frame(width: 64, height: 64)
                            Text("清空").font(.system(size: 14, weight: .medium)).foregroundColor(.white.opacity(0.7))
                        }
                    }
                    pinButton("0")
                    // 删除
                    Button {
                        if !passwordInput.isEmpty {
                            _ = withAnimation { passwordInput.removeLast() }
                        }
                    } label: {
                        ZStack {
                            Circle().fill(Color.white.opacity(0.1)).frame(width: 64, height: 64)
                            Image(systemName: "delete.left.fill")
                                .font(.system(size: 18))
                                .foregroundColor(.white.opacity(0.7))
                        }
                    }
                }
            }
        }
    }

    private func pinButton(_ label: String) -> some View {
        Button {
            let length = passwordLength
            guard passwordInput.count < length else { return }
            withAnimation(.spring(duration: 0.1)) { passwordInput += label }
            if passwordInput.count == length { verifyPassword() }
        } label: {
            ZStack {
                Circle()
                    .fill(.ultraThinMaterial)
                    .frame(width: 64, height: 64)
                    .overlay(Circle().stroke(Color.white.opacity(0.2), lineWidth: 1))
                Text(label)
                    .font(.system(.title2, design: .rounded, weight: .medium))
                    .foregroundColor(.white)
            }
        }
        .buttonStyle(.plain)
    }

    // MARK: - 动画
    private func startAnimations() {
        guard !reduceMotion else { return }
        withAnimation(.easeInOut(duration: 3).repeatForever(autoreverses: true)) {
            shieldOffsetY = -8
            shieldScale = 1.05
        }
        withAnimation(.linear(duration: 4).repeatForever(autoreverses: false)) {
            glowRotation = 360
        }
        withAnimation(.easeInOut(duration: 1.8).repeatForever(autoreverses: true)) {
            ringScale = 1.15
            ringOpacity = 0.0
        }
    }

    // MARK: - 验证
    private func verifyPassword() {
        guard lockManager.cooldownRemainingSeconds == 0 else {
            passwordInput = ""
            return
        }
        if lockManager.verifyPassword(passwordInput) {
            withAnimation { passwordInput = "" }
        } else {
            withAnimation {
                showingError = true
                if lockManager.cooldownRemainingSeconds > 0 {
                    errorMessage = "密码错误次数过多，请稍后再试"
                } else if lockManager.credentialAccessFailed {
                    errorMessage = "暂时无法读取锁屏密码，请重试"
                } else {
                    let remaining = max(0, AutoLockManager.maxFailedAttemptsBeforeCooldown - lockManager.failedAttempts)
                    errorMessage = remaining > 0 ? "密码错误，还可重试 \(remaining) 次" : "密码错误，请重试"
                }
                passwordInput = ""
            }
            DispatchQueue.main.asyncAfter(deadline: .now() + 2) {
                withAnimation { showingError = false }
            }
        }
    }

    private func refreshBiometricCapabilities() {
        guard UserDefaults.standard.bool(forKey: "enable_face_id") else {
            isBiometricAvailable = false
            return
        }
        let context = LAContext()
        var error: NSError?
        let available = context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error)
        isBiometricAvailable = available
        let isFaceID = context.biometryType == .faceID
        biometricLabel = isFaceID ? "使用 Face ID 解锁" : "使用 Touch ID 解锁"
        biometricIconName = isFaceID ? "faceid" : "touchid"
    }

    private func tryBiometricAuth() {
        guard UserDefaults.standard.bool(forKey: "enable_face_id") else { return }
        let context = LAContext()
        var error: NSError?
        guard context.canEvaluatePolicy(.deviceOwnerAuthenticationWithBiometrics, error: &error) else { return }
        context.evaluatePolicy(
            .deviceOwnerAuthenticationWithBiometrics,
            localizedReason: "验证身份以访问卡包"
        ) { success, _ in
            if success {
                Task { @MainActor in
                    withAnimation { lockManager.unlock() }
                }
            }
        }
    }
}
