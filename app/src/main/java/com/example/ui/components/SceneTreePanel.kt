package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.model.SceneObjectState
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentMuted
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun SceneTreePanel(
    objects: List<SceneObjectState>,
    selectedObjectId: String?,
    selectedNodeEntityId: Int?,
    isPlaying: Boolean,
    onSelectObject: (objectId: String, nodeEntityId: Int?) -> Unit,
    onToggleExpand: (objectId: String) -> Unit,
    onToggleVisibility: (objectId: String) -> Unit,
    onDeleteObject: (objectId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (objects.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(StudioPanel)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.AccountTree,
                contentDescription = null,
                tint = StudioTextMuted,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = "Sahnada obyektlar yo\u2018q. + .GLB Model yoki + Primitiv tugmasidan foydalaning.",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPanel)
            .testTag("scene_tree_list"),
        contentPadding = PaddingValues(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        items(objects, key = { it.id }) { obj ->
            val isSelected = obj.id == selectedObjectId
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) StudioAccentMuted.copy(alpha = 0.45f) else StudioPanelElevated,
                border = BorderStroke(1.dp, if (isSelected) StudioAccent else StudioBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onSelectObject(obj.id, obj.nodes.firstOrNull()?.entityId) }
                            .padding(start = 4.dp, end = 4.dp)
                            .testTag("scene_object_${obj.name}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { onToggleExpand(obj.id) }) {
                            Icon(
                                imageVector = if (obj.isExpandedInTree) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = stringResource(R.string.cd_toggle_panel),
                                tint = StudioTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ViewInAr,
                            contentDescription = null,
                            tint = if (isSelected) StudioAccent else StudioTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = obj.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = StudioTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${obj.sourceLabel} • ${obj.nodes.size} qism",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onToggleVisibility(obj.id) },
                            modifier = Modifier.testTag("toggle_visibility_${obj.name}")
                        ) {
                            Icon(
                                imageVector = if (obj.visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = stringResource(R.string.cd_toggle_visibility),
                                tint = if (obj.visible) StudioTextPrimary else StudioTextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (!isPlaying) {
                            IconButton(
                                onClick = { onDeleteObject(obj.id) },
                                modifier = Modifier.testTag("delete_object_${obj.name}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = stringResource(R.string.cd_delete_object),
                                    tint = StudioTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    // Child glTF Nodes / Meshes
                    if (obj.isExpandedInTree && obj.nodes.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 10.dp, bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            obj.nodes.forEach { node ->
                                val nodeSelected = isSelected && node.entityId == selectedNodeEntityId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .background(
                                            color = if (nodeSelected) StudioAccent.copy(alpha = 0.16f) else StudioPanel.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(6.dp)
                                        )
                                        .clickable { onSelectObject(obj.id, node.entityId) }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Spacer(modifier = Modifier.width((node.depth * 10).dp))
                                    Text(
                                        text = if (node.hasRenderable) "Mesh" else "Node",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (node.hasRenderable) StudioAccent else StudioTextMuted
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = node.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = StudioTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
