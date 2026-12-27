package com.example.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.engine.model.StudioPanelTab
import com.example.ui.components.AiBridgeDialog
import com.example.ui.components.ConsolePanel
import com.example.ui.components.EnvironmentPanel
import com.example.ui.components.FilamentViewport
import com.example.ui.components.InspectorPanel
import com.example.ui.components.PlayModeHudOverlay
import com.example.ui.components.ProjectManagerDialog
import com.example.ui.components.SceneTreePanel
import com.example.ui.components.ScriptEditorDialog
import com.example.ui.components.StudioTopToolbar
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary
import kotlinx.coroutines.delay

@Composable
fun StudioWorkspaceScreen(
    viewModel: StudioViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // Zero-permission SAF picker for .GLB / .GLTF models
    val glbPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.importGlbFromUri(uri)
        }
    }

    // Zero-permission SAF creator for exporting project .ZIP archive
    val zipExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportProjectZip(uri)
        }
    }

    // Back button exits Play Mode cleanly back into the Editor
    BackHandler(enabled = state.isPlaying) {
        viewModel.togglePlayMode()
    }

    LaunchedEffect(state.statusBanner) {
        if (state.statusBanner != null) {
            delay(2800)
            viewModel.clearStatusBanner()
        }
    }

    val selectedObject = state.objects.firstOrNull { it.id == state.selectedObjectId }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (!state.isPlaying) Modifier.navigationBarsPadding() else Modifier)
        ) {
            // Hide Top Toolbar cleanly during full-screen Play Mode
            if (!state.isPlaying) {
                StudioTopToolbar(
                    projectName = state.projectName,
                    isPlaying = state.isPlaying,
                    onImportGlbClick = {
                        glbPickerLauncher.launch(
                            arrayOf("model/gltf-binary", "model/gltf+json", "application/octet-stream", "*/*")
                        )
                    },
                    onAddPrimitive = { viewModel.addPrimitive(it) },
                    onOpenAiBridge = { viewModel.openAiBridgeDialog(true) },
                    onOpenScriptEditor = { viewModel.openScriptDialog(true) },
                    onOpenProjectMenu = { viewModel.openProjectDialog(true) },
                    onTogglePlay = { viewModel.togglePlayMode() }
                )
            }

            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val isWideStudio = maxWidth >= 720.dp

                if (isWideStudio) {
                    var rightWideTab by remember { mutableStateOf(StudioPanelTab.INSPECTOR) }

                    Row(modifier = Modifier.fillMaxSize()) {
                        // Left Collapsible Scene Tree (hidden during Play Mode)
                        if (!state.isPlaying && state.isPanelExpanded) {
                            Column(
                                modifier = Modifier
                                    .width(265.dp)
                                    .fillMaxHeight()
                                    .background(StudioPanel)
                            ) {
                                PanelHeader(
                                    title = stringResource(R.string.tab_scene_tree),
                                    icon = Icons.Filled.AccountTree,
                                    onCollapse = { viewModel.togglePanelExpanded() }
                                )
                                SceneTreePanel(
                                    objects = state.objects,
                                    selectedObjectId = state.selectedObjectId,
                                    selectedNodeEntityId = state.selectedNodeEntityId,
                                    isPlaying = state.isPlaying,
                                    onSelectObject = { id, node -> viewModel.selectObject(id, node) },
                                    onToggleExpand = { viewModel.toggleObjectTreeExpand(it) },
                                    onToggleVisibility = { viewModel.toggleObjectVisibility(it) },
                                    onDeleteObject = { viewModel.deleteObject(it) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            VerticalDivider(thickness = 1.dp, color = StudioBorder)
                        }

                        // Center 3D Viewport + Optional Console
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                            ) {
                                FilamentViewport(
                                    viewportController = viewModel.viewportController,
                                    onTextureViewCreated = { viewModel.attachTextureView(it) },
                                    fps = state.fps,
                                    isPlaying = state.isPlaying,
                                    showGrid = state.showGrid,
                                    isLoadingAsset = state.isLoadingAsset,
                                    onToggleGrid = { viewModel.toggleGrid() },
                                    onResetCamera = { viewModel.resetCamera() },
                                    modifier = Modifier.fillMaxSize()
                                )

                                if (state.isPlaying) {
                                    PlayModeHudOverlay(
                                        fps = state.fps,
                                        chaseCameraEnabled = state.chaseCameraEnabled,
                                        latestConsoleMessage = state.consoleLogs.lastOrNull()?.message,
                                        onToggleChaseCamera = { viewModel.toggleChaseCamera() },
                                        onStopPlay = { viewModel.togglePlayMode() },
                                        onJoystickMove = { x, y -> viewModel.updateJoystick(x, y) },
                                        onActionButtonState = { key, pressed ->
                                            viewModel.setActionButtonPressed(key, pressed)
                                        }
                                    )
                                }
                            }

                            if (!state.isPlaying) {
                                if (state.isPanelExpanded) {
                                    HorizontalDivider(thickness = 1.dp, color = StudioBorder)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(135.dp)
                                    ) {
                                        ConsolePanel(
                                            logs = state.consoleLogs,
                                            onClear = { viewModel.clearConsole() }
                                        )
                                    }
                                } else {
                                    CollapsedPanelStrip(
                                        activeTab = state.activeTab,
                                        onExpand = { viewModel.togglePanelExpanded() }
                                    )
                                }
                            }
                        }

                        // Right Collapsible Inspector / Environment (hidden during Play Mode)
                        if (!state.isPlaying && state.isPanelExpanded) {
                            VerticalDivider(thickness = 1.dp, color = StudioBorder)
                            Column(
                                modifier = Modifier
                                    .width(320.dp)
                                    .fillMaxHeight()
                                    .background(StudioPanel)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(StudioPanelElevated),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    listOf(StudioPanelTab.INSPECTOR, StudioPanelTab.ENVIRONMENT).forEach { tab ->
                                        val selected = rightWideTab == tab
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .background(if (selected) StudioPanel else StudioPanelElevated)
                                                .clickable { rightWideTab = tab }
                                                .padding(horizontal = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = if (tab == StudioPanelTab.INSPECTOR) Icons.Filled.Tune else Icons.Filled.Landscape,
                                                contentDescription = tab.labelUz,
                                                tint = if (selected) StudioAccent else StudioTextSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = tab.labelUz,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) StudioTextPrimary else StudioTextSecondary
                                            )
                                        }
                                    }
                                    IconButton(onClick = { viewModel.togglePanelExpanded() }) {
                                        Icon(
                                            imageVector = Icons.Filled.KeyboardArrowDown,
                                            contentDescription = stringResource(R.string.cd_toggle_panel),
                                            tint = StudioTextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                HorizontalDivider(thickness = 1.dp, color = StudioBorder)

                                if (rightWideTab == StudioPanelTab.INSPECTOR) {
                                    InspectorPanel(
                                        selectedObject = selectedObject,
                                        onTransformChange = { p, r, s -> viewModel.updateSelectedTransform(p, r, s) },
                                        onResetTransform = { viewModel.resetSelectedTransform() },
                                        onPhysicsChange = { viewModel.updateSelectedPhysics(it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                } else {
                                    EnvironmentPanel(
                                        environment = state.environment,
                                        onEnvironmentChange = { viewModel.updateEnvironment(it) },
                                        onTerrainSelect = { viewModel.selectTerrainPreset(it) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Portrait Handheld Layout: Center 3D Viewport + Collapsible Bottom Tabs (hidden in Play Mode)
                    Column(modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            FilamentViewport(
                                viewportController = viewModel.viewportController,
                                onTextureViewCreated = { viewModel.attachTextureView(it) },
                                fps = state.fps,
                                isPlaying = state.isPlaying,
                                showGrid = state.showGrid,
                                isLoadingAsset = state.isLoadingAsset,
                                onToggleGrid = { viewModel.toggleGrid() },
                                onResetCamera = { viewModel.resetCamera() },
                                modifier = Modifier.fillMaxSize()
                            )

                            if (state.isPlaying) {
                                PlayModeHudOverlay(
                                    fps = state.fps,
                                    chaseCameraEnabled = state.chaseCameraEnabled,
                                    latestConsoleMessage = state.consoleLogs.lastOrNull()?.message,
                                    onToggleChaseCamera = { viewModel.toggleChaseCamera() },
                                    onStopPlay = { viewModel.togglePlayMode() },
                                    onJoystickMove = { x, y -> viewModel.updateJoystick(x, y) },
                                    onActionButtonState = { key, pressed ->
                                        viewModel.setActionButtonPressed(key, pressed)
                                    }
                                )
                            }
                        }

                        if (!state.isPlaying) {
                            HorizontalDivider(thickness = 1.dp, color = StudioBorder)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(StudioPanelElevated)
                                    .padding(horizontal = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                StudioPanelTab.entries.forEach { tab ->
                                    val selected = state.activeTab == tab && state.isPanelExpanded
                                    val tabIcon = when (tab) {
                                        StudioPanelTab.SCENE_TREE -> Icons.Filled.AccountTree
                                        StudioPanelTab.INSPECTOR -> Icons.Filled.Tune
                                        StudioPanelTab.ENVIRONMENT -> Icons.Filled.Landscape
                                        StudioPanelTab.CONSOLE -> Icons.Filled.Terminal
                                    }
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .background(if (selected) StudioPanel else StudioPanelElevated)
                                            .clickable { viewModel.selectTab(tab) }
                                            .padding(horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = tabIcon,
                                            contentDescription = tab.labelUz,
                                            tint = if (selected) StudioAccent else StudioTextSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = tab.labelUz,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) StudioTextPrimary else StudioTextSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = { viewModel.togglePanelExpanded() },
                                    modifier = Modifier.testTag("toggle_bottom_panel_button")
                                ) {
                                    Icon(
                                        imageVector = if (state.isPanelExpanded) {
                                            Icons.Filled.KeyboardArrowDown
                                        } else {
                                            Icons.Filled.KeyboardArrowUp
                                        },
                                        contentDescription = stringResource(R.string.cd_toggle_panel),
                                        tint = StudioTextPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = state.isPanelExpanded,
                                enter = expandVertically(),
                                exit = shrinkVertically()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(275.dp)
                                ) {
                                    when (state.activeTab) {
                                        StudioPanelTab.SCENE_TREE -> SceneTreePanel(
                                            objects = state.objects,
                                            selectedObjectId = state.selectedObjectId,
                                            selectedNodeEntityId = state.selectedNodeEntityId,
                                            isPlaying = state.isPlaying,
                                            onSelectObject = { id, node -> viewModel.selectObject(id, node) },
                                            onToggleExpand = { viewModel.toggleObjectTreeExpand(it) },
                                            onToggleVisibility = { viewModel.toggleObjectVisibility(it) },
                                            onDeleteObject = { viewModel.deleteObject(it) }
                                        )

                                        StudioPanelTab.INSPECTOR -> InspectorPanel(
                                            selectedObject = selectedObject,
                                            onTransformChange = { p, r, s -> viewModel.updateSelectedTransform(p, r, s) },
                                            onResetTransform = { viewModel.resetSelectedTransform() },
                                            onPhysicsChange = { viewModel.updateSelectedPhysics(it) }
                                        )

                                        StudioPanelTab.ENVIRONMENT -> EnvironmentPanel(
                                            environment = state.environment,
                                            onEnvironmentChange = { viewModel.updateEnvironment(it) },
                                            onTerrainSelect = { viewModel.selectTerrainPreset(it) }
                                        )

                                        StudioPanelTab.CONSOLE -> ConsolePanel(
                                            logs = state.consoleLogs,
                                            onClear = { viewModel.clearConsole() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Transient status toast banner
        state.statusBanner?.let { banner ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = StudioPanelElevated,
                border = BorderStroke(1.dp, StudioPlayGreen),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
            ) {
                Text(
                    text = banner,
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioTextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }

    if (state.showScriptDialog) {
        ScriptEditorDialog(
            initialCode = state.scriptCode,
            initialErrorLine = state.scriptErrorLine,
            onSaveCode = { viewModel.updateScriptCode(it) },
            onValidateSyntax = { viewModel.validateScript() },
            onResetTemplate = { viewModel.resetScriptTemplate() },
            onDismiss = { viewModel.openScriptDialog(false) }
        )
    }

    if (state.showAiBridgeDialog) {
        AiBridgeDialog(
            buildPrompt = { goal -> viewModel.buildAiBridgePrompt(goal) },
            onApplyScriptFromAi = { code ->
                viewModel.updateScriptCode(code)
                viewModel.validateScript()
            },
            onDismiss = { viewModel.openAiBridgeDialog(false) }
        )
    }

    if (state.showProjectDialog) {
        ProjectManagerDialog(
            currentProjectName = state.projectName,
            savedProjects = state.savedProjects,
            onSaveProject = { viewModel.saveProjectLocally(it) },
            onLoadProject = { viewModel.loadSavedProject(it) },
            onExportZipClick = { suggestedName -> zipExportLauncher.launch(suggestedName) },
            onDismiss = { viewModel.openProjectDialog(false) }
        )
    }
}

@Composable
private fun PanelHeader(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onCollapse: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(StudioPanelElevated)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = StudioAccent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextPrimary
            )
        }
        IconButton(onClick = onCollapse) {
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(R.string.cd_toggle_panel),
                tint = StudioTextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
    HorizontalDivider(thickness = 1.dp, color = StudioBorder)
}

@Composable
private fun CollapsedPanelStrip(
    activeTab: StudioPanelTab,
    onExpand: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(StudioPanelElevated)
            .clickable(onClick = onExpand)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Panellarni ochish (${activeTab.labelUz})",
            style = MaterialTheme.typography.labelMedium,
            color = StudioTextSecondary
        )
        Icon(
            imageVector = Icons.Filled.KeyboardArrowUp,
            contentDescription = stringResource(R.string.cd_toggle_panel),
            tint = StudioTextPrimary,
            modifier = Modifier.size(20.dp)
        )
    }
}
