package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.model.GameActionButton
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioStopRed
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Full-screen Play Mode HUD overlay featuring:
 * - Left touch Virtual Joystick (normalized -1..1 X/Y)
 * - Right tactile Action / Shoot / Jump buttons
 * - Dynamic Chase/Follow Camera toggle & Stop button
 */
@Composable
fun PlayModeHudOverlay(
    fps: Int,
    chaseCameraEnabled: Boolean,
    latestConsoleMessage: String?,
    onToggleChaseCamera: () -> Unit,
    onStopPlay: () -> Unit,
    onJoystickMove: (x: Float, y: Float) -> Unit,
    onActionButtonState: (actionKey: String, pressed: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(14.dp)
            .testTag("play_mode_hud")
    ) {
        // Top HUD Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = StudioPanel.copy(alpha = 0.88f),
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(StudioPlayGreen, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "JONLI SINOV • $fps FPS",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextPrimary
                        )
                    }
                }

                OutlinedButton(
                    onClick = onToggleChaseCamera,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (chaseCameraEnabled) StudioAccent else StudioBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = StudioPanel.copy(alpha = 0.88f),
                        contentColor = StudioTextPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("play_toggle_chase_camera")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = "Kuzatuv kamerasi",
                        tint = if (chaseCameraEnabled) StudioAccent else StudioTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (chaseCameraEnabled) "Kuzatuv kamerasi" else "Erkin kamera",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            Button(
                onClick = onStopPlay,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StudioStopRed,
                    contentColor = StudioTextPrimary
                ),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("play_stop_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = "To\u2018xtatish",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "To\u2018xtatish",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        // Optional live console feedback banner
        if (!latestConsoleMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = StudioPanel.copy(alpha = 0.82f),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 56.dp)
            ) {
                Text(
                    text = latestConsoleMessage,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextSecondary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        // Bottom-Left: Touch Virtual Joystick
        VirtualJoystickPad(
            onMove = onJoystickMove,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(bottom = 8.dp)
        )

        // Bottom-Right: Action / Shoot / Jump Gamepad Buttons
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            GamePadActionButton(
                label = GameActionButton.ACTION.labelUz,
                icon = Icons.Filled.Bolt,
                accentColor = StudioAccent,
                onPressChanged = { onActionButtonState(GameActionButton.ACTION.key, it) },
                testTag = "hud_button_action"
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GamePadActionButton(
                    label = GameActionButton.JUMP.labelUz,
                    icon = Icons.Filled.ArrowUpward,
                    accentColor = StudioPlayGreen,
                    onPressChanged = { onActionButtonState(GameActionButton.JUMP.key, it) },
                    testTag = "hud_button_jump"
                )
                GamePadActionButton(
                    label = GameActionButton.FIRE.labelUz,
                    icon = Icons.Filled.GpsFixed,
                    accentColor = StudioStopRed,
                    onPressChanged = { onActionButtonState(GameActionButton.FIRE.key, it) },
                    testTag = "hud_button_fire"
                )
            }
        }
    }
}

@Composable
private fun VirtualJoystickPad(
    onMove: (x: Float, y: Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val baseColor = StudioPanelElevated.copy(alpha = 0.72f)
    val ringColor = StudioBorder
    val thumbColor = StudioAccent.copy(alpha = 0.85f)

    Box(
        modifier = modifier
            .size(136.dp)
            .testTag("virtual_joystick")
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = min(size.width, size.height) * 0.36f

                    fun updateFromPosition(pos: Offset) {
                        val delta = pos - center
                        val dist = sqrt(delta.x * delta.x + delta.y * delta.y)
                        val clamped = if (dist > maxRadius && dist > 1e-4f) {
                            Offset(delta.x * (maxRadius / dist), delta.y * (maxRadius / dist))
                        } else delta
                        knobOffset = clamped
                        onMove(
                            (clamped.x / maxRadius).coerceIn(-1f, 1f),
                            (clamped.y / maxRadius).coerceIn(-1f, 1f)
                        )
                    }

                    updateFromPosition(down.position)
                    drag(down.id) { change ->
                        change.consume()
                        updateFromPosition(change.position)
                    }
                    knobOffset = Offset.Zero
                    onMove(0f, 0f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension / 2f - 4.dp.toPx()
            val innerR = 24.dp.toPx()

            drawCircle(color = baseColor, radius = outerR, center = center)
            drawCircle(color = ringColor, radius = outerR, center = center, style = Stroke(width = 2.dp.toPx()))
            drawCircle(color = thumbColor, radius = innerR, center = center + knobOffset)
        }
    }
}

@Composable
private fun GamePadActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: androidx.compose.ui.graphics.Color,
    onPressChanged: (Boolean) -> Unit,
    testTag: String
) {
    var pressed by remember { mutableStateOf(false) }

    Surface(
        shape = CircleShape,
        color = if (pressed) accentColor.copy(alpha = 0.85f) else StudioPanelElevated.copy(alpha = 0.82f),
        border = BorderStroke(1.5.dp, if (pressed) StudioTextPrimary else accentColor),
        modifier = Modifier
            .size(64.dp)
            .testTag(testTag)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPressChanged(true)
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.changes.none { it.pressed }) break
                        }
                    } finally {
                        pressed = false
                        onPressChanged(false)
                    }
                }
            }
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = StudioTextPrimary,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextPrimary
            )
        }
    }
}
