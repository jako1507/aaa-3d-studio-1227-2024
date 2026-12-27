package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.model.PrimitiveType
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioStopRed
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun StudioTopToolbar(
    projectName: String,
    isPlaying: Boolean,
    onImportGlbClick: () -> Unit,
    onAddPrimitive: (PrimitiveType) -> Unit,
    onOpenAiBridge: () -> Unit,
    onOpenScriptEditor: () -> Unit,
    onOpenProjectMenu: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    var primitiveMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioPanel)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = StudioPanelElevated,
                    border = BorderStroke(1.dp, StudioBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ViewInAr,
                            contentDescription = stringResource(R.string.app_name),
                            tint = StudioAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                text = "AAA 3D STUDIO",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = StudioTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = projectName,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Button(
                onClick = onTogglePlay,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isPlaying) StudioStopRed else StudioPlayGreen,
                    contentColor = StudioTextPrimary
                ),
                shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("play_stop_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) stringResource(R.string.action_stop) else stringResource(R.string.action_play),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isPlaying) stringResource(R.string.action_stop) else "${stringResource(R.string.action_play)} (Play)",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarActionButton(
                text = stringResource(R.string.action_add_glb),
                icon = Icons.Filled.AddBox,
                accented = true,
                enabled = !isPlaying,
                onClick = onImportGlbClick,
                testTag = "import_glb_button"
            )

            Box {
                ToolbarActionButton(
                    text = stringResource(R.string.action_add_primitive),
                    icon = Icons.Filled.ViewInAr,
                    accented = false,
                    enabled = !isPlaying,
                    onClick = { primitiveMenuExpanded = true },
                    testTag = "add_primitive_button"
                )
                DropdownMenu(
                    expanded = primitiveMenuExpanded,
                    onDismissRequest = { primitiveMenuExpanded = false },
                    modifier = Modifier
                        .background(StudioPanelElevated)
                        .border(1.dp, StudioBorder, RoundedCornerShape(6.dp))
                ) {
                    PrimitiveType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = type.labelUz,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = StudioTextPrimary
                                )
                            },
                            onClick = {
                                primitiveMenuExpanded = false
                                onAddPrimitive(type)
                            },
                            modifier = Modifier.testTag("primitive_item_${type.name.lowercase()}")
                        )
                    }
                }
            }

            ToolbarActionButton(
                text = stringResource(R.string.action_ai_bridge),
                icon = Icons.Filled.AutoAwesome,
                accented = false,
                enabled = true,
                onClick = onOpenAiBridge,
                testTag = "ai_bridge_button"
            )

            ToolbarActionButton(
                text = stringResource(R.string.action_script),
                icon = Icons.Filled.Code,
                accented = false,
                enabled = true,
                onClick = onOpenScriptEditor,
                testTag = "script_editor_button"
            )

            ToolbarActionButton(
                text = stringResource(R.string.action_project),
                icon = Icons.Filled.FolderOpen,
                accented = false,
                enabled = !isPlaying,
                onClick = onOpenProjectMenu,
                testTag = "project_manager_button"
            )
        }

        HorizontalDivider(thickness = 1.dp, color = StudioBorder)
    }
}

@Composable
private fun ToolbarActionButton(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accented: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (accented && enabled) StudioAccent else StudioBorder),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (accented && enabled) StudioAccent.copy(alpha = 0.14f) else StudioPanelElevated,
            contentColor = StudioTextPrimary,
            disabledContainerColor = StudioPanel,
            disabledContentColor = StudioTextSecondary.copy(alpha = 0.5f)
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = text,
            tint = if (accented && enabled) StudioAccent else StudioTextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}
