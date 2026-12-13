package com.vivek.reclaim.ui.focus

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vivek.reclaim.domain.FocusSession
import com.vivek.reclaim.ui.components.AppPickerSheet
import com.vivek.reclaim.ui.components.SubScreenTopBar
import com.vivek.reclaim.ui.util.formatClock
import com.vivek.reclaim.ui.util.formatDayLabel
import com.vivek.reclaim.ui.util.formatSessionRange
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.ZoneId

/**
 * Focus sessions: pick a date and a start and end time. While a session runs, every app except a short allow-list
 * is closed (Settings stays open). A session that is running cannot be stopped or removed.
 */
@Composable
fun FocusScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FocusViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    // Re-reads the clock now and then so "starts in" and "running" stay right while the screen is open.
    val tick by produceState(0L) {
        while (true) {
            value = System.currentTimeMillis()
            delay(15_000)
        }
    }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            SubScreenTopBar(
                title = if (creating) "New focus session" else "Focus sessions",
                onBack = { if (creating) creating = false else onBack() },
            )
            Spacer(Modifier.height(20.dp))
            if (creating) {
                NewSessionForm(
                    state = state,
                    viewModel = viewModel,
                    onDone = { creating = false },
                )
            } else {
                SessionList(
                    state = state,
                    tick = tick,
                    viewModel = viewModel,
                    onNew = {
                        viewModel.clearMessage()
                        creating = true
                    },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SessionList(state: FocusUiState, tick: Long, viewModel: FocusViewModel, onNew: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(
            "Pick a date and a start and end time. While it runs, every app is closed except calls, your home screen, " +
                "Reclaim, Settings and the apps you allow. Once it starts you can't stop it, so choose the time carefully.",
            modifier = Modifier.padding(18.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Spacer(Modifier.height(16.dp))
    Button(onClick = onNew, modifier = Modifier.fillMaxWidth().height(56.dp), shape = CircleShape) {
        Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Schedule a session", style = MaterialTheme.typography.titleMedium)
    }
    Spacer(Modifier.height(10.dp))
    OutlinedButton(
        onClick = { viewModel.startNow {} },
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = CircleShape,
    ) {
        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Start now for 1 hour", style = MaterialTheme.typography.titleMedium)
    }
    if (state.message != null) {
        Spacer(Modifier.height(10.dp))
        Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
    Spacer(Modifier.height(16.dp))
    SilenceCard(state = state, viewModel = viewModel)
    Spacer(Modifier.height(20.dp))
    if (state.sessions.isEmpty()) {
        Text(
            "No sessions yet.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.sessions.forEach { session ->
                // Reading tick makes this row look at the clock again each time it changes.
                SessionCard(session = session, status = viewModel.statusOf(session).also { tick }, onRemove = { viewModel.remove(session) }, labelOf = viewModel::labelOf)
            }
        }
    }
}

@Composable
private fun SilenceCard(state: FocusUiState, viewModel: FocusViewModel) {
    val context = LocalContext.current
    // Coming back from the Do Not Disturb page: check again whether access was given.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshPermission() }
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Silence notifications", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "During a session, banners and sounds are turned off. Calls still ring. Your own settings come back afterwards.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(checked = state.silence, onCheckedChange = viewModel::setSilence)
            }
            if (state.silence && !state.dndGranted) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "One more step: allow Do Not Disturb access for Reclaim, or this does nothing.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = { context.startActivity(viewModel.dndAccessIntent()) }, shape = CircleShape) {
                    Text("Allow Do Not Disturb access")
                }
            }
        }
    }
}

@Composable
private fun SessionCard(session: FocusSession, status: FocusStatus, onRemove: () -> Unit, labelOf: (String) -> String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    when (status) {
                        FocusStatus.RUNNING -> "Running now"
                        FocusStatus.UPCOMING -> "Upcoming"
                        FocusStatus.FINISHED -> "Finished"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (status == FocusStatus.RUNNING) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    formatSessionRange(session.startMillis, session.endMillis),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (session.allowed.isEmpty()) "No extra apps allowed" else "Allowed: " + session.allowed.map(labelOf).sorted().joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (status == FocusStatus.RUNNING) {
                    Text(
                        "Locked until ${formatClock(session.endMillis)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (status == FocusStatus.RUNNING) {
                Icon(Icons.Outlined.Lock, contentDescription = "Locked", tint = MaterialTheme.colorScheme.primary)
            } else {
                IconButton(onClick = onRemove) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Remove this session")
                }
            }
        }
    }
}

@Composable
private fun NewSessionForm(state: FocusUiState, viewModel: FocusViewModel, onDone: () -> Unit) {
    val context = LocalContext.current
    val zone = remember { ZoneId.systemDefault() }

    // The date as a day number, and the two times as minutes since midnight, so they survive turning the phone.
    var dateEpochDay by rememberSaveable { mutableStateOf(LocalDate.now(zone).toEpochDay()) }
    val roundedNow = remember { java.time.LocalTime.now().let { (it.hour * 60 + it.minute + 10) / 5 * 5 } }
    var startMinutes by rememberSaveable { mutableStateOf(roundedNow.coerceAtMost(23 * 60 + 30)) }
    var endMinutes by rememberSaveable { mutableStateOf((roundedNow + 60).coerceAtMost(23 * 60 + 55)) }
    var allowed by remember { mutableStateOf(emptySet<String>()) }
    var picking by remember { mutableStateOf(false) }

    // An error about the old times should not linger once they change.
    LaunchedEffect(dateEpochDay, startMinutes, endMinutes) { viewModel.clearMessage() }

    val date = LocalDate.ofEpochDay(dateEpochDay)
    val startMs = date.atTime(startMinutes / 60, startMinutes % 60).atZone(zone).toInstant().toEpochMilli()
    // An end that is not later than the start means it runs past midnight.
    val endDate = if (endMinutes <= startMinutes) date.plusDays(1) else date
    val endMs = endDate.atTime(endMinutes / 60, endMinutes % 60).atZone(zone).toInstant().toEpochMilli()
    val lengthMinutes = ((endMs - startMs) / 60_000L).toInt()

    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PickerRow("Date", formatDayLabel(startMs)) {
                DatePickerDialog(
                    context,
                    { _, y, m, d -> dateEpochDay = LocalDate.of(y, m + 1, d).toEpochDay() },
                    date.year, date.monthValue - 1, date.dayOfMonth,
                ).apply { datePicker.minDate = System.currentTimeMillis() - 1000 }.show()
            }
            PickerRow("Starts", formatClock(startMs)) {
                TimePickerDialog(context, { _, h, m -> startMinutes = h * 60 + m }, startMinutes / 60, startMinutes % 60, DateFormat.is24HourFormat(context)).show()
            }
            PickerRow("Ends", formatClock(endMs) + if (endDate != date) " (next day)" else "") {
                TimePickerDialog(context, { _, h, m -> endMinutes = h * 60 + m }, endMinutes / 60, endMinutes % 60, DateFormat.is24HourFormat(context)).show()
            }
            Text(
                "${formatSessionRange(startMs, endMs)}  •  ${lengthLabel(lengthMinutes)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
    Spacer(Modifier.height(16.dp))
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text("Apps you can still open", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                "Calls, your home screen, Settings and Reclaim always work. Add a study app, a PDF reader or a calculator if you need one.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                if (allowed.isEmpty()) "None chosen" else allowed.map(viewModel::labelOf).sorted().joinToString(", "),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(onClick = { picking = true }, shape = CircleShape) { Text("Choose apps") }
        }
    }
    Spacer(Modifier.height(12.dp))
    Text(
        "Once it starts, a session can't be stopped, shortened or removed. Banking apps are closed too unless you allow them.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
    if (state.message != null) {
        Spacer(Modifier.height(10.dp))
        Text(state.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    }
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = { viewModel.create(startMs, endMs, allowed, onDone) },
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = CircleShape,
    ) { Text("Schedule session", style = MaterialTheme.typography.titleMedium) }

    if (picking) {
        AppPickerSheet(
            apps = state.apps,
            loadIcon = viewModel::loadIcon,
            onAdd = {
                allowed = it
                picking = false
            },
            onDismiss = { picking = false },
            title = "Apps you can still open",
            subtitle = "Everything else is closed during the session.",
            initiallyPicked = allowed,
            allowEmpty = true,
            confirmLabel = { count -> if (count == 0) "Allow no extra apps" else "Allow $count app${if (count == 1) "" else "s"}" },
        )
    }
}

@Composable
private fun PickerRow(label: String, value: String, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        OutlinedButton(onClick = onClick, shape = CircleShape) { Text(value) }
    }
}

private fun lengthLabel(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m min"
    }
}
