package com.example.habittracker.ui.screens.builtin.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.habittracker.domain.builtin.FocusSettings
import com.example.habittracker.ui.AppViewModelProvider
import com.example.habittracker.ui.components.ReminderSection
import com.example.habittracker.ui.screens.builtin.wakeup.SettingRow
import com.example.habittracker.ui.screens.builtin.wakeup.SettingStepper
import com.example.habittracker.ui.screens.builtin.wakeup.WakeUpTimeDialog
import com.example.habittracker.ui.screens.builtin.wakeup.formatMinutes
import com.example.habittracker.ui.screens.edit.DaysPicker

/** "16:00–17:35" for the whole block. */
fun FocusSettings.planText(): String =
    "${formatMinutes(startMinutes)}–${formatMinutes((startMinutes + blockMinutes) % (24 * 60))}"

@Composable
fun FocusSetupScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FocusSetupViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val uiState by viewModel.uiState.collectAsState()
    val settings = uiState.settings
    var showTimeDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onDone) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Wróć")
            }
            Text(
                text = if (uiState.isEditing) "Ustawienia bloku skupienia" else "Nowy nawyk: blok skupienia",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (uiState.isEditing) {
                IconButton(onClick = { showDeleteDialog = true }) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "Usuń nawyk",
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = uiState.name,
                onValueChange = viewModel::onNameChange,
                label = { Text("Nazwa") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            SettingRow(label = "Godzina startu") {
                TextButton(onClick = { showTimeDialog = true }) {
                    Text(formatMinutes(settings.startMinutes), style = MaterialTheme.typography.titleMedium)
                }
            }
            SettingStepper(
                label = "Liczba sesji",
                value = "${settings.sessions}",
                onMinus = { viewModel.updateSettings { it.copy(sessions = it.sessions - 1) } },
                onPlus = { viewModel.updateSettings { it.copy(sessions = it.sessions + 1) } },
                canMinus = settings.sessions > 1,
                canPlus = settings.sessions < 12,
            )
            SettingStepper(
                label = "Długość sesji",
                value = "${settings.sessionMinutes} min",
                onMinus = { viewModel.updateSettings { it.copy(sessionMinutes = it.sessionMinutes - 5) } },
                onPlus = { viewModel.updateSettings { it.copy(sessionMinutes = it.sessionMinutes + 5) } },
                canMinus = settings.sessionMinutes > 5,
                canPlus = settings.sessionMinutes < 90,
            )
            SettingStepper(
                label = "Przerwa",
                value = "${settings.breakMinutes} min",
                onMinus = { viewModel.updateSettings { it.copy(breakMinutes = it.breakMinutes - 1) } },
                onPlus = { viewModel.updateSettings { it.copy(breakMinutes = it.breakMinutes + 1) } },
                canMinus = settings.breakMinutes > 1,
                canPlus = settings.breakMinutes < 30,
            )
            SettingStepper(
                label = "Tolerancja startu",
                value = "${settings.toleranceMinutes} min",
                onMinus = { viewModel.updateSettings { it.copy(toleranceMinutes = it.toleranceMinutes - 5) } },
                onPlus = { viewModel.updateSettings { it.copy(toleranceMinutes = it.toleranceMinutes + 5) } },
                canMinus = settings.toleranceMinutes > 0,
                canPlus = settings.toleranceMinutes < 60,
            )

            Text(text = "Dni", style = MaterialTheme.typography.titleSmall)
            DaysPicker(selected = uiState.days, onToggle = viewModel::toggleDay)

            ReminderSection(
                reminderMinutes = uiState.reminderMinutes,
                onReminderChange = viewModel::onReminderChange,
                defaultMinutes = (settings.startMinutes - 5).coerceAtLeast(0),
            )

            Text(
                text = if (uiState.days.isEmpty()) {
                    "Wybierz co najmniej jeden dzień."
                } else {
                    "Plan: ${settings.planText()} · ${settings.sessions} × ${settings.sessionMinutes} min, " +
                        "przerwy ${settings.breakMinutes} min. Start możliwy do " +
                        "${formatMinutes((settings.startMinutes + settings.toleranceMinutes) % (24 * 60))}. " +
                        "Wyjście z aplikacji w trakcie sesji kończy cały blok; zablokowanie ekranu nie."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = if (uiState.days.isEmpty()) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        Button(
            onClick = { viewModel.save(onSaved = onDone) },
            enabled = uiState.canSave,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .height(52.dp),
        ) {
            Text("Zapisz")
        }
    }

    if (showTimeDialog) {
        WakeUpTimeDialog(
            title = "Godzina startu",
            initialMinutes = settings.startMinutes,
            onConfirm = { minutes ->
                viewModel.updateSettings { it.copy(startMinutes = minutes) }
                showTimeDialog = false
            },
            onDismiss = { showTimeDialog = false },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Usunąć nawyk?") },
            text = { Text("Cała historia tego nawyku zostanie trwale usunięta.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    viewModel.delete(onDeleted = onDone)
                }) {
                    Text("Usuń", color = MaterialTheme.colorScheme.tertiary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Anuluj") }
            },
        )
    }
}
