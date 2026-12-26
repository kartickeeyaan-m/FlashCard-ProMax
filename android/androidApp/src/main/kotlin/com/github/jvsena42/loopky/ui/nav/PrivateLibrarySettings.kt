package com.github.jvsena42.loopky.ui.nav

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.github.jvsena42.loopky.data.pubky.PubkyClient
import com.github.jvsena42.loopky.data.pubky.PrivateRecordStore
import com.github.jvsena42.loopky.data.repository.SrsRepository
import com.github.jvsena42.loopky.data.storage.DeckCacheStore
import com.github.jvsena42.loopky.data.storage.PendingReviewStore
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun PrivateLibrarySettings(openSettings: () -> Unit) {
    val context = LocalContext.current
    val store = koinInject<PubkyClient>() as PrivateRecordStore
    val srs = koinInject<SrsRepository>()
    val journal = koinInject<PendingReviewStore>()
    val cache = koinInject<DeckCacheStore>()
    val scope = rememberCoroutineScope()
    var syncDialog by remember { mutableStateOf(false) }
    val pairing = remember(context) { LanPairing(context) }
    val decks = koinInject<com.github.jvsena42.loopky.data.repository.DeckRepository>()
    val cards = koinInject<com.github.jvsena42.loopky.data.repository.CardRepository>()
    val settings = koinInject<com.github.jvsena42.loopky.data.repository.SettingsRepository>()
    var paired by remember { mutableStateOf(pairing.load() != null) }
    var laptopAddress by remember { mutableStateOf(pairing.load()?.first.orEmpty()) }
    var pairKey by remember { mutableStateOf(pairing.load()?.second.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var restored by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var selectedBackup by remember { mutableStateOf<java.io.File?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val result = runCatching {
                    val existing = selectedBackup
                    selectedBackup = null
                    srs.flush().getOrThrow()
                    context.contentResolver.openOutputStream(uri)?.use { output -> if (existing == null) store.exportBackup(output) else existing.inputStream().use { it.copyTo(output) } }
                        ?: error("Unable to open backup file")
                }
                message = if (result.isSuccess) "Backup saved. Keep it in a safe location." else "Backup failed: ${result.exceptionOrNull()?.message}"
                busy = false
            }
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val result = runCatching {
                    context.contentResolver.openInputStream(uri)?.let { store.restoreBackup(it) }
                        ?: error("Unable to open backup file")
                    // A restore only succeeds on an empty library; clear stale display and journal
                    // state before restarting the app to reconstruct the repository caches from disk.
                    journal.save(emptyList())
                    cache.clear()
                }
                busy = false
                if (result.isSuccess) restored = true
                else message = "Restore failed: ${result.exceptionOrNull()?.message}"
            }
        }
    }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Library", style = MaterialTheme.typography.headlineMedium)
        Text("Your decks are stored on this device. No account or online publishing.")
        Button(onClick = openSettings, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Study and app settings")
        }
        OutlinedButton(onClick = { selectedBackup = null; save.launch("flashcard-promax-backup.zip") }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Back up decks and progress")
        }
        OutlinedButton(onClick = { restore.launch(arrayOf("application/zip", "application/octet-stream")) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text("Restore backup")
        }
        OutlinedButton(onClick = { syncDialog = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (paired) "Sync now / change laptop" else "Pair with laptop")
        }
        if (paired) {
            Text("Automatic sync is enabled on the main library screens, every 45 seconds while the laptop is online.")
            Text(PrivateSyncCoordinator.message)
            TextButton(onClick = { pairing.clear(); paired = false; pairKey = ""; message = "Laptop disconnected" }, enabled = !busy) { Text("Disconnect laptop") }
        }
        Text("Automatic daily backups (up to 7)", style = MaterialTheme.typography.titleMedium)
        val automatic = DailyPrivateBackup.files(context)
        if (automatic.isEmpty()) Text("No automatic backup yet. Open the library to create one.")
        automatic.forEach { file ->
            OutlinedButton(onClick = { selectedBackup = file; save.launch(file.name) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Export ${file.name}") }
        }
        Text("Automatic backups remain on this device. Export one before uninstalling.")
        Text("Restore works in an empty library only. Backup files are not encrypted; store them securely.")
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Text(it) }
    }
    if (syncDialog) AlertDialog(
        onDismissRequest = { if (!busy) syncDialog = false },
        title = { Text("Sync private library") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Use the laptop's LAN launcher, on the same Wi-Fi. Back up both devices first. A conflict stops sync without overwriting either copy. After pairing, automatic sync runs on the main library screens. Study and editing are not interrupted.")
                OutlinedTextField(value = laptopAddress, onValueChange = { laptopAddress = it }, label = { Text("Laptop IP:port") }, singleLine = true)
                OutlinedTextField(value = pairKey, onValueChange = { pairKey = it }, label = { Text("Private pairing key") }, singleLine = true,
                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            }
        },
        confirmButton = { TextButton(enabled = !busy && laptopAddress.isNotBlank() && pairKey.isNotBlank(), onClick = {
            syncDialog = false
            busy = true
            scope.launch {
                val success = PrivateSyncCoordinator.exchange(store, srs, journal, cache, decks, cards, settings, laptopAddress.trim(), pairKey.trim())
                if (success) {
                    val saved = runCatching { pairing.save(laptopAddress.trim(), pairKey.trim()) }
                    paired = saved.isSuccess
                    message = if (paired) "Paired. Automatic sync enabled." else "Synced, but pairing could not be saved."
                } else message = PrivateSyncCoordinator.message
                busy = false
            }
        }) { Text("Sync now") } },
        dismissButton = { TextButton(onClick = { syncDialog = false }) { Text("Cancel") } },
    )
    if (restored) AlertDialog(
        onDismissRequest = {},
        title = { Text("Backup restored") },
        text = { Text("Close and reopen FlashCard ProMax to load the updated library.") },
        confirmButton = { TextButton(onClick = {
            (context as? Activity)?.finishAffinity()
            kotlin.system.exitProcess(0)
        }) { Text("Close app") } },
    )
}
