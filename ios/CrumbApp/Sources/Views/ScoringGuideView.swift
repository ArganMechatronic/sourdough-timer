import SwiftUI
import CrumbCore

enum ScoringPattern: CaseIterable, Identifiable {
    case singleEar
    case cross
    case square
    case wheatStalk
    case sCurve

    var id: Self { self }
}

struct ScoringGuideView: View {
    let strings: CrumbStrings
    let palette: CrumbPalette
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let items: [(ScoringPattern, String, String)] = [
            (.singleEar, strings.scoringEarTitle, strings.scoringEarTip),
            (.cross, strings.scoringCrossTitle, strings.scoringCrossTip),
            (.square, strings.scoringSquareTitle, strings.scoringSquareTip),
            (.wheatStalk, strings.scoringWheatTitle, strings.scoringWheatTip),
            (.sCurve, strings.scoringSpiralTitle, strings.scoringSpiralTip)
        ]

        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    ForEach(Array(items.enumerated()), id: \.element.0) { idx, item in
                        let (pattern, title, tip) = item
                        HStack(alignment: .center, spacing: 14) {
                            ScoringPatternCanvas(pattern: pattern, palette: palette)
                                .frame(width: 56, height: 56)

                            VStack(alignment: .leading, spacing: 3) {
                                Text(title)
                                    .font(.subheadline.weight(.bold))
                                    .foregroundStyle(palette.text)
                                Text(tip)
                                    .font(.caption)
                                    .foregroundStyle(palette.textMuted)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                            Spacer(minimumLength: 0)
                        }
                        .padding(.vertical, 12)

                        if idx < items.count - 1 {
                            Divider().overlay(palette.divider)
                        }
                    }
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
            }
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(strings.scoringGuideTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(strings.closeBtn) {
                        dismiss()
                    }
                    .fontWeight(.bold)
                    .foregroundStyle(palette.accent)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}

private struct ScoringPatternCanvas: View {
    let pattern: ScoringPattern
    let palette: CrumbPalette

    var body: some View {
        Canvas { context, size in
            let cx = size.width / 2
            let cy = size.height / 2
            let r = min(size.width, size.height) * 0.44
            let circleRect = CGRect(x: cx - r, y: cy - r, width: r * 2, height: r * 2)
            let circlePath = Path(ellipseIn: circleRect)

            context.fill(circlePath, with: .color(palette.accent.opacity(0.24)))
            context.stroke(circlePath, with: .color(palette.accent), lineWidth: 2)

            let deepStroke = StrokeStyle(lineWidth: 2.6, lineCap: .round, lineJoin: .round)
            let lightStroke = StrokeStyle(lineWidth: 1.6, lineCap: .round, lineJoin: .round)
            let cutColor = palette.text
            let accentCutColor = palette.accentLight

            switch pattern {
            case .singleEar:
                var p = Path()
                p.move(to: CGPoint(x: cx - r * 0.48, y: cy + r * 0.46))
                p.addCurve(
                    to: CGPoint(x: cx + r * 0.50, y: cy - r * 0.42),
                    control1: CGPoint(x: cx - r * 0.40, y: cy - r * 0.12),
                    control2: CGPoint(x: cx + r * 0.02, y: cy - r * 0.46)
                )
                context.stroke(p, with: .color(cutColor), style: deepStroke)

            case .cross:
                var v = Path()
                v.move(to: CGPoint(x: cx, y: cy - r * 0.62))
                v.addLine(to: CGPoint(x: cx, y: cy + r * 0.62))
                context.stroke(v, with: .color(cutColor), style: deepStroke)

                var h = Path()
                h.move(to: CGPoint(x: cx - r * 0.62, y: cy))
                h.addLine(to: CGPoint(x: cx + r * 0.62, y: cy))
                context.stroke(h, with: .color(cutColor), style: deepStroke)

            case .square:
                let d = r * 0.44
                let ext = r * 0.14
                let lines: [(CGPoint, CGPoint)] = [
                    (CGPoint(x: cx - d - ext, y: cy - d), CGPoint(x: cx + d + ext, y: cy - d)),
                    (CGPoint(x: cx - d - ext, y: cy + d), CGPoint(x: cx + d + ext, y: cy + d)),
                    (CGPoint(x: cx - d, y: cy - d - ext), CGPoint(x: cx - d, y: cy + d + ext)),
                    (CGPoint(x: cx + d, y: cy - d - ext), CGPoint(x: cx + d, y: cy + d + ext))
                ]
                for (start, end) in lines {
                    var seg = Path()
                    seg.move(to: start)
                    seg.addLine(to: end)
                    context.stroke(seg, with: .color(cutColor), style: deepStroke)
                }

            case .wheatStalk:
                var mainCut = Path()
                mainCut.move(to: CGPoint(x: cx - r * 0.46, y: cy + r * 0.48))
                mainCut.addCurve(
                    to: CGPoint(x: cx + r * 0.25, y: cy - r * 0.50),
                    control1: CGPoint(x: cx - r * 0.48, y: cy - r * 0.05),
                    control2: CGPoint(x: cx - r * 0.15, y: cy - r * 0.44)
                )
                context.stroke(mainCut, with: .color(cutColor), style: deepStroke)

                var stem = Path()
                stem.move(to: CGPoint(x: cx + r * 0.05, y: cy + r * 0.54))
                stem.addQuadCurve(
                    to: CGPoint(x: cx + r * 0.44, y: cy - r * 0.34),
                    control: CGPoint(x: cx + r * 0.22, y: cy + r * 0.05)
                )
                context.stroke(stem, with: .color(accentCutColor), style: lightStroke)

                let nicks: [(CGPoint, CGPoint)] = [
                    (CGPoint(x: cx + r * 0.12, y: cy + r * 0.28), CGPoint(x: cx + r * 0.34, y: cy + r * 0.22)),
                    (CGPoint(x: cx + r * 0.20, y: cy + r * 0.06), CGPoint(x: cx + r * 0.42, y: cy + r * 0.00)),
                    (CGPoint(x: cx + r * 0.28, y: cy - r * 0.14), CGPoint(x: cx + r * 0.50, y: cy - r * 0.18))
                ]
                for (start, end) in nicks {
                    var nick = Path()
                    nick.move(to: start)
                    nick.addLine(to: end)
                    context.stroke(nick, with: .color(accentCutColor), style: lightStroke)
                }

            case .sCurve:
                var p = Path()
                p.move(to: CGPoint(x: cx - r * 0.50, y: cy + r * 0.46))
                p.addCurve(
                    to: CGPoint(x: cx + r * 0.50, y: cy - r * 0.46),
                    control1: CGPoint(x: cx - r * 0.52, y: cy - r * 0.12),
                    control2: CGPoint(x: cx + r * 0.52, y: cy + r * 0.12)
                )
                context.stroke(p, with: .color(cutColor), style: deepStroke)
            }
        }
    }
}
