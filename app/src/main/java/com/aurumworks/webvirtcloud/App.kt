package com.aurumworks.webvirtcloud

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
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
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aurumworks.webvirtcloud.data.Backup
import com.aurumworks.webvirtcloud.data.ComputeSummary
import com.aurumworks.webvirtcloud.data.InterfaceInfo
import com.aurumworks.webvirtcloud.data.NetworkInfo
import com.aurumworks.webvirtcloud.data.StorageDetail
import com.aurumworks.webvirtcloud.data.StoragePool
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
    val tab by vm.tab.collectAsStateWithLifecycle()
    val selectedCompute by vm.selectedComputeId.collectAsStateWithLifecycle()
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
            selected != null -> DetailScreen(vm, snackbar, selected!!)
            selectedCompute != null -> ComputeDetailScreen(vm, snackbar, selectedCompute!!)
            tab == "computes" -> ComputesScreen(vm, snackbar)
            tab == "alerts" -> AlertsScreen(vm, snackbar)
            else -> ListScreen(vm, snackbar)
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
                    IconButton(onClick = { vm.showSetup.value = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { MainBottomBar(vm) },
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

    BackHandler { vm.tab.value = "vms" }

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
        bottomBar = { MainBottomBar(vm) },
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
    val consoleUrl = "${vm.serverUrl.value}/console/${inst.compute}/${inst.uuid}/"
    val context = LocalContext.current
    var reloadKey by remember { mutableStateOf(0) }
    var ui by remember { mutableStateOf(ConsoleUi()) }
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
                    IconButton(onClick = { openExternal(context, consoleUrl) }) {
                        Icon(Icons.Default.Share, contentDescription = "Open in browser")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (ui.loading) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            if (ui.loginShown && ui.error == null) {
                Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Sign in to your WebVirtCloud panel to open the console. You only need to do this once; the session is remembered.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                key(reloadKey) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.setSupportZoom(false)
                                settings.setSupportMultipleWindows(false)
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                settings.mediaPlaybackRequiresUserGesture = false
                                val cookies = CookieManager.getInstance()
                                cookies.setAcceptCookie(true)
                                cookies.setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                        if (url == null) return
                                        ui = ui.copy(
                                            loading = true,
                                            url = url,
                                            error = null,
                                            loginShown = ui.loginShown || isLoginUrl(url),
                                        )
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        if (url == null) return
                                        val login = isLoginUrl(url)
                                        val onConsole = url.contains("/console/")
                                        val stillLogin = if (login) true else if (onConsole) false else ui.loginShown
                                        ui = ui.copy(loading = false, url = url, loginShown = stillLogin)
                                        CookieManager.getInstance().flush()
                                        if (onConsole) {
                                            view.scrollTo(0, 0)
                                            // Android WebView reports 100dvh as supported but resolves it to 0,
                                            // collapsing the console's flex container (noVNC canvas ends 0x0).
                                            view.evaluateJavascript(CONSOLE_FIX_JS, null)
                                        }
                                        if (!login && !onConsole && stillLogin) {
                                            // signed in, but the panel did not send us back to the console: go there once
                                            ui = ui.copy(loginShown = false)
                                            view.loadUrl(consoleUrl)
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        error: WebResourceError,
                                    ) {
                                        if (request.isForMainFrame) {
                                            ui = ui.copy(
                                                loading = false,
                                                error = "${error.description} (${error.errorCode})",
                                            )
                                        }
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        errorResponse: WebResourceResponse,
                                    ) {
                                        if (request.isForMainFrame && errorResponse.statusCode >= 400) {
                                            ui = ui.copy(
                                                loading = false,
                                                error = "HTTP ${errorResponse.statusCode} ${errorResponse.reasonPhrase.orEmpty()}".trim(),
                                            )
                                        }
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        val u = request.url?.toString() ?: return false
                                        return if (u.startsWith("http://") || u.startsWith("https://")) {
                                            false
                                        } else {
                                            openExternal(context, u)
                                            true
                                        }
                                    }
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage): Boolean {
                                        Log.d(
                                            "WvcConsole",
                                            "${consoleMessage.messageLevel()} ${consoleMessage.message()} (${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})",
                                        )
                                        return true
                                    }
                                }
                                setBackgroundColor(android.graphics.Color.parseColor("#0F1117"))
                                loadUrl(consoleUrl)
                                webView = this
                            }
                        },
                    )
                }
                ui.error?.let { err ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Console page failed to load", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = { reloadKey++ }) { Text("Retry") }
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { openExternal(context, consoleUrl) }) { Text("Open in browser") }
                    }
                }
            }
        }
    }
}

private val CONSOLE_FIX_JS = """
(function () {
  var wrap = document.querySelector('body > div[style*="100dvh"]');
  if (!wrap) return;
  function fix() {
    var h = window.innerHeight || document.documentElement.clientHeight;
    if (h > 0) wrap.style.height = h + 'px';
  }
  fix();
  setTimeout(fix, 100);
  setTimeout(fix, 500);
  setTimeout(fix, 1500);
  window.addEventListener('resize', fix);
})();
""".trimIndent()

private data class ConsoleUi(
    val loading: Boolean = true,
    val url: String? = null,
    val loginShown: Boolean = false,
    val error: String? = null,
)

private fun isLoginUrl(url: String): Boolean =
    url.contains("/accounts/login") || url.contains("/accounts/otp")

private fun openExternal(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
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

@Composable
private fun MainBottomBar(vm: WvcViewModel) {
    val tab by vm.tab.collectAsStateWithLifecycle()
    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
        NavigationBarItem(
            selected = tab == "vms",
            onClick = { vm.tab.value = "vms" },
            icon = { Icon(Icons.Default.Home, contentDescription = null) },
            label = { Text("VMs") },
        )
        NavigationBarItem(
            selected = tab == "computes",
            onClick = { vm.tab.value = "computes" },
            icon = { Icon(Icons.Default.List, contentDescription = null) },
            label = { Text("Computes") },
        )
        NavigationBarItem(
            selected = tab == "alerts",
            onClick = { vm.tab.value = "alerts" },
            icon = { Icon(Icons.Default.Warning, contentDescription = null) },
            label = { Text("Alerts") },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComputesScreen(vm: WvcViewModel, snackbar: SnackbarHostState) {
    val computes by vm.computes.collectAsStateWithLifecycle()

    BackHandler { vm.tab.value = "vms" }

    LaunchedEffect(Unit) {
        if (!vm.computes.value.loaded) vm.loadComputes()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Computes", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = {
                    if (computes.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 8.dp).size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    IconButton(onClick = { vm.loadComputes() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { MainBottomBar(vm) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                computes.forbidden -> Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Superuser token needed", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "The compute list, storage pools, networks and interfaces are only available with an API token " +
                                "from a WebVirtCloud administrator account. VM controls still work with your current token.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                computes.loading && computes.computes.isEmpty() -> Box(
                    Modifier.fillMaxWidth().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
                computes.computes.isEmpty() -> {
                    computes.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        if (computes.loaded && computes.error == null) "No computes configured." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (computes.error != null) {
                        TextButton(onClick = { vm.loadComputes() }) { Text("Retry") }
                    }
                }
                else -> {
                    computes.error?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                    computes.computes.forEach { c ->
                        ComputeCard(c) { vm.openCompute(c.id) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ComputeCard(c: ComputeSummary, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        c.hostname,
                        c.connType,
                        c.login?.let { "login $it" },
                        c.details,
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (c.tags.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                TagChip(c.tags.joinToString(", "))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComputeDetailScreen(vm: WvcViewModel, snackbar: SnackbarHostState, id: Int) {
    val computes by vm.computes.collectAsStateWithLifecycle()
    val detailMap by vm.computeDetails.collectAsStateWithLifecycle()
    val compute = computes.computes.firstOrNull { it.id == id }
    val detail = detailMap[id] ?: ComputeDetailState()

    BackHandler { vm.closeCompute() }

    LaunchedEffect(id) { vm.loadComputeDetail(id) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(compute?.name ?: "Compute", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { vm.closeCompute() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (detail.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.padding(end = 8.dp).size(18.dp),
                            strokeWidth = 2.dp,
                        )
                    }
                    IconButton(onClick = { vm.loadComputeDetail(id, force = true) }) {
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
            if (compute == null) {
                Text("Compute not found", color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Host", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    InfoRow("Hostname", compute.hostname)
                    InfoRow("Connection", compute.connType)
                    InfoRow("Login", compute.login)
                    InfoRow("Details", compute.details)
                    InfoRow("Migration", compute.migrationAddress)
                    InfoRow("Migration TLS", if (compute.migrationTls) "yes" else "no")
                    if (compute.tags.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            compute.tags.forEach { TagChip(it) }
                        }
                    }
                }
            }

            if (detail.forbidden) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Text(
                        "Storage pools, networks and interfaces need a superuser API token.",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            detail.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            if (detail.loading && !detail.loaded) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            if (detail.storages.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Storage pools (${detail.storages.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        detail.storages.forEach { pool ->
                            StoragePoolRow(vm, id, pool, detail)
                        }
                    }
                }
            }

            if (detail.networks.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Networks (${detail.networks.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        detail.networks.forEach { n -> NetworkRow(n) }
                    }
                }
            }

            if (detail.interfaces.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Interfaces (${detail.interfaces.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        detail.interfaces.forEach { i -> InterfaceRow(i) }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StoragePoolRow(vm: WvcViewModel, computeId: Int, pool: StoragePool, detail: ComputeDetailState) {
    var expanded by remember { mutableStateOf(false) }
    val sd = detail.storageDetails[pool.name]

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                expanded = !expanded
                if (expanded) vm.loadStorageDetail(computeId, pool.name)
            }
            .padding(vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LabelChip(if (pool.active) "Active" else "Stopped", if (pool.active) Color(0xFF9ECE6A) else Color(0xFF8B93A7))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(pool.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(
                        pool.type,
                        pool.sizeBytes?.let { fmtBytes(it) },
                        pool.volumeCount?.let { "$it volumes" },
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (expanded) {
            when {
                detail.loadingStorage == pool.name && sd == null -> Row(
                    modifier = Modifier.padding(start = 8.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Reading pool…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                sd != null -> PoolDetail(sd)
            }
        }
    }
}

@Composable
private fun PoolDetail(sd: StorageDetail) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val size = sd.sizeBytes
        val free = sd.freeBytes
        if (size != null && size > 0) {
            val used = if (free != null) (size - free).coerceAtLeast(0) else null
            if (used != null) {
                LinearProgressIndicator(
                    progress = { (used.toFloat() / size.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "${fmtBytes(used)} used · ${fmtBytes(free)} free of ${fmtBytes(size)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text("Capacity ${fmtBytes(size)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        InfoRow("Path", sd.path)
        InfoRow("Type", sd.type)
        InfoRow("Status", sd.status)
        InfoRow("Autostart", if (sd.autostart) "yes" else "no")
        if (sd.volumes.isNotEmpty()) {
            Text("Volumes (${sd.volumes.size})", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
            sd.volumes.take(60).forEach { v ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        v.name,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        fmtBytes(v.sizeBytes),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (sd.volumes.size > 60) {
                Text("… and ${sd.volumes.size - 60} more", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (sd.active) {
            Text("No volumes in this pool.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun NetworkRow(n: NetworkInfo) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LabelChip(if (n.active) "Active" else "Stopped", if (n.active) Color(0xFF9ECE6A) else Color(0xFF8B93A7))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(n.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    n.device?.let { "bridge $it" },
                    n.forward?.let { "forward $it" },
                ).joinToString(" · ").ifBlank { "isolated" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun InterfaceRow(i: InterfaceInfo) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(i.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    i.type,
                    i.mac,
                    i.state,
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
