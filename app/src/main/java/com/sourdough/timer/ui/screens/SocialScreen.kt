package com.sourdough.timer.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.sourdough.timer.data.AppLanguage
import com.sourdough.timer.data.AuthUserProfile
import com.sourdough.timer.data.BULK_FOLD_COUNT
import com.sourdough.timer.data.BakeStage
import com.sourdough.timer.data.FamilyBakeActionRequest
import com.sourdough.timer.data.FamilyInfo
import com.sourdough.timer.data.LeaderboardEntry
import com.sourdough.timer.data.OvenPhase
import com.sourdough.timer.data.PersistedBakeRecord
import com.sourdough.timer.data.SourdoughState
import com.sourdough.timer.data.TimeFormatting
import com.sourdough.timer.data.TimerStatus
import com.sourdough.timer.i18n.AppStrings
import com.sourdough.timer.ui.FamilyBakesUiState
import com.sourdough.timer.ui.InspectedUserStatsUiState
import com.sourdough.timer.ui.LeaderboardUiState
import com.sourdough.timer.ui.theme.SourdoughTheme
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SocialScreen(
    state: SourdoughState,
    nowMs: Long,
    strings: AppStrings,
    googleWebClientId: String,
    authBusy: Boolean,
    leaderboardPeriod: String,
    leaderboardState: LeaderboardUiState,
    inspectedUserStatsState: InspectedUserStatsUiState,
    familyBakesState: FamilyBakesUiState,
    familyActionBusy: Boolean,
    onBack: () -> Unit,
    onRefreshAll: () -> Unit,
    onLaunchGoogleSignIn: () -> Unit,
    onSignInDevMock: (displayName: String, email: String) -> Unit,
    onUpdateProfile: (displayName: String?, leaderboardOptIn: Boolean?) -> Unit,
    onSignOut: () -> Unit,
    onSelectLeaderboardPeriod: (String) -> Unit,
    onOpenUserStats: (String) -> Unit,
    onDismissUserStats: () -> Unit,
    onCreateFamily: (String) -> Unit,
    onJoinFamily: (String) -> Unit,
    onLeaveFamily: () -> Unit,
    onPerformFamilyAction: (bakeUuid: String, FamilyBakeActionRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    val dividerColor = colors.border.copy(alpha = 0.45f)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.extras.statsBackDesc,
                    tint = colors.textMuted,
                    modifier = Modifier.size(22.dp)
                )
            }

            Text(
                text = strings.v4.socialTitle,
                style = MaterialTheme.typography.titleLarge,
                color = colors.text,
                modifier = Modifier.align(Alignment.Center)
            )

            IconButton(
                onClick = onRefreshAll,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(40.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = strings.extras.statsRefreshDesc,
                    tint = colors.textMuted,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        HorizontalDivider(thickness = 1.dp, color = dividerColor)

        AccountSection(
            authUser = state.authUser,
            isSignedIn = state.isSignedIn,
            googleWebClientId = googleWebClientId,
            authBusy = authBusy,
            strings = strings,
            onLaunchGoogleSignIn = onLaunchGoogleSignIn,
            onSignInDevMock = onSignInDevMock,
            onUpdateProfile = onUpdateProfile,
            onSignOut = onSignOut
        )

        HorizontalDivider(thickness = 1.dp, color = dividerColor)

        if (state.isSignedIn) {
            FamilySection(
                family = state.familyState,
                familyBakesState = familyBakesState,
                familyActionBusy = familyActionBusy,
                nowMs = nowMs,
                lang = state.lang,
                strings = strings,
                onCreateFamily = onCreateFamily,
                onJoinFamily = onJoinFamily,
                onLeaveFamily = onLeaveFamily,
                onPerformFamilyAction = onPerformFamilyAction
            )
            HorizontalDivider(thickness = 1.dp, color = dividerColor)
        }

        LeaderboardSection(
            period = leaderboardPeriod,
            leaderboardState = leaderboardState,
            strings = strings,
            onSelectPeriod = onSelectLeaderboardPeriod,
            onSelectEntry = { entry -> onOpenUserStats(entry.userUuid) }
        )
    }

    if (inspectedUserStatsState !is InspectedUserStatsUiState.Idle) {
        InspectedUserStatsDialog(
            state = inspectedUserStatsState,
            lang = state.lang,
            strings = strings,
            onDismiss = onDismissUserStats
        )
    }
}

@Composable
private fun AccountSection(
    authUser: AuthUserProfile?,
    isSignedIn: Boolean,
    googleWebClientId: String,
    authBusy: Boolean,
    strings: AppStrings,
    onLaunchGoogleSignIn: () -> Unit,
    onSignInDevMock: (displayName: String, email: String) -> Unit,
    onUpdateProfile: (displayName: String?, leaderboardOptIn: Boolean?) -> Unit,
    onSignOut: () -> Unit
) {
    val colors = SourdoughTheme.colors
    var mockName by remember { mutableStateOf("") }
    var showDevMock by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AccountCircle,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = strings.v4.accountTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text
            )
        }

        if (!isSignedIn || authUser == null) {
            Text(
                text = strings.v4.accountGuestNote,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textMuted
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (googleWebClientId.isNotBlank()) {
                    Button(
                        onClick = onLaunchGoogleSignIn,
                        enabled = !authBusy,
                        shape = RoundedCornerShape(10.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = strings.v4.signInWithGoogleBtn,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Button(
                    onClick = { showDevMock = !showDevMock },
                    enabled = !authBusy,
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (googleWebClientId.isBlank()) colors.accentSoft else colors.surfaceWarm,
                        contentColor = if (googleWebClientId.isBlank()) colors.accent else colors.text
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = strings.v4.signInDevMockBtn,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (showDevMock) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = mockName,
                        onValueChange = { mockName = it },
                        singleLine = true,
                        label = { Text(strings.v4.displayNameLabel) },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = colors.surfaceWarm,
                            unfocusedContainerColor = colors.surfaceWarm,
                            focusedIndicatorColor = colors.accent,
                            unfocusedIndicatorColor = colors.border.copy(alpha = 0.6f),
                            focusedTextColor = colors.text,
                            unfocusedTextColor = colors.text
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSignInDevMock(mockName, "") },
                        enabled = !authBusy,
                        shape = RoundedCornerShape(10.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        )
                    ) {
                        Text(strings.btnStart, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            var editedName by remember(authUser.userUuid, authUser.displayName) {
                mutableStateOf(authUser.displayName)
            }
            Text(
                text = strings.v4.accountSignedInAs(authUser.displayName.ifBlank { authUser.email }),
                style = MaterialTheme.typography.titleSmall,
                color = colors.success
            )
            if (authUser.email.isNotBlank()) {
                Text(
                    text = authUser.email,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    singleLine = true,
                    label = { Text(strings.v4.displayNameLabel) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = colors.surfaceWarm,
                        unfocusedContainerColor = colors.surfaceWarm,
                        focusedIndicatorColor = colors.accent,
                        unfocusedIndicatorColor = colors.border.copy(alpha = 0.6f),
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onUpdateProfile(editedName, null) },
                    enabled = !authBusy && editedName.isNotBlank() && editedName != authUser.displayName,
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentSoft,
                        contentColor = colors.accent
                    )
                ) {
                    Text(strings.saveBtn, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = strings.v4.leaderboardOptInLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.text,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = authUser.leaderboardOptIn,
                    onCheckedChange = { optIn -> onUpdateProfile(null, optIn) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = colors.onAccent,
                        checkedTrackColor = colors.accent
                    )
                )
            }

            Button(
                onClick = onSignOut,
                enabled = !authBusy,
                shape = RoundedCornerShape(10.dp),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.surfaceWarm,
                    contentColor = colors.textMuted
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.v4.signOutBtn, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun FamilySection(
    family: FamilyInfo?,
    familyBakesState: FamilyBakesUiState,
    familyActionBusy: Boolean,
    nowMs: Long,
    lang: AppLanguage,
    strings: AppStrings,
    onCreateFamily: (String) -> Unit,
    onJoinFamily: (String) -> Unit,
    onLeaveFamily: () -> Unit,
    onPerformFamilyAction: (bakeUuid: String, FamilyBakeActionRequest) -> Unit
) {
    val colors = SourdoughTheme.colors
    var familyNameInput by remember { mutableStateOf("") }
    var inviteCodeInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Groups,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = strings.v4.familyTitle,
                style = MaterialTheme.typography.titleMedium,
                color = colors.text
            )
        }

        if (family == null) {
            Text(
                text = strings.v4.familyCreateTitle,
                style = MaterialTheme.typography.labelLarge,
                color = colors.text
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = familyNameInput,
                    onValueChange = { familyNameInput = it },
                    singleLine = true,
                    placeholder = { Text(strings.v4.familyNameHint, fontSize = 13.sp) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = colors.surfaceWarm,
                        unfocusedContainerColor = colors.surfaceWarm,
                        focusedIndicatorColor = colors.accent,
                        unfocusedIndicatorColor = colors.border.copy(alpha = 0.6f),
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onCreateFamily(familyNameInput) },
                    enabled = !familyActionBusy,
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    )
                ) {
                    Text(strings.v4.familyCreateBtn, fontWeight = FontWeight.Bold)
                }
            }

            HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.35f))

            Text(
                text = strings.v4.familyJoinTitle,
                style = MaterialTheme.typography.labelLarge,
                color = colors.text
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextField(
                    value = inviteCodeInput,
                    onValueChange = { inviteCodeInput = it.uppercase() },
                    singleLine = true,
                    placeholder = { Text(strings.v4.familyInviteCodeHint, fontSize = 13.sp) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = colors.surfaceWarm,
                        unfocusedContainerColor = colors.surfaceWarm,
                        focusedIndicatorColor = colors.accent,
                        unfocusedIndicatorColor = colors.border.copy(alpha = 0.6f),
                        focusedTextColor = colors.text,
                        unfocusedTextColor = colors.text
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { onJoinFamily(inviteCodeInput) },
                    enabled = !familyActionBusy && inviteCodeInput.isNotBlank(),
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentSoft,
                        contentColor = colors.accent
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GroupAdd,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.v4.familyJoinBtn, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = family.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text
                    )
                    Text(
                        text = strings.v4.familyInviteCodeLabel(family.inviteCode),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        ),
                        color = colors.accent
                    )
                }
                TextButton(
                    onClick = onLeaveFamily,
                    enabled = !familyActionBusy
                ) {
                    Text(
                        text = strings.v4.familyLeaveBtn,
                        color = colors.alert,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp
                    )
                }
            }

            if (family.members.isNotEmpty()) {
                Text(
                    text = "${strings.v4.familyMembersLabel}: ${family.members.joinToString(", ") { it.displayName.ifBlank { it.userUuid.take(6) } }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }

            FamilyActiveBakesSection(
                familyBakesState = familyBakesState,
                familyActionBusy = familyActionBusy,
                nowMs = nowMs,
                lang = lang,
                strings = strings,
                onPerformFamilyAction = onPerformFamilyAction
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FamilyActiveBakesSection(
    familyBakesState: FamilyBakesUiState,
    familyActionBusy: Boolean,
    nowMs: Long,
    lang: AppLanguage,
    strings: AppStrings,
    onPerformFamilyAction: (bakeUuid: String, FamilyBakeActionRequest) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = SourdoughTheme.colors
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = strings.v4.familyActiveBakesTitle,
            style = MaterialTheme.typography.titleSmall,
            color = colors.text
        )

        when (familyBakesState) {
            FamilyBakesUiState.Idle, FamilyBakesUiState.Loading -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        color = colors.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = strings.extras.statsLoading,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
            }
            is FamilyBakesUiState.Error -> {
                Text(
                    text = familyBakesState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.alert
                )
            }
            is FamilyBakesUiState.Loaded -> {
                val activeBakes = familyBakesState.data.bakes.filter { rec ->
                    val stage = BakeStage.fromCode(rec.bakeStage)
                    val status = TimerStatus.fromCode(rec.timerStatus)
                    !(stage == BakeStage.COMPLETED && status == TimerStatus.FINISHED)
                }
                if (activeBakes.isEmpty()) {
                    Text(
                        text = strings.v4.familyNoActiveBakes,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                } else {
                    activeBakes.forEachIndexed { idx, rec ->
                        FamilyRemoteBakeItem(
                            rec = rec,
                            busy = familyActionBusy,
                            nowMs = nowMs,
                            lang = lang,
                            strings = strings,
                            onAction = { req -> onPerformFamilyAction(rec.bakeUuid, req) }
                        )
                        if (idx < activeBakes.lastIndex) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = colors.border.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FamilyRemoteBakeItem(
    rec: PersistedBakeRecord,
    busy: Boolean,
    nowMs: Long,
    lang: AppLanguage,
    strings: AppStrings,
    onAction: (FamilyBakeActionRequest) -> Unit
) {
    val colors = SourdoughTheme.colors
    val stage = BakeStage.fromCode(rec.bakeStage)
    val status = TimerStatus.fromCode(rec.timerStatus)
    val stageLabel = when (stage) {
        BakeStage.PREPARATION -> strings.stagePrepShort
        BakeStage.BULK_FERMENTATION -> strings.stageBulkShort
        BakeStage.FIRST_SHAPING -> strings.stageShape1Short
        BakeStage.COLD_PROOF -> strings.stageFridgeShort
        BakeStage.BAKING -> strings.stageBakeShort
        BakeStage.COMPLETED -> strings.stageCoolShort
    }

    val liveTimeText = when (stage) {
        BakeStage.COLD_PROOF -> {
            val start = rec.fridgeStartMs ?: rec.stageStartMs
            if (start != null && status == TimerStatus.RUNNING) {
                TimeFormatting.formatHMS((nowMs - start).coerceAtLeast(0L))
            } else {
                strings.secondShapingTitle
            }
        }
        else -> when (status) {
            TimerStatus.RUNNING -> {
                val start = rec.stageStartMs
                if (start != null) TimeFormatting.formatHMS((nowMs - start).coerceAtLeast(0L)) else strings.statusRunning
            }
            TimerStatus.PAUSED -> "${strings.statusPaused} (${TimeFormatting.formatHMS(rec.pausedElapsedMs)})"
            TimerStatus.FINISHED -> strings.badgeDone
            TimerStatus.IDLE -> strings.statusIdle
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rec.breadCooked,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$stageLabel • ${rec.flourGrams}g • ${rec.loafCount}× • $liveTimeText",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.accent
                )
                if (rec.lastUpdatedByName.isNotBlank()) {
                    Text(
                        text = strings.v4.familyUpdatedBy(rec.lastUpdatedByName),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                }
            }

            Surface(shape = CircleShape, color = colors.surfaceWarm) {
                Text(
                    text = "v${rec.version}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    color = colors.textMuted,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        // Quick shared actions: stretch-and-folds, timer start/pause/resume, oven adjustments
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (stage != BakeStage.COLD_PROOF) {
                val cmd = when (status) {
                    TimerStatus.IDLE -> "start"
                    TimerStatus.RUNNING -> "pause"
                    TimerStatus.PAUSED -> "resume"
                    TimerStatus.FINISHED -> null
                }
                if (cmd != null) {
                    Button(
                        onClick = {
                            onAction(
                                FamilyBakeActionRequest(
                                    action = "timer_control",
                                    expectedVersion = rec.version,
                                    command = cmd
                                )
                            )
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(8.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accentSoft,
                            contentColor = colors.accent
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(
                            imageVector = if (cmd == "pause") Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when (cmd) {
                                "start" -> strings.btnStart
                                "pause" -> strings.btnPause
                                else -> strings.btnResume
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else if (rec.fridgeStartMs == null) {
                Button(
                    onClick = {
                        onAction(
                            FamilyBakeActionRequest(
                                action = "timer_control",
                                expectedVersion = rec.version,
                                command = "start"
                            )
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(8.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accentSoft,
                        contentColor = colors.accent
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(strings.putInFridgeBtn, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (stage == BakeStage.BULK_FERMENTATION) {
                for (stepId in 1..BULK_FOLD_COUNT) {
                    val checked = stepId in rec.checkedSteps
                    Button(
                        onClick = {
                            onAction(
                                FamilyBakeActionRequest(
                                    action = "toggle_fold",
                                    expectedVersion = rec.version,
                                    stepId = stepId,
                                    checked = !checked
                                )
                            )
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(8.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (checked) colors.successSoft else colors.surfaceWarm,
                            contentColor = if (checked) colors.success else colors.text
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text("F$stepId", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (stage == BakeStage.COLD_PROOF && rec.loafCount > 1) {
                Button(
                    onClick = {
                        onAction(
                            FamilyBakeActionRequest(
                                action = "split_loaf",
                                expectedVersion = rec.version
                            )
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(8.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceWarm,
                        contentColor = colors.text
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(strings.extras.bakeOneLoafBtn(rec.loafCount - 1), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (stage == BakeStage.BAKING) {
                val activePhase = OvenPhase.fromCode(rec.ovenPhase)
                for (delta in listOf(-1, 1)) {
                    Button(
                        onClick = {
                            onAction(
                                FamilyBakeActionRequest(
                                    action = "adjust_oven_phase",
                                    expectedVersion = rec.version,
                                    phase = activePhase.code,
                                    deltaMinutes = delta
                                )
                            )
                        },
                        enabled = !busy,
                        shape = RoundedCornerShape(8.dp),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceWarm,
                            contentColor = colors.text
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(if (delta > 0) "+1m" else "-1m", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            val nextStageCode = when (stage) {
                BakeStage.PREPARATION -> BakeStage.BULK_FERMENTATION.code
                BakeStage.BULK_FERMENTATION -> BakeStage.FIRST_SHAPING.code
                BakeStage.FIRST_SHAPING -> BakeStage.COLD_PROOF.code
                BakeStage.COLD_PROOF -> BakeStage.BAKING.code
                BakeStage.BAKING -> BakeStage.COMPLETED.code
                BakeStage.COMPLETED -> null
            }
            if (nextStageCode != null) {
                Button(
                    onClick = {
                        onAction(
                            FamilyBakeActionRequest(
                                action = "advance_stage",
                                expectedVersion = rec.version,
                                targetStage = nextStageCode
                            )
                        )
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(8.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.surfaceWarm,
                        contentColor = colors.text
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = when (stage) {
                            BakeStage.PREPARATION -> strings.proceedToBulkBtn
                            BakeStage.BULK_FERMENTATION -> strings.proceedFirstShapingBtn
                            BakeStage.FIRST_SHAPING -> strings.proceedSecondShapingBtn
                            BakeStage.COLD_PROOF -> strings.startBakingBtn
                            BakeStage.BAKING -> strings.moveToCoolingBtn
                            BakeStage.COMPLETED -> ""
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun LeaderboardSection(
    period: String,
    leaderboardState: LeaderboardUiState,
    strings: AppStrings,
    onSelectPeriod: (String) -> Unit,
    onSelectEntry: (LeaderboardEntry) -> Unit
) {
    val colors = SourdoughTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = strings.v4.leaderboardTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.text
                )
            }

            if (leaderboardState is LeaderboardUiState.Loaded && leaderboardState.data.myRank != null) {
                Surface(shape = CircleShape, color = colors.accentSoft) {
                    Text(
                        text = strings.v4.leaderboardMyRank(leaderboardState.data.myRank),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.accent,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val periods = listOf(
                "all" to strings.v4.leaderboardPeriodAll,
                "30d" to strings.v4.leaderboardPeriod30d,
                "7d" to strings.v4.leaderboardPeriod7d
            )
            periods.forEach { (code, label) ->
                val selected = period == code
                Button(
                    onClick = { onSelectPeriod(code) },
                    shape = RoundedCornerShape(10.dp),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selected) colors.accent else colors.surfaceWarm,
                        contentColor = if (selected) colors.onAccent else colors.text
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        when (leaderboardState) {
            LeaderboardUiState.Idle, LeaderboardUiState.Loading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(
                        color = colors.accent,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            is LeaderboardUiState.Error -> {
                Text(
                    text = leaderboardState.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.alert
                )
            }
            is LeaderboardUiState.Loaded -> {
                val entries = leaderboardState.data.entries
                if (entries.isEmpty()) {
                    Text(
                        text = strings.v4.leaderboardEmpty,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textMuted
                    )
                } else {
                    entries.forEachIndexed { idx, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectEntry(entry) }
                                .padding(horizontal = 6.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(if (entry.rank <= 3) colors.accentSoft else colors.surfaceWarm),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "#${entry.rank}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (entry.rank <= 3) colors.accent else colors.textMuted
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.displayName.ifBlank { entry.userUuid.take(8) },
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.text,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val streakText = if (entry.currentWeeklyStreak > 0) {
                                    " • ${entry.currentWeeklyStreak}w"
                                } else {
                                    ""
                                }
                                Text(
                                    text = "${entry.totalBatches} ${strings.v4.statsBatchesLabel.lowercase()} • ${String.format(Locale.US, "%.0f", entry.avgHydrationPct)}%$streakText",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = colors.textMuted
                                )
                            }

                            Text(
                                text = "${entry.totalLoaves} ${strings.v4.leaderboardLoavesUnit}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = colors.accent
                            )
                        }
                        if (idx < entries.lastIndex) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = colors.border.copy(alpha = 0.45f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectedUserStatsDialog(
    state: InspectedUserStatsUiState,
    lang: AppLanguage,
    strings: AppStrings,
    onDismiss: () -> Unit
) {
    val colors = SourdoughTheme.colors
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val headerTitle = when (state) {
                        is InspectedUserStatsUiState.Loaded ->
                            state.data.user.displayName.ifBlank { strings.v4.viewBakerStatsTitle }
                        else -> strings.v4.viewBakerStatsTitle
                    }
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.text,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.closeBtn,
                            tint = colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = colors.border.copy(alpha = 0.45f))

                when (state) {
                    InspectedUserStatsUiState.Idle -> Unit
                    InspectedUserStatsUiState.Loading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = colors.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    is InspectedUserStatsUiState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.isPrivate) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = if (state.isPrivate) strings.v4.bakerStatsPrivate else state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.isPrivate) colors.textMuted else colors.alert,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    is InspectedUserStatsUiState.Loaded -> {
                        StatsContentSections(
                            stats = state.data.stats,
                            lang = lang,
                            strings = strings,
                            onViewPhoto = null
                        )
                    }
                }
            }
        }
    }
}
