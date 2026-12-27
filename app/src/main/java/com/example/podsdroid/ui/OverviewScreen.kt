package com.example.podsdroid.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.example.podsdroid.AapConnectionState
import com.example.podsdroid.AirPodsFormFactor
import com.example.podsdroid.NoiseMode
import com.example.podsdroid.PodsStatus
import com.example.podsdroid.PodsUiState
import com.example.podsdroid.R
import com.example.podsdroid.ScanState

private enum class InspectedPart { LEFT, RIGHT, CASE }

@Composable
fun OverviewScreen(
    state: PodsUiState,
    onRescan: () -> Unit,
    onConnectControl: () -> Unit,
    onSelectNoiseMode: (NoiseMode) -> Unit,
    onSetVolumePercent: (Int) -> Unit,
    onEnableOneBudAnc: () -> Unit,
    onEnableDemo: () -> Unit,
    onOpenControls: () -> Unit,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val haptics = LocalHapticFeedback.current
    val status = state.status
    val connState = state.control.connectionState
    val isConnected = connState is AapConnectionState.Connected
    var inspectedPart by remember { mutableStateOf<InspectedPart?>(null) }

    val realDeviceName = when (connState) {
        is AapConnectionState.Connected -> connState.deviceName
        else -> state.selectedDevice?.name
    }

    val modes = if (!state.capabilities.supportsNoiseControl) {
        emptyList()
    } else if (state.capabilities.supportsAdaptiveAudio) {
        NoiseMode.entries
    } else {
        NoiseMode.entries.filter { it != NoiseMode.ADAPTIVE }
    }
    val allowedModes = modes.filter {
        !(state.isOnePodAncLocked && (it == NoiseMode.ANC || it == NoiseMode.ADAPTIVE))
    }
    val isAtLastAllowedMode = isConnected &&
        allowedModes.isNotEmpty() &&
        allowedModes.indexOf(state.activeNoiseMode) >= allowedModes.lastIndex

    fun stepNoiseModeForward() {
        if (!isConnected || allowedModes.isEmpty()) return
        val curIdx = allowedModes.indexOf(state.activeNoiseMode)
        if (curIdx >= allowedModes.lastIndex) {
            // Stop after the last available mode (Adaptive) instead of wrapping back to Off.
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            return
        }
        val next = allowedModes[curIdx + 1]
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onSelectNoiseMode(next)
    }

    val eyebrowText = when {
        status == null && state.scanState is ScanState.Error -> state.scanState.message
        status == null && isConnected -> "Control channel connected"
        status == null -> "Wireless Earbuds"
        status.isDemo -> "AirPods Pro 2 • Demo preview"
        else -> {
            val modelLabel = status.model.displayName.takeIf { status.model.code >= 0 } ?: "Wireless Earbuds"
            val ageSec = ((state.nowMs - status.lastSeenMs).coerceAtLeast(0L) / 1000L)
            val freshness = when {
                ageSec <= 2 -> "Live"
                ageSec < 60 -> "${ageSec}s ago"
                else -> "${ageSec / 60}m ago"
            }
            "$modelLabel • $freshness"
        }
    }

    val headlineRaw = when {
        status?.isDemo == true -> "AirPods Pro 2"
        !realDeviceName.isNullOrBlank() -> realDeviceName
        status != null -> status.model.displayName
        else -> "Nearby AirPods"
    }

    val primaryBattery = when {
        status == null -> null
        status.leftInEar && status.leftLive && status.left != null &&
            !(status.rightInEar && status.rightLive && status.right != null) -> status.left
        status.rightInEar && status.rightLive && status.right != null &&
            !(status.leftInEar && status.leftLive && status.left != null) -> status.right
        else -> listOfNotNull(
            status.left?.takeIf { status.leftLive },
            status.right?.takeIf { status.rightLive },
        ).takeIf { it.isNotEmpty() }?.average()?.toInt()
            ?: status.lowestPodBattery
            ?: status.case
    }
    val primarySuffix = when {
        status == null && state.scanState is ScanState.Scanning -> "SCAN"
        status == null -> "IDLE"
        status.isDemo -> "DEMO"
        status.leftCharging || status.rightCharging -> "CHG"
        status.isExactFromAap -> "LIVE"
        state.isStatusStale -> "LAST"
        else -> "BLE"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
    ) {
        // 1. Floating hero stage with breathing AirPods Pro render & mode-reactive ambient glow
        HeroShowcaseStage(
            isDark = isDark,
            isScanning = status == null && state.scanState is ScanState.Scanning,
            status = status,
            isConnected = isConnected,
            activeMode = state.activeNoiseMode,
            isSpeakingDucked = state.control.isSpeakingDucked,
            isStale = state.isStatusStale,
        )

        // 2. Editorial typography + animated battery readout + spring circular action button
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
        ) {
            Text(
                text = eyebrowText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(4.dp))

            SplitWeightHeadline(
                text = headlineRaw,
                color = MaterialTheme.colorScheme.onBackground,
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AnimatedContent(
                        targetState = primaryBattery?.let { "$it%" } ?: "—",
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically { it / 4 }) togetherWith
                                (fadeOut(tween(140)) + slideOutVertically { -it / 4 })
                        },
                        label = "primaryBattery",
                    ) { value ->
                        Text(
                            text = value,
                            fontSize = 36.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-1).sp,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        text = primarySuffix,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }

                CircularHeroActionButton(
                    isConnected = isConnected,
                    isConnecting = connState is AapConnectionState.Connecting,
                    activeMode = state.activeNoiseMode,
                    isDark = isDark,
                    onClick = {
                        when {
                            isConnected && state.capabilities.supportsNoiseControl -> stepNoiseModeForward()
                            status == null && state.selectedDevice == null -> {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onRescan()
                            }
                            !isConnected -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onConnectControl()
                            }
                            else -> onOpenControls()
                        }
                    },
                )
            }

            // Live pulsing Conversation Awareness speech ducking indicator
            AnimatedVisibility(
                visible = state.control.isSpeakingDucked,
                enter = fadeIn() + slideInVertically { -it / 2 },
                exit = fadeOut() + slideOutVertically { -it / 2 },
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PodsColors.Amber.copy(alpha = if (isDark) 0.22f else 0.16f),
                    modifier = Modifier.padding(top = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(PodsColors.Amber),
                        )
                        val restoreLabel = state.control.volumeBeforeDuckPercent?.let { " → restoring $it%" } ?: ""
                        Text(
                            text = "Speaking • Vol ${state.control.mediaVolumePercent}%$restoreLabel",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isDark) Color(0xFFFCD34D) else Color(0xFFB45309),
                        )
                    }
                }
            }

            // Interactive sleek pill volume slider (supports drag & tap-to-jump)
            Spacer(Modifier.height(14.dp))
            InteractiveVolumeSlider(
                percent = state.control.mediaVolumePercent,
                isDucked = state.control.isSpeakingDucked,
                isDark = isDark,
                onPercentChange = onSetVolumePercent,
            )

            if (status == null && !isConnected) {
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onRescan()
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    ) {
                        Text("Rescan")
                    }
                    FilledTonalButton(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onEnableDemo()
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Text("Try demo")
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // 3. Interactive 2x2 Bento tiles (tap any tile for live detail sheet!)
        if (status != null) {
            BentoBatteryGrid(
                status = status,
                lowThreshold = state.settings.lowBatteryThreshold,
                isDark = isDark,
                activeMode = state.activeNoiseMode,
                isConnected = isConnected,
                supportsNoiseControl = state.capabilities.supportsNoiseControl,
                isAtLastAllowedMode = isAtLastAllowedMode,
                hasAllowedModes = allowedModes.isNotEmpty(),
                onStepModeForward = ::stepNoiseModeForward,
                onOpenControls = onOpenControls,
                onInspect = { part ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    inspectedPart = part
                },
            )
            Spacer(Modifier.height(14.dp))
        }

        // 4. Tactile inline Listening Mode selector
        if (state.capabilities.supportsNoiseControl && isConnected) {
            InlineNoiseModeStrip(
                modes = modes,
                activeMode = state.activeNoiseMode,
                onePodAncLocked = state.isOnePodAncLocked,
                isDark = isDark,
                onSelectMode = { mode ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectNoiseMode(mode)
                },
                onEnableOneBudAnc = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onEnableOneBudAnc()
                },
                onOpenControls = onOpenControls,
            )
        } else if (connState is AapConnectionState.Failed) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = connState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenControls)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }

    // Interactive Pod / Case Detail Sheet
    val part = inspectedPart
    if (part != null && status != null) {
        ComponentDetailSheet(
            part = part,
            status = status,
            isDark = isDark,
            lowThreshold = state.settings.lowBatteryThreshold,
            isSinglePodInEar = state.isSinglePodInEar,
            supportsOneBudAnc = state.capabilities.supportsOneBudAnc,
            oneBudAncEnabled = state.control.oneBudAnc == true,
            onToggleOneBudAnc = {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onEnableOneBudAnc()
            },
            onDismiss = { inspectedPart = null },
        )
    }
}

@Composable
private fun HeroShowcaseStage(
    isDark: Boolean,
    isScanning: Boolean,
    status: PodsStatus?,
    isConnected: Boolean,
    activeMode: NoiseMode?,
    isSpeakingDucked: Boolean,
    isStale: Boolean,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val bgColor = MaterialTheme.colorScheme.background
    val targetGlow = when {
        isSpeakingDucked -> PodsColors.Amber
        isConnected && activeMode != null -> when (activeMode) {
            NoiseMode.OFF -> if (isDark) PodsColors.GlowDark else PodsColors.GlowLight
            NoiseMode.ANC -> if (isDark) Color(0xFF4F8DFF) else Color(0xFF6366F1)
            NoiseMode.TRANSPARENCY -> PodsColors.Amber
            NoiseMode.ADAPTIVE -> PodsColors.Teal
        }
        else -> if (isDark) PodsColors.GlowDark else PodsColors.GlowLight
    }
    val glowColor by animateColorAsState(targetGlow, animationSpec = tween(480), label = "heroGlowColor")

    // Interactive 3D tilt parallax (drag finger over the headphones!)
    var tiltX by remember { mutableStateOf(0f) }
    var tiltY by remember { mutableStateOf(0f) }
    val animTiltX by animateFloatAsState(
        targetValue = tiltX,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "tiltX",
    )
    val animTiltY by animateFloatAsState(
        targetValue = tiltY,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "tiltY",
    )

    // Interactive tap acoustic wave burst
    val tapPulse = remember { Animatable(1f) }
    val tapScale = remember { Animatable(1f) }

    val infinite = rememberInfiniteTransition(label = "heroMotion")
    val glowAlpha by infinite.animateFloat(
        initialValue = if (isDark) 0.16f else 0.13f,
        targetValue = when {
            isSpeakingDucked -> 0.36f
            isScanning -> if (isDark) 0.30f else 0.24f
            else -> if (isDark) 0.24f else 0.19f
        },
        animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glowAlpha",
    )
    val floatY by infinite.animateFloat(
        initialValue = -5f,
        targetValue = 5f,
        animationSpec = infiniteRepeatable(tween(3000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "floatY",
    )
    // Continuous mode-aware acoustic wave phase (inward for ANC, outward for Transparency, smooth for Adaptive)
    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "wavePhase",
    )

    val badgeText = when {
        status?.isDemo == true -> "Demo"
        isSpeakingDucked -> "Speaking"
        status?.isExactFromAap == true && (status.left != null || status.right != null || status.case != null) -> "AAP 1%"
        isConnected -> "Connected"
        isStale -> "Last seen"
        status != null && status.rssi != 0 -> "${status.rssi} dBm"
        else -> null
    }
    val badgeColor = when {
        status?.isDemo == true || isSpeakingDucked -> PodsColors.Amber
        status?.isExactFromAap == true || isConnected -> if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark
        isStale -> PodsColors.Slate
        else -> MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(278.dp)
            .pointerInput(Unit) {
                detectTapGestures {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        launch {
                            tapPulse.snapTo(0f)
                            tapPulse.animateTo(1f, animationSpec = tween(750, easing = FastOutSlowInEasing))
                        }
                        launch {
                            tapScale.animateTo(0.95f, animationSpec = tween(90))
                            tapScale.animateTo(1f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium))
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = { tiltX = 0f; tiltY = 0f },
                    onDragCancel = { tiltX = 0f; tiltY = 0f },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        tiltY = (tiltY + dragAmount.x * 0.08f).coerceIn(-12f, 12f)
                        tiltX = (tiltX - dragAmount.y * 0.08f).coerceIn(-10f, 10f)
                    },
                )
            },
    ) {
        // Subtle background radial halo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.50f + animTiltY * 3.5f
            val cy = size.height * 0.56f - animTiltX * 2.5f
            val maxR = size.width * 0.50f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(cx, cy + 16f),
                    radius = maxR * 1.12f,
                ),
                center = Offset(cx, cy + 16f),
                radius = maxR * 1.12f,
            )
        }

        // Model-aware hero hardware with 3D perspective tilt + gentle float
        val heroModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                translationY = floatY
                translationX = animTiltY * 1.6f
                rotationY = animTiltY
                rotationX = animTiltX
                scaleX = tapScale.value
                scaleY = tapScale.value
                cameraDistance = 12f * density
            }

        if (status?.model?.formFactor == AirPodsFormFactor.MAX) {
            Box(modifier = heroModifier, contentAlignment = Alignment.Center) {
                AirPodGlyph(
                    isLeft = true,
                    formFactor = AirPodsFormFactor.MAX,
                    tint = if (isDark) Color(0xFFE2E8F0) else Color(0xFF1E293B),
                    modifier = Modifier.size(168.dp),
                )
            }
        } else {
            Image(
                painter = painterResource(
                    id = if (isDark) R.drawable.airpods_hero_dark else R.drawable.airpods_hero_light,
                ),
                contentDescription = "AirPods Pro",
                contentScale = ContentScale.Crop,
                modifier = heroModifier,
            )
        }

        // Visible translucent acoustic wave rings & tap ripple radiating around the AirPods
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.50f + animTiltY * 3.5f
            val cy = size.height * 0.54f - animTiltX * 2.5f + floatY
            val maxR = size.width * 0.48f

            if (isConnected || isScanning || isSpeakingDucked) {
                val inward = activeMode == NoiseMode.ANC && !isSpeakingDucked
                val waveCount = if (isSpeakingDucked) 3 else 2
                for (i in 0 until waveCount) {
                    val raw = (wavePhase + i.toFloat() / waveCount) % 1f
                    val progress = if (inward) 1f - raw else raw
                    val r = maxR * (0.34f + progress * 0.60f)
                    val fade = (1f - raw) * raw * 4f * (if (isSpeakingDucked) 0.34f else if (isDark) 0.22f else 0.16f)
                    drawCircle(
                        color = glowColor.copy(alpha = fade),
                        radius = r,
                        center = Offset(cx, cy),
                        style = Stroke(width = if (isSpeakingDucked) 4f else 2.5f),
                    )
                }
            }

            val p = tapPulse.value
            if (p < 0.99f) {
                drawCircle(
                    color = glowColor.copy(alpha = (1f - p) * 0.55f),
                    radius = maxR * (0.20f + p * 0.88f),
                    center = Offset(cx, cy),
                    style = Stroke(width = (1f - p) * 8f),
                )
            }
        }

        // Seamless vertical fade into screen background
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(bgColor, Color.Transparent))),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, bgColor))),
        )

        if (badgeText != null) {
            StatusPill(
                text = badgeText,
                color = badgeColor,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 24.dp, top = 8.dp),
            )
        }
    }
}

@Composable
private fun InteractiveVolumeSlider(
    percent: Int,
    isDucked: Boolean,
    isDark: Boolean,
    onPercentChange: (Int) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var isDragging by remember { mutableStateOf(false) }
    var dragPercent by remember { mutableFloatStateOf(percent.toFloat()) }
    var lastHapticBucket by remember { mutableStateOf(percent / 10) }

    val targetPct = if (isDragging) dragPercent else percent.toFloat()
    val animatedPct by animateFloatAsState(
        targetValue = targetPct.coerceIn(0f, 100f),
        animationSpec = if (isDragging) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
        label = "volFill",
    )
    val trackHeight by animateFloatAsState(
        targetValue = if (isDragging) 14f else 10f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "volTrackH",
    )
    val thumbSize by animateFloatAsState(
        targetValue = if (isDragging) 26f else 21f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "volThumbSize",
    )
    val pctScale by animateFloatAsState(
        targetValue = if (isDragging) 1.12f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "volPctScale",
    )
    val startColor by animateColorAsState(
        targetValue = when {
            isDucked && !isDragging -> Color(0xFFF59E0B)
            isDark -> Color(0xFF2563EB)
            else -> Color(0xFF0052FF)
        },
        animationSpec = tween(220),
        label = "volStart",
    )
    val endColor by animateColorAsState(
        targetValue = when {
            isDucked && !isDragging -> Color(0xFFFBBF24)
            isDark -> Color(0xFF60A5FA)
            else -> Color(0xFF3B82F6)
        },
        animationSpec = tween(220),
        label = "volEnd",
    )

    fun emitPercent(raw: Float) {
        val clamped = raw.coerceIn(0f, 100f)
        dragPercent = clamped
        val rounded = clamped.roundToInt()
        val bucket = rounded / 10
        if (bucket != lastHapticBucket || rounded == 0 || rounded == 100) {
            if (rounded != lastHapticBucket * 10 || bucket != lastHapticBucket) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                lastHapticBucket = bucket
            }
        }
        onPercentChange(rounded)
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Minimal speaker icon scaled subtly with volume
        Canvas(modifier = Modifier.size(18.dp)) {
            val ink = if (isDucked && !isDragging) PodsColors.Amber else endColor
            val w = size.width
            val h = size.height
            val body = androidx.compose.ui.graphics.Path().apply {
                moveTo(w * 0.14f, h * 0.36f)
                lineTo(w * 0.36f, h * 0.36f)
                lineTo(w * 0.60f, h * 0.16f)
                lineTo(w * 0.60f, h * 0.84f)
                lineTo(w * 0.36f, h * 0.64f)
                lineTo(w * 0.14f, h * 0.64f)
                close()
            }
            drawPath(body, color = ink)
            if (animatedPct > 5f) {
                drawArc(
                    color = ink,
                    startAngle = -50f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(w * 0.44f, h * 0.28f),
                    size = androidx.compose.ui.geometry.Size(w * 0.36f, h * 0.44f),
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round),
                )
            }
            if (animatedPct > 55f) {
                drawArc(
                    color = ink.copy(alpha = 0.72f),
                    startAngle = -50f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(w * 0.44f, h * 0.14f),
                    size = androidx.compose.ui.geometry.Size(w * 0.56f, h * 0.72f),
                    style = Stroke(width = 2.4f, cap = StrokeCap.Round),
                )
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(34.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        emitPercent((offset.x / width) * 100f)
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            emitPercent((offset.x / width) * 100f)
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val width = size.width.toFloat().coerceAtLeast(1f)
                            emitPercent((change.position.x / width) * 100f)
                        },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val fraction = (animatedPct / 100f).coerceIn(0f, 1f)
            val usableWidth = (maxWidth - thumbSize.dp).coerceAtLeast(0.dp)
            val thumbOffset = usableWidth * fraction

            // Track background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
            // Gradient filled track
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceAtLeast(0.02f))
                    .height(trackHeight.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(startColor, endColor))),
            )
            // Sleek circular glowing knob
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(thumbSize.dp)
                    .shadow(
                        elevation = if (isDragging) 10.dp else 4.dp,
                        shape = CircleShape,
                        ambientColor = startColor.copy(alpha = 0.45f),
                        spotColor = startColor.copy(alpha = 0.55f),
                    )
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isDragging) 10.dp else 7.dp)
                        .clip(CircleShape)
                        .background(endColor),
                )
            }
        }

        Text(
            text = "${animatedPct.roundToInt()}%",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (isDucked && !isDragging) PodsColors.Amber else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.graphicsLayer {
                scaleX = pctScale
                scaleY = pctScale
            },
        )
    }
}

@Composable
private fun SplitWeightHeadline(text: String, color: Color) {
    val trimmed = text.trim()
    val spaceIdx = trimmed.indexOf(' ')
    val annotated = buildAnnotatedString {
        if (spaceIdx > 0) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(trimmed.substring(0, spaceIdx))
            }
            append(' ')
            withStyle(SpanStyle(fontWeight = FontWeight.Normal)) {
                append(trimmed.substring(spaceIdx + 1))
            }
        } else {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(trimmed)
            }
        }
    }
    Text(
        text = annotated,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.5).sp,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun CircularHeroActionButton(
    isConnected: Boolean,
    isConnecting: Boolean,
    activeMode: NoiseMode?,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "heroBtnScale",
    )
    val targetColor = if (isConnected && activeMode != null && activeMode != NoiseMode.OFF) {
        noiseModeAccent(activeMode, isDark)
    } else {
        MaterialTheme.colorScheme.primary
    }
    val btnColor by animateColorAsState(targetColor, tween(280), label = "heroBtnColor")

    Box(
        modifier = Modifier
            .size(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = if (pressed) 4.dp else 12.dp,
                shape = CircleShape,
                ambientColor = btnColor.copy(alpha = 0.35f),
                spotColor = btnColor.copy(alpha = 0.45f),
            )
            .clip(CircleShape)
            .background(btnColor)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isConnecting,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = if (isConnected) activeMode else null,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.72f)) togetherWith
                    (fadeOut(tween(140)) + scaleOut(targetScale = 0.72f))
            },
            label = "heroBtnIcon",
        ) { mode ->
            if (mode != null) {
                NoiseModeGlyph(
                    mode = mode,
                    color = Color.White,
                    modifier = Modifier.size(25.dp),
                )
            } else {
                Canvas(modifier = Modifier.size(22.dp)) {
                    val stroke = 4.6f
                    drawLine(Color.White, Offset(size.width / 2f, 2f), Offset(size.width / 2f, size.height - 2f), stroke, cap = StrokeCap.Round)
                    drawLine(Color.White, Offset(2f, size.height / 2f), Offset(size.width - 2f, size.height / 2f), stroke, cap = StrokeCap.Round)
                }
            }
        }
    }
}

@Composable
private fun BentoBatteryGrid(
    status: PodsStatus,
    lowThreshold: Int,
    isDark: Boolean,
    activeMode: NoiseMode?,
    isConnected: Boolean,
    supportsNoiseControl: Boolean,
    isAtLastAllowedMode: Boolean,
    hasAllowedModes: Boolean,
    onStepModeForward: () -> Unit,
    onOpenControls: () -> Unit,
    onInspect: (InspectedPart) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (status.model.formFactor == AirPodsFormFactor.MAX) {
            MinimalBentoTile(
                title = "Headphones",
                value = status.left?.let { "$it%" } ?: "—",
                subtext = podSubtext(status.left, status.leftCharging, status.leftInEar, false, status.leftLive),
                dotColor = podDotColor(status.left, status.leftCharging, status.leftInEar, status.leftLive, lowThreshold, isDark),
                isDark = isDark,
                onClick = { onInspect(InspectedPart.LEFT) },
                modifier = Modifier.fillMaxWidth(),
                glyph = { tint ->
                    AirPodGlyph(true, AirPodsFormFactor.MAX, tint, modifier = Modifier.size(26.dp))
                },
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MinimalBentoTile(
                    title = "Left Pod",
                    value = status.left?.let { "$it%" } ?: "—",
                    subtext = podSubtext(status.left, status.leftCharging, status.leftInEar, status.leftInCase, status.leftLive),
                    dotColor = podDotColor(status.left, status.leftCharging, status.leftInEar, status.leftLive, lowThreshold, isDark),
                    isDark = isDark,
                    charging = status.leftCharging,
                    dimValue = status.left != null && !status.leftLive,
                    onClick = { onInspect(InspectedPart.LEFT) },
                    modifier = Modifier.weight(1f),
                    glyph = { tint ->
                        AirPodGlyph(true, status.model.formFactor, tint, modifier = Modifier.size(26.dp))
                    },
                )
                MinimalBentoTile(
                    title = "Right Pod",
                    value = status.right?.let { "$it%" } ?: "—",
                    subtext = podSubtext(status.right, status.rightCharging, status.rightInEar, status.rightInCase, status.rightLive),
                    dotColor = podDotColor(status.right, status.rightCharging, status.rightInEar, status.rightLive, lowThreshold, isDark),
                    isDark = isDark,
                    charging = status.rightCharging,
                    dimValue = status.right != null && !status.rightLive,
                    onClick = { onInspect(InspectedPart.RIGHT) },
                    modifier = Modifier.weight(1f),
                    glyph = { tint ->
                        AirPodGlyph(false, status.model.formFactor, tint, modifier = Modifier.size(26.dp))
                    },
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (status.model.hasCase) {
                    MinimalBentoTile(
                        title = "Charging Case",
                        value = status.case?.let { "$it%" } ?: "—",
                        subtext = when {
                            status.caseCharging -> "Charging"
                            status.case != null && status.caseLive -> "Live"
                            status.case != null -> "Last seen"
                            else -> "Open lid"
                        },
                        dotColor = if (status.case == null) PodsColors.Slate.copy(alpha = 0.4f)
                        else batteryColor(status.case, status.caseCharging, lowThreshold, isDark)
                            .copy(alpha = if (status.caseLive) 1f else 0.45f),
                        isDark = isDark,
                        charging = status.caseCharging,
                        dimValue = status.case != null && !status.caseLive,
                        onClick = { onInspect(InspectedPart.CASE) },
                        modifier = Modifier.weight(1f),
                        glyph = { tint ->
                            ChargingCaseGlyph(
                                tint = tint,
                                ledColor = when {
                                    status.caseCharging -> PodsColors.Emerald
                                    status.caseLive -> PodsColors.ElectricBlueDark
                                    else -> PodsColors.Slate.copy(alpha = 0.5f)
                                },
                                isWideProCase = status.model.formFactor == AirPodsFormFactor.PRO,
                                modifier = Modifier.size(26.dp),
                            )
                        },
                    )
                }

                val modeAccent = if (activeMode != null) noiseModeAccent(activeMode, isDark)
                else MaterialTheme.colorScheme.primary
                val modeTileEnabled = isConnected && supportsNoiseControl && hasAllowedModes && !isAtLastAllowedMode
                MinimalBentoTile(
                    title = if (supportsNoiseControl) "Listening Mode" else "Model Features",
                    value = when {
                        supportsNoiseControl && isConnected && hasAllowedModes -> activeMode?.shortLabel ?: "Ready"
                        supportsNoiseControl && isConnected -> "Unavailable"
                        supportsNoiseControl -> "Offline"
                        else -> "View"
                    },
                    subtext = when {
                        supportsNoiseControl && isConnected && !hasAllowedModes -> "Not available"
                        supportsNoiseControl && isConnected && isAtLastAllowedMode -> "Max mode"
                        supportsNoiseControl && isConnected -> "Tap for next"
                        supportsNoiseControl -> "Connect AAP"
                        else -> "Capabilities"
                    },
                    dotColor = if (isConnected && activeMode != null && hasAllowedModes) modeAccent
                    else PodsColors.Slate.copy(alpha = 0.4f),
                    isDark = isDark,
                    onClick = when {
                        modeTileEnabled -> onStepModeForward
                        supportsNoiseControl && isConnected -> null // blocked after Adaptive or when unavailable
                        else -> onOpenControls
                    },
                    modifier = Modifier.weight(1f),
                    glyph = { tint ->
                        if (activeMode != null && supportsNoiseControl) {
                            NoiseModeGlyph(
                                activeMode,
                                if (isConnected && hasAllowedModes) modeAccent else tint,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            NavIconGlyph(1, tint, modifier = Modifier.size(22.dp))
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun MinimalBentoTile(
    title: String,
    value: String,
    subtext: String,
    dotColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    charging: Boolean = false,
    dimValue: Boolean = false,
    onClick: (() -> Unit)? = null,
    glyph: @Composable (Color) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "tileScale",
    )
    val animatedDot by animateColorAsState(dotColor, tween(280), label = "dotColor")

    Surface(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(24.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    )
                } else Modifier,
            ),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        shadowElevation = if (isDark) 0.dp else if (pressed) 0.dp else 1.dp,
        border = if (isDark) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                glyph(
                    if (dimValue) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
                    else MaterialTheme.colorScheme.onSurface,
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(animatedDot),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AnimatedContent(
                        targetState = value,
                        transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                        label = "tileValue",
                    ) { v ->
                        Text(
                            text = v,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (dimValue) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                            else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                    if (charging) {
                        BoltGlyph(
                            color = if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Text(
                    text = "$title • $subtext",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun InlineNoiseModeStrip(
    modes: List<NoiseMode>,
    activeMode: NoiseMode?,
    onePodAncLocked: Boolean,
    isDark: Boolean,
    onSelectMode: (NoiseMode) -> Unit,
    onEnableOneBudAnc: () -> Unit,
    onOpenControls: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shadowElevation = if (isDark) 0.dp else 1.dp,
            border = if (isDark) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                modes.forEach { mode ->
                    val locked = onePodAncLocked && (mode == NoiseMode.ANC || mode == NoiseMode.ADAPTIVE)
                    val selected = activeMode == mode
                    val accent = noiseModeAccent(mode, isDark)
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) accent.copy(alpha = if (isDark) 0.24f else 0.14f) else Color.Transparent,
                        animationSpec = tween(220),
                        label = "modePillBg",
                    )
                    val labelColor by animateColorAsState(
                        targetValue = when {
                            selected -> accent
                            locked -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(220),
                        label = "modeLabelColor",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(pillBg)
                            .clickable(enabled = !locked) { onSelectMode(mode) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = mode.shortLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = labelColor,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = onePodAncLocked) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.55f else 0.7f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "One pod in ear — enable One-Bud ANC to use ANC or Adaptive.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Text(
                        text = "Enable",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onEnableOneBudAnc)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        if (!onePodAncLocked) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = activeMode?.description ?: "Tap any mode above to switch",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "All controls",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenControls)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComponentDetailSheet(
    part: InspectedPart,
    status: PodsStatus,
    isDark: Boolean,
    lowThreshold: Int,
    isSinglePodInEar: Boolean,
    supportsOneBudAnc: Boolean,
    oneBudAncEnabled: Boolean,
    onToggleOneBudAnc: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val title = when (part) {
        InspectedPart.LEFT -> if (status.model.formFactor == AirPodsFormFactor.MAX) "Headphones" else "Left AirPod"
        InspectedPart.RIGHT -> "Right AirPod"
        InspectedPart.CASE -> "Charging Case"
    }
    val level = when (part) {
        InspectedPart.LEFT -> status.left
        InspectedPart.RIGHT -> status.right
        InspectedPart.CASE -> status.case
    }
    val charging = when (part) {
        InspectedPart.LEFT -> status.leftCharging
        InspectedPart.RIGHT -> status.rightCharging
        InspectedPart.CASE -> status.caseCharging
    }
    val isLive = when (part) {
        InspectedPart.LEFT -> status.leftLive
        InspectedPart.RIGHT -> status.rightLive
        InspectedPart.CASE -> status.caseLive
    }
    val stateLabel = when (part) {
        InspectedPart.LEFT -> podSubtext(status.left, status.leftCharging, status.leftInEar, status.leftInCase, status.leftLive)
        InspectedPart.RIGHT -> podSubtext(status.right, status.rightCharging, status.rightInEar, status.rightInCase, status.rightLive)
        InspectedPart.CASE -> when {
            status.caseCharging -> "Charging"
            status.caseLive -> "Awake & reporting"
            status.case != null -> "Asleep (last seen)"
            else -> "Open lid to read"
        }
    }
    val ringColor = batteryColor(level, charging, lowThreshold, isDark)
        .copy(alpha = if (level != null && !isLive) 0.5f else 1f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium)

            BatteryRing(
                level = level,
                color = ringColor,
                ringSize = 116.dp,
                strokeWidth = 9.dp,
            ) {
                when (part) {
                    InspectedPart.LEFT -> AirPodGlyph(true, status.model.formFactor, MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(48.dp))
                    InspectedPart.RIGHT -> AirPodGlyph(false, status.model.formFactor, MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(48.dp))
                    InspectedPart.CASE -> ChargingCaseGlyph(
                        tint = MaterialTheme.colorScheme.onSurface,
                        ledColor = if (charging) PodsColors.Emerald else PodsColors.Slate,
                        isWideProCase = status.model.formFactor == AirPodsFormFactor.PRO,
                        modifier = Modifier.size(48.dp),
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = level?.let { "$it%" } ?: "—",
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (charging) {
                    BoltGlyph(
                        color = if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            StatusPill(
                text = stateLabel,
                color = if (charging) (if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark)
                else if (isLive) MaterialTheme.colorScheme.primary
                else PodsColors.Slate,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = when (part) {
                    InspectedPart.CASE -> "The AirPods charging case has no Bluetooth radio. It reports live battery whenever the lid is open or an earbud inside is awake."
                    else -> if (status.isExactFromAap) "Reading exact 1%-granularity battery and ear detection over Apple AAP."
                    else "Reading 10%-step battery from Apple BLE proximity broadcasts."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (part != InspectedPart.CASE && isSinglePodInEar && supportsOneBudAnc && !oneBudAncEnabled) {
                FilledTonalButton(
                    onClick = {
                        onToggleOneBudAnc()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                ) {
                    Text("Enable Noise Cancellation with One AirPod")
                }
            }
        }
    }
}

private fun podSubtext(level: Int?, charging: Boolean, inEar: Boolean, inCase: Boolean, isLive: Boolean): String = when {
    charging -> "Charging"
    inEar && isLive -> "In ear"
    inCase -> "In case"
    level != null && !isLive -> "Last seen"
    level == null -> "Offline"
    else -> "Ready"
}

private fun podDotColor(level: Int?, charging: Boolean, inEar: Boolean, isLive: Boolean, lowThreshold: Int, isDark: Boolean): Color = when {
    level == null -> PodsColors.Slate.copy(alpha = 0.35f)
    charging -> if (isDark) PodsColors.Emerald else PodsColors.EmeraldDark
    inEar && isLive -> if (isDark) PodsColors.ElectricBlueDark else PodsColors.ElectricBlue
    !isLive -> PodsColors.Slate.copy(alpha = 0.45f)
    else -> batteryColor(level, false, lowThreshold, isDark)
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}
