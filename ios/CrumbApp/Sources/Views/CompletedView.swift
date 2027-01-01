import SwiftUI
import PhotosUI
import UIKit
import CrumbCore

struct CompletedView: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    var onStartNewBake: (() -> Void)? = nil

    @State private var nameInput: String = ""
    @State private var showInfoSheet = false
    @State private var showPhotoPreview = false
    @State private var showCameraPicker = false
    @State private var selectedPhotoItem: PhotosPickerItem?
    @State private var photoReloadToken: Int = 0
    @FocusState private var nameFieldFocused: Bool

    private var bake: BakeSession { store.activeBake }
    private var ingredients: ScaledIngredients { bake.currentIngredients() }
    private var timings: ScaledTimings { bake.currentTimings(nowMs: store.nowMs) }

    var body: some View {
        let coolingDurationMs = timings.coolingDurationMs
        let elapsed = min(max(0, bake.currentStageElapsedMs(nowMs: store.nowMs)), coolingDurationMs)
        let remaining = max(0, coolingDurationMs - elapsed)
        let progress = coolingDurationMs > 0 ? min(1.0, max(0.0, Double(elapsed) / Double(coolingDurationMs))) : 0.0
        let totalPrepMs = bake.totalBakePrepMs(nowMs: store.nowMs)
        let baseStartTs = bake.effectiveStartTimestamp(nowMs: store.nowMs)
        let isCoolingActive = bake.status == .running || bake.status == .paused
        let isCoolingDone = !isCoolingActive

        let (coolPillBg, coolPillFg, coolStatusText): (Color, Color, String) = {
            switch bake.status {
            case .running: return (palette.accentSoft, palette.accent, store.strings.statusCoolingRunning)
            case .paused: return (palette.surfaceWarm, palette.textMuted, store.strings.statusPaused)
            default: return (palette.successSoft, palette.success, store.strings.statusCoolingFinished)
            }
        }()

        let (syncPillBg, syncPillFg, syncIcon, syncLabel): (Color, Color, String, String) = {
            switch bake.syncStatus {
            case .synced: return (palette.successSoft, palette.success, "checkmark.icloud.fill", store.strings.syncStatusSynced)
            case .syncing: return (palette.accentSoft, palette.accent, "icloud.and.arrow.up", store.strings.syncStatusSyncing)
            case .failed: return (palette.alertSoft, palette.alert, "exclamationmark.icloud.fill", store.strings.syncStatusFailed)
            case .idle: return (palette.surfaceWarm, palette.textMuted, "arrow.triangle.2.circlepath", store.strings.syncStatusIdle)
            }
        }()

        VStack(spacing: 14) {
            ZStack {
                if isCoolingDone {
                    Image(systemName: "checkmark")
                        .font(.system(size: 22, weight: .bold))
                        .foregroundStyle(palette.success)
                        .frame(width: 44, height: 44)
                        .background(palette.successSoft, in: Circle())
                } else {
                    Text(store.strings.coolingTitle)
                        .font(.title3.bold())
                        .foregroundStyle(palette.text)
                        .multilineTextAlignment(.center)
                }

                HStack {
                    Spacer()
                    Button {
                        showInfoSheet = true
                    } label: {
                        Image(systemName: "info.circle")
                            .font(.system(size: 19))
                            .foregroundStyle(palette.textMuted)
                            .frame(width: 34, height: 34)
                    }
                    .accessibilityLabel(store.strings.stageInfoDesc)
                }
            }

            if isCoolingDone {
                Text(store.strings.completedTitle)
                    .font(.title3.bold())
                    .foregroundStyle(palette.success)
            }

            HStack(spacing: 7) {
                Circle()
                    .fill(coolPillFg)
                    .frame(width: 8, height: 8)
                Text(coolStatusText.uppercased())
                    .font(.system(size: 11, weight: .bold))
                    .foregroundStyle(coolPillFg)
            }
            .padding(.horizontal, 12)
            .padding(.vertical, 5)
            .background(coolPillBg, in: Capsule())

            if isCoolingActive {
                Text(TimeFormatting.formatMMSS(remaining))
                    .font(.system(size: 54, weight: .heavy).monospacedDigit())
                    .foregroundStyle(palette.text)
                    .padding(.vertical, 2)

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Capsule()
                            .fill(palette.surfaceWarm)
                        Capsule()
                            .fill(
                                LinearGradient(
                                    colors: [palette.accentLight, palette.accent],
                                    startPoint: .leading,
                                    endPoint: .trailing
                                )
                            )
                            .frame(width: max(0, geo.size.width * progress))
                    }
                }
                .frame(height: 10)

                HStack(spacing: 10) {
                    Button {
                        if bake.status == .running {
                            store.pauseTimer()
                        } else {
                            store.startOrResumeTimer()
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: bake.status == .running ? "pause.fill" : "play.fill")
                                .font(.subheadline.weight(.bold))
                            Text(bake.status == .running ? store.strings.btnPause : store.strings.btnResume)
                                .font(.subheadline.weight(.bold))
                        }
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity)
                        .frame(height: 48)
                        .background(bake.status == .paused ? palette.success : palette.accent, in: RoundedRectangle(cornerRadius: 12))
                    }

                    Button {
                        store.finishBake()
                    } label: {
                        HStack(spacing: 4) {
                            Image(systemName: "checkmark")
                                .font(.subheadline.weight(.bold))
                            Text(store.strings.stageDoneShort)
                                .font(.subheadline.weight(.bold))
                        }
                        .foregroundStyle(palette.success)
                        .padding(.horizontal, 16)
                        .frame(height: 48)
                        .background(palette.successSoft, in: RoundedRectangle(cornerRadius: 12))
                    }
                }

                Divider().overlay(palette.divider)
            }

            // Summary rows
            VStack(spacing: 8) {
                HStack {
                    Text(store.strings.completedTotalPrepLabel)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                    Spacer()
                    Text(TimeFormatting.formatHMS(totalPrepMs))
                        .font(.subheadline.monospacedDigit().weight(.bold))
                        .foregroundStyle(palette.text)
                }

                Divider().overlay(palette.divider)

                HStack {
                    Text(store.strings.completedBatchLabel)
                        .font(.caption)
                        .foregroundStyle(palette.textMuted)
                    Spacer()
                    Text(
                        store.strings.loafSingleWeightReadout(
                            loaves: ingredients.loafCount,
                            singleGrams: ingredients.singleLoafDoughWeightGrams,
                            totalGrams: ingredients.totalDoughWeightGrams
                        )
                    )
                    .font(.caption.monospacedDigit().weight(.bold))
                    .foregroundStyle(palette.text)
                }
            }

            // Bake name input
            VStack(alignment: .leading, spacing: 4) {
                Text(store.strings.bakeNameLabel)
                    .font(.caption.weight(.medium))
                    .foregroundStyle(palette.textMuted)

                TextField(store.strings.bakeNameHint, text: $nameInput)
                    .textFieldStyle(.plain)
                    .focused($nameFieldFocused)
                    .submitLabel(.done)
                    .padding(.vertical, 10)
                    .padding(.horizontal, 12)
                    .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    .onChange(of: nameInput) { _, newValue in
                        if newValue != bake.name {
                            store.updateBakeName(newValue)
                        }
                    }
                    .onSubmit {
                        store.updateBakeName(nameInput)
                        nameFieldFocused = false
                    }
            }

            Divider().overlay(palette.divider)

            // Loaf Photo section
            loafPhotoSection

            // Sync status pill & Sync button
            HStack {
                HStack(spacing: 6) {
                    Image(systemName: syncIcon)
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(syncPillFg)
                    Text(syncLabel)
                        .font(.caption.weight(.bold))
                        .foregroundStyle(syncPillFg)
                }
                .padding(.horizontal, 10)
                .padding(.vertical, 6)
                .background(syncPillBg, in: Capsule())

                Spacer()

                Button {
                    store.updateBakeName(nameInput)
                    nameFieldFocused = false
                    Task { await store.syncActiveBake() }
                } label: {
                    HStack(spacing: 6) {
                        Image(systemName: "arrow.triangle.2.circlepath")
                            .font(.caption.weight(.bold))
                        Text(store.strings.syncNowBtn)
                            .font(.footnote.weight(.bold))
                    }
                    .foregroundStyle(palette.accent)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 8)
                    .background(palette.accentSoft, in: RoundedRectangle(cornerRadius: 10))
                }
                .disabled(bake.syncStatus == .syncing)
            }

            Button {
                nameInput = ""
                nameFieldFocused = false
                if let onStartNewBake {
                    onStartNewBake()
                } else {
                    store.startNewBakeAfterCompletion()
                }
            } label: {
                HStack(spacing: 8) {
                    Image(systemName: "arrow.clockwise")
                        .font(.subheadline.weight(.bold))
                    Text(store.strings.startNewBakeBtn)
                        .font(.subheadline.weight(.bold))
                }
                .foregroundStyle(palette.onAccent)
                .frame(maxWidth: .infinity)
                .frame(height: 52)
                .background(palette.accent, in: RoundedRectangle(cornerRadius: 12))
            }
        }
        .padding(.horizontal, 4)
        .padding(.vertical, 14)
        .onAppear {
            nameInput = bake.name
        }
        .onChange(of: bake.id) { _, _ in
            nameInput = bake.name
        }
        .onChange(of: bake.serverUuid) { _, _ in
            nameInput = bake.name
        }
        .onChange(of: bake.name) { _, newValue in
            if !nameFieldFocused && nameInput != newValue {
                nameInput = newValue
            }
        }
        .onChange(of: selectedPhotoItem) { _, newItem in
            guard let newItem else { return }
            Task {
                if let data = try? await newItem.loadTransferable(type: Data.self) {
                    store.attachLoafPhoto(imageData: data)
                    photoReloadToken += 1
                } else {
                    store.showToast(store.strings.toastPhotoError)
                }
                selectedPhotoItem = nil
            }
        }
        .sheet(isPresented: $showInfoSheet) {
            CoolingInfoSheet(
                store: store,
                palette: palette,
                isCoolingActive: isCoolingActive,
                isCoolingDone: isCoolingDone,
                coolingDurationMinutes: timings.coolingMinutes,
                readyClock: TimeFormatting.formatClock(baseStartTs + coolingDurationMs),
                lastSyncError: bake.lastSyncError
            )
        }
        .sheet(isPresented: $showPhotoPreview) {
            PhotoPreviewSheet(
                store: store,
                palette: palette,
                photoReloadToken: photoReloadToken,
                selectedPhotoItem: $selectedPhotoItem
            )
        }
        .sheet(isPresented: $showCameraPicker) {
            CameraPickerView(
                onImagePicked: { image in
                    store.attachLoafPhoto(image: image)
                    photoReloadToken += 1
                },
                onCancel: {}
            )
            .ignoresSafeArea()
        }
    }

    @ViewBuilder
    private var loafPhotoSection: some View {
        let localPath = bake.localPhotoPath?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if localPath.isEmpty {
            VStack(alignment: .leading, spacing: 8) {
                Text(store.strings.loafPhotoLabel)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(palette.text)

                HStack(spacing: 8) {
                    Button {
                        if UIImagePickerController.isSourceTypeAvailable(.camera) {
                            showCameraPicker = true
                        } else {
                            store.showToast(store.strings.toastPhotoError)
                        }
                    } label: {
                        HStack(spacing: 6) {
                            Image(systemName: "camera")
                                .font(.subheadline)
                            Text(store.strings.photoCameraBtn)
                                .font(.footnote.weight(.semibold))
                                .lineLimit(1)
                        }
                        .foregroundStyle(palette.text)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }

                    PhotosPicker(selection: $selectedPhotoItem, matching: .images) {
                        HStack(spacing: 6) {
                            Image(systemName: "photo.on.rectangle")
                                .font(.subheadline)
                            Text(store.strings.photoGalleryBtn)
                                .font(.footnote.weight(.semibold))
                                .lineLimit(1)
                        }
                        .foregroundStyle(palette.text)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 10)
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }
                }
            }
        } else {
            HStack(spacing: 12) {
                Button {
                    showPhotoPreview = true
                } label: {
                    if let uiImage = store.loadLocalPhotoImage(at: localPath) {
                        Image(uiImage: uiImage)
                            .resizable()
                            .scaledToFill()
                            .frame(width: 56, height: 56)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                            .id("\(localPath)-\(photoReloadToken)")
                    } else {
                        Image(systemName: "camera")
                            .font(.title3)
                            .foregroundStyle(palette.textMuted)
                            .frame(width: 56, height: 56)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }
                }

                VStack(alignment: .leading, spacing: 2) {
                    Text(store.strings.loafPhotoLabel)
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(palette.text)
                    Text(bake.photoSynced ? store.strings.photoSyncedStatus : store.strings.photoReadyStatus)
                        .font(.caption.weight(.medium))
                        .foregroundStyle(bake.photoSynced ? palette.success : palette.textMuted)
                }

                Spacer()

                Button {
                    if UIImagePickerController.isSourceTypeAvailable(.camera) {
                        showCameraPicker = true
                    } else {
                        store.showToast(store.strings.toastPhotoError)
                    }
                } label: {
                    Image(systemName: "camera")
                        .font(.subheadline)
                        .foregroundStyle(palette.textMuted)
                        .frame(width: 34, height: 34)
                }
                .accessibilityLabel(store.strings.photoCameraBtn)

                PhotosPicker(selection: $selectedPhotoItem, matching: .images) {
                    Image(systemName: "photo.on.rectangle")
                        .font(.subheadline)
                        .foregroundStyle(palette.textMuted)
                        .frame(width: 34, height: 34)
                }
                .accessibilityLabel(store.strings.photoReplaceBtn)

                Button {
                    store.clearLoafPhoto()
                } label: {
                    Image(systemName: "trash")
                        .font(.subheadline)
                        .foregroundStyle(palette.alert)
                        .frame(width: 34, height: 34)
                }
                .accessibilityLabel(store.strings.photoRemoveBtn)
            }
        }
    }
}

private struct CoolingInfoSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let isCoolingActive: Bool
    let isCoolingDone: Bool
    let coolingDurationMinutes: Int
    let readyClock: String
    let lastSyncError: String?
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Text(
                        isCoolingDone
                            ? store.strings.coolingDoneSub
                            : store.strings.coolingDesc(coolingDurationMinutes)
                    )
                    .font(.body)
                    .foregroundStyle(palette.text)

                    Text(store.strings.coolingAirGapTip)
                        .font(.footnote)
                        .foregroundStyle(palette.textMuted)

                    if isCoolingActive {
                        Divider().overlay(palette.divider)
                        Text("\(store.strings.expectedFinishCoolingLabel): \(readyClock)")
                            .font(.subheadline.monospacedDigit().weight(.bold))
                            .foregroundStyle(palette.accent)
                    }

                    if let lastSyncError, !lastSyncError.isEmpty {
                        Divider().overlay(palette.divider)
                        Text(lastSyncError)
                            .font(.footnote)
                            .foregroundStyle(palette.alert)
                    }
                }
                .padding(16)
            }
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(isCoolingActive ? store.strings.coolingTitle : store.strings.completedTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.strings.closeBtn) {
                        dismiss()
                    }
                    .fontWeight(.bold)
                    .foregroundStyle(palette.accent)
                }
            }
        }
        .presentationDetents([.medium])
    }
}

private struct PhotoPreviewSheet: View {
    @Bindable var store: AppStateStore
    let palette: CrumbPalette
    let photoReloadToken: Int
    @Binding var selectedPhotoItem: PhotosPickerItem?
    @Environment(\.dismiss) private var dismiss
    @State private var previewImage: UIImage?

    private var currentPhotoPath: String? {
        store.activeBake.localPhotoPath
    }

    var body: some View {
        let reloadKey = "\(currentPhotoPath ?? "")-\(photoReloadToken)"
        NavigationStack {
            VStack(spacing: 16) {
                if let uiImage = previewImage ?? store.loadLocalPhotoImage(at: currentPhotoPath) {
                    Image(uiImage: uiImage)
                        .resizable()
                        .scaledToFit()
                        .frame(maxWidth: .infinity, maxHeight: 380)
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                        .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 12))
                        .id(reloadKey)
                } else {
                    Text(store.strings.photoDecodeError)
                        .font(.subheadline)
                        .foregroundStyle(palette.alert)
                        .padding(24)
                }

                HStack(spacing: 10) {
                    PhotosPicker(selection: $selectedPhotoItem, matching: .images) {
                        Text(store.strings.photoReplaceBtn)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(palette.text)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(palette.surfaceWarm, in: RoundedRectangle(cornerRadius: 10))
                    }

                    Button {
                        store.clearLoafPhoto()
                        dismiss()
                    } label: {
                        Text(store.strings.photoRemoveBtn)
                            .font(.subheadline.weight(.semibold))
                            .foregroundStyle(palette.alert)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 12)
                            .background(palette.alertSoft, in: RoundedRectangle(cornerRadius: 10))
                    }
                }

                Spacer()
            }
            .padding(16)
            .background(palette.background.ignoresSafeArea())
            .navigationTitle(store.strings.photoPreviewTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.strings.closeBtn) {
                        dismiss()
                    }
                    .fontWeight(.bold)
                    .foregroundStyle(palette.accent)
                }
            }
            .task(id: reloadKey) {
                previewImage = store.loadLocalPhotoImage(at: currentPhotoPath)
            }
        }
    }
}

private struct CameraPickerView: UIViewControllerRepresentable {
    let onImagePicked: (UIImage) -> Void
    let onCancel: () -> Void
    @Environment(\.dismiss) private var dismiss

    func makeCoordinator() -> Coordinator {
        Coordinator(self)
    }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = .camera
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    final class Coordinator: NSObject, UINavigationControllerDelegate, UIImagePickerControllerDelegate {
        private let parent: CameraPickerView

        init(_ parent: CameraPickerView) {
            self.parent = parent
        }

        func imagePickerController(
            _ picker: UIImagePickerController,
            didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]
        ) {
            if let image = info[.originalImage] as? UIImage {
                parent.onImagePicked(image)
            }
            parent.dismiss()
        }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) {
            parent.onCancel()
            parent.dismiss()
        }
    }
}
