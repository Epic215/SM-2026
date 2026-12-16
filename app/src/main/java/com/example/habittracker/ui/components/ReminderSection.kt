package com.example.habittracker.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.habittracker.ui.screens.builtin.wakeup.WakeUpTimeDialog
import com.example.habittracker.ui.screens.builtin.wakeup.formatMinutes

@Composable
fun ReminderSection(
    reminderMinutes: Int?,
    onReminderChange: (Int?) -> Unit,
    defaultMinutes: Int = 9 * 60,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showTimeDialog by rememberSaveable { mutableStateOf(false) }
    var hasPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Przypomnienie",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f),
                )
                if (reminderMinutes != null) {
                    TextButton(onClick = { showTimeDialog = true }) {
                        Text(
                            text = formatMinutes(reminderMinutes),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
                Switch(
                    checked = reminderMinutes != null,
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            onReminderChange(defaultMinutes.coerceIn(0, 23 * 60 + 59))
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasPermission) {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        } else {
                            onReminderChange(null)
                        }
                    },
                )
            }
        }
        if (reminderMinutes != null && !hasPermission) {
            Text(
                text = "Włącz powiadomienia w ustawieniach systemu, aby otrzymywać przypomnienia.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
    }

    if (showTimeDialog && reminderMinutes != null) {
        WakeUpTimeDialog(
            title = "Godzina przypomnienia",
            initialMinutes = reminderMinutes,
            onConfirm = { minutes ->
                onReminderChange(minutes)
                showTimeDialog = false
            },
            onDismiss = { showTimeDialog = false },
        )
    }
}
