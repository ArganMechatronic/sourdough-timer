import Foundation

public enum BakeStage: String, Codable, CaseIterable, Sendable {
    case preparation = "preparation"
    case bulkFermentation = "bulk_fermentation"
    case firstShaping = "first_shaping"
    case coldProof = "cold_proof"
    case baking = "baking"
    case completed = "completed"

    public var code: String { rawValue }

    public static func fromCode(_ code: String?) -> BakeStage {
        switch code {
        case "bulk_fermentation": return .bulkFermentation
        case "first_shaping": return .firstShaping
        case "second_shaping", "cold_proof": return .coldProof
        case "baking": return .baking
        case "cooling", "completed": return .completed
        default: return .preparation
        }
    }
}

public enum OvenPhase: String, Codable, CaseIterable, Sendable {
    case closed = "closed"
    case open = "open"
    case upsideDown = "upside_down"

    public var code: String { rawValue }

    public func nextPhase() -> OvenPhase? {
        switch self {
        case .closed: return .open
        case .open: return .upsideDown
        case .upsideDown: return nil
        }
    }

    public static func fromCode(_ code: String?) -> OvenPhase {
        switch code {
        case "open": return .open
        case "upside_down": return .upsideDown
        default: return .closed
        }
    }
}

public enum TimerStatus: String, Codable, CaseIterable, Sendable {
    case idle = "idle"
    case running = "running"
    case paused = "paused"
    case finished = "finished"

    public var code: String { rawValue }

    public static func fromCode(_ code: String?) -> TimerStatus {
        switch code {
        case "running": return .running
        case "paused": return .paused
        case "finished": return .finished
        default: return .idle
        }
    }
}

public struct FermentationStep: Codable, Equatable, Hashable, Identifiable, Sendable {
    public let id: Int
    public let minutes: Int
    public let offsetLabel: String
    public let nameFr: String
    public let nameEn: String

    public init(id: Int, minutes: Int, offsetLabel: String, nameFr: String, nameEn: String) {
        self.id = id
        self.minutes = minutes
        self.offsetLabel = offsetLabel
        self.nameFr = nameFr
        self.nameEn = nameEn
    }

    public var offsetMs: Int64 { Int64(minutes) * 60_000 }

    public func name(_ lang: AppLanguage) -> String {
        lang == .fr ? nameFr : nameEn
    }
}

public struct RecipeStep: Equatable, Identifiable, Sendable {
    public var id: Int { num }
    public let num: Int
    public let highlight: Bool
    public let titleFr: String
    public let titleEn: String
    public let bodyFr: String
    public let bodyEn: String

    public init(num: Int, highlight: Bool = false, titleFr: String, titleEn: String, bodyFr: String, bodyEn: String) {
        self.num = num
        self.highlight = highlight
        self.titleFr = titleFr
        self.titleEn = titleEn
        self.bodyFr = bodyFr
        self.bodyEn = bodyEn
    }

    public func title(_ lang: AppLanguage) -> String { lang == .fr ? titleFr : titleEn }
    public func body(_ lang: AppLanguage) -> String { lang == .fr ? bodyFr : bodyEn }
}

public enum BakeConstants {
    public static let bulkFoldCount = 6
    public static let finalBulkStepId = bulkFoldCount + 1
    public static let autolyseMinutes = 20
    public static let autolyseDurationMs: Int64 = Int64(autolyseMinutes) * 60_000
    public static let ovenOvertimeMinutes = 3
    public static let ovenOvertimeDelayMs: Int64 = Int64(ovenOvertimeMinutes) * 60_000
    public static let totalDefaultMinutes = 300
    public static let totalDefaultMs: Int64 = Int64(totalDefaultMinutes) * 60_000

    public static let targetIdAutolyse = 10
    public static let targetIdFirstShaping = 11
    public static let targetIdOvenClosed = 21
    public static let targetIdOvenOpen = 22
    public static let targetIdOvenUpsideDown = 23
    public static let targetIdOvenOvertime = 24
    public static let targetIdCooling = 31

    public static let allAlarmTargetIds: [Int] = Array(1...finalBulkStepId) + [
        targetIdAutolyse,
        targetIdFirstShaping,
        targetIdOvenClosed,
        targetIdOvenOpen,
        targetIdOvenUpsideDown,
        targetIdOvenOvertime,
        targetIdCooling
    ]

    public static func phaseTargetId(_ phase: OvenPhase) -> Int {
        switch phase {
        case .closed: return targetIdOvenClosed
        case .open: return targetIdOvenOpen
        case .upsideDown: return targetIdOvenUpsideDown
        }
    }

    public static let baseFermentationSteps: [FermentationStep] = [
        FermentationStep(id: 1, minutes: 43, offsetLabel: "+0h43", nameFr: "Rabat 1", nameEn: "Stretch & Fold 1"),
        FermentationStep(id: 2, minutes: 86, offsetLabel: "+1h26", nameFr: "Rabat 2", nameEn: "Stretch & Fold 2"),
        FermentationStep(id: 3, minutes: 129, offsetLabel: "+2h09", nameFr: "Rabat 3", nameEn: "Stretch & Fold 3"),
        FermentationStep(id: 4, minutes: 171, offsetLabel: "+2h51", nameFr: "Rabat 4", nameEn: "Stretch & Fold 4"),
        FermentationStep(id: 5, minutes: 214, offsetLabel: "+3h34", nameFr: "Rabat 5", nameEn: "Stretch & Fold 5"),
        FermentationStep(id: 6, minutes: 257, offsetLabel: "+4h17", nameFr: "Rabat 6", nameEn: "Stretch & Fold 6"),
        FermentationStep(id: finalBulkStepId, minutes: 300, offsetLabel: "+5h00", nameFr: "Fin de fermentation", nameEn: "End of Bulk Fermentation")
    ]
}

public struct BakeAlarmTarget: Equatable, Sendable {
    public enum Kind: Equatable, Sendable {
        case bulkStep(FermentationStep)
        case autolyse(durationMinutes: Int)
        case firstShaping(durationMinutes: Int)
        case ovenPhase(phase: OvenPhase, durationMinutes: Int, tempC: Int)
        case ovenOvertime(overtimeMinutes: Int)
        case cooling(durationMinutes: Int)
    }

    public let id: Int
    public let kind: Kind
    public let isFinalInStage: Bool
    public let offsetMs: Int64
    public let scheduledAtMs: Int64
    public let title: String
    public let subtitle: String

    public init(
        id: Int,
        kind: Kind,
        isFinalInStage: Bool,
        offsetMs: Int64,
        scheduledAtMs: Int64,
        title: String,
        subtitle: String
    ) {
        self.id = id
        self.kind = kind
        self.isFinalInStage = isFinalInStage
        self.offsetMs = offsetMs
        self.scheduledAtMs = scheduledAtMs
        self.title = title
        self.subtitle = subtitle
    }

    public var stopsTimerOnTrigger: Bool { isFinalInStage }

    public var playsFinalChime: Bool {
        if isFinalInStage { return true }
        if case .ovenPhase = kind { return true }
        return false
    }

    public var isOvenSafetyAlarm: Bool {
        switch kind {
        case .ovenPhase, .ovenOvertime: return true
        default: return false
        }
    }

    public var offsetLabel: String {
        switch kind {
        case .bulkStep(let step): return step.offsetLabel
        case .autolyse(let min): return "+\(min)m"
        case .firstShaping(let min): return "+\(min)m"
        case .ovenPhase(_, let min, let tempC): return "\(min)m • \(tempC)°C"
        case .ovenOvertime(let min): return "+\(min)m"
        case .cooling(let min): return "+\(min)m"
        }
    }

    public func isValid(for bake: BakeSession) -> Bool {
        switch kind {
        case .bulkStep: return bake.bakeStage == .bulkFermentation
        case .autolyse: return bake.bakeStage == .preparation
        case .firstShaping: return bake.bakeStage == .firstShaping
        case .ovenPhase, .ovenOvertime: return bake.bakeStage == .baking
        case .cooling: return bake.bakeStage == .completed
        }
    }
}

public enum TimeFormatting {
    public static func formatClock(_ timestampMs: Int64) -> String {
        let date = Date(timeIntervalSince1970: TimeInterval(timestampMs) / 1000.0)
        let formatter = DateFormatter()
        formatter.dateFormat = "HH:mm"
        return formatter.string(from: date)
    }

    public static func formatMMSS(_ ms: Int64) -> String {
        let totalSec = Int64(ceil(Double(max(0, ms)) / 1000.0))
        let h = totalSec / 3600
        let m = (totalSec % 3600) / 60
        let s = totalSec % 60
        if h > 0 {
            return String(format: "%d:%02d:%02d", h, m, s)
        } else {
            return String(format: "%02d:%02d", m, s)
        }
    }

    public static func formatHMS(_ ms: Int64) -> String {
        let totalSec = Int64(floor(Double(max(0, ms)) / 1000.0))
        let h = totalSec / 3600
        let m = (totalSec % 3600) / 60
        let s = totalSec % 60
        return String(format: "%dh %02dm %02ds", h, m, s)
    }
}
