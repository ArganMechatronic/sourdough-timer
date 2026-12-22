package com.sourdough.timer.ui

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sourdough.timer.data.AppTab
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.data.resolveAlarmTarget
import com.sourdough.timer.i18n.Strings
import com.sourdough.timer.ui.components.ActiveAlertBanner
import com.sourdough.timer.ui.components.AppHeader
import com.sourdough.timer.ui.components.SegmentedTabs
import com.sourdough.timer.ui.screens.RecipeScreen
import com.sourdough.timer.ui.screens.TimerScreen
import com.sourdough.timer.ui.theme.DarkSourdoughColors
import com.sourdough.timer.ui.theme.LightSourdoughColors
import com.sourdough.timer.ui.theme.SourdoughTheme
import com.sourdough.timer.ui.theme.SourdoughTimerTheme
import com.sourdough.timer.ui.theme.isDarkTheme

class MainActivity : ComponentActivity() {

    private val viewModel: SourdoughViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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

            SourdoughTimerTheme(themeMode = state.themeMode) {
                SourdoughAppRoot(
                    state = state,
                    viewModel = viewModel
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPermissionStatus()
    }
}

@Composable
private fun SourdoughAppRoot(
    state: SourdoughState,
    viewModel: SourdoughViewModel
) {
    val colors = SourdoughTheme.colors
    val nowMs by viewModel.nowMs.collectAsStateWithLifecycle()
    val canPostNotifications by viewModel.canPostNotifications.collectAsStateWithLifecycle()

    val strings = Strings.forLang(state.lang)
    val snackbarHostState = remember { SnackbarHostState() }
    var showResetDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.onNotificationPermissionResult(granted)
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AppHeader(
                    strings = strings,
                    lang = state.lang,
                    themeMode = state.themeMode,
                    muted = state.muted,
                    feedReminderEnabled = state.feedReminderEnabled,
                    feedReminderHour = state.feedReminderHour,
                    feedReminderMinute = state.feedReminderMinute,
                    onLanguageSelected = viewModel::setLanguage,
                    onCycleThemeMode = viewModel::cycleThemeMode,
                    onToggleMute = viewModel::toggleMute,
                    onUpdateFeedReminder = viewModel::updateFeedReminder
                )

                SegmentedTabs(
                    strings = strings,
                    activeTab = state.activeTab,
                    onTabSelected = viewModel::setActiveTab
                )

                val activeTarget = state.activeAlertId?.let { resolveAlarmTarget(it, state) }
                ActiveAlertBanner(
                    activeTarget = activeTarget,
                    baseStartTs = state.effectiveStartTimestamp(nowMs),
                    lang = state.lang,
                    strings = strings,
                    onAcknowledge = viewModel::acknowledgeActiveAlert,
                    onSilence = viewModel::silenceActiveAlert
                )

                when (state.activeTab) {
                    AppTab.RECIPE -> {
                        RecipeScreen(
                            state = state,
                            strings = strings,
                            onFlourGramsSelected = viewModel::setFlourGrams,
                            onAdjustFlourGrams = viewModel::adjustFlourGrams,
                            onLoafCountSelected = viewModel::setLoafCount,
                            onToggleIngredient = viewModel::toggleIngredient,
                            onJumpToTimer = { viewModel.setActiveTab(AppTab.TIMER) }
                        )
                    }
                    AppTab.TIMER -> {
                        TimerScreen(
                            state = state,
                            nowMs = nowMs,
                            strings = strings,
                            onStartPause = {
                                viewModel.startOrPauseTimer(
                                    onRequestReset = { showResetDialog = true }
                                )
                            },
                            onResetClick = {
                                if (state.status == TimerStatus.IDLE &&
                                    state.bakeStage == BakeStage.BULK_FERMENTATION &&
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
                            onStartBaking = viewModel::startBaking,
                            onStartNextOvenPhase = viewModel::startNextOvenPhase,
                            onFinishBake = viewModel::finishBake
                        )
                    }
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
}
