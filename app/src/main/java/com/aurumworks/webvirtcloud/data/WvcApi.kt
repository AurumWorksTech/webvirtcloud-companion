package com.aurumworks.webvirtcloud.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class InstanceSummary(
    val id: Int,
    val compute: Int,
    val name: String,
    val uuid: String,
    val isTemplate: Boolean,
    val tags: List<String>,
)

data class DiskInfo(
    val dev: String?,
    val bus: String?,
    val format: String?,
    val sizeBytes: Long?,
    val usedBytes: Long?,
    val readonly: Boolean,
)

data class NetInfo(
    val mac: String?,
    val model: String?,
    val network: String?,
    val state: String?,
    val ipv4: String?,
    val ipv6: String?,
)

data class InstanceDetail(
    val id: Int,
    val compute: Int,
    val name: String,
    val uuid: String,
    val status: Int?,
    val vcpu: Int?,
    val memoryMiB: Int?,
    val arch: String?,
    val machine: String?,
    val title: String?,
    val description: String?,
    val stateReason: String?,
    val autostart: Boolean?,
    val bootmenu: Boolean?,
    val disks: List<DiskInfo>,
    val networks: List<NetInfo>,
    val consoleType: String?,
    val guestAgentReady: Boolean?,
    val tags: List<String>,
)

data class Job(
    val id: String,
    val kind: String,
    val label: String,
    val username: String?,
    val resourceLabel: String?,
    val state: String,
    val phase: String?,
    val progressDone: Long?,
    val progressTotal: Long?,
    val error: String?,
    val warning: String?,
    val createdAt: String?,
    val startedAt: String?,
    val finishedAt: String?,
    val cancellable: Boolean,
)

data class Backup(
    val uuid: String,
    val target: String?,
    val instanceId: Int?,
    val vmName: String,
    val vmUuid: String?,
    val computeName: String?,
    val state: String,
    val consistency: String?,
    val sizeBytes: Long?,
    val createdAt: String?,
    val finishedAt: String?,
    val verifiedAt: String?,
    val damage: String?,
)

object JobState {
    fun label(state: String): String = when (state) {
        "queued" -> "Queued"
        "running" -> "Running"
        "cancelling" -> "Cancelling"
        "succeeded" -> "Succeeded"
        "failed" -> "Failed"
        "cancelled" -> "Cancelled"
        "uncertain" -> "Uncertain"
        else -> state.replaceFirstChar { it.uppercase() }
    }

    fun isActive(state: String): Boolean = state == "queued" || state == "running" || state == "cancelling"
    fun isProblem(state: String): Boolean = state == "failed" || state == "uncertain"
}

class ApiException(val status: Int, message: String) : Exception(message)

class WvcClient(
    rawBase: String,
    private val token: String,
    private val http: OkHttpClient = defaultHttp(),
) {
    val baseUrl: String = normalizeBase(rawBase)
    private val apiBase = "$baseUrl/api/v1"

    suspend fun listInstances(): List<InstanceSummary> =
        WvcJson.parseInstances(request("GET", "/instances/"))

    suspend fun detail(compute: Int, id: Int): InstanceDetail =
        WvcJson.parseDetail(request("GET", "/computes/$compute/instances/$id/"))

    suspend fun action(compute: Int, id: Int, action: String): String {
        val body = request("POST", "/computes/$compute/instances/$id/$action/", "{}")
        return WvcJson.parseActionMessage(body)
    }

    suspend fun jobs(): List<Job> =
        WvcJson.parseJobs(request("GET", "/operations/"))

    suspend fun backups(): List<Backup> =
        WvcJson.parseBackups(request("GET", "/backups/"))

    suspend fun cancelJob(id: String): Job =
        WvcJson.parseJob(request("POST", "/operations/$id/cancel/", "{}"))

    private suspend fun request(method: String, path: String, body: String? = null): String =
        withContext(Dispatchers.IO) {
            val builder = Request.Builder()
                .url(apiBase + path)
                .header("Authorization", "Token $token")
                .header("Accept", "application/json")
            when (method) {
                "POST" -> builder.post((body ?: "{}").toRequestBody(JSON))
                "PUT" -> builder.put((body ?: "{}").toRequestBody(JSON))
                "DELETE" -> builder.delete()
                else -> builder.get()
            }
            http.newCall(builder.build()).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw ApiException(resp.code, WvcJson.errorMessage(resp.code, text))
                }
                text
            }
        }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        fun defaultHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .build()

        fun normalizeBase(raw: String): String {
            var s = raw.trim().trimEnd('/')
            if (!s.startsWith("http://") && !s.startsWith("https://")) s = "https://$s"
            return s
        }
    }
}

object VmStatus {
    fun label(status: Int?): String = when (status) {
        0 -> "No state"
        1 -> "Running"
        2 -> "Blocked"
        3 -> "Paused"
        4 -> "Shutting down"
        5 -> "Shut off"
        6 -> "Crashed"
        7 -> "Suspended"
        else -> "Unknown"
    }

    /** libvirt state ids the power actions allow, as webvirtcloud's instances/states.py. */
    fun actions(status: Int?): List<String> = when (status) {
        1, 2 -> listOf("poweroff", "powercycle", "forceoff", "suspend")
        3 -> listOf("resume", "forceoff")
        4, 6, 7 -> listOf("forceoff")
        5 -> listOf("poweron")
        else -> emptyList()
    }

    fun actionLabel(action: String): String = when (action) {
        "poweron" -> "Start"
        "poweroff" -> "Shut down"
        "powercycle" -> "Reboot"
        "forceoff" -> "Force off"
        "suspend" -> "Suspend"
        "resume" -> "Resume"
        else -> action
    }

    fun needsConfirm(action: String): Boolean =
        action == "poweroff" || action == "powercycle" || action == "forceoff" || action == "suspend"

    fun confirmText(action: String, name: String): String = when (action) {
        "poweroff" -> "Send a graceful ACPI shutdown to \"$name\"?"
        "powercycle" -> "Reboot \"$name\"? The guest will be reset."
        "forceoff" -> "Force off \"$name\"? This pulls the virtual power plug and may lose unsaved data."
        "suspend" -> "Suspend \"$name\" to RAM?"
        else -> "Run ${actionLabel(action)} on \"$name\"?"
    }
}

object WvcJson {
    fun parseInstances(body: String): List<InstanceSummary> {
        val arr = JSONArray(body)
        val out = ArrayList<InstanceSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            out += InstanceSummary(
                id = o.getInt("id"),
                compute = o.getInt("compute"),
                name = o.optString("name", ""),
                uuid = o.optString("uuid", ""),
                isTemplate = o.optBoolean("is_template", false),
                tags = parseTags(o),
            )
        }
        return out
    }

    fun parseDetail(body: String): InstanceDetail {
        val o = JSONObject(body)
        val disks = ArrayList<DiskInfo>()
        o.optJSONArray("disks")?.let { a ->
            for (i in 0 until a.length()) {
                val d = a.optJSONObject(i) ?: continue
                disks += DiskInfo(
                    dev = str(d, "dev"),
                    bus = str(d, "bus"),
                    format = str(d, "format"),
                    sizeBytes = d.optLong("size", 0L).takeIf { it > 0 },
                    usedBytes = d.optLong("used", 0L).takeIf { it > 0 },
                    readonly = d.optBoolean("readonly", false),
                )
            }
        }
        val nets = ArrayList<NetInfo>()
        o.optJSONArray("networks")?.let { a ->
            for (i in 0 until a.length()) {
                val n = a.optJSONObject(i) ?: continue
                nets += NetInfo(
                    mac = str(n, "mac"),
                    model = str(n, "model"),
                    network = str(n, "nic") ?: str(n, "source") ?: str(n, "network"),
                    state = str(n, "state"),
                    ipv4 = str(n, "ipv4"),
                    ipv6 = str(n, "ipv6"),
                )
            }
        }
        return InstanceDetail(
            id = o.optInt("id", 0),
            compute = o.optInt("compute", 0),
            name = o.optString("name", ""),
            uuid = o.optString("uuid", ""),
            status = if (o.has("status") && !o.isNull("status")) o.optInt("status") else null,
            vcpu = if (o.has("vcpu") && !o.isNull("vcpu")) o.optInt("vcpu") else null,
            memoryMiB = if (o.has("memory") && !o.isNull("memory")) o.optInt("memory") else null,
            arch = str(o, "arch"),
            machine = str(o, "machine"),
            title = str(o, "title"),
            description = str(o, "description"),
            stateReason = o.optJSONObject("state_reason")?.let { str(it, "text") },
            autostart = if (o.has("autostart") && !o.isNull("autostart")) o.optInt("autostart") != 0 else null,
            bootmenu = if (o.has("bootmenu") && !o.isNull("bootmenu")) o.optBoolean("bootmenu") else null,
            disks = disks,
            networks = nets,
            consoleType = str(o, "console_type"),
            guestAgentReady = if (o.has("guest_agent_ready") && !o.isNull("guest_agent_ready")) o.optBoolean("guest_agent_ready") else null,
            tags = parseTags(o),
        )
    }

    fun parseJobs(body: String): List<Job> {
        val trimmed = body.trim()
        val arr = if (trimmed.startsWith("[")) JSONArray(trimmed)
        else (JSONObject(trimmed).optJSONArray("results") ?: JSONArray())
        val out = ArrayList<Job>(arr.length())
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { out += parseJobObject(it) }
        }
        return out
    }

    fun parseJob(body: String): Job = parseJobObject(JSONObject(body))

    private fun parseJobObject(o: JSONObject): Job {
        val progressDone = if (o.has("progress_done") && !o.isNull("progress_done")) o.optLong("progress_done") else null
        val progressTotal = if (o.has("progress_total") && !o.isNull("progress_total")) o.optLong("progress_total") else null
        return Job(
            id = o.optString("id", ""),
            kind = o.optString("kind", ""),
            label = o.optString("label", o.optString("kind", "Job")),
            username = str(o, "username"),
            resourceLabel = str(o, "resource_label"),
            state = o.optString("state", ""),
            phase = str(o, "phase"),
            progressDone = progressDone,
            progressTotal = progressTotal,
            error = looseText(o.opt("error")),
            warning = o.optJSONObject("result")?.let { str(it, "warning") },
            createdAt = str(o, "created_at"),
            startedAt = str(o, "started_at"),
            finishedAt = str(o, "finished_at"),
            cancellable = o.optBoolean("cancellable", false),
        )
    }

    fun parseBackups(body: String): List<Backup> {
        val trimmed = body.trim()
        val arr = if (trimmed.startsWith("[")) JSONArray(trimmed)
        else (JSONObject(trimmed).optJSONArray("results") ?: JSONArray())
        val out = ArrayList<Backup>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out += Backup(
                uuid = o.optString("uuid", ""),
                target = str(o, "target"),
                instanceId = if (o.has("instance") && !o.isNull("instance")) o.optInt("instance") else null,
                vmName = o.optString("vm_name", ""),
                vmUuid = str(o, "vm_uuid"),
                computeName = str(o, "compute_name"),
                state = o.optString("state", ""),
                consistency = str(o, "consistency"),
                sizeBytes = o.optLong("size", 0L).takeIf { it > 0 },
                createdAt = str(o, "created_at"),
                finishedAt = str(o, "finished_at"),
                verifiedAt = str(o, "verified_at"),
                damage = str(o, "damage"),
            )
        }
        return out
    }

    private fun looseText(v: Any?): String? = when (v) {
        null, JSONObject.NULL -> null
        is String -> v.trim().ifEmpty { null }
        is JSONArray -> (0 until v.length()).mapNotNull { i -> v.optString(i).trim().ifEmpty { null } }
            .joinToString(" · ").ifEmpty { null }
        else -> v.toString().trim().ifEmpty { null }
    }

    fun parseActionMessage(body: String): String {
        if (body.isBlank()) return "OK"
        return try {
            val o = JSONObject(body)
            val messages = o.optJSONArray("messages")
            val msgs = ArrayList<String>()
            if (messages != null) for (i in 0 until messages.length()) msgs += messages.optString(i)
            msgs.filter { it.isNotBlank() }.joinToString(" · ").ifBlank { str(o, "status") ?: "OK" }
        } catch (_: Exception) {
            "OK"
        }
    }

    fun errorMessage(code: Int, body: String): String {
        val fallback = when (code) {
            401 -> "Authentication failed — check your API token."
            403 -> "Not allowed (permission denied)."
            404 -> "Not found."
            409 -> "Conflict — the request is not allowed in this state."
            503 -> "Compute host is unreachable."
            else -> "Request failed (HTTP $code)."
        }
        try {
            val o = JSONObject(body)
            str(o, "detail")?.let { return it }
            val key = o.keys().asSequence().firstOrNull() ?: return fallback
            val v = o.opt(key)
            return when (v) {
                is JSONArray -> "$key: " + (0 until v.length()).joinToString("; ") { v.optString(it) }
                is String -> "$key: $v"
                else -> "$key: $v"
            }
        } catch (_: Exception) {
        }
        return fallback
    }

    private fun parseTags(o: JSONObject): List<String> {
        val a = o.optJSONArray("tags") ?: return emptyList()
        val out = ArrayList<String>(a.length())
        for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotBlank() }?.let { out += it }
        return out
    }

    private fun str(o: JSONObject, key: String): String? {
        if (!o.has(key) || o.isNull(key)) return null
        return o.optString(key).trim().ifEmpty { null }
    }
}
