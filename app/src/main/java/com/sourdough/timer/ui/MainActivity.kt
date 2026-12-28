package com.sourdough.timer.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.data.BakeSession
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.resolveAlarmTarget
import com.sourdough.timer.i18n.Strings
import com.sourdough.timer.ui.components.ActiveAlertBanner
import com.sourdough.timer.ui.components.AppHeader
import com.sourdough.timer.ui.screens.SocialScreen
import com.sourdough.timer.ui.screens.StatsScreen
import com.sourdough.timer.ui.screens.TimerScreen
import com.sourdough.timer.ui.theme.DarkSourdoughColors
import com.sourdough.timer.ui.theme.LightSourdoughColors
import com.sourdough.timer.ui.theme.SourdoughTheme
import com.sourdough.timer.ui.theme.SourdoughTimerTheme
import com.sourdough.timer.ui.theme.isDarkTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: SourdoughViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleBakeIntent(intent)

        setContent {
            val state by viewModel.state.collectAsStateWithLifecycle()
            val isDark = isDarkTheme(state.themeMode)

            LaunchedEffect(isDark) {
                val bgArgb = (if (isDark) DarkSourdoughColors.background else LightSourdoughColors.background).toArgb()
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(bgArgb)
                } else {
                    SystemBarStyle.light(bgArgb, bgArgb)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            SourdoughTimerTheme(
                themeMode = state.themeMode,
                christmasMode = state.christmasMode
            ) {
                SourdoughAppRoot(
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleBakeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissionStatus()
    }

    private fun handleBakeIntent(intent: Intent?) {
        val bakeId = intent?.getStringExtra(NotificationHelper.EXTRA_BAKE_ID)
        if (!bakeId.isNullOrBlank()) {
            viewModel.selectBake(bakeId)
        }
    }
}

@Composable
private fun SourdoughAppRoot(
    state: SourdoughState,
    viewModel: SourdoughViewModel
) {
    val colors = SourdoughTheme.colors
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val nowMs by viewModel.nowMs.collectAsStateWithLifecycle()
    val canPostNotifications by viewModel.canPostNotifications.collectAsStateWithLifecycle()
    val serverHealthState by viewModel.serverHealthState.collectAsStateWithLifecycle()
    val statsState by viewModel.statsState.collectAsStateWithLifecycle()
    val isDetectingTemp by viewModel.isDetectingTemp.collectAsStateWithLifecycle()
    val authBusy by viewModel.authBusy.collectAsStateWithLifecycle()
    val leaderboardPeriod by viewModel.leaderboardPeriod.collectAsStateWithLifecycle()
    val leaderboardState by viewModel.leaderboardState.collectAsStateWithLifecycle()
    val inspectedUserStatsState by viewModel.inspectedUserStatsState.collectAsStateWithLifecycle()
    val familyBakesState by viewModel.familyBakesState.collectAsStateWithLifecycle()
    val familyActionBusy by viewModel.familyActionBusy.collectAsStateWithLifecycle()

    val strings = Strings.forLang(state.lang)
    val snackbarHostState = remember { SnackbarHostState() }
    var showResetDialog by remember { mutableStateOf(false) }
    var showStatsScreen by rememberSaveable { mutableStateOf(false) }
    var showSocialScreen by rememberSaveable { mutableStateOf(false) }
    var bakeToRemove by remember { mutableStateOf<BakeSession?>(null) }

    BackHandler(enabled = showStatsScreen) {
        showStatsScreen = false
    }

    BackHandler(enabled = showSocialScreen && !showStatsScreen) {
        showSocialScreen = false
    }

    LaunchedEffect(showSocialScreen, state.isSignedIn, state.familyState?.id) {
        viewModel.setFamilyPollingVisible(showSocialScreen)
    }

    fun launchGoogleSignIn() {
        val webClientId = viewModel.googleWebClientId
        if (webClientId.isBlank()) return
        coroutineScope.launch {
            try {
                val credentialManager = CredentialManager.create(context)
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val result = credentialManager.getCredential(context, request)
                val cred = result.credential
                if (cred is CustomCredential &&
                    cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                    viewModel.signInWithGoogleIdToken(
                        idToken = googleCred.idToken,
                        displayName = googleCred.displayName
                    )
                }
            } catch (exc: Exception) {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(
                    message = strings.v4.toastAuthFailed(exc.message ?: "Google Sign-In cancelled"),
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted)
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.detectAmbientTemp(onRequestLocationPermission = {})
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.let { data ->
                IntentCompat.getParcelableExtra(
                    data,
                    RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
                    Uri::class.java
                )
            }
            if (uri == null) {
                viewModel.setAlarmRingtone(null, null)
            } else {
                val title = try {
                    RingtoneManager.getRingtone(context, uri)?.getTitle(context)
                } catch (_: Exception) {
                    null
                }
                viewModel.setAlarmRingtone(uri.toString(), title)
            }
        }
    }

    // Request POST_NOTIFICATIONS cleanly on first launch on Android 13+ if not yet granted
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !canPostNotifications) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.toastMessages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
    }

    Scaffold(
        containerColor = colors.background,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = colors.snackbarContainer,
                    contentColor = colors.snackbarContent,
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }
    ) { innerPadding ->
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 700.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (showStatsScreen) {
                    StatsScreen(
                        statsState = statsState,
                        serverBaseUrl = state.serverBaseUrl,
                        lang = state.lang,
                        strings = strings,
                        onBack = { showStatsScreen = false },
                        onRefresh = { viewModel.loadStats() },
                        onFetchPhotoBytes = viewModel::fetchBakePhotoBytes
                    )
                } else if (showSocialScreen) {
                    SocialScreen(
                        state = state,
                        nowMs = nowMs,
                        strings = strings,
                        googleWebClientId = viewModel.googleWebClientId,
                        authBusy = authBusy,
                        leaderboardPeriod = leaderboardPeriod,
                        leaderboardState = leaderboardState,
                        inspectedUserStatsState = inspectedUserStatsState,
                        familyBakesState = familyBakesState,
                        familyActionBusy = familyActionBusy,
                        onBack = { showSocialScreen = false },
                        onRefreshAll = {
                            viewModel.loadLeaderboard(leaderboardPeriod)
                            viewModel.refreshFamilyBakes(silent = false)
                        },
                        onLaunchGoogleSignIn = ::launchGoogleSignIn,
                        onSignInDevMock = viewModel::signInDevMock,
                        onUpdateProfile = viewModel::updateProfile,
                        onSignOut = viewModel::signOut,
                        onSelectLeaderboardPeriod = viewModel::loadLeaderboard,
                        onOpenUserStats = viewModel::loadUserStats,
                        onDismissUserStats = viewModel::clearInspectedUserStats,
                        onCreateFamily = viewModel::createFamily,
                        onJoinFamily = viewModel::joinFamily,
                        onLeaveFamily = viewModel::leaveFamily,
                        onPerformFamilyAction = viewModel::performFamilyAction
                    )
                } else {
                    AppHeader(
                        strings = strings,
                        lang = state.lang,
                        themeMode = state.themeMode,
                        christmasMode = state.christmasMode,
                        muted = state.muted,
                        alarmRingtoneTitle = state.alarmRingtoneTitle,
                        feedReminderEnabled = state.feedReminderEnabled,
                        feedReminderHour = state.feedReminderHour,
                        feedReminderMinute = state.feedReminderMinute,
                        serverBaseUrl = state.serverBaseUrl,
                        serverHealthState = serverHealthState,
                        onLanguageSelected = viewModel::setLanguage,
                        onThemeModeSelected = viewModel::setThemeMode,
                        onToggleChristmasMode = viewModel::setChristmasMode,
                        onToggleMute = viewModel::toggleMute,
                        onPickRingtone = {
                            val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                            val existingUri = state.alarmRingtoneUri
                                ?.takeIf { it.isNotBlank() }
                                ?.let { raw ->
                                    try {
                                        Uri.parse(raw)
                                    } catch (_: Exception) {
                                        null
                                    }
                                } ?: defaultUri
                            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, strings.settingsRingtonePickerTitle)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, defaultUri)
                                putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
                            }
                            ringtonePickerLauncher.launch(intent)
                        },
                        onUpdateFeedReminder = viewModel::updateFeedReminder,
                        onCheckServerHealth = viewModel::checkServerHealth,
                        onSaveServerUrl = viewModel::updateServerBaseUrl,
                        onSyncAllBakes = viewModel::syncAllBakes,
                        onRestoreActiveBakes = viewModel::restoreActiveBakesFromServer,
                        onOpenStats = {
                            showStatsScreen = true
                            viewModel.loadStats()
                        },
                        onOpenSocial = {
                            showSocialScreen = true
                            viewModel.loadLeaderboard(leaderboardPeriod)
                            viewModel.refreshFamilyBakes(silent = false)
                        },
                        accountSummary = state.authUser?.let { user ->
                            val label = user.displayName.ifBlank { user.email }
                            if (state.familyState != null) {
                                "$label • ${state.familyState.name}"
                            } else {
                                label
                            }
                        }
                    )

                    // Show alert banner for whichever bake is currently ringing (preferring active bake)
                    val alertingBake = state.activeBake.takeIf { it.activeAlertId != null }
                        ?: state.firstAlertingBake()
                    val activeTarget = alertingBake?.activeAlertId?.let { resolveAlarmTarget(it, alertingBake, nowMs) }
                    ActiveAlertBanner(
                        activeTarget = activeTarget,
                        baseStartTs = alertingBake?.effectiveStartTimestamp(nowMs) ?: nowMs,
                        timings = alertingBake?.currentTimings(nowMs) ?: state.currentTimings(nowMs),
                        lang = state.lang,
                        strings = strings,
                        bakeName = if (alertingBake != null && state.safeBakes.size > 1) {
                            alertingBake.displayName(state.lang)
                        } else {
                            null
                        },
                        onAcknowledge = { viewModel.acknowledgeActiveAlert(alertingBake?.id) },
                        onSilence = { viewModel.silenceActiveAlert(alertingBake?.id) }
                    )

                    TimerScreen(
                        state = state,
                        nowMs = nowMs,
                        strings = strings,
                        onSelectBake = viewModel::selectBake,
                        onAddBake = viewModel::addNewBake,
                        onRequestRemoveBake = { bake ->
                            if (bake.isInProgress()) {
                                bakeToRemove = bake
                            } else {
                                viewModel.removeBake(bake.id)
                            }
                        },
                        onFlourGramsSelected = viewModel::setFlourGrams,
                        onAdjustFlourGrams = viewModel::adjustFlourGrams,
                        onLoafCountSelected = viewModel::setLoafCount,
                        onSelectFlourMixPreset = viewModel::selectFlourMixPreset,
                        onAdjustFlourPct = viewModel::adjustFlourPct,
                        onAdjustSeedPct = viewModel::adjustSeedPct,
                        onAdjustHydrationPct = viewModel::adjustHydrationPct,
                        onAdjustAmbientTemp = viewModel::adjustAmbientTempC,
                        isDetectingTemp = isDetectingTemp,
                        onDetectAmbientTemp = {
                            viewModel.detectAmbientTemp(
                                onRequestLocationPermission = {
                                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                            )
                        },
                        onToggleIngredient = viewModel::toggleIngredient,
                        onProceedToBulk = viewModel::proceedToBulkFermentation,
                        onStartPause = {
                            viewModel.startOrPauseTimer(
                                onRequestReset = { showResetDialog = true }
                            )
                        },
                        onResetAutolyse = viewModel::resetAutolyseTimer,
                        onResetClick = {
                            if (state.status == TimerStatus.IDLE &&
                                state.bakeStage == BakeStage.PREPARATION &&
                                state.checkedIds.isEmpty()
                            ) {
                                viewModel.notifyAlreadyZero()
                            } else {
                                showResetDialog = true
                            }
                        },
                        onToggleStep = viewModel::toggleStepChecked,
                        onProceedToFirstShaping = viewModel::proceedToFirstShaping,
                        onProceedToSecondShaping = viewModel::proceedToSecondShaping,
                        onPutInFridge = viewModel::putInFridgeStartChronometer,
                        onBakeOneLoaf = viewModel::bakeOneLoafFromFridge,
                        onStartBaking = viewModel::startBaking,
                        onAdjustOvenPhaseMinutes = viewModel::adjustOvenPhaseMinutes,
                        onProceedToCooling = viewModel::proceedToCooling,
                        onFinishBake = viewModel::finishBake,
                        onUnmuteSound = viewModel::unmuteSound,
                        onUpdateBakeName = viewModel::updateActiveBakeName,
                        onPrepareCameraCapture = viewModel::prepareCameraCaptureForActiveBake,
                        onAttachPhotoFromUri = viewModel::attachLoafPhotoFromUri,
                        onClearPhoto = viewModel::clearLoafPhoto,
                        onSyncActiveBake = viewModel::syncActiveBake,
                        familyBakesState = familyBakesState,
                        familyActionBusy = familyActionBusy,
                        onPerformFamilyAction = viewModel::performFamilyAction,
                        onToggleShareWithFamily = viewModel::toggleActiveBakeShareWithFamily
                    )
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            containerColor = colors.surface,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = strings.resetModalTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text
                )
            },
            text = {
                Text(
                    text = strings.resetModalDesc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        viewModel.performReset()
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.alert,
                        contentColor = colors.onAlert
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(strings.confirmReset, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetDialog = false }) {
                    Text(
                        text = strings.cancelBtn,
                        color = colors.textMuted,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }

    val pendingRemove = bakeToRemove
    if (pendingRemove != null) {
        AlertDialog(
            onDismissRequest = { bakeToRemove = null },
            containerColor = colors.surface,
            shape = RoundedCornerShape(16.dp),
            title = {
                Text(
                    text = strings.removeBakeTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.text
                )
            },
            text = {
                Text(
                    text = strings.removeBakeDesc(pendingRemove.displayName(state.lang)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        bakeToRemove = null
                        viewModel.removeBake(pendingRemove.id)
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.alert,
                        contentColor = colors.onAlert
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(strings.removeBakeConfirm, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { bakeToRemove = null }) {
                    Text(
                        text = strings.cancelBtn,
                        color = colors.textMuted,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }
}
