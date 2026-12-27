package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.scripting.ScriptValidationResult
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioAccent
import com.example.ui.theme.StudioBackground
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioPanel
import com.example.ui.theme.StudioPanelElevated
import com.example.ui.theme.StudioPlayGreen
import com.example.ui.theme.StudioStopRed
import com.example.ui.theme.StudioTextPrimary
import com.example.ui.theme.StudioTextSecondary

@Composable
fun ScriptEditorDialog(
    initialCode: String,
    initialErrorLine: Int?,
    onSaveCode: (String) -> Unit,
    onValidateSyntax: (String) -> ScriptValidationResult,
    onResetTemplate: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var draftCode by remember(initialCode) { mutableStateOf(initialCode) }
    var validationResult by remember(initialErrorLine) {
        mutableStateOf(
            if (initialErrorLine != null) {
                ScriptValidationResult(false, initialErrorLine, "$initialErrorLine-qatorda xatolik aniqlandi")
            } else null
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 700.dp)
                .testTag("script_editor_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Code,
                            contentDescription = null,
                            tint = StudioAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Rhino JS Skript Muharriri",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioTextPrimary
                            )
                            Text(
                                text = "studio_script.js (org.mozilla:rhino:1.7.14)",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Yopish",
                            tint = StudioTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = StudioBorder)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = draftCode,
                        onValueChange = {
                            draftCode = it
                            validationResult = null
                        },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = StudioTextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = StudioBackground,
                            unfocusedContainerColor = StudioBackground,
                            focusedBorderColor = if (validationResult?.isValid == false) StudioStopRed else StudioAccent,
                            unfocusedBorderColor = if (validationResult?.isValid == false) StudioStopRed else StudioBorder
                        ),
                        minLines = 12,
                        maxLines = 18,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("script_code_input")
                    )

                    validationResult?.let { res ->
                        val isOk = res.isValid
                        val errLineText = res.errorLine?.let { ln ->
                            val lines = draftCode.lines()
                            lines.getOrNull(ln - 1)?.trim()?.take(80)
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isOk) StudioPlayGreen.copy(alpha = 0.14f) else StudioStopRed.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, if (isOk) StudioPlayGreen else StudioStopRed),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (isOk) Icons.Filled.CheckCircleOutline else Icons.Filled.ErrorOutline,
                                        contentDescription = null,
                                        tint = if (isOk) StudioPlayGreen else StudioStopRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = res.message,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioTextPrimary
                                    )
                                }
                                if (!isOk && !errLineText.isNullOrBlank()) {
                                    Text(
                                        text = "${res.errorLine}-qator: $errLineText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StudioTextSecondary,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = StudioBorder)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            val pasted = readClipboardText(context)
                            if (!pasted.isNullOrBlank()) {
                                draftCode = cleanMarkdownFences(pasted)
                                validationResult = null
                            }
                        },
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("script_paste_button")
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Joylash", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Joylash", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = onResetTemplate,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = "Namuna", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Namuna", style = MaterialTheme.typography.labelLarge)
                    }

                    OutlinedButton(
                        onClick = {
                            onSaveCode(draftCode)
                            validationResult = onValidateSyntax(draftCode)
                        },
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("script_validate_button")
                    ) {
                        Icon(Icons.Filled.CheckCircleOutline, contentDescription = "Tekshirish", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tekshirish", style = MaterialTheme.typography.labelLarge)
                    }

                    Button(
                        onClick = {
                            onSaveCode(draftCode)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccent),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("script_save_button")
                    ) {
                        Text("Saqlash", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun AiBridgeDialog(
    buildPrompt: (String) -> String,
    onApplyScriptFromAi: (String) -> ScriptValidationResult,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var userGoal by remember { mutableStateOf("") }
    var aiResponseCode by remember { mutableStateOf("") }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var isErrorFeedback by remember { mutableStateOf(false) }

    val generatedPrompt = remember(userGoal) { buildPrompt(userGoal) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 720.dp)
                .testTag("ai_bridge_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = StudioAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "AI Ko\u2018prik (Qwen / Google AI Studio)",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioTextPrimary
                            )
                            Text(
                                text = "Bepul tashqi AI uchun tayyor texnik prompt va JS qabul qiluvchi",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Yopish",
                            tint = StudioTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = StudioBorder)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "1-QADAM: O\u2018yin g\u2018oyangizni yozing (barcha .GLB tugunlar va JS API avtomatik qo\u2018shiladi)",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )
                    OutlinedTextField(
                        value = userGoal,
                        onValueChange = { userGoal = it },
                        placeholder = {
                            Text(
                                "Masalan: Bu qiruvchi samolyot uchsin, raketa otsin va dushman nishonlarini yo\u2018q qilsin",
                                style = MaterialTheme.typography.bodySmall,
                                color = StudioTextSecondary
                            )
                        },
                        textStyle = MaterialTheme.typography.bodySmall.copy(color = StudioTextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = StudioBackground,
                            unfocusedContainerColor = StudioBackground,
                            focusedBorderColor = StudioAccent,
                            unfocusedBorderColor = StudioBorder
                        ),
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = StudioBackground,
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = generatedPrompt.take(420) + if (generatedPrompt.length > 420) "\n..." else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioTextSecondary,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            copyToClipboard(context, generatedPrompt)
                            isErrorFeedback = false
                            feedbackMessage = "To\u2018liq sahna prompti buferga nusxalandi! Endi Qwen yoki AI Studio'ga tashlang."
                        },
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, StudioAccent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("ai_copy_prompt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            tint = StudioAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Promptni Nusxalash",
                            style = MaterialTheme.typography.labelLarge,
                            color = StudioTextPrimary
                        )
                    }

                    HorizontalDivider(thickness = 1.dp, color = StudioBorder)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "2-QADAM: AI qaytargan JS kodini joylashtiring",
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val pasted = readClipboardText(context)
                                if (!pasted.isNullOrBlank()) {
                                    aiResponseCode = cleanMarkdownFences(pasted)
                                    isErrorFeedback = false
                                    feedbackMessage = "Buferdan JS kodi joylashtirildi."
                                }
                            },
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, StudioBorder),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Filled.ContentPaste, contentDescription = "Buferdan", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buferdan", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    OutlinedTextField(
                        value = aiResponseCode,
                        onValueChange = { aiResponseCode = it },
                        placeholder = {
                            Text(
                                "function onUpdate(dt) { ... }",
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioTextSecondary
                            )
                        },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = StudioTextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = StudioBackground,
                            unfocusedContainerColor = StudioBackground,
                            focusedBorderColor = StudioAccent,
                            unfocusedBorderColor = StudioBorder
                        ),
                        minLines = 5,
                        maxLines = 9,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_response_code_input")
                    )

                    feedbackMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isErrorFeedback) StudioStopRed else StudioPlayGreen
                        )
                    }
                }

                HorizontalDivider(thickness = 1.dp, color = StudioBorder)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, StudioBorder),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Bekor qilish", style = MaterialTheme.typography.labelLarge)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (aiResponseCode.isNotBlank()) {
                                val cleaned = cleanMarkdownFences(aiResponseCode)
                                val validation = onApplyScriptFromAi(cleaned)
                                if (validation.isValid) {
                                    onDismiss()
                                } else {
                                    isErrorFeedback = true
                                    feedbackMessage = "Sintaksis xatosi (${validation.message}). Skript muharririda tekshiring."
                                }
                            } else {
                                isErrorFeedback = true
                                feedbackMessage = "Avval AI JS kodini kiriting."
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioAccent),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("ai_apply_script_button")
                    ) {
                        Text("Skriptga qo\u2018llash", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
fun ProjectManagerDialog(
    currentProjectName: String,
    savedProjects: List<String>,
    onSaveProject: (String) -> Unit,
    onLoadProject: (String) -> Unit,
    onExportZipClick: (suggestedFileName: String) -> Unit,
    onDismiss: () -> Unit
) {
    var projectNameInput by remember(currentProjectName) { mutableStateOf(currentProjectName) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = StudioPanel,
            border = BorderStroke(1.dp, StudioBorder),
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 640.dp)
                .testTag("project_manager_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = StudioAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Loyihani Saqlash va .ZIP Eksport",
                            style = MaterialTheme.typography.titleMedium,
                            color = StudioTextPrimary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Yopish",
                            tint = StudioTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 1.dp, color = StudioBorder)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "LOYIHA NOMI",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )
                    OutlinedTextField(
                        value = projectNameInput,
                        onValueChange = { projectNameInput = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = StudioTextPrimary),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = StudioBackground,
                            unfocusedContainerColor = StudioBackground,
                            focusedBorderColor = StudioAccent,
                            unfocusedBorderColor = StudioBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("project_name_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onSaveProject(projectNameInput)
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = StudioAccent),
                            shape = RoundedCornerShape(6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_project_button")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Xotiraga saqlash", style = MaterialTheme.typography.labelLarge)
                        }

                        OutlinedButton(
                            onClick = {
                                val clean = projectNameInput.trim().ifBlank { "Sahna_01" }
                                onExportZipClick("AAA_3D_${clean}.zip")
                                onDismiss()
                            },
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, StudioAccent),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_zip_button")
                        ) {
                            Icon(Icons.Filled.Archive, contentDescription = null, tint = StudioAccent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(".ZIP Eksport", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    HorizontalDivider(thickness = 1.dp, color = StudioBorder)

                    Text(
                        text = "SAQLANGAN LOYIHALAR (${savedProjects.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = StudioTextSecondary
                    )

                    if (savedProjects.isEmpty()) {
                        Text(
                            text = "Hali saqlangan loyihalar yo\u2018q.",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioTextSecondary
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            savedProjects.forEach { proj ->
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = StudioPanelElevated,
                                    border = BorderStroke(1.dp, StudioBorder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { onLoadProject(proj) }
                                        .testTag("load_project_$proj")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = proj,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = StudioTextPrimary
                                        )
                                        Text(
                                            text = "Ochish",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = StudioAccent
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
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return
    cm.setPrimaryClip(ClipData.newPlainText("AAA 3D Studio", text))
}

private fun readClipboardText(context: Context): String? {
    val cm = context.getSystemService(ClipboardManager::class.java) ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount <= 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

private fun cleanMarkdownFences(raw: String): String {
    var s = raw.trim()
    if (s.startsWith("```javascript")) s = s.removePrefix("```javascript")
    else if (s.startsWith("```js")) s = s.removePrefix("```js")
    else if (s.startsWith("```")) s = s.removePrefix("```")
    if (s.endsWith("```")) s = s.removeSuffix("```")
    return s.trim()
}
