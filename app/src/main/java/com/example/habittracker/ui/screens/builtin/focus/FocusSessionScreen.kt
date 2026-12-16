package com.example.habittracker.ui.screens.builtin.focus

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.habittracker.domain.builtin.FocusDayState
import com.example.habittracker.domain.builtin.FocusPhase
import com.example.habittracker.ui.AppViewModelProvider
import com.example.habittracker.ui.screens.builtin.wakeup.formatMinutes

@Composable
fun FocusSessionScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FocusSessionViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val uiState by viewModel.uiState.collectAsState()
    val habit = uiState.habit
    val settings = uiState.settings
    val context = LocalContext.current
    var showStopDialog by rememberSaveable { mutableStateOf(false) }

    // Vibrate on every transition: session -> break -> session ... -> end of block.
    val phaseKey = uiState.phase?.key() ?: uiState.completed?.let { "END" }
    var previousKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(phaseKey) {
        if (previousKey != null && phaseKey != null && phaseKey != previousKey) vibrate(context)
        if (phaseKey != null) previousKey = phaseKey
    }

    if (uiState.isLoading) return
    if (habit == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }

    val habitColor = Color(habit.color)

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Wróć")
            }
            Text(
                text = habit.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            val phase = uiState.phase
            when {
                phase is FocusPhase.Session -> TimerContent(
                    title = "Sesja ${phase.number} z ${settings.sessions}",
                    remainingMillis = phase.remainingMillis,
                    totalMillis = phase.totalMillis,
                    color = habitColor,
                    hint = "Nie wychodź z aplikacji, bo blok się zakończy. Zablokować ekran możesz.",
                )
                phase is FocusPhase.Break -> TimerContent(
                    title = "Przerwa",
                    remainingMillis = phase.remainingMillis,
                    totalMillis = phase.totalMillis,
                    color = MaterialTheme.colorScheme.secondary,
                    hint = "Odpocznij. W czasie przerwy możesz wyjść z aplikacji. " +
                        "Następna sesja: ${phase.afterSession + 1} z ${settings.sessions}.",
                )
                phase == FocusPhase.Done -> MessageContent("Kończenie bloku…")
                uiState.completed != null -> {
                    val done = uiState.completed ?: 0
                    MessageContent(
                        title = if (done >= settings.sessions) "Blok ukończony!" else "Blok przerwany",
                        text = "Ukończone sesje: $done z ${settings.sessions}",
                    )
                }
                uiState.dayState == FocusDayState.READY -> {
                    MessageContent(
                        title = "Gotowy?",
                        text = "${settings.sessions} × ${settings.sessionMinutes} min, przerwy ${settings.breakMinutes} min " +
                            "(${settings.planText()}).",
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = viewModel::startBlock, shape = RoundedCornerShape(16.dp)) {
                        Text("Start bloku")
                    }
                }
                uiState.dayState == FocusDayState.UPCOMING -> MessageContent(
                    title = "Jeszcze nie teraz",
                    text = "Blok można zacząć od ${formatMinutes(settings.startMinutes)} do " +
                        "${formatMinutes((settings.startMinutes + settings.toleranceMinutes) % (24 * 60))}.",
                )
                uiState.dayState == FocusDayState.MISSED -> MessageContent(
                    title = "Okno startu minęło",
                    text = "Dzisiejszy blok nie został rozpoczęty.",
                )
                else -> MessageContent(title = "Dziś nie ma bloku")
            }
        }

        if (uiState.phase != null && uiState.phase != FocusPhase.Done) {
            OutlinedButton(
                onClick = { showStopDialog = true },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(52.dp),
            ) {
                Text("Zakończ blok", color = MaterialTheme.colorScheme.tertiary)
            }
        } else if (uiState.completed != null) {
            Button(
                onClick = onBack,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(52.dp),
            ) {
                Text("Wróć")
            }
        }
    }

    if (showStopDialog) {
        AlertDialog(
            onDismissRequest = { showStopDialog = false },
            title = { Text("Zakończyć blok?") },
            text = { Text("Zostaną zaliczone tylko ukończone sesje. Dziś nie będzie można wrócić do bloku.") },
            confirmButton = {
                TextButton(onClick = {
                    showStopDialog = false
                    viewModel.stopBlock()
                }) {
                    Text("Zakończ", color = MaterialTheme.colorScheme.tertiary)
                }
            },
            dismissButton = {
                TextButton(onClick = { showStopDialog = false }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
private fun TimerContent(
    title: String,
    remainingMillis: Long,
    totalMillis: Long,
    color: Color,
    hint: String,
) {
    Text(text = title, style = MaterialTheme.typography.titleLarge)
    Spacer(Modifier.height(24.dp))
    Box(contentAlignment = Alignment.Center) {
        CircularProgressIndicator(
            progress = { 1f - remainingMillis.toFloat() / totalMillis.coerceAtLeast(1) },
            modifier = Modifier.size(240.dp),
            color = color,
            strokeWidth = 12.dp,
            trackColor = color.copy(alpha = 0.15f),
        )
        Text(
            text = formatCountdown(remainingMillis),
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Bold,
        )
    }
    Spacer(Modifier.height(24.dp))
    Text(
        text = hint,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun MessageContent(title: String, text: String? = null) {
    Text(text = title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    if (text != null) {
        Spacer(Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private fun vibrate(context: Context) {
    val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    } ?: return
    vibrator.vibrate(VibrationEffect.createOneShot(400, VibrationEffect.DEFAULT_AMPLITUDE))
}
