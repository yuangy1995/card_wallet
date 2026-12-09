import Foundation
import Combine

@MainActor
public final class AutoLockManager: ObservableObject {
    public static let shared = AutoLockManager()
    public static let timeoutKey = "app_auto_lock_timeout_seconds"
    public static let allowedTimeouts: [TimeInterval] = [60, 300, 900, 1800]
    public static let defaultTimeout: TimeInterval = 300
    public static let maxFailedAttemptsBeforeCooldown = 5
    public static let cooldownDurationSeconds: TimeInterval = 60

    @Published public private(set) var isLocked = false
    @Published public private(set) var credentialAccessFailed = false
    @Published public private(set) var passwordLength = 6
    @Published public var autoLockTimeout: TimeInterval {
        didSet {
            let normalized = Self.normalizeTimeout(autoLockTimeout)
            if normalized != autoLockTimeout {
                autoLockTimeout = normalized
                return
            }
            defaults.set(normalized, forKey: Self.timeoutKey)
            if !isLocked {
                resetTimer()
            }
        }
    }
    @Published public private(set) var failedAttempts = 0
    @Published public private(set) var cooldownRemainingSeconds = 0

    private var lockTimer: Timer?
    private var cooldownTimer: Timer?
    private var cooldownUntil: Date?
    private var hasPasswordCached = false
    private let defaults: UserDefaults
    private let loadPasswordData: @Sendable () -> Result<Data?, Error>

    private static func normalizeTimeout(_ raw: TimeInterval) -> TimeInterval {
        allowedTimeouts.contains(raw) ? raw : defaultTimeout
    }

    private convenience init() {
        self.init(
            defaults: .standard,
            loadPasswordData: { KeychainManager.loadDataResult(key: "app_lock_password") }
        )
    }

    init(
        defaults: UserDefaults = .standard,
        loadPasswordData: @escaping @Sendable () -> Result<Data?, Error>
    ) {
        self.defaults = defaults
        self.loadPasswordData = loadPasswordData
        let storedTimeout = defaults.double(forKey: Self.timeoutKey)
        self.autoLockTimeout = storedTimeout > 0 ? Self.normalizeTimeout(storedTimeout) : Self.defaultTimeout
        checkInitialLock()
    }

    public var isInCooldown: Bool {
        refreshCooldownState()
        return cooldownRemainingSeconds > 0
    }

    private func checkInitialLock() {
        guard defaults.bool(forKey: "app_lock_enabled") else { return }
        refreshPasswordState()
        if hasPasswordCached {
            isLocked = true
        }
    }

    private func refreshPasswordState() {
        guard defaults.bool(forKey: "app_lock_enabled") else {
            hasPasswordCached = false
            credentialAccessFailed = false
            return
        }
        switch loadPasswordData() {
        case .success(let data):
            credentialAccessFailed = false
            if let data, !data.isEmpty, let password = String(data: data, encoding: .utf8), !password.isEmpty {
                hasPasswordCached = true
                passwordLength = password.count
            } else {
                hasPasswordCached = false
                defaults.set(false, forKey: "app_lock_enabled")
            }
        case .failure:
            // 系统钥匙串暂不可访问时保持锁定，绝不关闭应用锁。
            hasPasswordCached = true
            credentialAccessFailed = true
        }
    }

    public func retryCredentialAccess() {
        refreshPasswordState()
        if !hasPasswordCached && !credentialAccessFailed && isLocked {
            unlock()
        }
    }

    public func verifyPassword(_ input: String) -> Bool {
        guard !isInCooldown else { return false }
        switch loadPasswordData() {
        case .success(let data):
            credentialAccessFailed = false
            guard let data, !data.isEmpty, let savedPassword = String(data: data, encoding: .utf8), !savedPassword.isEmpty else {
                hasPasswordCached = false
                defaults.set(false, forKey: "app_lock_enabled")
                clearFailedAttempts()
                unlock()
                return true
            }
            hasPasswordCached = true
            passwordLength = savedPassword.count
            if input == savedPassword {
                clearFailedAttempts()
                unlock()
                return true
            }
            recordFailedAttempt()
            return false
        case .failure:
            hasPasswordCached = true
            credentialAccessFailed = true
            return false
        }
    }

    private func recordFailedAttempt() {
        failedAttempts += 1
        if failedAttempts >= Self.maxFailedAttemptsBeforeCooldown {
            cooldownUntil = Date().addingTimeInterval(Self.cooldownDurationSeconds)
            startCooldownTimer()
        }
    }

    private func clearFailedAttempts() {
        failedAttempts = 0
        cooldownUntil = nil
        cooldownRemainingSeconds = 0
        cooldownTimer?.invalidate()
        cooldownTimer = nil
    }

    private func startCooldownTimer() {
        refreshCooldownState()
        cooldownTimer?.invalidate()
        cooldownTimer = Timer.scheduledTimer(withTimeInterval: 1.0, repeats: true) { [weak self] _ in
            Task { @MainActor in
                self?.refreshCooldownState()
            }
        }
    }

    private func refreshCooldownState() {
        guard let until = cooldownUntil else {
            cooldownRemainingSeconds = 0
            return
        }
        let remaining = Int(ceil(until.timeIntervalSinceNow))
        if remaining <= 0 {
            cooldownUntil = nil
            failedAttempts = 0
            cooldownRemainingSeconds = 0
            cooldownTimer?.invalidate()
            cooldownTimer = nil
        } else {
            cooldownRemainingSeconds = remaining
        }
    }

    /// 忘记密码后清空本机加密数据与本机凭据（不删除 WebDAV 云端备份）。
    public func resetLocalDataForForgottenPassword() {
        lockTimer?.invalidate()
        lockTimer = nil
        clearFailedAttempts()
        SyncCoordinator.shared.setSuspended(isLocked: true)
        CardSystemNotificationCenter.shared.suspendForLock()
        CryptoManager.clearCachedLocalKey()

        let fm = FileManager.default
        let appDir = fm.urls(for: .documentDirectory, in: .userDomainMask)[0].appendingPathComponent("CardWallet", isDirectory: true)
        for name in ["cards.json", "sync_ledger.json", "sync-history.enc"] {
            try? fm.removeItem(at: appDir.appendingPathComponent(name))
        }

        for key in [
            "app_lock_password",
            "local_data_encryption_key_v1",
            "webdav_username",
            "webdav_password",
            "webdav_sync_password_v4"
        ] {
            KeychainManager.delete(key: key)
        }

        defaults.set(false, forKey: "app_lock_enabled")
        defaults.set(false, forKey: "enable_face_id")
        defaults.set(false, forKey: "enable_webdav_sync")
        defaults.removeObject(forKey: "webdav_url")
        defaults.removeObject(forKey: "webdav_last_sync_at_ms")
        defaults.removeObject(forKey: "webdav_last_sync_duration_seconds")
        defaults.removeObject(forKey: "webdav_sync_history_v1")

        hasPasswordCached = false
        credentialAccessFailed = false
        passwordLength = 6
        isLocked = false
        SyncCoordinator.shared.setSuspended(isLocked: false)
    }

    public func updatePasswordState(password: String?) {
        if let password, !password.isEmpty {
            hasPasswordCached = true
            passwordLength = password.count
            credentialAccessFailed = false
            if !isLocked {
                resetTimer()
            }
        } else {
            hasPasswordCached = false
            credentialAccessFailed = false
            lockTimer?.invalidate()
            lockTimer = nil
        }
    }

    public func unlock() {
        clearFailedAttempts()
        isLocked = false
        resetTimer()
    }

    public func lock() {
        lockTimer?.invalidate()
        lockTimer = nil
        isLocked = true
        CryptoManager.clearCachedLocalKey()
        SyncCoordinator.shared.setSuspended(isLocked: true)
        CardSystemNotificationCenter.shared.suspendForLock()
    }

    public func userInteracted() {
        guard !isLocked else { return }
        resetTimer()
    }

    public func appWillResignActive() {
        guard defaults.bool(forKey: "app_lock_enabled") else { return }
        if !hasPasswordCached {
            refreshPasswordState()
        }
        guard hasPasswordCached else { return }
        lock()
    }

    private func resetTimer() {
        guard defaults.bool(forKey: "app_lock_enabled"), hasPasswordCached else {
            lockTimer?.invalidate()
            lockTimer = nil
            return
        }
        lockTimer?.invalidate()
        lockTimer = Timer.scheduledTimer(withTimeInterval: autoLockTimeout, repeats: false) { [weak self] _ in
            Task { @MainActor in
                self?.lock()
            }
        }
    }
}
