package com.aurumworks.webvirtcloud

import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aurumworks.webvirtcloud.data.Backup
import com.aurumworks.webvirtcloud.data.InstanceDetail
import com.aurumworks.webvirtcloud.data.InstanceSummary
import com.aurumworks.webvirtcloud.data.Job
import com.aurumworks.webvirtcloud.data.JobState
import com.aurumworks.webvirtcloud.data.VmStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.Duration
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun WvcApp(vm: WvcViewModel) {
    val url by vm.serverUrl.collectAsStateWithLifecycle()
    val token by vm.token.collectAsStateWithLifecycle()
    val showSetup by vm.showSetup.collectAsStateWithLifecycle()
    val showAlerts by vm.showAlerts.collectAsStateWithLifecycle()
    val consoleTarget by vm.consoleTarget.collectAsStateWithLifecycle()
    val selected by vm.selectedId.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        val m = message
        if (m != null) {
            snackbar.showSnackbar(m)
            vm.consumeMessage()
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when {
            url.isBlank() || token.isBlank() || showSetup -> SetupScreen(vm, snackbar)
            consoleTarget != null -> ConsoleScreen(vm, consoleTarget!!)
            showAlerts -> AlertsScreen(vm, snackbar)
            selected == null -> ListScreen(vm, snackbar)
            else -> DetailScreen(vm, snackbar, selected!!)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetupScreen(vm: WvcViewModel, snackbar: SnackbarHostState) {
    val editing = vm.serverUrl.value.isNotBlank()
    var urlText by rememberSaveable { mutableStateOf(vm.serverUrl.value) }
    var tokenText by rememberSaveable { mutableStateOf(vm.token.value) }
    val loggingIn by vm.loggingIn.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()

    BackHandler(enabled = editing) { vm.showSetup.value = false }

    Scaffold(
        topBar = {
            if (editing) {
                TopAppBar(
                    title = { Text("Settings") },
                    navigationIcon = {
                        IconButton(onClick = { vm.showSetup.value = false }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!editing) {
                Spacer(Modifier.height(24.dp))
                Text("WebVirtCloud", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Companion app for your WebVirtCloud panel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = urlText,
                onValueChange = { urlText = it },
                label = { Text("Server URL") },
                placeholder = { Text("https://kvm.example.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                value = tokenText,
                onValueChange = { tokenText = it },
                label = { Text("API token") },
                placeholder = { Text("wvc_…") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            )

            Button(
                onClick = { vm.connect(urlText, tokenText) {} },
                enabled = !loggingIn && urlText.isNotBlank() && tokenText.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (loggingIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text("Connect")
                }
            }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Text(
                "Create a token in WebVirtCloud under Profile → API Tokens (it starts with wvc_). " +
                    "The token is stored only on this device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (editing) {
                TextButton(onClick = { vm.disconnect() }) {
                    Text("Sign out / forget server", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListScreen(vm: WvcViewModel, snackbar: SnackbarHostState) {
    val instances by vm.instances.collectAsStateWithLifecycle()
    val details by vm.details.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val refreshing by vm.refreshing.collectAsStateWithLifecycle()
    val error by vm.error.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(Unit) {
        if (!vm.loaded.value) vm.refresh()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("WebVirtCloud", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    if (refreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 8.dp).size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    IconButton(onClick = { vm.refresh() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                    IconButton(onClick = { vm.showAlerts.value = true }) {
                        Icon(Icons.Default.Warning, contentDescription = "Alerts")
                    }
                    IconButton(onClick = { vm.showSetup.value = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                placeholder = { Text("Search VMs, hosts, states, tags") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
            )

            val filtered = instances.filter { inst ->
                query.isBlank() ||
                    inst.name.contains(query, ignoreCase = true) ||
                    inst.tags.any { it.contains(query, ignoreCase = true) } ||
                    "compute ${inst.compute}".contains(query, ignoreCase = true) ||
                    (details[inst.id]?.status?.let { VmStatus.label(it).contains(query, ignoreCase = true) } ?: false)
            }
            val running = instances.count { inst -> details[inst.id]?.status.let { it == 1 || it == 2 } }

            Text(
                "${instances.size} VMs · $running running" + if (query.isNotBlank()) " · ${filtered.size} shown" else "",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )

            error?.let { err ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { vm.consumeError(); vm.refresh() }) { Text("Retry") }
                }
            }

            when {
                loading && instances.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                loaded && instances.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No VMs visible for this account", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                filtered.isEmpty() && query.isNotBlank() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No matches for \"$query\"", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 16.dp),
                ) {
                    items(filtered, key = { it.id }) { inst ->
                        InstanceCard(
                            inst = inst,
                            detail = details[inst.id],
                            onClick = { vm.select(inst) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InstanceCard(inst: InstanceSummary, detail: InstanceDetail?, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp)
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusDot(detail?.status)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    inst.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = buildString {
                    append("compute #${inst.compute}")
                    detail?.let { d ->
                        if (d.vcpu != null) append(" · ${d.vcpu} vCPU")
                        if (d.memoryMiB != null) append(" · ${fmtMem(d.memoryMiB)}")
                        d.networks.firstNotNullOfOrNull { it.ipv4 }?.let { append(" · $it") }
                    }
                    if (inst.tags.isNotEmpty()) append(" · ${inst.tags.joinToString(", ")}")
                }
                Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            StatusChip(detail?.status)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetailScreen(vm: WvcViewModel, snackbar: SnackbarHostState, id: Int) {
    val instances by vm.instances.collectAsStateWithLifecycle()
    val details by vm.details.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val inst = instances.firstOrNull { it.id == id }
    val detail = details[id]
    var confirmAction by remember { mutableStateOf<String?>(null) }

    BackHandler { vm.closeDetail() }

    LaunchedEffect(id) {
        if (inst != null) {
            while (isActive) {
                vm.refreshDetail(inst.compute, inst.id)
                delay(5_000)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(inst?.name ?: "VM", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { vm.closeDetail() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (inst == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Instance not found", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusChip(detail?.status)
                Spacer(Modifier.width(10.dp))
                Text(
                    "compute #${inst.compute}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (inst.isTemplate) {
                    Spacer(Modifier.width(8.dp))
                    TagChip("template")
                }
            }

            if (inst.tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    inst.tags.forEach { TagChip(it) }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Power", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    val actions = VmStatus.actions(detail?.status)
                    if (actions.isEmpty()) {
                        Text(
                            if (detail == null) "Loading…" else "No power actions available in this state.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        actions.chunked(2).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { action ->
                                    val primary = action == "poweron" || action == "resume"
                                    if (!primary) {
                                        OutlinedButton(
                                            onClick = {
                                                if (VmStatus.needsConfirm(action)) confirmAction = action else vm.runAction(action)
                                            },
                                            enabled = !busy,
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.outlinedButtonColors(
                                                contentColor = if (action == "forceoff") MaterialTheme.colorScheme.error
                                                else MaterialTheme.colorScheme.onSurface,
                                            ),
                                        ) { Text(VmStatus.actionLabel(action), maxLines = 1) }
                                    } else {
                                        Button(
                                            onClick = {
                                                if (VmStatus.needsConfirm(action)) confirmAction = action else vm.runAction(action)
                                            },
                                            enabled = !busy,
                                            modifier = Modifier.weight(1f),
                                        ) { Text(VmStatus.actionLabel(action), maxLines = 1) }
                                    }
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }

            OutlinedButton(
                onClick = { vm.openConsole(inst) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Open console") }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Details", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    InfoRow("Status", detail?.let { VmStatus.label(it.status) } ?: "Loading…")
                    InfoRow("Fault", detail?.stateReason, MaterialTheme.colorScheme.error)
                    InfoRow("vCPU", detail?.vcpu?.toString())
                    InfoRow("Memory", detail?.memoryMiB?.let { fmtMem(it) })
                    InfoRow("Architecture", detail?.arch)
                    InfoRow("Machine", detail?.machine)
                    InfoRow("UUID", detail?.uuid ?: inst.uuid)
                    InfoRow("Autostart", detail?.autostart?.let { if (it) "yes" else "no" })
                    InfoRow("Guest agent", detail?.guestAgentReady?.let { if (it) "ready" else "not ready" })
                    InfoRow("Console", detail?.consoleType)
                    InfoRow("Title", detail?.title)
                    InfoRow("Description", detail?.description)
                }
            }

            val disks = detail?.disks.orEmpty()
            if (disks.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Disks", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        disks.forEach { d ->
                            Column {
                                Text(
                                    "${d.dev ?: "disk"} · ${d.bus ?: "?"} · ${d.format ?: "?"}" +
                                        if (d.readonly) " · read-only" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                Text(
                                    fmtBytes(d.sizeBytes) + (d.usedBytes?.let { " (${fmtBytes(it)} used)" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            val nets = detail?.networks.orEmpty()
            if (nets.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Networks", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        nets.forEach { n ->
                            Column {
                                Text(
                                    "${n.network ?: n.model ?: "nic"} · ${n.mac ?: "no mac"}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    listOfNotNull(
                                        n.ipv4?.let { "IPv4 $it" },
                                        n.ipv6?.let { "IPv6 $it" },
                                        n.state?.let { "link $it" },
                                    ).joinToString(" · ").ifBlank { "no address" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    confirmAction?.let { act ->
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(VmStatus.actionLabel(act)) },
            text = { Text(VmStatus.confirmText(act, inst?.name ?: "this VM")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAction = null
                    vm.runAction(act)
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { confirmAction = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun StatusDot(status: Int?) {
    Box(Modifier.size(10.dp).background(statusColor(status), CircleShape))
}

@Composable
private fun StatusChip(status: Int?) {
    val color = statusColor(status)
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
        Text(
            VmStatus.label(status),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
        )
    }
}

@Composable
private fun TagChip(tag: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
        Text(
            tag,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun InfoRow(label: String, value: String?, color: Color? = null) {
    if (value == null) return
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            modifier = Modifier.width(110.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = color ?: MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun statusColor(status: Int?): Color = when (status) {
    1, 2 -> Color(0xFF9ECE6A)
    3 -> Color(0xFFE0AF68)
    4, 7 -> Color(0xFFE0AF68)
    5 -> Color(0xFF8B93A7)
    6 -> Color(0xFFF7768E)
    else -> Color(0xFF8B93A7)
}

private fun fmtMem(mib: Int): String =
    if (mib >= 1024) String.format(Locale.US, "%.1f GiB", mib / 1024.0) else "$mib MiB"

private fun fmtBytes(bytes: Long?): String {
    if (bytes == null || bytes <= 0) return "size unknown"
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 1.0) String.format(Locale.US, "%.1f GiB", gb)
    else String.format(Locale.US, "%.0f MiB", bytes / 1_048_576.0)
}

private fun fmtTime(iso: String?): String? {
    if (iso.isNullOrBlank()) return null
    return try {
        val t = OffsetDateTime.parse(iso)
        val secs = Duration.between(t, OffsetDateTime.now()).seconds
        when {
            secs < 60 -> "just now"
            secs < 3600 -> "${secs / 60}m ago"
            secs < 86400 -> "${secs / 3600}h ago"
            secs < 7 * 86400 -> "${secs / 86400}d ago"
            else -> t.format(DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US))
        }
    } catch (_: Exception) {
        iso
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertsScreen(vm: WvcViewModel, snackbar: SnackbarHostState) {
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val instances by vm.instances.collectAsStateWithLifecycle()
    val details by vm.details.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf("all") }

    BackHandler { vm.showAlerts.value = false }

    LaunchedEffect(Unit) {
        vm.loadAlerts()
        while (isActive) {
            delay(10_000)
            vm.loadAlerts()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Alerts", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { vm.showAlerts.value = false }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (alerts.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 8.dp).size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    IconButton(onClick = { vm.loadAlerts() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (alerts.loading && alerts.jobs.isEmpty() && alerts.backups.isEmpty() && instances.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            alerts.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            val faulted = instances.mapNotNull { inst ->
                val d = details[inst.id] ?: return@mapNotNull null
                if (d.stateReason != null || d.status == 6) inst to d else null
            }
            if (faulted.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Attention", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        faulted.forEach { (inst, d) ->
                            Column {
                                Text(inst.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    d.stateReason ?: "VM crashed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }

            val failedBackups = alerts.backups.filter {
                it.state == "failed" || it.state == "missing" || !it.damage.isNullOrBlank()
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Failed backups", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    when {
                        alerts.backupsForbidden -> Text(
                            "Backup list needs a superuser API token.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        !alerts.backupsLoaded && alerts.backups.isEmpty() -> Text(
                            "Loading…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        failedBackups.isEmpty() -> Text(
                            "No failed or damaged backups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        else -> failedBackups.forEach { b -> BackupRow(b) }
                    }
                }
            }

            val jobs = alerts.jobs
            val shown = when (filter) {
                "failed" -> jobs.filter { JobState.isProblem(it.state) }
                "active" -> jobs.filter { JobState.isActive(it.state) }
                else -> jobs
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Recent jobs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterTag("All (${jobs.size})", filter == "all") { filter = "all" }
                        FilterTag("Failed (${jobs.count { JobState.isProblem(it.state) }})", filter == "failed") { filter = "failed" }
                        FilterTag("Active (${jobs.count { JobState.isActive(it.state) }})", filter == "active") { filter = "active" }
                    }
                    if (shown.isEmpty()) {
                        Text(
                            when (filter) {
                                "failed" -> "No failed jobs."
                                "active" -> "No active jobs."
                                else -> "No recent jobs."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        shown.forEach { job -> JobRow(job) { vm.cancelJob(job.id) } }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FilterTag(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
        else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BackupRow(b: Backup) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LabelChip(
                if (b.state == "missing") "Missing" else "Failed",
                if (b.state == "missing") Color(0xFFE0AF68) else Color(0xFFF7768E),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                b.vmName.ifBlank { b.vmUuid ?: "VM" },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            listOfNotNull(
                b.target?.let { "target $it" },
                b.computeName,
                b.sizeBytes?.let { fmtBytes(it) },
                fmtTime(b.createdAt),
            ).joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        b.damage?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun JobRow(job: Job, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LabelChip(JobState.label(job.state), jobStateColor(job.state))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    job.label.ifBlank { job.kind },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    listOfNotNull(
                        job.resourceLabel,
                        job.username?.let { "by $it" },
                        fmtTime(job.createdAt),
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (job.cancellable) {
                TextButton(onClick = onCancel) { Text("Cancel", color = MaterialTheme.colorScheme.error) }
            }
        }
        if (JobState.isActive(job.state)) {
            val total = job.progressTotal
            val done = job.progressDone ?: 0L
            if (total != null && total > 0) {
                LinearProgressIndicator(
                    progress = { (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            job.phase?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        job.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        job.warning?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFE0AF68))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConsoleScreen(vm: WvcViewModel, inst: InstanceSummary) {
    val url = "${vm.serverUrl.value}/console/${inst.compute}/${inst.uuid}/"
    var reloadKey by remember { mutableStateOf(0) }
    var webView by remember { mutableStateOf<WebView?>(null) }

    BackHandler {
        val w = webView
        if (w != null && w.canGoBack()) w.goBack() else vm.closeConsole()
    }

    DisposableEffect(Unit) {
        onDispose { webView?.stopLoading() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(inst.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { vm.closeConsole() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Close console")
                    }
                },
                actions = {
                    IconButton(onClick = { reloadKey++ }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Reload console")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        key(reloadKey) {
            AndroidView(
                modifier = Modifier.padding(padding).fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.setSupportZoom(false)
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                        settings.mediaPlaybackRequiresUserGesture = false
                        val cookies = CookieManager.getInstance()
                        cookies.setAcceptCookie(true)
                        cookies.setAcceptThirdPartyCookies(this, true)
                        webViewClient = WebViewClient()
                        webChromeClient = WebChromeClient()
                        setBackgroundColor(android.graphics.Color.parseColor("#0F1117"))
                        loadUrl(url)
                        webView = this
                    }
                },
            )
        }
    }
}

@Composable
private fun LabelChip(text: String, color: Color) {
    Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f)) {
        Text(
            text,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
        )
    }
}

private fun jobStateColor(state: String): Color = when (state) {
    "succeeded" -> Color(0xFF9ECE6A)
    "failed" -> Color(0xFFF7768E)
    "running" -> Color(0xFF7AA2F7)
    "queued" -> Color(0xFF8B93A7)
    "cancelling", "uncertain" -> Color(0xFFE0AF68)
    else -> Color(0xFF8B93A7)
}
