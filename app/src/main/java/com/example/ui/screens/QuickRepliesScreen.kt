package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AdminToolsHub
import com.example.database.QuickReplyEntity
import com.example.ui.components.EmptyStateBox
import com.example.ui.components.SectionHeader
import com.example.ui.components.TacticalCard
import com.example.ui.theme.AdminBlue
import com.example.ui.theme.AdminBlueBright
import com.example.ui.theme.AdminBlueContainer
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AdminToolsViewModel

@Composable
fun QuickRepliesScreen(viewModel: AdminToolsViewModel) {
    val context = LocalContext.current
    val replies by viewModel.quickReplies.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val target by viewModel.targetPlayer.collectAsStateWithLifecycle()

    var editingItem by remember { mutableStateOf<QuickReplyEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = ObsidianBg,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingItem = null
                    showEditor = true
                },
                containerColor = AdminBlue,
                modifier = Modifier.testTag("add_quick_reply_fab")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Добавить ответ", tint = TextPrimary)
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SectionHeader(
                    title = "Быстрые ответы и команды",
                    subtitle = "Синхронизируются с Admin Keyboard. Поддерживается переменная {ID}"
                )
            }

            item {
                TacticalCard(borderColor = AdminBlue.copy(alpha = 0.4f)) {
                    Text(
                        text = "Шаблон для кнопки «Следить» (/ans)",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = settings.activeFollowAnswerTemplate,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ObsidianBg
                    ) {
                        Text(
                            text = "/ans ${target?.playerId ?: "{ID}"} ${settings.activeFollowAnswerTemplate}",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = AdminBlueBright,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
            }

            if (replies.isEmpty()) {
                item {
                    EmptyStateBox(
                        icon = Icons.Rounded.QuestionAnswer,
                        title = "Нет быстрых ответов",
                        description = "Нажмите «+», чтобы добавить ответ или административную команду."
                    )
                }
            } else {
                items(replies, key = { it.id }) { item ->
                    TacticalCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    if (item.isCommand) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = AdminBlueContainer
                                        ) {
                                            Text(
                                                "CMD",
                                                fontFamily = MonoFontFamily,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AdminBlueBright,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = item.text,
                                    fontFamily = if (item.isCommand) MonoFontFamily else null,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            IconButton(
                                onClick = {
                                    val resolved = AdminToolsHub.commandManager.resolvePlaceholders(
                                        item.text,
                                        target?.playerId,
                                        null
                                    )
                                    AdminToolsHub.commandManager.copyCommandToClipboard(context, resolved, true)
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Скопировать", tint = AdminBlueBright, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    editingItem = item
                                    showEditor = true
                                }
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Редактировать", tint = TextSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { viewModel.deleteQuickReply(item) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить", tint = StatusRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        QuickReplyDialog(
            initial = editingItem,
            onDismiss = { showEditor = false },
            onSave = { title, text, isCmd ->
                viewModel.saveQuickReply(
                    QuickReplyEntity(
                        id = editingItem?.id ?: 0L,
                        title = title,
                        text = text,
                        isCommand = isCmd,
                        sortOrder = editingItem?.sortOrder ?: replies.size
                    )
                )
                showEditor = false
            }
        )
    }
}

@Composable
private fun QuickReplyDialog(
    initial: QuickReplyEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, Boolean) -> Unit
) {
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var text by remember { mutableStateOf(initial?.text.orEmpty()) }
    var isCommand by remember { mutableStateOf(initial?.isCommand ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Новый шаблон" else "Редактировать") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Короткое название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Текст ответа или команда ({ID})") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isCommand, onCheckedChange = { isCommand = it })
                    Text("Это команда (начинается с /)", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank() && text.isNotBlank()) {
                        onSave(title.trim(), text.trim(), isCommand)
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
