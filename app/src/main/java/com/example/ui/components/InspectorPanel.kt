package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.model.ColliderShape
import com.example.engine.model.PhysicsConfig
import com.example.engine.model.SceneObjectState
import com.example.engine.model.Vec3
import com.example.ui.theme.AxisXRed
import com.example.ui.theme.AxisYGreen
import com.example.ui.theme.AxisZBlue
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentMuted
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioTextMuted
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InspectorPanel(
    selectedObject: SceneObjectState?,
    onTransformChange: (position: Vec3?, rotation: Vec3?, scale: Vec3?) -> Unit,
    onResetTransform: () -> Unit,
    onPhysicsChange: (PhysicsConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    if (selectedObject == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(StudioPanel)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Tune,
                contentDescription = null,
                tint = StudioTextMuted,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = stringResource(R.string.inspector_empty),
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPanel)
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
            .testTag("inspector_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = StudioPanelElevated,
            border = BorderStroke(1.dp, StudioBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedObject.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioTextPrimary
                    )
                    Text(
                        text = selectedObject.sourceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioTextSecondary
                    )
                }
                IconButton(
                    onClick = onResetTransform,
                    modifier = Modifier.testTag("inspector_reset_transform")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.cd_reset_transform),
                        tint = StudioAccent,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Transform Section
        InspectorSectionCard(title = stringResource(R.string.section_transform)) {
            Vec3SliderGroup(
                label = stringResource(R.string.label_position),
                value = selectedObject.position,
                range = -15f..15f,
                unitSuffix = "m",
                onValueChange = { onTransformChange(it, null, null) }
            )
            HorizontalDivider(thickness = 1.dp, color = StudioBorder, modifier = Modifier.padding(vertical = 8.dp))
            Vec3SliderGroup(
                label = stringResource(R.string.label_rotation),
                value = selectedObject.rotation,
                range = -180f..180f,
                unitSuffix = "\u00b0",
                onValueChange = { onTransformChange(null, it, null) }
            )
            HorizontalDivider(thickness = 1.dp, color = StudioBorder, modifier = Modifier.padding(vertical = 8.dp))
            Vec3SliderGroup(
                label = stringResource(R.string.label_scale),
                value = selectedObject.scale,
                range = 0.1f..5.0f,
                unitSuffix = "x",
                onValueChange = { onTransformChange(null, null, it) }
            )
        }

        // Physics & Collider Section
        InspectorSectionCard(title = stringResource(R.string.section_physics)) {
            val physics = selectedObject.physics

            PhysicsSwitchRow(
                label = stringResource(R.string.label_gravity),
                checked = physics.gravityEnabled,
                onCheckedChange = { onPhysicsChange(physics.copy(gravityEnabled = it)) },
                testTag = "inspector_gravity_switch"
            )

            PhysicsSwitchRow(
                label = stringResource(R.string.label_static_body),
                checked = physics.isStatic,
                onCheckedChange = { onPhysicsChange(physics.copy(isStatic = it)) },
                testTag = "inspector_static_switch"
            )

            Spacer(modifier = Modifier.height(6.dp))
            PhysicsSliderRow(
                label = stringResource(R.string.label_mass),
                valueText = "%.1f kg".format(physics.mass),
                value = physics.mass,
                range = 0.1f..50.0f,
                onValueChange = { onPhysicsChange(physics.copy(mass = it)) },
                testTag = "inspector_mass_slider"
            )

            PhysicsSliderRow(
                label = stringResource(R.string.label_friction),
                valueText = "%.2f".format(physics.friction),
                value = physics.friction,
                range = 0.0f..1.0f,
                onValueChange = { onPhysicsChange(physics.copy(friction = it)) },
                testTag = "inspector_friction_slider"
            )

            PhysicsSliderRow(
                label = stringResource(R.string.label_restitution),
                valueText = "%.2f".format(physics.restitution),
                value = physics.restitution,
                range = 0.0f..1.0f,
                onValueChange = { onPhysicsChange(physics.copy(restitution = it)) },
                testTag = "inspector_restitution_slider"
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.label_collision),
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextPrimary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ColliderShape.entries.forEach { shape ->
                    val selected = physics.colliderShape == shape
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) StudioAccentMuted else StudioPanel,
                        border = BorderStroke(1.dp, if (selected) StudioAccent else StudioBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { onPhysicsChange(physics.copy(colliderShape = shape)) }
                            .testTag("collider_chip_${shape.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = shape.labelUz,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) StudioTextPrimary else StudioTextSecondary
                            )
                        }
                    }
                }
            }
        }

        if (selectedObject.animations.isNotEmpty()) {
            InspectorSectionCard(title = "GLTF ANIMATSIYALAR (${selectedObject.animations.size})") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectedObject.animations.forEach { animName ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = StudioPanel,
                            border = BorderStroke(1.dp, StudioBorder)
                        ) {
                            Text(
                                text = animName,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhysicsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = StudioTextPrimary
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = StudioTextPrimary,
                checkedTrackColor = StudioAccent,
                uncheckedThumbColor = StudioTextSecondary,
                uncheckedTrackColor = StudioPanel
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun PhysicsSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextPrimary
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                color = StudioAccent
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = StudioAccent,
                activeTrackColor = StudioAccent,
                inactiveTrackColor = StudioBorder
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun InspectorSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = StudioPanelElevated,
        border = BorderStroke(1.dp, StudioBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            content()
        }
    }
}

@Composable
private fun Vec3SliderGroup(
    label: String,
    value: Vec3,
    range: ClosedFloatingPointRange<Float>,
    unitSuffix: String,
    onValueChange: (Vec3) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = StudioTextPrimary,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        AxisSliderRow(
            axis = "X",
            axisColor = AxisXRed,
            value = value.x,
            range = range,
            unitSuffix = unitSuffix,
            onValueChange = { onValueChange(value.copy(x = it)) }
        )
        AxisSliderRow(
            axis = "Y",
            axisColor = AxisYGreen,
            value = value.y,
            range = range,
            unitSuffix = unitSuffix,
            onValueChange = { onValueChange(value.copy(y = it)) }
        )
        AxisSliderRow(
            axis = "Z",
            axisColor = AxisZBlue,
            value = value.z,
            range = range,
            unitSuffix = unitSuffix,
            onValueChange = { onValueChange(value.copy(z = it)) }
        )
    }
}

@Composable
private fun AxisSliderRow(
    axis: String,
    axisColor: Color,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unitSuffix: String,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(4.dp),
            color = axisColor.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, axisColor.copy(alpha = 0.55f))
        ) {
            Text(
                text = axis,
                style = MaterialTheme.typography.labelSmall,
                color = axisColor,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = axisColor,
                activeTrackColor = axisColor,
                inactiveTrackColor = StudioBorder
            ),
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "%.2f%s".format(value, unitSuffix),
            style = MaterialTheme.typography.labelSmall,
            color = StudioTextPrimary,
            modifier = Modifier.width(56.dp)
        )
    }
}
