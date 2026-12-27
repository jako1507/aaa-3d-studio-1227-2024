package com.example.ui.components

import android.view.TextureView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.engine.filament.FilamentViewportController
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun FilamentViewport(
    viewportController: FilamentViewportController,
    onTextureViewCreated: (TextureView) -> Unit,
    fps: Int,
    isPlaying: Boolean,
    showGrid: Boolean,
    isLoadingAsset: Boolean,
    onToggleGrid: () -> Unit,
    onResetCamera: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewportController) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewportController.resumeRendering()
                Lifecycle.Event.ON_PAUSE -> viewportController.pauseRendering()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewportController.pauseRendering()
        }
    }

    Box(
        modifier = modifier
            .background(StudioBackground)
            .testTag("filament_viewport_container")
    ) {
        AndroidView(
            factory = { context ->
                TextureView(context).also { textureView ->
                    onTextureViewCreated(textureView)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Top-Left Telemetry Badge
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = StudioPanel.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(
                            color = if (isPlaying) StudioPlayGreen else StudioAccent,
                            shape = CircleShape
                        )
                )
                Text(
                    text = if (isPlaying) "SINOV • $fps FPS" else "FILAMENT PBR • $fps FPS",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTextPrimary
                )
            }
        }

        // Top-Right Viewport Controls (Grid & Reset Camera)
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = StudioPanel.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleGrid,
                    modifier = Modifier.testTag("viewport_toggle_grid")
                ) {
                    Icon(
                        imageVector = Icons.Filled.GridOn,
                        contentDescription = stringResource(R.string.cd_toggle_grid),
                        tint = if (showGrid) StudioAccent else StudioTextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = onResetCamera,
                    modifier = Modifier.testTag("viewport_reset_camera")
                ) {
                    Icon(
                        imageVector = Icons.Filled.CenterFocusStrong,
                        contentDescription = stringResource(R.string.cd_reset_camera),
                        tint = StudioTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Bottom-Left Orbit Help Hint
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = StudioPanel.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Text(
                text = "1 barmoq: Aylantirish  •  2 barmoq: Yaqinlashtirish / Surish",
                style = MaterialTheme.typography.labelSmall,
                color = StudioTextSecondary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        if (isLoadingAsset) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = StudioPanel.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, StudioBorder),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator(
                        color = StudioAccent,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.5.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = ".GLB modeli yuklanmoqda...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioTextPrimary,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }
        }
    }
}
