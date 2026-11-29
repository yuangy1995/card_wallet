import Foundation
import Combine

@MainActor
public final class AutoLockManager: ObservableObject {
    public static let shared = AutoLockManager()

    @Published public private(set) var isLocked = false
    @Published public private(set) var credentialAccessFailed = false
    @Published public private(set) var passwordLength = 6

    private var lockTimer: Timer?
    private let timeoutInterval: TimeInterval = 60.0
    private var hasPasswordCached = false
    private let defaults: UserDefaults
    private let loadPasswordData: @Sendable () -> Result<Data?, Error>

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
        checkInitialLock()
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
        switch loadPasswordData() {
        case .success(let data):
            credentialAccessFailed = false
            guard let data, !data.isEmpty, let savedPassword = String(data: data, encoding: .utf8), !savedPassword.isEmpty else {
                hasPasswordCached = false
                defaults.set(false, forKey: "app_lock_enabled")
                unlock()
                return true
            }
            hasPasswordCached = true
            passwordLength = savedPassword.count
            if input == savedPassword {
                unlock()
                return true
            }
            return false
        case .failure:
            hasPasswordCached = true
            credentialAccessFailed = true
            return false
        }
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
        isLocked = false
        resetTimer()
    }

    public func lock() {
        lockTimer?.invalidate()
        lockTimer = nil
        isLocked = true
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
        lockTimer = Timer.scheduledTimer(withTimeInterval: timeoutInterval, repeats: false) { [weak self] _ in
            Task { @MainActor in
                self?.lock()
            }
        }
    }
}
