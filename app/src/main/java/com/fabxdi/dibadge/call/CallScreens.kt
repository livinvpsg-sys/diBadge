package com.fabxdi.dibadge.call

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.FlipCameraAndroid
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Message
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fabxdi.dibadge.ui.theme.DiBadgeTheme
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

private val CallBg = Color(0xFF0E1114)
private val CallText = Color(0xFFF0F3F5)
private val CallMuted = Color(0xFF8A9199)
private val CallButton = Color(0xFF222831)
private val CallRed = Color(0xFFE8837A)
private val CallAmber = Color(0xFFF2B84B)

/**
 * The call screens: incoming, voice and video. They only show what [CallEngine] says and call its
 * functions. [onAnswer] and [onToggleCamera] are here because they may need a permission first.
 */
@Composable
fun CallScreen(
    engine: CallEngine,
    onAnswer: () -> Unit,
    onToggleCamera: (turnOn: Boolean) -> Unit
) {
    val state by engine.state.collectAsState()
    val localTrack by engine.localVideo.collectAsState()
    val remoteTrack by engine.remoteVideo.collectAsState()
    val remoteVideos by engine.remoteVideos.collectAsState()
    var showReplies by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize().background(CallBg)) {
        when {
            state.isGroup && state.phase != CallPhase.ENDED -> GroupLayout(state, engine, localTrack, remoteVideos, onToggleCamera)
            state.phase == CallPhase.RINGING_IN -> IncomingLayout(state, onDecline = { engine.decline() }, onAccept = onAnswer, onMessage = { showReplies = true })
            state.isVideo || state.cameraOn -> VideoLayout(state, engine, localTrack, remoteTrack, onToggleCamera)
            else -> VoiceLayout(state, engine, onToggleCamera)
        }
        if (showReplies && state.phase == CallPhase.RINGING_IN) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f))
                    .clickable { showReplies = false; writing = false }
            )
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                    .background(Color(0xFF1A1D22))
                    .clickable(enabled = false) {}
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Text("Decline and send a message", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = CallText)
                Spacer(Modifier.height(8.dp))
                if (!writing) {
                    listOf(
                        "Can't talk now. I'll call you back.",
                        "In a meeting. Message me.",
                        "I'm driving. Will call later."
                    ).forEach { reply ->
                        QuickReplyRow(reply, CallText) { showReplies = false; engine.declineWithMessage(reply) }
                    }
                    QuickReplyRow("Write your own…", CallMuted) { writing = true }
                } else {
                    androidx.compose.foundation.text.BasicTextField(
                        value = custom,
                        onValueChange = { custom = it.take(300) },
                        textStyle = androidx.compose.ui.text.TextStyle(color = CallText, fontSize = 15.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(DiBadgeTheme.colors.accent),
                        modifier = Modifier.fillMaxWidth()
                            .border(1.dp, Color(0xFF2E343D), RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Send and decline", fontSize = 14.sp, color = if (custom.isNotBlank()) DiBadgeTheme.colors.accent else CallMuted,
                        modifier = Modifier.align(Alignment.End)
                            .clickable(enabled = custom.isNotBlank()) {
                                val m = custom
                                showReplies = false; writing = false; custom = ""
                                engine.declineWithMessage(m)
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
        if (state.phase == CallPhase.CONNECTED && (state.weakSignal || state.reconnecting)) {
            Box(
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding()
                    .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(CallAmber.copy(alpha = 0.16f))
                    .border(1.dp, CallAmber.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(if (state.reconnecting) "Connection lost. Reconnecting…" else "Poor connection. Audio may break up.", fontSize = 13.sp, color = CallAmber, modifier = Modifier.align(Alignment.Center))
            }
        }
    }
}

// ---------------------------------------------------------------- incoming

@Composable
private fun IncomingLayout(state: CallState, onDecline: () -> Unit, onAccept: () -> Unit, onMessage: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(72.dp))
        Text(
            if (state.isVideo) "diBadge video call" else "diBadge voice call",
            fontSize = 14.sp, color = CallMuted
        )
        Spacer(Modifier.height(28.dp))
        CallAvatar(state.peerName, 120)
        Spacer(Modifier.height(24.dp))
        Text(state.peerName.ifBlank { "Someone" }, fontSize = 26.sp, color = CallText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Text("Incoming call…", fontSize = 15.sp, color = CallMuted)
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.clip(RoundedCornerShape(50))
                .border(1.dp, CallMuted.copy(alpha = 0.5f), RoundedCornerShape(50))
                .clickable(onClick = onMessage)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Message, null, tint = CallText, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Message", fontSize = 14.sp, color = CallText)
        }
        Spacer(Modifier.height(28.dp))
        Row(modifier = Modifier.fillMaxWidth().padding(bottom = 64.dp), horizontalArrangement = Arrangement.SpaceAround) {
            RoundAction(Icons.Outlined.CallEnd, "Decline", size = 68, container = CallRed, tint = CallBg, onClick = onDecline)
            RoundAction(Icons.Outlined.Call, "Accept", size = 68, container = DiBadgeTheme.colors.accentFill, tint = Color.White, onClick = onAccept)
        }
    }
}

@Composable
private fun QuickReplyRow(text: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier.padding(top = 8.dp).fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, Color(0xFF2E343D), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) { Text(text, fontSize = 14.sp, color = color) }
}

// ---------------------------------------------------------------- group

@Composable
private fun GroupLayout(
    state: CallState,
    engine: CallEngine,
    localTrack: VideoTrack?,
    remoteVideos: Map<String, VideoTrack>,
    onToggleCamera: (Boolean) -> Unit
) {
    val people = state.participants
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 10.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(state.peerName.ifBlank { "Group call" }, fontSize = 17.sp, color = CallText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (people.size > 1 && state.phase == CallPhase.CONNECTED) statusText(state) + " · ${people.size} people" else statusText(state),
                fontSize = 13.sp, color = CallMuted
            )
        }
        if (people.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(if (state.phase == CallPhase.STARTING) "Starting…" else "Joining…", fontSize = 15.sp, color = CallMuted)
            }
        } else {
            val cols = when {
                people.size <= 2 -> 1
                people.size <= 6 -> 2
                else -> 3
            }
            val rows = (people.size + cols - 1) / cols
            Column(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in 0 until rows) {
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (c in 0 until cols) {
                            val idx = r * cols + c
                            if (idx < people.size) {
                                val p = people[idx]
                                androidx.compose.runtime.key(p.uid) {
                                    GroupTile(
                                        person = p,
                                        track = if (p.isMe) localTrack else remoteVideos[p.uid],
                                        showVideo = if (p.isMe) state.cameraOn else p.cameraOn,
                                        mirror = p.isMe && state.frontCamera,
                                        engine = engine,
                                        modifier = Modifier.weight(1f).fillMaxSize()
                                    )
                                }
                            } else {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        ControlsRow(state, engine, onToggleCamera, showFlip = true)
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun GroupTile(
    person: GroupMemberState,
    track: VideoTrack?,
    showVideo: Boolean,
    mirror: Boolean,
    engine: CallEngine,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFF1B2027)),
        contentAlignment = Alignment.Center
    ) {
        if (showVideo && track != null) {
            WebRtcVideo(track = track, eglContext = engine.eglContext, mirror = mirror, overlay = false, modifier = Modifier.fillMaxSize())
        } else {
            CallAvatar(person.name.ifBlank { "?" }, 64)
        }
        Row(
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (person.muted) {
                Icon(Icons.Outlined.MicOff, null, tint = CallText, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(
                if (person.isMe) "You" else person.name.ifBlank { "Someone" },
                fontSize = 12.sp, color = CallText, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------------------------------------------------------------- voice

@Composable
private fun VoiceLayout(state: CallState, engine: CallEngine, onToggleCamera: (Boolean) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(72.dp))
        Text("diBadge voice call", fontSize = 14.sp, color = CallMuted)
        Spacer(Modifier.height(28.dp))
        CallAvatar(state.peerName, 120)
        Spacer(Modifier.height(24.dp))
        Text(state.peerName.ifBlank { "Someone" }, fontSize = 26.sp, color = CallText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Text(statusText(state), fontSize = 15.sp, color = CallMuted, textAlign = TextAlign.Center)
        Spacer(Modifier.weight(1f))
        ControlsRow(state, engine, onToggleCamera, showFlip = false)
        Spacer(Modifier.height(48.dp))
    }
}

// ---------------------------------------------------------------- video

@Composable
private fun VideoLayout(
    state: CallState,
    engine: CallEngine,
    localTrack: VideoTrack?,
    remoteTrack: VideoTrack?,
    onToggleCamera: (Boolean) -> Unit
) {
    var remoteHasVideo by remember(remoteTrack) { mutableStateOf(false) }
    // Tap the small box to swap: your own video full screen, the other person small (tap again to swap back)
    var swapped by remember { mutableStateOf(false) }
    // With your camera off there is nothing of yours to enlarge
    val bigIsLocal = swapped && state.cameraOn

    // The small box can be dragged anywhere; on release it slides to the nearest corner
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dragScope = androidx.compose.runtime.rememberCoroutineScope()
    var areaW by remember { mutableStateOf(0f) }
    var areaH by remember { mutableStateOf(0f) }
    val posX = remember { androidx.compose.animation.core.Animatable(0f) }
    val posY = remember { androidx.compose.animation.core.Animatable(0f) }
    var placed by remember { mutableStateOf(false) }
    val boxW = with(density) { 96.dp.toPx() }
    val boxH = with(density) { 132.dp.toPx() }
    val edge = with(density) { 14.dp.toPx() }
    val topInset = WindowInsets.statusBars.getTop(density).toFloat() + with(density) { 76.dp.toPx() }
    // keeps clear of the buttons at the bottom
    val bottomInset = WindowInsets.navigationBars.getBottom(density).toFloat() + with(density) { 170.dp.toPx() }
    val minX = edge
    val maxX = (areaW - boxW - edge).coerceAtLeast(minX)
    val minY = topInset
    val maxY = (areaH - boxH - bottomInset).coerceAtLeast(minY)
    androidx.compose.runtime.LaunchedEffect(areaW, areaH, topInset, bottomInset) {
        if (areaW > 0f && areaH > 0f) {
            if (!placed) {
                posX.snapTo(maxX); posY.snapTo(minY); placed = true
            } else {
                // The screen was measured again: keep the box inside the new limits
                posX.snapTo(posX.value.coerceIn(minX, maxX)); posY.snapTo(posY.value.coerceIn(minY, maxY))
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().androidx_onSize { w, h -> areaW = w; areaH = h }) {
        // The big picture. Recreated on a swap so each picture is drawn (and mirrored) correctly.
        androidx.compose.runtime.key(bigIsLocal) {
            // The other person: their picture until their video starts
            if (!bigIsLocal && !remoteHasVideo) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CallAvatar(state.peerName, 120)
                }
            }
            WebRtcVideo(
                track = if (bigIsLocal) localTrack else remoteTrack,
                eglContext = engine.eglContext,
                mirror = bigIsLocal && state.frontCamera,
                overlay = false,
                onFirstFrame = { if (!bigIsLocal) remoteHasVideo = true },
                modifier = Modifier.fillMaxSize().alpha(if (bigIsLocal || remoteHasVideo) 1f else 0f)
            )
        }

        // Name and time over a soft shade
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent)))
                .statusBarsPadding()
                .padding(top = 16.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(state.peerName.ifBlank { "Someone" }, fontSize = 18.sp, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(statusText(state), fontSize = 13.sp, color = Color(0xFFC3C9D0))
        }

        // The small box (you, or the other person after a swap). Drag it; it settles in a corner.
        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(posX.value.toInt(), posY.value.toInt()) }
                .alpha(if (placed) 1f else 0f)
                .size(width = 96.dp, height = 132.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF3A3F52)),
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.runtime.key(bigIsLocal) {
                if (bigIsLocal) {
                    // The other person, small
                    if (!remoteHasVideo) CallAvatar(state.peerName, 40)
                    WebRtcVideo(
                        track = remoteTrack,
                        eglContext = engine.eglContext,
                        mirror = false,
                        overlay = true,
                        onFirstFrame = { remoteHasVideo = true },
                        modifier = Modifier.fillMaxSize().alpha(if (remoteHasVideo) 1f else 0f)
                    )
                } else if (state.cameraOn) {
                    WebRtcVideo(
                        track = localTrack,
                        eglContext = engine.eglContext,
                        mirror = state.frontCamera,
                        overlay = true,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text("Camera off", fontSize = 12.sp, color = Color(0xFFC3C9D0))
                }
            }
            // Catches the tap (the video view itself does not pass it on)
            // The gesture code never restarts (fixed key) and reads the latest sizes through these holders,
            // so a change of screen size or insets in the middle of a touch cannot cancel it.
            val latestBounds by androidx.compose.runtime.rememberUpdatedState(floatArrayOf(minX, maxX, minY, maxY, areaW, boxW, boxH))
            val canSwap by androidx.compose.runtime.rememberUpdatedState(state.cameraOn)
            Box(
                modifier = Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures {
                            if (canSwap) swapped = !swapped
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd = {
                                val bd = latestBounds
                                val toRight = posX.value + bd[5] / 2 > bd[4] / 2
                                val toBottom = posY.value + bd[6] / 2 > (bd[2] + bd[3] + bd[6]) / 2
                                dragScope.launch { posX.animateTo(if (toRight) bd[1] else bd[0]) }
                                dragScope.launch { posY.animateTo(if (toBottom) bd[3] else bd[2]) }
                            }
                        ) { change, amount ->
                            change.consume()
                            dragScope.launch {
                                val bd = latestBounds
                                posX.snapTo((posX.value + amount.x).coerceIn(bd[0], bd[1]))
                                posY.snapTo((posY.value + amount.y).coerceIn(bd[2], bd[3]))
                            }
                        }
                    }
            )
        }

        // Controls over a soft shade
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA000000))))
                .navigationBarsPadding()
                .padding(top = 40.dp, bottom = 40.dp, start = 16.dp, end = 16.dp)
        ) {
            ControlsRow(state, engine, onToggleCamera, showFlip = true)
        }
    }
}

// ---------------------------------------------------------------- shared pieces

@Composable
private fun ControlsRow(state: CallState, engine: CallEngine, onToggleCamera: (Boolean) -> Unit, showFlip: Boolean) {
    val w = if (showFlip) 60 else 72
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        RoundAction(
            if (state.muted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
            if (state.muted) "Unmute" else "Mute",
            active = state.muted,
            onClick = { engine.setMuted(!state.muted) },
            width = w
        )
        if (showFlip) {
            RoundAction(
                if (state.cameraOn) Icons.Outlined.Videocam else Icons.Outlined.VideocamOff,
                "Camera",
                active = !state.cameraOn,
                onClick = { onToggleCamera(!state.cameraOn) },
                width = w
            )
            RoundAction(Icons.Outlined.FlipCameraAndroid, "Flip", onClick = { engine.switchCamera() }, enabled = state.cameraOn, width = w)
            AudioRouteButton(state, engine, width = w)
        } else {
            AudioRouteButton(state, engine, width = w)
            RoundAction(Icons.Outlined.Videocam, "Video", onClick = { onToggleCamera(true) }, width = w)
        }
        RoundAction(Icons.Outlined.CallEnd, "End", container = CallRed, tint = CallBg, onClick = { engine.hangUp() }, width = w)
    }
}

private fun routeIcon(r: AudioRoute): ImageVector = when (r) {
    AudioRoute.EARPIECE -> Icons.Outlined.PhoneInTalk
    AudioRoute.SPEAKER -> Icons.Outlined.VolumeUp
    AudioRoute.BLUETOOTH -> Icons.Outlined.Bluetooth
    AudioRoute.WIRED -> Icons.Outlined.Headphones
}

private fun routeLabel(r: AudioRoute): String = when (r) {
    AudioRoute.EARPIECE -> "Phone"
    AudioRoute.SPEAKER -> "Speaker"
    AudioRoute.BLUETOOTH -> "Bluetooth"
    AudioRoute.WIRED -> "Headset"
}

/**
 * Shows where the sound comes out. With only the phone and the speaker, one tap switches between
 * them. With a headset connected it opens a short list to choose from.
 */
@Composable
private fun AudioRouteButton(state: CallState, engine: CallEngine, width: Int) {
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        RoundAction(
            routeIcon(state.audioRoute),
            routeLabel(state.audioRoute),
            // lit whenever the sound is NOT on the phone's own earpiece (speaker, Bluetooth, headset)
            active = state.audioRoute != AudioRoute.EARPIECE,
            onClick = {
                if (state.routes.size <= 2) {
                    engine.setAudioRoute(if (state.audioRoute == AudioRoute.SPEAKER) AudioRoute.EARPIECE else AudioRoute.SPEAKER)
                } else {
                    menuOpen = true
                }
            },
            width = width
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            state.routes.forEach { r ->
                val selected = r == state.audioRoute
                DropdownMenuItem(
                    modifier = Modifier.background(
                        if (selected) DiBadgeTheme.colors.accent.copy(alpha = 0.22f) else Color.Transparent
                    ),
                    text = {
                        Text(
                            routeLabel(r),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) DiBadgeTheme.colors.accent else CallText
                        )
                    },
                    leadingIcon = {
                        Icon(
                            routeIcon(r), null,
                            tint = if (selected) DiBadgeTheme.colors.accent else CallText
                        )
                    },
                    trailingIcon = {
                        if (selected) Icon(Icons.Outlined.Check, null, tint = DiBadgeTheme.colors.accent)
                    },
                    onClick = { menuOpen = false; engine.setAudioRoute(r) }
                )
            }
        }
    }
}

@Composable
private fun RoundAction(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    size: Int = 56,
    container: Color = CallButton,
    tint: Color = CallText,
    active: Boolean = false,
    enabled: Boolean = true,
    width: Int = 72
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(width.dp)) {
        Box(
            modifier = Modifier
                .size(size.dp)
                .clip(CircleShape)
                .background(if (active) CallText else container)
                .alpha(if (enabled) 1f else 0.4f)
                .clickable(enabled = enabled) { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (active) CallBg else tint, modifier = Modifier.size((size * 0.43f).dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 11.sp, color = CallMuted, maxLines = 1)
    }
}

@Composable
private fun CallAvatar(name: String, size: Int) {
    val palette = listOf(0xFFE39A6B, 0xFF6BA8E3, 0xFF9B7BD6, 0xFF5FB88C, 0xFFD66B8A, 0xFFC9A93F)
    val color = Color(palette[(name.hashCode() and 0x7FFFFFFF) % palette.size])
    Box(
        modifier = Modifier.size(size.dp).clip(CircleShape).background(color),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = name.trim().firstOrNull()?.uppercase() ?: "?",
            fontSize = (size * 0.4f).sp, fontWeight = FontWeight.SemiBold, color = Color.White
        )
    }
}

private fun statusText(s: CallState): String = when (s.phase) {
    CallPhase.STARTING -> "Starting…"
    CallPhase.RINGING_OUT -> "Ringing…"
    CallPhase.RINGING_IN -> "Incoming call…"
    CallPhase.CONNECTING -> "Connecting…"
    CallPhase.CONNECTED -> CallRepository.formatDuration(s.seconds) + if (s.reconnecting) " · reconnecting" else if (s.weakSignal) " · weak signal" else ""
    CallPhase.ENDED -> when (s.endReason) {
        CallEndReason.DECLINED -> "Declined"
        CallEndReason.NO_ANSWER -> "No answer"
        CallEndReason.CANCELLED -> "Call cancelled"
        CallEndReason.FAILED -> "Call failed"
        else -> "Call ended"
    }
    CallPhase.IDLE -> ""
}

/** Reports the size of the element in pixels. */
private fun Modifier.androidx_onSize(onSize: (Float, Float) -> Unit): Modifier =
    this.onSizeChanged { size -> onSize(size.width.toFloat(), size.height.toFloat()) }

/** Draws one WebRTC video track. */
@Composable
private fun WebRtcVideo(
    track: VideoTrack?,
    eglContext: EglBase.Context,
    mirror: Boolean,
    overlay: Boolean,
    modifier: Modifier = Modifier,
    onFirstFrame: () -> Unit = {}
) {
    val renderer = remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    val firstFrame by rememberUpdatedState(onFirstFrame)

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            SurfaceViewRenderer(ctx).apply {
                init(eglContext, object : RendererCommon.RendererEvents {
                    override fun onFirstFrameRendered() { post { firstFrame() } }
                    override fun onFrameResolutionChanged(videoWidth: Int, videoHeight: Int, rotation: Int) {}
                })
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                if (overlay) setZOrderMediaOverlay(true)
                renderer.value = this
            }
        },
        update = { it.setMirror(mirror) },
        onRelease = { it.release() }
    )

    val r = renderer.value
    DisposableEffect(track, r) {
        if (track != null && r != null) track.addSink(r)
        onDispose { if (track != null && r != null) runCatching { track.removeSink(r) } }
    }
}