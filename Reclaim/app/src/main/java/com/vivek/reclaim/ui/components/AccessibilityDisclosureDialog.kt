package com.vivek.reclaim.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Says what the Accessibility service is used for and asks for agreement before the person is sent to switch it on
 * (Google Play's "prominent disclosure and consent" rule). Closing it any other way than "I agree" does nothing.
 */
@Composable
fun AccessibilityDisclosureDialog(onAgree: () -> Unit, onDecline: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDecline,
        title = { Text("Reclaim uses the Accessibility service") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("What it reads: which app has just opened on your screen (the app's name only).")
                Text("Why: to cover the apps you chose once your daily time is used up, and other apps during a focus session you start.")
                Text("What it does not read: your screen's content, messages, passwords or anything you type.")
                Text("This information stays on your phone. It is not collected, sent or shared.")
                Text("You can turn the service off at any time in your phone's Accessibility settings.")
            }
        },
        confirmButton = { TextButton(onClick = onAgree) { Text("I agree") } },
        dismissButton = { TextButton(onClick = onDecline) { Text("Not now") } },
    )
}
