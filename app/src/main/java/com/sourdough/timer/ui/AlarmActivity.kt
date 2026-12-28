package com.sourdough.timer.ui

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.sourdough.timer.SourdoughApp
import com.sourdough.timer.alarm.AlarmPlaybackService
import com.sourdough.timer.alarm.AlarmScheduler
import com.sourdough.timer.alarm.NotificationHelper
import com.sourdough.timer.data.BakeAlarmTarget
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.resolveAlarmTarget
import com.sourdough.timer.i18n.Strings
import com.sourdough.timer.ui.theme.SourdoughTheme
import com.sourdough.timer.ui.theme.SourdoughTimerTheme
import kotlinx.coroutines.launch

class AlarmActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableLockScreenDisplay()

        val app = application as SourdoughApp
        val initialStepId = intent.getIntExtra(NotificationHelper.EXTRA_STEP_ID, -1)
        val bakeIdExtra = intent.getStringExtra(NotificationHelper.EXTRA_BAKE_ID)
        val bakeNameExtra = intent.getStringExtra(NotificationHelper.EXTRA_BAKE_NAME)
        val scheduledAtMs = intent.getLongExtra(
            NotificationHelper.EXTRA_SCHEDULED_AT,
            System.currentTimeMillis()
        )

        setContent {
            val state by app.dataStore.stateFlow.collectAsState(initial = SourdoughState())

            SourdoughTimerTheme(themeMode = state.themeMode) {
                val colors = SourdoughTheme.colors
                val strings = Strings.forLang(state.lang)
                val targetBake = state.findBake(bakeIdExtra) ?: state.activeBake
                val targetId = targetBake.activeAlertId ?: initialStepId
                val target = resolveAlarmTarget(targetId, targetBake)

                val displayBakeName = bakeNameExtra?.takeIf { it.isNotBlank() }
                    ?: if (state.safeBakes.size > 1) targetBake.displayName(state.lang) else null
                val rawTitle = target?.alertTitle(state.lang, strings) ?: strings.appTitle
                val title = if (displayBakeName != null) "$displayBakeName\n$rawTitle" else rawTitle
                val subtitle = target?.alertSubtitle(scheduledAtMs, state.lang, strings)
                    ?: strings.notificationBody

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.alert)
                        .safeDrawingPadding()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(92.dp)
                                .clip(CircleShape)
                                .background(colors.onAlert.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = colors.onAlert,
                                modifier = Modifier.size(48.dp)
                            )
                        }

                        Text(
                            text = title,
                            color = colors.onAlert,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            lineHeight = 34.sp
                        )

                        Text(
                            text = subtitle,
                            color = colors.onAlert.copy(alpha = 0.92f),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = { handleAcknowledge(app, targetBake.id, targetBake.slot, targetId) },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = colors.alert
                            ),
                            contentPadding = PaddingValues(vertical = 18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.ackBtn,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Button(
                            onClick = { handleSilence(app, targetBake.id) },
                            shape = RoundedCornerShape(16.dp),
                            elevation = ButtonDefaults.buttonElevation(
                                defaultElevation = 0.dp,
                                pressedElevation = 0.dp
                            ),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.onAlert.copy(alpha = 0.2f),
                                contentColor = colors.onAlert
                            ),
                            contentPadding = PaddingValues(vertical = 16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.silenceBtn,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    private fun handleAcknowledge(app: SourdoughApp, bakeId: String, slot: Int, stepId: Int) {
        AlarmPlaybackService.stop(applicationContext)
        if (stepId == BakeAlarmTarget.TARGET_ID_OVEN_UPSIDE_DOWN ||
            stepId == BakeAlarmTarget.TARGET_ID_OVEN_OVERTIME
        ) {
            AlarmScheduler.cancelOvenOvertimeAlarm(applicationContext, slot)
        }
        lifecycleScope.launch {
            app.dataStore.updateState { s ->
                s.updateBake(bakeId) { b ->
                    val newChecked = if (stepId > 0) b.checkedIds + stepId else b.checkedIds
                    b.copy(
                        checkedIds = newChecked,
                        activeAlertId = null
                    )
                }
            }
            finish()
        }
    }

    private fun handleSilence(app: SourdoughApp, bakeId: String) {
        AlarmPlaybackService.stop(applicationContext)
        lifecycleScope.launch {
            app.dataStore.updateState { s ->
                s.updateBake(bakeId) { b -> b.copy(activeAlertId = null) }
            }
            finish()
        }
    }

    private fun enableLockScreenDisplay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            keyguardManager.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
