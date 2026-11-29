import SwiftUI

public struct LockScreenView: View {
    @State private var passwordInput = ""
    @State private var errorText = ""
    @State private var supportsTouchID = false
    @FocusState private var passwordFocused: Bool
    @Environment(\.walletPalette) private var palette
    @Environment(\.walletAnimation) private var animation

    public var body: some View {
        ZStack {
            WalletBackground(palette: palette)
            VStack(spacing: 22) {
                Image(systemName: "lock.shield")
                    .font(.system(size: 35, weight: .light))
                    .foregroundStyle(palette.accent)
                    .frame(width: 76, height: 76)
                    .background(palette.surface, in: RoundedRectangle(cornerRadius: 23))
                VStack(spacing: 8) {
                    Text("卡包已锁定").font(.system(size: 26, weight: .semibold))
                    Text("每张卡，安心收好。").font(.subheadline).foregroundStyle(.secondary)
                }
                if AutoLockManager.shared.credentialAccessFailed {
                    Text("还未能读取已有密码。首次升级需要允许系统读取旧密码，转入本地后不再重复申请。")
                        .font(.caption).foregroundStyle(.secondary)
                    Button("重新读取已有密码") { AutoLockManager.shared.retryCredentialAccess() }
                }
                if supportsTouchID {
                    Button {
                        AutoLockManager.shared.evaluateTouchID { success in
                            if !success { errorText = String(localized: "验证未完成，也可以使用密码解锁。") }
                        }
                    } label: {
                        Label("使用 Touch ID", systemImage: "touchid").frame(maxWidth: .infinity)
                    }
                    .controlSize(.large)
                }
                VStack(spacing: 12) {
                    SecureField("解锁密码", text: $passwordInput)
                        .textFieldStyle(.roundedBorder).controlSize(.large)
                        .focused($passwordFocused).onSubmit(unlock)
                    if !errorText.isEmpty {
                        Text(errorText).font(.caption).foregroundStyle(.red)
                            .frame(maxWidth: .infinity, alignment: .leading)
                    }
                    Button(action: unlock) { Text("解锁卡包").frame(maxWidth: .infinity) }
                        .buttonStyle(.borderedProminent).controlSize(.large).disabled(passwordInput.isEmpty)
                }
                Divider()
                Button { NSApplication.shared.terminate(nil) } label: { Label("退出卡包", systemImage: "power") }
                    .buttonStyle(.plain).foregroundStyle(.secondary).font(.caption)
            }
            .padding(30)
            .frame(width: 350)
            .modifier(WalletGlass())
            .clipShape(RoundedRectangle(cornerRadius: 22))
            .overlay(RoundedRectangle(cornerRadius: 22).stroke(palette.edge, lineWidth: 1))
        }
        .onAppear {
            supportsTouchID = AutoLockManager.shared.isTouchIDAvailable
            passwordFocused = true
        }
        .onChange(of: passwordInput) { _, _ in errorText = "" }
        .animation(animation, value: errorText.isEmpty)
    }

    private func unlock() {
        guard !passwordInput.isEmpty else { return }
        if AutoLockManager.shared.unlock(password: passwordInput) {
            passwordInput = ""
            errorText = ""
        } else {
            errorText = String(localized: "未能解锁，请检查密码，并允许系统读取已保存的密码。")
            passwordFocused = true
        }
    }
}
