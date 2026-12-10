import Foundation

/// 仅追踪当前客户端发起的网络请求与待执行的重试，锁定时可立即取消而不影响其他 URLSession。
final class WebDAVRequestRegistry: @unchecked Sendable {
    private struct PendingRetry {
        let workItem: DispatchWorkItem
        let onCancelled: @Sendable () -> Void
    }

    private let lock = NSLock()
    private var tasks: [URLSessionTask] = []
    private var pendingRetries: [UUID: PendingRetry] = [:]
    private var suspended = false
    private var generation: UInt64 = 0

    var currentGeneration: UInt64 {
        lock.lock()
        defer { lock.unlock() }
        return generation
    }

    func canContinue(generation expected: UInt64) -> Bool {
        lock.lock()
        defer { lock.unlock() }
        return !suspended && generation == expected
    }

    func start(_ task: URLSessionTask) {
        lock.lock()
        tasks.removeAll { $0.state == .completed }
        let allowed = !suspended
        if allowed { tasks.append(task) }
        lock.unlock()
        if allowed { task.resume() } else { task.cancel(); task.resume() }
    }

    func scheduleRetry(
        after delay: TimeInterval,
        generation expected: UInt64,
        execute: @escaping @Sendable () -> Void,
        onCancelled: @escaping @Sendable () -> Void
    ) {
        let id = UUID()
        let workItem = DispatchWorkItem { [weak self] in
            guard let self else {
                onCancelled()
                return
            }
            let entry: PendingRetry?
            let allowed: Bool
            self.lock.lock()
            entry = self.pendingRetries.removeValue(forKey: id)
            allowed = !self.suspended && self.generation == expected
            self.lock.unlock()
            guard let entry else { return }
            if allowed {
                execute()
            } else {
                entry.onCancelled()
            }
        }
        lock.lock()
        let allowed = !suspended && generation == expected
        if allowed {
            pendingRetries[id] = PendingRetry(workItem: workItem, onCancelled: onCancelled)
        }
        lock.unlock()
        if allowed {
            DispatchQueue.global(qos: .utility).asyncAfter(deadline: .now() + delay, execute: workItem)
        } else {
            onCancelled()
        }
    }

    func setSuspended(_ value: Bool) {
        lock.lock()
        suspended = value
        if value { generation &+= 1 }
        let active = value ? tasks : []
        let cancelledRetries = value ? Array(pendingRetries.values) : []
        if value {
            tasks.removeAll()
            pendingRetries.removeAll()
        }
        lock.unlock()
        cancelledRetries.forEach { retry in
            retry.workItem.cancel()
            DispatchQueue.global(qos: .utility).async(execute: retry.onCancelled)
        }
        active.forEach { $0.cancel() }
    }

    func cancelAll() {
        lock.lock()
        generation &+= 1
        let active = tasks
        let cancelledRetries = Array(pendingRetries.values)
        tasks.removeAll()
        pendingRetries.removeAll()
        lock.unlock()
        cancelledRetries.forEach { retry in
            retry.workItem.cancel()
            DispatchQueue.global(qos: .utility).async(execute: retry.onCancelled)
        }
        active.forEach { $0.cancel() }
    }
}
