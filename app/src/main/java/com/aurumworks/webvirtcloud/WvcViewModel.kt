package com.aurumworks.webvirtcloud

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aurumworks.webvirtcloud.data.ApiException
import com.aurumworks.webvirtcloud.data.Backup
import com.aurumworks.webvirtcloud.data.ComputeSummary
import com.aurumworks.webvirtcloud.data.InterfaceInfo
import com.aurumworks.webvirtcloud.data.NetworkInfo
import com.aurumworks.webvirtcloud.data.StorageDetail
import com.aurumworks.webvirtcloud.data.StoragePool
import com.aurumworks.webvirtcloud.data.InstanceDetail
import com.aurumworks.webvirtcloud.data.InstanceSummary
import com.aurumworks.webvirtcloud.data.Job
import com.aurumworks.webvirtcloud.data.WvcClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.IOException

data class AlertsState(
    val jobs: List<Job> = emptyList(),
    val backups: List<Backup> = emptyList(),
    val backupsForbidden: Boolean = false,
    val backupsLoaded: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
)

data class ComputesState(
    val computes: List<ComputeSummary> = emptyList(),
    val forbidden: Boolean = false,
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
)

data class ComputeDetailState(
    val storages: List<StoragePool> = emptyList(),
    val networks: List<NetworkInfo> = emptyList(),
    val interfaces: List<InterfaceInfo> = emptyList(),
    val storageDetails: Map<String, StorageDetail> = emptyMap(),
    val loadingStorage: String? = null,
    val loading: Boolean = false,
    val loaded: Boolean = false,
    val forbidden: Boolean = false,
    val error: String? = null,
)

class WvcViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("wvc_prefs", Context.MODE_PRIVATE)

    val serverUrl = MutableStateFlow(prefs.getString("server_url", "") ?: "")
    val token = MutableStateFlow(prefs.getString("token", "") ?: "")
    val showSetup = MutableStateFlow(false)
    val instances = MutableStateFlow<List<InstanceSummary>>(emptyList())
    val details = MutableStateFlow<Map<Int, InstanceDetail>>(emptyMap())
    val loaded = MutableStateFlow(false)
    val loading = MutableStateFlow(false)
    val refreshing = MutableStateFlow(false)
    val loggingIn = MutableStateFlow(false)
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)
    val message = MutableStateFlow<String?>(null)
    val selectedId = MutableStateFlow<Int?>(null)
    val tab = MutableStateFlow("vms")
    val consoleTarget = MutableStateFlow<InstanceSummary?>(null)
    val alerts = MutableStateFlow(AlertsState())
    val computes = MutableStateFlow(ComputesState())
    val computeDetails = MutableStateFlow<Map<Int, ComputeDetailState>>(emptyMap())
    val selectedComputeId = MutableStateFlow<Int?>(null)

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(15_000)
                if (loaded.value && selectedId.value == null && selectedComputeId.value == null &&
                    !showSetup.value && consoleTarget.value == null && tab.value == "vms" &&
                    !loading.value && !refreshing.value
                ) {
                    refresh(silent = true)
                }
            }
        }
    }

    private fun client(): WvcClient? {
        val s = serverUrl.value.trim()
        val t = token.value.trim()
        if (s.isEmpty() || t.isEmpty()) return null
        return WvcClient(s, t)
    }

    fun connect(rawUrl: String, rawToken: String, onSuccess: () -> Unit) {
        if (loggingIn.value) return
        viewModelScope.launch {
            loggingIn.value = true
            error.value = null
            try {
                val debuggable = (getApplication<Application>().applicationInfo.flags and
                    android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                if (!debuggable && WvcClient.normalizeBase(rawUrl).startsWith("http://")) {
                    error.value = "HTTPS is required — plain http:// server URLs are not allowed"
                    return@launch
                }
                val c = WvcClient(rawUrl, rawToken.trim())
                c.listInstances() // validates URL and token
                serverUrl.value = c.baseUrl
                token.value = rawToken.trim()
                prefs.edit().putString("server_url", c.baseUrl).putString("token", rawToken.trim()).apply()
                loaded.value = false
                details.value = emptyMap()
                instances.value = emptyList()
                alerts.value = AlertsState()
                tab.value = "vms"
                computes.value = ComputesState()
                computeDetails.value = emptyMap()
                selectedComputeId.value = null
                consoleTarget.value = null
                showSetup.value = false
                onSuccess()
                refresh()
            } catch (e: Exception) {
                error.value = friendly(e)
            } finally {
                loggingIn.value = false
            }
        }
    }

    fun disconnect() {
        prefs.edit().clear().apply()
        serverUrl.value = ""
        token.value = ""
        instances.value = emptyList()
        details.value = emptyMap()
        loaded.value = false
        selectedId.value = null
        showSetup.value = false
        tab.value = "vms"
        consoleTarget.value = null
        alerts.value = AlertsState()
        computes.value = ComputesState()
        computeDetails.value = emptyMap()
        selectedComputeId.value = null
        error.value = null
    }

    fun loadComputes() {
        if (computes.value.loading) return
        viewModelScope.launch {
            val c = client() ?: return@launch
            computes.value = computes.value.copy(loading = true, error = null)
            try {
                val list = c.computes()
                computes.value = ComputesState(computes = list, loaded = true, loading = false)
            } catch (e: ApiException) {
                if (e.status == 403) {
                    computes.value = ComputesState(forbidden = true, loaded = true, loading = false)
                } else {
                    computes.value = computes.value.copy(loading = false, error = friendly(e))
                }
            } catch (e: Throwable) {
                computes.value = computes.value.copy(loading = false, error = friendly(e))
            }
        }
    }

    fun openCompute(id: Int) {
        selectedComputeId.value = id
        loadComputeDetail(id)
    }

    fun closeCompute() {
        selectedComputeId.value = null
    }

    private fun updateCompute(id: Int, transform: (ComputeDetailState) -> ComputeDetailState) {
        computeDetails.value = computeDetails.value +
            (id to transform(computeDetails.value[id] ?: ComputeDetailState()))
    }

    fun loadComputeDetail(id: Int, force: Boolean = false) {
        val cur = computeDetails.value[id]
        if (cur?.loading == true) return
        if (!force && cur?.loaded == true) return
        viewModelScope.launch {
            updateCompute(id) { it.copy(loading = true, error = null) }
            val c = client() ?: return@launch
            val storagesRes = runCatching { c.computeStorages(id) }
            val networksRes = runCatching { c.computeNetworks(id) }
            val interfacesRes = runCatching { c.computeInterfaces(id) }
            val results = listOf(storagesRes, networksRes, interfacesRes)
            val forbidden = results.any { (it.exceptionOrNull() as? ApiException)?.status == 403 }
            val err = results.mapNotNull { it.exceptionOrNull() }
                .firstOrNull { (it as? ApiException)?.status != 403 }
            updateCompute(id) {
                it.copy(
                    storages = storagesRes.getOrNull() ?: it.storages,
                    networks = networksRes.getOrNull() ?: it.networks,
                    interfaces = interfacesRes.getOrNull() ?: it.interfaces,
                    loading = false,
                    loaded = true,
                    forbidden = forbidden,
                    error = err?.let { e -> friendly(e) },
                )
            }
        }
    }

    fun loadStorageDetail(computeId: Int, pool: String) {
        val cur = computeDetails.value[computeId]
        if (cur?.storageDetails?.containsKey(pool) == true || cur?.loadingStorage == pool) return
        viewModelScope.launch {
            updateCompute(computeId) { it.copy(loadingStorage = pool) }
            try {
                val d = client()?.storageDetail(computeId, pool) ?: return@launch
                updateCompute(computeId) {
                    it.copy(storageDetails = it.storageDetails + (pool to d), loadingStorage = null)
                }
            } catch (e: Throwable) {
                updateCompute(computeId) { it.copy(loadingStorage = null) }
                message.value = friendly(e)
            }
        }
    }

    fun openConsole(inst: InstanceSummary) {
        consoleTarget.value = inst
    }

    fun closeConsole() {
        consoleTarget.value = null
    }

    fun loadAlerts() {
        if (alerts.value.loading) return
        viewModelScope.launch {
            val c = client() ?: return@launch
            alerts.value = alerts.value.copy(loading = true, error = null)
            var jobs = alerts.value.jobs
            var backups = alerts.value.backups
            var forbidden = alerts.value.backupsForbidden
            var backupsLoaded = alerts.value.backupsLoaded
            var error: String? = null

            val jobsRes = runCatching { c.jobs() }
            jobsRes.getOrNull()?.let { jobs = it }
            jobsRes.exceptionOrNull()?.let { error = friendly(it) }

            val backupsRes = runCatching { c.backups() }
            backupsRes.getOrNull()?.let {
                backups = it
                backupsLoaded = true
                forbidden = false
            }
            backupsRes.exceptionOrNull()?.let { e ->
                if ((e as? ApiException)?.status == 403) {
                    forbidden = true
                    backupsLoaded = false
                    backups = emptyList()
                } else if (error == null) {
                    error = friendly(e)
                }
            }

            alerts.value = AlertsState(
                jobs = jobs,
                backups = backups,
                backupsForbidden = forbidden,
                backupsLoaded = backupsLoaded,
                loading = false,
                error = error,
            )
        }
    }

    fun cancelJob(id: String) {
        viewModelScope.launch {
            try {
                client()?.cancelJob(id)
                message.value = "Cancel requested"
                delay(500)
                loadAlerts()
            } catch (e: Exception) {
                message.value = friendly(e)
            }
        }
    }

    fun refresh(silent: Boolean = false) {
        if (loading.value || refreshing.value) return
        viewModelScope.launch {
            if (silent) refreshing.value = true else loading.value = true
            try {
                load()
            } catch (e: Exception) {
                if (!silent || instances.value.isEmpty()) error.value = friendly(e)
            } finally {
                loading.value = false
                refreshing.value = false
            }
        }
    }

    private suspend fun load() {
        val c = client() ?: return
        val list = c.listInstances()
        instances.value = list
        val sem = Semaphore(4)
        val fetched = coroutineScope {
            list.map { inst ->
                async(Dispatchers.IO) {
                    sem.withPermit { runCatching { c.detail(inst.compute, inst.id) }.getOrNull() }
                }
            }.awaitAll()
        }
        val map = HashMap<Int, InstanceDetail>()
        list.forEachIndexed { i, inst -> fetched[i]?.let { map[inst.id] = it } }
        details.value = map
        loaded.value = true
        error.value = null
    }

    fun select(inst: InstanceSummary) {
        selectedId.value = inst.id
        refreshDetail(inst.compute, inst.id)
    }

    fun closeDetail() {
        selectedId.value = null
    }

    fun refreshDetail(compute: Int, id: Int) {
        viewModelScope.launch {
            try {
                val d = client()?.detail(compute, id) ?: return@launch
                details.value = details.value + (id to d)
            } catch (_: Exception) {
            }
        }
    }

    fun runAction(action: String) {
        val inst = instances.value.firstOrNull { it.id == selectedId.value } ?: return
        if (busy.value) return
        viewModelScope.launch {
            busy.value = true
            try {
                val msg = client()?.action(inst.compute, inst.id, action).orEmpty()
                message.value = msg.ifBlank { actionDoneLabel(action) }
                delay(700)
                refreshDetail(inst.compute, inst.id)
                refresh(silent = true)
            } catch (e: Exception) {
                message.value = friendly(e)
            } finally {
                busy.value = false
            }
        }
    }

    fun consumeMessage() {
        message.value = null
    }

    fun consumeError() {
        error.value = null
    }

    private fun actionDoneLabel(action: String): String = when (action) {
        "poweron" -> "Start requested"
        "poweroff" -> "Shut down requested"
        "powercycle" -> "Reboot requested"
        "forceoff" -> "Force off requested"
        "suspend" -> "Suspend requested"
        "resume" -> "Resume requested"
        else -> "Done"
    }

    private fun friendly(e: Throwable): String = when (e) {
        is ApiException -> e.message ?: "Request failed (HTTP ${e.status})"
        is IOException -> "Could not reach server: ${e.message ?: "network error"}"
        else -> e.message ?: "Unexpected error"
    }
}
