package com.solarframe.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.solarframe.app.ui.AppViewModel
import com.solarframe.app.ui.Banner
import com.solarframe.app.ui.Kind
import com.solarframe.app.ui.Segmented
import com.solarframe.app.ui.TextInput

@Composable
fun SettingsDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    var useServer by remember { mutableStateOf(vm.useServer) }
    var url by remember { mutableStateOf(vm.server) }
    var result by remember { mutableStateOf<Boolean?>(null) }
    var testing by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Where to calculate") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Segmented(listOf("On this phone", "My server"), if (useServer) 1 else 0, { useServer = it == 1; result = null })
                if (!useServer) {
                    Text("The engineering runs inside the app. No internet or server is needed. A full design can take a minute on a phone.")
                } else {
                    Text("Use a SolarFrame server that you run on a computer. It is faster for big roofs.")
                    TextInput("Server address", url, { url = it; result = null })
                    Text("Emulator: http://10.0.2.2:8080     Phone on Wi-Fi: http://<your computer's address>:8080")
                }
                when (result) {
                    true -> Banner(if (useServer) "Connected. The server is running." else "The engine on this phone is ready.", Kind.Good)
                    false -> Banner("Could not reach the server at that address.", Kind.Bad)
                    null -> {}
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.setEngine(useServer, url); onDismiss() }) { Text("Save") }
        },
        dismissButton = {
            TextButton(enabled = !testing, onClick = {
                testing = true
                vm.setEngine(useServer, url)
                vm.checkServer { ok -> result = ok; testing = false }
            }) { Text(if (testing) "Testing…" else "Test") }
        },
    )
}
