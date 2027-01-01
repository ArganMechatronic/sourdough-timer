import Foundation
import UIKit

final class PhotoStorageService: Sendable {
    static let shared = PhotoStorageService()
    static let maxDimension: CGFloat = 1600
    static let jpegQuality: CGFloat = 0.85

    private let photosDirectory: URL

    init(photosDirectory: URL? = nil) {
        if let photosDirectory {
            self.photosDirectory = photosDirectory
        } else {
            let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first
                ?? FileManager.default.temporaryDirectory
            self.photosDirectory = support
                .appendingPathComponent("CrumbApp", isDirectory: true)
                .appendingPathComponent("Photos", isDirectory: true)
        }
    }

    func savePhoto(data: Data, bakeUuid: String) -> String? {
        guard !data.isEmpty, let image = UIImage(data: data) else {
            return nil
        }
        return savePhoto(image: image, bakeUuid: bakeUuid)
    }

    func savePhoto(image: UIImage, bakeUuid: String) -> String? {
        guard let normalized = normalizeAndResize(image, maxDimension: Self.maxDimension),
              let jpegData = normalized.jpegData(compressionQuality: Self.jpegQuality),
              !jpegData.isEmpty else {
            return nil
        }
        do {
            try FileManager.default.createDirectory(at: photosDirectory, withIntermediateDirectories: true)
            let safeId = sanitizeSegment(bakeUuid)
            let destUrl = photosDirectory.appendingPathComponent("\(safeId).jpg")
            try jpegData.write(to: destUrl, options: [.atomic])
            return destUrl.path
        } catch {
            return nil
        }
    }

    func loadData(at path: String?) -> Data? {
        let clean = path?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        guard !clean.isEmpty else { return nil }
        let url = URL(fileURLWithPath: clean)
        guard FileManager.default.isReadableFile(atPath: url.path) else { return nil }
        guard let data = try? Data(contentsOf: url), !data.isEmpty else { return nil }
        return data
    }

    func loadImage(at path: String?) -> UIImage? {
        guard let data = loadData(at: path) else { return nil }
        return UIImage(data: data)
    }

    func decodeImage(data: Data?) -> UIImage? {
        guard let data, !data.isEmpty else { return nil }
        return UIImage(data: data)
    }

    func deletePhoto(at path: String?) {
        let clean = path?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        guard !clean.isEmpty else { return }
        let url = URL(fileURLWithPath: clean)
        if FileManager.default.fileExists(atPath: url.path) {
            try? FileManager.default.removeItem(at: url)
        }
    }

    private func normalizeAndResize(_ image: UIImage, maxDimension: CGFloat) -> UIImage? {
        let size = image.size
        guard size.width > 0, size.height > 0 else { return nil }
        let longest = max(size.width, size.height)
        let scaleFactor = longest > maxDimension ? (maxDimension / longest) : 1.0
        let targetSize = CGSize(
            width: max(1, (size.width * scaleFactor).rounded()),
            height: max(1, (size.height * scaleFactor).rounded())
        )
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1.0
        format.opaque = true
        let renderer = UIGraphicsImageRenderer(size: targetSize, format: format)
        return renderer.image { _ in
            image.draw(in: CGRect(origin: .zero, size: targetSize))
        }
    }

    private func sanitizeSegment(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        let cleaned = trimmed.replacingOccurrences(
            of: "[^A-Za-z0-9._-]",
            with: "_",
            options: .regularExpression
        )
        if cleaned.isEmpty {
            return "bake_\(Int64(Date().timeIntervalSince1970 * 1000))"
        }
        return cleaned
    }
}
