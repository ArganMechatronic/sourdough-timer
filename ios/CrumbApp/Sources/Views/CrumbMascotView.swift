import SwiftUI
import CrumbCore

struct CrumbBrandEmblem: View {
    let christmasMode: Bool
    var size: CGFloat = 38

    var body: some View {
        Canvas { context, canvasSize in
            let cx = canvasSize.width / 2
            let cy = canvasSize.height * (christmasMode ? 0.56 : 0.52)
            let diameter = min(canvasSize.width, canvasSize.height) * (christmasMode ? 0.72 : 0.80)
            CrumbBouleRenderer.drawBoule(
                in: &context,
                center: CGPoint(x: cx, y: cy),
                diameter: diameter,
                santaHat: christmasMode
            )
        }
        .frame(width: size, height: size)
        .accessibilityLabel("Crumb")
    }
}

struct CrumbMascotView: View {
    let stage: BakeStage
    let status: TimerStatus
    let christmasMode: Bool
    let palette: CrumbPalette
    let subtitle: String

    var body: some View {
        VStack(spacing: 4) {
            TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { timeline in
                let t = timeline.date.timeIntervalSinceReferenceDate
                let flowPhase = (t.truncatingRemainder(dividingBy: 2.8) + 2.8).truncatingRemainder(dividingBy: 2.8) / 2.8
                let pulse = sin(t * .pi / 1.6)
                let shiver = sin(t * .pi / 0.12)

                Canvas { context, size in
                    drawMascot(
                        in: &context,
                        size: size,
                        flowPhase: flowPhase,
                        pulse: pulse,
                        shiver: shiver
                    )
                }
                .frame(width: 180, height: 108)
            }

            if !subtitle.isEmpty {
                Text(subtitle)
                    .font(.caption)
                    .tracking(0.6)
                    .foregroundStyle(palette.textMuted.opacity(0.72))
                    .multilineTextAlignment(.center)
                    .padding(.top, 2)
                    .padding(.bottom, 4)
            }
        }
        .frame(maxWidth: .infinity)
        .padding(.top, 6)
    }

    private func drawMascot(
        in context: inout GraphicsContext,
        size: CGSize,
        flowPhase: Double,
        pulse: Double,
        shiver: Double
    ) {
        let cx = size.width / 2
        let baseCy = size.height * 0.60
        let bouleSize = size.height * 0.66
        let isOvertime = stage == .baking && status == .finished
        let isCoolingActive = stage == .completed && (status == .running || status == .paused)

        // Subtle ground shadow (except when elevated on wire cooling rack)
        if stage != .completed {
            let shadowRect = CGRect(
                x: cx - bouleSize * 0.44,
                y: baseCy + bouleSize * 0.34,
                width: bouleSize * 0.88,
                height: bouleSize * 0.14
            )
            context.fill(Path(ellipseIn: shadowRect), with: .color(palette.divider.opacity(0.55)))
        }

        switch stage {
        case .preparation:
            let bobY = pulse * 2.5
            let sx = 1.0 - pulse * 0.025
            let sy = 1.0 + pulse * 0.025
            CrumbBouleRenderer.drawBoule(
                in: &context,
                center: CGPoint(x: cx, y: baseCy + bobY),
                diameter: bouleSize,
                scaleX: sx,
                scaleY: sy,
                santaHat: christmasMode
            )
            let baseParticleColor = status == .running
                ? palette.info.opacity(0.70)
                : Color(red: 0.98, green: 0.965, blue: 0.941).opacity(0.65)
            let offsets: [Double] = [-0.68, -0.34, 0.36, 0.66]
            for (idx, xFactor) in offsets.enumerated() {
                let p = (flowPhase + Double(idx) * 0.25).truncatingRemainder(dividingBy: 1.0)
                let py = baseCy - bouleSize * 0.62 + p * bouleSize * 0.55
                let px = cx + bouleSize * xFactor + sin(p * 2 * .pi) * 3.0
                let alpha = max(0, min(1, sin(p * .pi)))
                let r = 2.0 + Double(idx % 2) * 0.8
                let circle = Path(ellipseIn: CGRect(x: px - r, y: py - r, width: r * 2, height: r * 2))
                context.fill(circle, with: .color(baseParticleColor.opacity(alpha)))
            }

        case .bulkFermentation:
            let rise = (pulse + 1.0) * 0.5
            let sx = 1.0 + rise * 0.055
            let sy = 1.0 + rise * 0.075
            let liftY = -rise * 3.0
            CrumbBouleRenderer.drawBoule(
                in: &context,
                center: CGPoint(x: cx, y: baseCy + liftY),
                diameter: bouleSize,
                scaleX: sx,
                scaleY: sy,
                santaHat: christmasMode
            )
            let bubbleXs: [Double] = [-0.56, -0.18, 0.24, 0.58]
            for (idx, xFactor) in bubbleXs.enumerated() {
                let p = (flowPhase + Double(idx) * 0.27).truncatingRemainder(dividingBy: 1.0)
                let py = baseCy - bouleSize * 0.10 - p * bouleSize * 0.62
                let px = cx + bouleSize * xFactor + sin((p + Double(idx)) * 2 * .pi) * 3.0
                let alpha = max(0, min(1, sin(p * .pi)))
                let r = 2.4 + Double(idx % 3) * 1.0
                let circle = Path(ellipseIn: CGRect(x: px - r, y: py - r, width: r * 2, height: r * 2))
                context.stroke(
                    circle,
                    with: .color(palette.accentLight.opacity(0.72 * alpha)),
                    lineWidth: 1.4
                )
            }

        case .firstShaping:
            let squish = pulse * 0.09
            let sx = 1.0 + squish
            let sy = 1.0 - squish
            let tiltDeg = pulse * 3.5
            CrumbBouleRenderer.drawBoule(
                in: &context,
                center: CGPoint(x: cx, y: baseCy + squish * 8.0),
                diameter: bouleSize,
                scaleX: sx,
                scaleY: sy,
                rotationDeg: tiltDeg,
                blushAlpha: 0.28,
                santaHat: christmasMode
            )
            let pressShift = (1.0 - pulse) * 3.5
            let arcColor = palette.accentLight.opacity(0.85)
            let strokeStyle = StrokeStyle(lineWidth: 2.2, lineCap: .round)

            var leftArc = Path()
            let lx = cx - bouleSize * 0.58 - pressShift
            leftArc.move(to: CGPoint(x: lx + 4, y: baseCy - 14))
            leftArc.addQuadCurve(to: CGPoint(x: lx + 4, y: baseCy + 14), control: CGPoint(x: lx - 6, y: baseCy))
            context.stroke(leftArc, with: .color(arcColor), style: strokeStyle)

            var rightArc = Path()
            let rx = cx + bouleSize * 0.58 + pressShift
            rightArc.move(to: CGPoint(x: rx - 4, y: baseCy - 14))
            rightArc.addQuadCurve(to: CGPoint(x: rx - 4, y: baseCy + 14), control: CGPoint(x: rx + 6, y: baseCy))
            context.stroke(rightArc, with: .color(arcColor), style: strokeStyle)

            let outerColor = palette.accentLight.opacity(0.42)
            var leftOuter = Path()
            let lox = cx - bouleSize * 0.70 - pressShift
            leftOuter.move(to: CGPoint(x: lox + 2, y: baseCy - 9))
            leftOuter.addQuadCurve(to: CGPoint(x: lox + 2, y: baseCy + 9), control: CGPoint(x: lox - 4, y: baseCy))
            context.stroke(leftOuter, with: .color(outerColor), style: strokeStyle)

            var rightOuter = Path()
            let rox = cx + bouleSize * 0.70 + pressShift
            rightOuter.move(to: CGPoint(x: rox - 2, y: baseCy - 9))
            rightOuter.addQuadCurve(to: CGPoint(x: rox - 2, y: baseCy + 9), control: CGPoint(x: rox + 4, y: baseCy))
            context.stroke(rightOuter, with: .color(outerColor), style: strokeStyle)

        case .coldProof:
            let inFridge = status == .running
            let frostColor = Color(red: 0.486, green: 0.769, blue: 0.980) // #7CC4FA
            let shiverX = inFridge ? shiver * 2.2 : 0.0
            let swayDeg = inFridge ? 0.0 : pulse * 2.5

            if inFridge {
                let glowRadius = bouleSize * 0.78
                let glowRect = CGRect(
                    x: cx - glowRadius,
                    y: baseCy - glowRadius,
                    width: glowRadius * 2,
                    height: glowRadius * 2
                )
                context.fill(
                    Path(ellipseIn: glowRect),
                    with: .radialGradient(
                        Gradient(colors: [frostColor.opacity(0.34), .clear]),
                        center: CGPoint(x: cx, y: baseCy),
                        startRadius: 0,
                        endRadius: glowRadius
                    )
                )
            }

            context.drawLayer { layerCtx in
                if swayDeg != 0 {
                    let pivot = CGPoint(x: cx, y: baseCy + bouleSize * 0.25)
                    layerCtx.translateBy(x: pivot.x, y: pivot.y)
                    layerCtx.rotate(by: .degrees(swayDeg))
                    layerCtx.translateBy(x: -pivot.x, y: -pivot.y)
                }

                CrumbBouleRenderer.drawBoule(
                    in: &layerCtx,
                    center: CGPoint(x: cx + shiverX, y: baseCy - 4),
                    diameter: bouleSize * 0.90,
                    scaleX: inFridge ? 0.97 : 1.0,
                    scaleY: inFridge ? 1.02 : 1.0,
                    tintOverlay: inFridge ? frostColor.opacity(0.24) : nil,
                    santaHat: christmasMode
                )

                // Woven banneton cradle covering lower half
                let bw = bouleSize * 1.12
                let bh = bouleSize * 0.42
                let topY = baseCy + 2.0
                let basketCx = cx + shiverX * 0.45
                var basketPath = Path()
                basketPath.move(to: CGPoint(x: basketCx - bw / 2, y: topY))
                basketPath.addLine(to: CGPoint(x: basketCx - bw * 0.38, y: topY + bh))
                basketPath.addQuadCurve(
                    to: CGPoint(x: basketCx + bw * 0.38, y: topY + bh),
                    control: CGPoint(x: basketCx, y: topY + bh + 6)
                )
                basketPath.addLine(to: CGPoint(x: basketCx + bw / 2, y: topY))
                basketPath.closeSubpath()

                let basketFill = inFridge
                    ? Color(red: 0.773, green: 0.722, blue: 0.659)
                    : Color(red: 0.839, green: 0.706, blue: 0.541)
                let basketStroke = inFridge
                    ? Color(red: 0.490, green: 0.557, blue: 0.608)
                    : Color(red: 0.612, green: 0.463, blue: 0.298)

                layerCtx.fill(basketPath, with: .color(basketFill))
                layerCtx.stroke(
                    basketPath,
                    with: .color(basketStroke),
                    style: StrokeStyle(lineWidth: 1.8, lineCap: .round, lineJoin: .round)
                )

                for i in 1...2 {
                    let ry = topY + bh * (Double(i) / 3.0)
                    let inset = bw * 0.05 * Double(i)
                    var coil = Path()
                    coil.move(to: CGPoint(x: basketCx - bw / 2 + inset, y: ry))
                    coil.addLine(to: CGPoint(x: basketCx + bw / 2 - inset, y: ry))
                    layerCtx.stroke(
                        coil,
                        with: .color(basketStroke.opacity(0.7)),
                        style: StrokeStyle(lineWidth: 1.4, lineCap: .round)
                    )
                }
            }

            if inFridge {
                let flakeXs: [Double] = [-0.78, -0.42, 0.44, 0.78]
                for (idx, xFactor) in flakeXs.enumerated() {
                    let p = (flowPhase + Double(idx) * 0.25).truncatingRemainder(dividingBy: 1.0)
                    let py = baseCy - bouleSize * 0.68 + p * bouleSize * 0.95
                    let px = cx + bouleSize * xFactor + sin((p + Double(idx) * 0.4) * 2 * .pi) * 4.0
                    let alpha = max(0, min(1, sin(p * .pi)))
                    CrumbBouleRenderer.drawSnowflake(
                        in: &context,
                        center: CGPoint(x: px, y: py),
                        radius: 3.2 + Double(idx % 2) * 1.1,
                        color: frostColor.opacity(0.85 * alpha)
                    )
                }
            }

        case .baking:
            let heatPulse = (pulse + 1.0) * 0.5
            let hotCore = isOvertime
                ? Color(red: 1.0, green: 0.302, blue: 0.180)
                : Color(red: 1.0, green: 0.478, blue: 0.184)
            let glowRadius = bouleSize * (0.76 + heatPulse * 0.14)
            let glowRect = CGRect(
                x: cx - glowRadius,
                y: baseCy - glowRadius,
                width: glowRadius * 2,
                height: glowRadius * 2
            )
            context.fill(
                Path(ellipseIn: glowRect),
                with: .radialGradient(
                    Gradient(colors: [
                        hotCore.opacity(isOvertime ? 0.55 : 0.40),
                        Color(red: 1.0, green: 0.702, blue: 0.278).opacity(0.16),
                        .clear
                    ]),
                    center: CGPoint(x: cx, y: baseCy),
                    startRadius: 0,
                    endRadius: glowRadius
                )
            )
            let jiggleX = isOvertime ? shiver * 1.5 : 0.0
            CrumbBouleRenderer.drawBoule(
                in: &context,
                center: CGPoint(x: cx + jiggleX, y: baseCy),
                diameter: bouleSize,
                scaleX: 1.0 + heatPulse * 0.03,
                scaleY: 1.0 + heatPulse * 0.03,
                tintOverlay: hotCore.opacity(isOvertime ? 0.26 : 0.14),
                blushAlpha: 0.45,
                santaHat: christmasMode
            )
            let waveXs: [Double] = [-0.34, 0.0, 0.34]
            let heatStyle = StrokeStyle(lineWidth: 2.0, lineCap: .round)
            for (idx, xFactor) in waveXs.enumerated() {
                let p = (flowPhase + Double(idx) * 0.33).truncatingRemainder(dividingBy: 1.0)
                let startY = baseCy - bouleSize * 0.42 - p * 8.0
                let endY = startY - 18.0
                let wx = cx + bouleSize * xFactor
                let sway = sin((p + Double(idx)) * 2 * .pi) * 3.5
                let alpha = max(0, min(1, sin(p * .pi)))
                var heatPath = Path()
                heatPath.move(to: CGPoint(x: wx, y: startY))
                heatPath.addCurve(
                    to: CGPoint(x: wx, y: endY),
                    control1: CGPoint(x: wx - sway, y: startY - 6),
                    control2: CGPoint(x: wx + sway, y: endY + 6)
                )
                context.stroke(heatPath, with: .color(hotCore.opacity(0.80 * alpha)), style: heatStyle)
            }

        case .completed:
            let gridY = baseCy + bouleSize * 0.28
            let gridHalfW = bouleSize * 0.74
            let legBottomY = gridY + 11.0
            let gridColor = palette.textMuted.opacity(0.85)
            let gridStyle = StrokeStyle(lineWidth: 2.0, lineCap: .round)

            var bar = Path()
            bar.move(to: CGPoint(x: cx - gridHalfW, y: gridY))
            bar.addLine(to: CGPoint(x: cx + gridHalfW, y: gridY))
            context.stroke(bar, with: .color(gridColor), style: gridStyle)

            var leftLeg = Path()
            leftLeg.move(to: CGPoint(x: cx - gridHalfW * 0.82, y: gridY))
            leftLeg.addLine(to: CGPoint(x: cx - gridHalfW * 0.82, y: legBottomY))
            context.stroke(leftLeg, with: .color(gridColor), style: gridStyle)

            var rightLeg = Path()
            rightLeg.move(to: CGPoint(x: cx + gridHalfW * 0.82, y: gridY))
            rightLeg.addLine(to: CGPoint(x: cx + gridHalfW * 0.82, y: legBottomY))
            context.stroke(rightLeg, with: .color(gridColor), style: gridStyle)

            for slot in -3...3 {
                let gx = cx + Double(slot) * (gridHalfW * 0.24)
                var tick = Path()
                tick.move(to: CGPoint(x: gx, y: gridY - 2))
                tick.addLine(to: CGPoint(x: gx, y: gridY + 2))
                context.stroke(
                    tick,
                    with: .color(gridColor.opacity(0.55)),
                    style: StrokeStyle(lineWidth: 1.5, lineCap: .round)
                )
            }

            let bobY = isCoolingActive ? pulse * 1.2 : pulse * 2.0
            CrumbBouleRenderer.drawBoule(
                in: &context,
                center: CGPoint(x: cx, y: gridY - bouleSize * 0.34 + bobY),
                diameter: bouleSize * 0.94,
                santaHat: christmasMode
            )

            if isCoolingActive {
                let steamStyle = StrokeStyle(lineWidth: 1.7, lineCap: .round)
                for (idx, xFactor) in [-0.24, 0.22].enumerated() {
                    let p = (flowPhase + Double(idx) * 0.45).truncatingRemainder(dividingBy: 1.0)
                    let sy = gridY - bouleSize * 0.72 - p * 12.0
                    let sx = cx + bouleSize * xFactor
                    let sway = sin((p + Double(idx)) * 2 * .pi) * 3.0
                    let alpha = max(0, min(1, sin(p * .pi)))
                    var wisp = Path()
                    wisp.move(to: CGPoint(x: sx, y: sy))
                    wisp.addQuadCurve(
                        to: CGPoint(x: sx - sway * 0.5, y: sy - 14.0),
                        control: CGPoint(x: sx + sway, y: sy - 7.0)
                    )
                    context.stroke(
                        wisp,
                        with: .color(palette.textMuted.opacity(0.55 * alpha)),
                        style: steamStyle
                    )
                }
            } else {
                let sparkleCoords = [
                    CGPoint(x: cx - bouleSize * 0.62, y: baseCy - bouleSize * 0.36),
                    CGPoint(x: cx + bouleSize * 0.62, y: baseCy - bouleSize * 0.30),
                    CGPoint(x: cx, y: baseCy - bouleSize * 0.66)
                ]
                for (idx, pos) in sparkleCoords.enumerated() {
                    let p = (flowPhase + Double(idx) * 0.33).truncatingRemainder(dividingBy: 1.0)
                    let scale = max(0.2, min(1.0, sin(p * .pi)))
                    CrumbBouleRenderer.drawSparkle(
                        in: &context,
                        center: pos,
                        radius: 4.5 * scale,
                        color: palette.accentLight.opacity(0.85 * scale)
                    )
                }
            }
        }

        if christmasMode && stage != .coldProof {
            let snowColor = Color(red: 0.98, green: 0.965, blue: 0.941)
            let xs: [Double] = [-0.82, -0.50, 0.52, 0.84]
            for (idx, xFactor) in xs.enumerated() {
                let p = (flowPhase + Double(idx) * 0.27).truncatingRemainder(dividingBy: 1.0)
                let py = baseCy - bouleSize * 0.66 + p * bouleSize * 0.98
                let px = cx + bouleSize * xFactor + sin((p + Double(idx) * 0.35) * 2 * .pi) * 3.5
                let alpha = max(0, min(1, sin(p * .pi)))
                CrumbBouleRenderer.drawSnowflake(
                    in: &context,
                    center: CGPoint(x: px, y: py),
                    radius: 2.6 + Double(idx % 2) * 0.9,
                    color: snowColor.opacity(0.60 * alpha)
                )
            }
        }
    }
}

private enum CrumbBouleRenderer {
    static func drawBoule(
        in context: inout GraphicsContext,
        center: CGPoint,
        diameter: CGFloat,
        scaleX: CGFloat = 1.0,
        scaleY: CGFloat = 1.0,
        rotationDeg: Double = 0.0,
        tintOverlay: Color? = nil,
        blushAlpha: Double = 0.0,
        santaHat: Bool = false
    ) {
        let unit = diameter / 60.0

        func pt(_ ix: CGFloat, _ iy: CGFloat) -> CGPoint {
            CGPoint(
                x: center.x + (ix - 54.0) * unit,
                y: center.y + (iy - 54.0) * unit
            )
        }

        context.drawLayer { layerCtx in
            if rotationDeg != 0 || scaleX != 1 || scaleY != 1 {
                layerCtx.translateBy(x: center.x, y: center.y)
                layerCtx.rotate(by: .degrees(rotationDeg))
                layerCtx.scaleBy(x: scaleX, y: scaleY)
                layerCtx.translateBy(x: -center.x, y: -center.y)
            }

            // Boule silhouette
            var loafPath = Path()
            loafPath.move(to: pt(54, 28))
            loafPath.addCurve(to: pt(24, 56), control1: pt(36, 28), control2: pt(24, 40))
            loafPath.addCurve(to: pt(45, 79), control1: pt(24, 69), control2: pt(33, 77))
            loafPath.addCurve(to: pt(54, 80), control1: pt(48, 79.6), control2: pt(51, 80))
            loafPath.addCurve(to: pt(63, 79), control1: pt(57, 80), control2: pt(60, 79.6))
            loafPath.addCurve(to: pt(84, 56), control1: pt(75, 77), control2: pt(84, 69))
            loafPath.addCurve(to: pt(54, 28), control1: pt(84, 40), control2: pt(72, 28))
            loafPath.closeSubpath()
            layerCtx.fill(loafPath, with: .color(Color(red: 0.722, green: 0.420, blue: 0.153)))

            // Crust highlight
            var highlightPath = Path()
            highlightPath.move(to: pt(54, 32))
            highlightPath.addCurve(to: pt(29, 53), control1: pt(40, 32), control2: pt(30, 41))
            highlightPath.addCurve(to: pt(54, 43), control1: pt(37, 46), control2: pt(46, 43))
            highlightPath.addCurve(to: pt(79, 53), control1: pt(62, 43), control2: pt(71, 46))
            highlightPath.addCurve(to: pt(54, 32), control1: pt(78, 41), control2: pt(68, 32))
            highlightPath.closeSubpath()
            layerCtx.fill(highlightPath, with: .color(Color(red: 0.851, green: 0.557, blue: 0.243)))

            if let tintOverlay {
                layerCtx.fill(loafPath, with: .color(tintOverlay))
            }

            if blushAlpha > 0 {
                let blushColor = Color(red: 1.0, green: 0.420, blue: 0.341).opacity(blushAlpha)
                let pLeft = pt(31, 56)
                let pRight = pt(65, 57)
                layerCtx.fill(
                    Path(ellipseIn: CGRect(x: pLeft.x, y: pLeft.y, width: 8 * unit, height: 4.5 * unit)),
                    with: .color(blushColor)
                )
                layerCtx.fill(
                    Path(ellipseIn: CGRect(x: pRight.x, y: pRight.y, width: 8 * unit, height: 4.5 * unit)),
                    with: .color(blushColor)
                )
            }

            // Curved spherical eyes
            let eyeColor = Color(red: 0.980, green: 0.965, blue: 0.941)
            var leftEye = Path()
            leftEye.move(to: pt(40.8, 51.0))
            leftEye.addCurve(to: pt(39.1, 48.2), control1: pt(39.5, 50.8), control2: pt(38.9, 49.6))
            leftEye.addCurve(to: pt(46.8, 37.8), control1: pt(39.8, 43.0), control2: pt(42.8, 39.2))
            leftEye.addCurve(to: pt(49.6, 39.2), control1: pt(48.1, 37.7), control2: pt(49.3, 38.2))
            leftEye.addCurve(to: pt(48.1, 41.6), control1: pt(49.8, 40.1), control2: pt(49.1, 41.0))
            leftEye.addCurve(to: pt(43.1, 49.2), control1: pt(45.4, 43.3), control2: pt(43.5, 46.0))
            leftEye.addCurve(to: pt(40.8, 51.0), control1: pt(42.9, 50.5), control2: pt(41.9, 51.2))
            leftEye.closeSubpath()

            var rightEye = Path()
            rightEye.move(to: pt(54.8, 53.0))
            rightEye.addCurve(to: pt(53.1, 50.2), control1: pt(53.5, 52.8), control2: pt(52.9, 51.6))
            rightEye.addCurve(to: pt(61.2, 39.5), control1: pt(53.9, 44.9), control2: pt(57.1, 41.0))
            rightEye.addCurve(to: pt(63.6, 40.8), control1: pt(62.5, 39.1), control2: pt(63.4, 39.8))
            rightEye.addCurve(to: pt(62.1, 43.3), control1: pt(63.7, 41.7), control2: pt(63.1, 42.7))
            rightEye.addCurve(to: pt(57.1, 51.2), control1: pt(59.3, 45.0), control2: pt(57.5, 47.9))
            rightEye.addCurve(to: pt(54.8, 53.0), control1: pt(56.9, 52.5), control2: pt(55.9, 53.1))
            rightEye.closeSubpath()

            layerCtx.fill(leftEye, with: .color(eyeColor))
            layerCtx.fill(rightEye, with: .color(eyeColor))

            if santaHat {
                var hatCap = Path()
                hatCap.move(to: pt(41.5, 30.8))
                hatCap.addCurve(to: pt(79.6, 22.3), control1: pt(47.0, 16.0), control2: pt(66.2, 13.2))
                hatCap.addCurve(to: pt(84.8, 30.8), control1: pt(82.8, 24.5), control2: pt(84.6, 27.6))
                hatCap.addCurve(to: pt(70.1, 29.8), control1: pt(79.8, 27.6), control2: pt(75.0, 27.2))
                hatCap.addCurve(to: pt(65.8, 37.0), control1: pt(69.4, 33.1), control2: pt(67.8, 35.4))
                hatCap.closeSubpath()
                layerCtx.fill(hatCap, with: .color(Color(red: 0.784, green: 0.196, blue: 0.196)))

                var hatHighlight = Path()
                hatHighlight.move(to: pt(46.0, 28.9))
                hatHighlight.addCurve(to: pt(75.6, 22.1), control1: pt(51.2, 18.8), control2: pt(65.0, 16.5))
                hatHighlight.addCurve(to: pt(51.2, 30.4), control1: pt(69.1, 20.7), control2: pt(57.1, 22.7))
                hatHighlight.closeSubpath()
                layerCtx.fill(hatHighlight, with: .color(Color(red: 0.875, green: 0.290, blue: 0.290)))

                var furBrim = Path()
                furBrim.move(to: pt(39.0, 29.6))
                furBrim.addCurve(to: pt(69.8, 33.9), control1: pt(47.6, 25.8), control2: pt(60.0, 27.4))
                furBrim.addCurve(to: pt(70.6, 40.2), control1: pt(71.9, 35.4), control2: pt(72.4, 38.3))
                furBrim.addCurve(to: pt(64.6, 40.9), control1: pt(69.1, 41.9), control2: pt(66.5, 42.0))
                furBrim.addCurve(to: pt(39.9, 36.8), control1: pt(56.5, 35.8), control2: pt(46.7, 34.5))
                furBrim.addCurve(to: pt(35.2, 33.4), control1: pt(37.4, 37.6), control2: pt(35.2, 35.8))
                furBrim.addCurve(to: pt(39.0, 29.6), control1: pt(35.2, 31.6), control2: pt(36.8, 30.3))
                furBrim.closeSubpath()
                layerCtx.fill(furBrim, with: .color(eyeColor))
                layerCtx.stroke(
                    furBrim,
                    with: .color(Color(red: 0.898, green: 0.855, blue: 0.796)),
                    lineWidth: 0.8
                )

                let pomCenter = pt(84.2, 30.8)
                let pomRadius = 5.5 * unit
                let pomRect = CGRect(
                    x: pomCenter.x - pomRadius,
                    y: pomCenter.y - pomRadius,
                    width: pomRadius * 2,
                    height: pomRadius * 2
                )
                let pomPath = Path(ellipseIn: pomRect)
                layerCtx.fill(pomPath, with: .color(eyeColor))
                layerCtx.stroke(
                    pomPath,
                    with: .color(Color(red: 0.898, green: 0.855, blue: 0.796)),
                    lineWidth: 0.7
                )
            }
        }
    }

    static func drawSnowflake(
        in context: inout GraphicsContext,
        center: CGPoint,
        radius: CGFloat,
        color: Color
    ) {
        let style = StrokeStyle(lineWidth: 1.4, lineCap: .round)
        for angleDeg in [0.0, 60.0, 120.0] {
            let rad = angleDeg * .pi / 180.0
            let dx = cos(rad) * radius
            let dy = sin(rad) * radius
            var line = Path()
            line.move(to: CGPoint(x: center.x - dx, y: center.y - dy))
            line.addLine(to: CGPoint(x: center.x + dx, y: center.y + dy))
            context.stroke(line, with: .color(color), style: style)
        }
    }

    static func drawSparkle(
        in context: inout GraphicsContext,
        center: CGPoint,
        radius: CGFloat,
        color: Color
    ) {
        var path = Path()
        path.move(to: CGPoint(x: center.x, y: center.y - radius))
        path.addQuadCurve(to: CGPoint(x: center.x + radius, y: center.y), control: center)
        path.addQuadCurve(to: CGPoint(x: center.x, y: center.y + radius), control: center)
        path.addQuadCurve(to: CGPoint(x: center.x - radius, y: center.y), control: center)
        path.addQuadCurve(to: CGPoint(x: center.x, y: center.y - radius), control: center)
        path.closeSubpath()
        context.fill(path, with: .color(color))
    }
}
