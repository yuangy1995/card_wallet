import Foundation
import Vision
import ImageIO

struct CardOCRResult: Equatable, Sendable {
    let cardNumber: String?
    let valid: String?

    var isEmpty: Bool {
        (cardNumber?.isEmpty ?? true) && (valid?.isEmpty ?? true)
    }
}

enum CardImageOCR {
    /// 使用系统 Vision 离线识别银行卡图片中的卡号与 MM/YY 有效期。
    static func recognize(from data: Data) -> CardOCRResult {
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let cgImage = CGImageSourceCreateImageAtIndex(source, 0, nil) else {
            return CardOCRResult(cardNumber: nil, valid: nil)
        }
        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        request.usesLanguageCorrection = false
        let handler = VNImageRequestHandler(cgImage: cgImage, options: [:])
        guard (try? handler.perform([request])) != nil else {
            return CardOCRResult(cardNumber: nil, valid: nil)
        }
        let lines = (request.results ?? []).compactMap { $0.topCandidates(1).first?.string }
        return parse(lines: lines)
    }

    static func recognize(asset: CardImageAsset) -> CardOCRResult {
        let payload = asset.data.range(of: "base64,").map { String(asset.data[$0.upperBound...]) } ?? asset.data
        guard let data = Data(base64Encoded: payload, options: .ignoreUnknownCharacters) else {
            return CardOCRResult(cardNumber: nil, valid: nil)
        }
        return recognize(from: data)
    }

    static func recognize(url: URL) -> CardOCRResult {
        let accessed = url.startAccessingSecurityScopedResource()
        defer { if accessed { url.stopAccessingSecurityScopedResource() } }
        guard let handle = try? FileHandle(forReadingFrom: url) else {
            return CardOCRResult(cardNumber: nil, valid: nil)
        }
        defer { try? handle.close() }
        guard let raw = try? handle.read(upToCount: CardImagePolicy.maximumInputBytes + 1),
              raw.count <= CardImagePolicy.maximumInputBytes else {
            return CardOCRResult(cardNumber: nil, valid: nil)
        }
        return recognize(from: raw)
    }

    static func parse(lines: [String]) -> CardOCRResult {
        var candidates: [String] = []
        var detectedExpiry: String?

        let expiryRegex = try? NSRegularExpression(pattern: #"(?:^|\D)(0[1-9]|1[0-2])\s*[/\-]\s*(?:20)?(\d{2})(?:\D|$)"#)

        for line in lines {
            let trimmed = line.trimmingCharacters(in: .whitespacesAndNewlines)
            if detectedExpiry == nil, let regex = expiryRegex {
                let nsRange = NSRange(trimmed.startIndex..<trimmed.endIndex, in: trimmed)
                if let match = regex.firstMatch(in: trimmed, range: nsRange),
                   let monthRange = Range(match.range(at: 1), in: trimmed),
                   let yearRange = Range(match.range(at: 2), in: trimmed) {
                    detectedExpiry = "\(trimmed[monthRange])/\(trimmed[yearRange])"
                }
            }
            let digitsOnly = trimmed.filter { $0.isNumber }
            if (13...19).contains(digitsOnly.count) {
                candidates.append(digitsOnly)
            }
        }

        // 某些卡面卡号会分多行显示（每行 4 位数字），尝试拼合相邻纯数字行
        if candidates.isEmpty {
            let fourDigitChunks = lines
                .map { $0.filter { $0.isNumber } }
                .filter { $0.count == 4 }
            if fourDigitChunks.count >= 4 {
                let joined = fourDigitChunks.prefix(4).joined()
                candidates.append(joined)
            }
        }

        let bestNumber = candidates.first(where: passesLuhn) ?? candidates.first
        return CardOCRResult(cardNumber: bestNumber, valid: detectedExpiry)
    }

    private static func passesLuhn(_ digits: String) -> Bool {
        var sum = 0
        var shouldDouble = false
        for ch in digits.reversed() {
            guard let digit = ch.wholeNumberValue else { return false }
            if shouldDouble {
                let doubled = digit * 2
                sum += doubled > 9 ? doubled - 9 : doubled
            } else {
                sum += digit
            }
            shouldDouble.toggle()
        }
        return sum % 10 == 0
    }
}

enum CardImageImporter {
    static func read(_ urls: [URL]) -> [CardImageAsset] {
        urls.compactMap { url in
            let accessed = url.startAccessingSecurityScopedResource()
            defer { if accessed { url.stopAccessingSecurityScopedResource() } }
            guard let handle = try? FileHandle(forReadingFrom: url) else { return nil }
            defer { try? handle.close() }
            guard let raw = try? handle.read(upToCount: CardImagePolicy.maximumInputBytes + 1),
                  let jpeg = CardImagePolicy.jpeg(from: raw) else { return nil }
            return CardImageAsset(mimeType: "image/jpeg", data: "data:image/jpeg;base64,\(jpeg.base64EncodedString())", source: "mac_upload", name: url.lastPathComponent)
        }
    }
}
