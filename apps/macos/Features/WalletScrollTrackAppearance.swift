import SwiftUI
import AppKit

/// 保留系统滚动条的显示偏好与拖动行为，彻底移除轨道底色并避免新版 AppKit 图层重影。
struct WalletScrollTrackAppearance: NSViewRepresentable {
    func makeNSView(context: Context) -> ScrollTrackView { ScrollTrackView() }

    func updateNSView(_ nsView: ScrollTrackView, context: Context) {
        nsView.updateScrollView()
        DispatchQueue.main.async { [weak nsView] in
            nsView?.updateScrollView()
        }
    }

    final class ScrollTrackView: NSView {
        override func viewDidMoveToSuperview() {
            super.viewDidMoveToSuperview()
            updateScrollView()
        }

        override func viewDidMoveToWindow() {
            super.viewDidMoveToWindow()
            updateScrollView()
            DispatchQueue.main.async { [weak self] in
                self?.updateScrollView()
            }
        }

        override func layout() {
            super.layout()
            updateScrollView()
        }

        func updateScrollView() {
            guard let scrollView = enclosingScrollView else { return }
            scrollView.drawsBackground = false
            scrollView.backgroundColor = .clear
            scrollView.contentView.drawsBackground = false
            scrollView.contentView.backgroundColor = .clear

            if let scroller = scrollView.verticalScroller {
                if let trackless = scroller as? WalletTracklessScroller {
                    trackless.suppressSystemSublayers()
                } else {
                    scrollView.verticalScroller = makeReplacement(from: scroller)
                }
            }

            if let scroller = scrollView.horizontalScroller {
                if let trackless = scroller as? WalletTracklessScroller {
                    trackless.suppressSystemSublayers()
                } else {
                    scrollView.horizontalScroller = makeReplacement(from: scroller)
                }
            }
        }

        private func makeReplacement(from scroller: NSScroller) -> WalletTracklessScroller {
            let replacement = WalletTracklessScroller(frame: scroller.frame)
            replacement.controlSize = scroller.controlSize
            replacement.scrollerStyle = scroller.scrollerStyle
            replacement.knobStyle = scroller.knobStyle
            replacement.doubleValue = scroller.doubleValue
            replacement.knobProportion = scroller.knobProportion
            replacement.suppressSystemSublayers()
            return replacement
        }
    }
}

final class WalletTracklessScroller: NSScroller {
    override var isOpaque: Bool { false }
    /// 禁用 AppKit 图层默认绘制，改由单一自绘路径呈现透明轨道与唯一柔和胶囊滑块。
    override var wantsUpdateLayer: Bool { false }
    override class var isCompatibleWithOverlayScrollers: Bool { true }

    private var isPointerHovering = false
    private var hoverTrackingArea: NSTrackingArea?

    override init(frame frameRect: NSRect) {
        super.init(frame: frameRect)
        suppressSystemSublayers()
    }

    required init?(coder: NSCoder) {
        super.init(coder: coder)
        suppressSystemSublayers()
    }

    override func viewDidMoveToWindow() {
        super.viewDidMoveToWindow()
        suppressSystemSublayers()
    }

    override func updateTrackingAreas() {
        super.updateTrackingAreas()
        if let hoverTrackingArea { removeTrackingArea(hoverTrackingArea) }
        let area = NSTrackingArea(
            rect: bounds,
            options: [.mouseEnteredAndExited, .activeInKeyWindow, .inVisibleRect],
            owner: self,
            userInfo: nil
        )
        addTrackingArea(area)
        hoverTrackingArea = area
    }

    override func mouseEntered(with event: NSEvent) {
        super.mouseEntered(with: event)
        isPointerHovering = true
        needsDisplay = true
    }

    override func mouseExited(with event: NSEvent) {
        super.mouseExited(with: event)
        isPointerHovering = false
        needsDisplay = true
    }

    override func layout() {
        super.layout()
        suppressSystemSublayers()
    }

    override func updateLayer() {
        super.updateLayer()
        suppressSystemSublayers()
    }

    /// 隐藏 AppKit 自动附加的轨道与滑块子图层，避免白槽与双滑块重影。
    func suppressSystemSublayers() {
        layer?.backgroundColor = NSColor.clear.cgColor
        layer?.isOpaque = false
        layer?.borderWidth = 0
        for sublayer in layer?.sublayers ?? [] {
            sublayer.isHidden = true
            sublayer.opacity = 0
        }
    }

    override func drawKnobSlot(in slotRect: NSRect, highlight flag: Bool) {}

    override func drawKnob() {
        guard knobProportion > 0, knobProportion < 1 else { return }
        let rawRect = rect(for: .knob)
        guard !rawRect.isEmpty else { return }

        let isVertical = bounds.height >= bounds.width
        let thickness: CGFloat = isPointerHovering ? 7.5 : 5.5
        let knobRect: NSRect
        if isVertical {
            let x = rawRect.midX - thickness / 2
            knobRect = NSRect(x: x, y: rawRect.minY + 3, width: thickness, height: max(24, rawRect.height - 6))
        } else {
            let y = rawRect.midY - thickness / 2
            knobRect = NSRect(x: rawRect.minX + 3, y: y, width: max(24, rawRect.width - 6), height: thickness)
        }

        let isDark = effectiveAppearance.bestMatch(from: [.darkAqua, .aqua]) == .darkAqua
        let baseColor: NSColor = isDark ? .white : .black
        let alpha: CGFloat = isPointerHovering ? (isDark ? 0.42 : 0.34) : (isDark ? 0.24 : 0.20)
        baseColor.withAlphaComponent(alpha).setFill()

        let radius = thickness / 2
        NSBezierPath(roundedRect: knobRect, xRadius: radius, yRadius: radius).fill()
    }

    override func draw(_ dirtyRect: NSRect) {
        suppressSystemSublayers()
        drawKnob()
    }
}

extension View {
    /// 挂在 ScrollView 内部内容视图上，移除外层 NSScrollView 的白色滚动条轨道底色。
    func walletTracklessScroll() -> some View {
        background(WalletScrollTrackAppearance())
    }
}
