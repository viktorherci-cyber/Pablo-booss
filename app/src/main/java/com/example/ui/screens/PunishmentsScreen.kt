package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.database.PunishmentTemplateEntity
import com.example.punishment_system.PunishmentManager
import com.example.ui.components.CommandCodePill
import com.example.ui.components.TacticalCard
import com.example.ui.components.punishmentIconForKey
import com.example.ui.theme.AdminBlue
import com.example.ui.theme.AdminBlueBright
import com.example.ui.theme.AdminBlueContainer
import com.example.ui.theme.GraphiteBorder
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AdminToolsViewModel

@Composable
fun PunishmentsScreen(
    viewModel: AdminToolsViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val templates by viewModel.punishments.collectAsStateWithLifecycle()
    val target by viewModel.targetPlayer.collectAsStateWithLifecycle()

    var manualIdInput by remember(target?.playerId) { mutableStateOf(target?.playerId?.toString().orEmpty()) }
    var editingTemplate by remember { mutableStateOf<PunishmentTemplateEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    var previewTemplate by remember { mutableStateOf<PunishmentTemplateEntity?>(null) }
    var previewDuration by remember { mutableIntStateOf(40) }

    Scaffold(
        containerColor = ObsidianBg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingTemplate = null
                    showEditor = true
                },
                containerColor = AdminBlue,
                modifier = Modifier.testTag("add_punishment_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Добавить шаблон наказания", tint = TextPrimary)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("punishments_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад", tint = TextPrimary)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text("Система наказаний", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
                        Text(
                            text = "Синхронизирована с независимой плавающей панелью",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            // Target Player ID Selector
            item {
                TacticalCard(borderColor = AdminBlue.copy(alpha = 0.45f)) {
                    Text(
                        text = target?.let { "Выбран игрок: ${it.nickName} [${it.playerId}]" }
                            ?: "Игрок не выбран — укажите ID",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (target != null) AdminBlueBright else TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualIdInput,
                            onValueChange = { manualIdInput = it.filter(Char::isDigit).take(5) },
                            label = { Text("ID игрока") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("punish_player_id_input")
                        )
                        Button(
                            onClick = {
                                val parsed = manualIdInput.toIntOrNull()
                                if (parsed != null) {
                                    viewModel.setManualPlayer(parsed)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(54.dp)
                        ) {
                            Text("Выбрать")
                        }
                    }
                }
            }

            // Preview Confirmation Box (NEVER sends without confirmation!)
            previewTemplate?.let { tpl ->
                val activeTarget = target
                if (activeTarget != null) {
                    val preview = PunishmentManager.buildPreview(activeTarget, tpl, previewDuration)
                    item {
                        TacticalCard(borderColor = StatusGreen.copy(alpha = 0.7f)) {
                            Text("Предварительный просмотр", style = MaterialTheme.typography.labelMedium, color = StatusGreen)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("Игрок: ${preview.playerNick} • ID: ${preview.playerId}", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text("Нарушение: ${tpl.code} (${tpl.name})", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            Spacer(modifier = Modifier.height(8.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(PunishmentManager.PRESET_DURATIONS) { mins ->
                                    FilterChip(
                                        selected = previewDuration == mins,
                                        onClick = { previewDuration = mins },
                                        label = { Text("${mins} мин") }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            CommandCodePill(preview.command)
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        viewModel.confirmPunishment(context, tpl, previewDuration)
                                        previewTemplate = null
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = StatusGreen),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("confirm_punishment_btn")
                                ) {
                                    Text("ПОДТВЕРДИТЬ", color = ObsidianBg)
                                }
                                OutlinedButton(
                                    onClick = { previewTemplate = null },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, GraphiteBorder),
                                    modifier = Modifier.weight(0.6f)
                                ) {
                                    Text("ОТМЕНА", color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }

            // Violation templates list
            items(templates, key = { it.id }) { tpl ->
                TacticalCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AdminBlueContainer
                        ) {
                            Icon(
                                imageVector = punishmentIconForKey(tpl.iconKey),
                                contentDescription = tpl.name,
                                tint = AdminBlueBright,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(tpl.name, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = ObsidianBg
                                ) {
                                    Text(
                                        tpl.code,
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AdminBlueBright,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${tpl.commandTemplate}  •  ${tpl.defaultMinutes} мин",
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            if (tpl.description.isNotBlank()) {
                                Text(tpl.description, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                        }
                        IconButton(onClick = {
                            editingTemplate = tpl
                            showEditor = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Редактировать", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { viewModel.deletePunishment(tpl) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить", tint = StatusRed, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (target == null && manualIdInput.toIntOrNull() != null) {
                                viewModel.setManualPlayer(manualIdInput.toInt())
                            }
                            previewTemplate = tpl
                            previewDuration = tpl.defaultMinutes
                        },
                        enabled = target != null || manualIdInput.toIntOrNull() != null,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Rounded.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Сформировать ${tpl.code}")
                    }
                }
            }
        }
    }

    if (showEditor) {
        PunishmentEditorDialog(
            initial = editingTemplate,
            onDismiss = { showEditor = false },
            onSave = { entity ->
                viewModel.savePunishment(entity)
                showEditor = false
            }
        )
    }
}

@Composable
private fun PunishmentEditorDialog(
    initial: PunishmentTemplateEntity?,
    onDismiss: () -> Unit,
    onSave: (PunishmentTemplateEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var code by remember { mutableStateOf(initial?.code.orEmpty()) }
    var command by remember { mutableStateOf(initial?.commandTemplate ?: "/jail {ID} {TIME} ") }
    var minutes by remember { mutableStateOf((initial?.defaultMinutes ?: 40).toString()) }
    var desc by remember { mutableStateOf(initial?.description.orEmpty()) }
    var iconKey by remember { mutableStateOf(initial?.iconKey ?: "gavel") }
    var isQuick by remember { mutableStateOf(initial?.isQuick ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новый шаблон наказания" else "Изменить шаблон") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название (напр. Deathmatch)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().take(8) },
                    label = { Text("Сокращение (DM, DB, TK...)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = command,
                    onValueChange = { command = it },
                    label = { Text("Команда ({ID} {TIME})") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minutes,
                    onValueChange = { minutes = it.filter(Char::isDigit).take(4) },
                    label = { Text("Время по умолчанию (мин)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Описание") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isQuick, onCheckedChange = { isQuick = it })
                    Text("Показывать в «Быстрых наказаниях»", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = minutes.toIntOrNull()?.coerceIn(1, 9999) ?: 30
                    if (name.isNotBlank() && code.isNotBlank() && command.isNotBlank()) {
                        onSave(
                            PunishmentTemplateEntity(
                                id = initial?.id ?: 0L,
                                name = name.trim(),
                                code = code.trim(),
                                commandTemplate = command.trim(),
                                defaultMinutes = mins,
                                description = desc.trim(),
                                iconKey = iconKey,
                                isQuick = isQuick,
                                sortOrder = initial?.sortOrder ?: 99
                            )
                        )
                    }
                }
            ) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}
