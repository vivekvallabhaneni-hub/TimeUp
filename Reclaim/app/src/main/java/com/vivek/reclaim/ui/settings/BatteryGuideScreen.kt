package com.vivek.reclaim.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.vivek.reclaim.domain.BatteryGuide
import com.vivek.reclaim.ui.components.SubScreenTopBar

/**
 * "Keep Reclaim running": phone makers switch background apps off to save battery, which stops blocking. This lists
 * what to change on the person's own phone first, then every other brand.
 */
@Composable
fun BatteryGuideScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BatteryGuideViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val mine = remember { BatteryGuide.guideFor(BatteryGuide.brandOf(Build.MANUFACTURER, Build.BRAND)) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

    Box(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            SubScreenTopBar(title = "Keep Reclaim running", onBack = onBack)
            Spacer(Modifier.height(16.dp))
            Text(
                "Phones switch background apps off to save battery. When that happens to Reclaim, nothing is blocked. " +
                    "These steps stop it. Names can differ a little between phone versions.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))

            if (state.batteryUnrestricted) {
                Text("✓ Battery restrictions are off for Reclaim.", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            } else {
                Button(
                    onClick = { context.startActivity(viewModel.requestUnrestrictedIntent()) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = CircleShape,
                ) { Text("Let Reclaim run in the background", style = MaterialTheme.typography.titleMedium) }
            }
            if (!state.notificationsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = CircleShape,
                ) { Text("Show the “Reclaim is on” notification", style = MaterialTheme.typography.titleMedium) }
            }
            Spacer(Modifier.height(10.dp))
            if (state.backupAllowed) {
                Text(
                    "✓ Backup blocker is ready. It takes over if the Accessibility switch is off.",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            } else {
                OutlinedButton(
                    onClick = { context.startActivity(viewModel.overlayPermissionIntent()) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = CircleShape,
                ) { Text("Turn on the backup blocker", style = MaterialTheme.typography.titleMedium) }
                Spacer(Modifier.height(6.dp))
                Text(
                    "Needs “Display over other apps”. It keeps blocking when the Accessibility switch is off. " +
                        "Some banking apps object to this permission.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(16.dp))

            GuideCard(title = "Your phone: ${mine.title}", steps = mine.steps, highlighted = true)
            Spacer(Modifier.height(12.dp))
            GuideCard(title = "On every phone", steps = BatteryGuide.common, highlighted = false)
            Spacer(Modifier.height(16.dp))

            Button(
                onClick = { context.startActivity(viewModel.appInfoIntent()) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = CircleShape,
            ) { Text("Open Reclaim's app info", style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = { context.startActivity(viewModel.batterySettingsIntent()) },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = CircleShape,
            ) { Text("Open battery settings", style = MaterialTheme.typography.titleMedium) }

            Spacer(Modifier.height(24.dp))
            Text("Other phones", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                BatteryGuide.all.filter { it.brand != mine.brand }.forEach { GuideCard(title = it.title, steps = it.steps, highlighted = false) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GuideCard(title: String, steps: List<String>, highlighted: Boolean) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        shadowElevation = if (highlighted) 0.dp else 2.dp,
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val on = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            Text(title, style = MaterialTheme.typography.titleMedium, color = on)
            steps.forEachIndexed { index, step ->
                Text("${index + 1}. $step", style = MaterialTheme.typography.bodyMedium, color = on)
            }
        }
    }
}
