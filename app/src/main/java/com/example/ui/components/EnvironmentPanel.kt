package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.engine.model.EnvironmentColorPreset
import com.example.engine.model.EnvironmentConfig
import com.example.engine.model.TerrainPreset
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioAccentMuted
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EnvironmentPanel(
    environment: EnvironmentConfig,
    onEnvironmentChange: (EnvironmentConfig) -> Unit,
    onTerrainSelect: (TerrainPreset) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioPanel)
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
            .testTag("environment_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Sun & Sky Lighting
        EnvCard(title = "QUYOSH VA YORUG\u2018LIK") {
            EnvSlider(
                label = "Quyosh balandligi",
                valueText = "${environment.sunElevationDeg.toInt()}\u00b0",
                value = environment.sunElevationDeg,
                range = 5f..88f,
                onValueChange = { onEnvironmentChange(environment.copy(sunElevationDeg = it)) },
                testTag = "env_sun_elevation"
            )
            EnvSlider(
                label = "Quyosh yorqinligi",
                valueText = "${(environment.sunIntensity / 1000f).toInt()}k lx",
                value = environment.sunIntensity,
                range = 10_000f..150_000f,
                onValueChange = { onEnvironmentChange(environment.copy(sunIntensity = it)) },
                testTag = "env_sun_intensity"
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Osmon (Skybox) rangi",
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextPrimary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            ColorPresetChips(
                selected = environment.skyboxColor,
                onSelect = { onEnvironmentChange(environment.copy(skyboxColor = it)) },
                testTagPrefix = "skybox"
            )
        }

        // Atmospheric Fog
        EnvCard(title = "ATMOSFERA TUMANI (FOG)") {
            EnvSlider(
                label = "Tuman zichligi",
                valueText = "%.3f".format(environment.fogDensity),
                value = environment.fogDensity,
                range = 0.0f..0.06f,
                onValueChange = { onEnvironmentChange(environment.copy(fogDensity = it)) },
                testTag = "env_fog_density"
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Tuman rangi",
                style = MaterialTheme.typography.bodyMedium,
                color = StudioTextPrimary,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            ColorPresetChips(
                selected = environment.fogColor,
                onSelect = { onEnvironmentChange(environment.copy(fogColor = it)) },
                testTagPrefix = "fog"
            )
        }

        // 3D Terrain Generator
        EnvCard(title = "3D YER RELYEFI (TERRAIN)") {
            Text(
                text = "Sahnaga tayyor 3D relyef qo\u2018shish (fizika bilan to\u2018liq ishlaydi):",
                style = MaterialTheme.typography.bodySmall,
                color = StudioTextSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TerrainPreset.entries.forEach { preset ->
                    val selected = environment.terrainPreset == preset
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (selected) StudioAccentMuted else StudioPanel,
                        border = BorderStroke(1.dp, if (selected) StudioAccent else StudioBorder),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { onTerrainSelect(preset) }
                            .testTag("terrain_preset_${preset.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = preset.labelUz,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) StudioTextPrimary else StudioTextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EnvCard(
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
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = StudioTextSecondary,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            content()
        }
    }
}

@Composable
private fun EnvSlider(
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPresetChips(
    selected: EnvironmentColorPreset,
    onSelect: (EnvironmentColorPreset) -> Unit,
    testTagPrefix: String
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EnvironmentColorPreset.entries.forEach { preset ->
            val isSelected = selected == preset
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isSelected) StudioAccentMuted else StudioPanel,
                border = BorderStroke(1.dp, if (isSelected) StudioAccent else StudioBorder),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clickable { onSelect(preset) }
                    .testTag("${testTagPrefix}_${preset.name.lowercase()}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .background(Color(preset.r, preset.g, preset.b, 1f), CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = preset.labelUz,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) StudioTextPrimary else StudioTextSecondary
                    )
                }
            }
        }
    }
}
