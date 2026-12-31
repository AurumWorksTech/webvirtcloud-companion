package com.aurumworks.webvirtcloud

import com.aurumworks.webvirtcloud.data.JobState
import com.aurumworks.webvirtcloud.data.VmStatus
import com.aurumworks.webvirtcloud.data.WvcClient
import com.aurumworks.webvirtcloud.data.WvcJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WvcJsonTest {

    @Test fun parsesInstanceList() {
        val body = """
            [
              {"id": 3, "compute": 1, "name": "win11", "uuid": "abc-123",
               "is_template": false, "protected": false, "created": "2026-01-01T00:00:00Z",
               "drbd": "None", "tags": ["prod", "windows"]},
              {"id": 4, "compute": 2, "name": "debian", "uuid": "def-456",
               "is_template": true, "tags": []}
            ]
        """.trimIndent()
        val list = WvcJson.parseInstances(body)
        assertEquals(2, list.size)
        assertEquals(3, list[0].id)
        assertEquals(1, list[0].compute)
        assertEquals("win11", list[0].name)
        assertEquals(listOf("prod", "windows"), list[0].tags)
        assertTrue(list[1].isTemplate)
        assertTrue(list[1].tags.isEmpty())
    }

    @Test fun parsesDetailWithDisksAndNetworks() {
        val body = """
            {"id": 3, "compute": 1, "name": "win11", "uuid": "abc-123",
             "status": 1, "vcpu": 4, "memory": 8192, "arch": "x86_64", "machine": "pc-q35-8.2",
             "title": "Windows 11", "description": "", "autostart": 1, "bootmenu": true,
             "console_type": "vnc", "guest_agent_ready": true, "tags": ["prod"],
             "disks": [
               {"dev": "vda", "bus": "virtio", "format": "qcow2", "size": 107374182400, "used": 21474836480, "readonly": false},
               {"dev": "sda", "bus": "sata", "format": "raw", "size": 0, "readonly": true}
             ],
             "networks": [
               {"mac": "52:54:00:aa:bb:cc", "model": "virtio", "nic": "default", "state": "up", "ipv4": "10.22.4.55", "ipv6": null}
             ]}
        """.trimIndent()
        val d = WvcJson.parseDetail(body)
        assertEquals(3, d.id)
        assertEquals(1, d.compute)
        assertEquals(1, d.status)
        assertEquals(4, d.vcpu)
        assertEquals(8192, d.memoryMiB)
        assertEquals("x86_64", d.arch)
        assertEquals("Windows 11", d.title)
        assertNull(d.description)
        assertEquals(true, d.autostart)
        assertEquals("vnc", d.consoleType)
        assertEquals(2, d.disks.size)
        assertEquals("vda", d.disks[0].dev)
        assertEquals(107374182400L, d.disks[0].sizeBytes)
        assertEquals(null, d.disks[1].sizeBytes)
        assertTrue(d.disks[1].readonly)
        assertEquals(1, d.networks.size)
        assertEquals("10.22.4.55", d.networks[0].ipv4)
        assertEquals("default", d.networks[0].network)
        assertNull(d.networks[0].ipv6)
    }

    @Test fun mapsLibvirtStatesToLabelsAndActions() {
        assertEquals("Running", VmStatus.label(1))
        assertEquals("Shut off", VmStatus.label(5))
        assertEquals("Crashed", VmStatus.label(6))
        assertTrue(VmStatus.actions(1).containsAll(listOf("poweroff", "powercycle", "forceoff", "suspend")))
        assertEquals(listOf("poweron"), VmStatus.actions(5))
        assertEquals(listOf("resume", "forceoff"), VmStatus.actions(3))
        assertEquals(listOf("forceoff"), VmStatus.actions(4))
        assertTrue(VmStatus.actions(null).isEmpty())
        assertTrue(VmStatus.needsConfirm("forceoff"))
        assertFalse(VmStatus.needsConfirm("poweron"))
    }

    @Test fun normalizesBaseUrl() {
        assertEquals("https://kvm.22tus.com", WvcClient.normalizeBase("kvm.22tus.com/"))
        assertEquals("http://10.22.4.3:8080", WvcClient.normalizeBase("http://10.22.4.3:8080//"))
    }

    @Test fun extractsApiErrorMessages() {
        assertEquals("Invalid token.", WvcJson.errorMessage(401, "{\"detail\": \"Invalid token.\"}"))
        assertEquals("Authentication failed — check your API token.", WvcJson.errorMessage(401, ""))
        assertEquals("name: This field is required.", WvcJson.errorMessage(400, "{\"name\": [\"This field is required.\"]}"))
        assertEquals("Templates cannot be started.", WvcJson.errorMessage(409, "{\"detail\": \"Templates cannot be started.\"}"))
    }

    @Test fun parsesActionMessage() {
        assertEquals("poweron command send", WvcJson.parseActionMessage("{\"status\": \"poweron command send\", \"messages\": []}"))
        assertEquals("a · b", WvcJson.parseActionMessage("{\"status\": \"x\", \"messages\": [\"a\", \"b\"]}"))
        assertEquals("OK", WvcJson.parseActionMessage(""))
    }

    @Test fun parsesPaginatedJobs() {
        val body = """
            {"count": 3, "next": null, "previous": null, "results": [
              {"id": "job-1", "kind": "backup.create", "label": "Back up a VM", "username": "cameron",
               "resource": "instance:1", "resource_label": "debian-web", "state": "failed", "phase": "",
               "progress_done": null, "progress_total": null, "result": {}, "error": "The target has no free space",
               "created_at": "2026-12-30T19:00:00-05:00", "started_at": "2026-12-30T19:00:01-05:00",
               "finished_at": "2026-12-30T19:00:10-05:00", "cancel_requested": false, "cancellable": false},
              {"id": "job-2", "kind": "instance.migrate", "label": "Migrate a VM", "username": null,
               "resource_label": "win11", "state": "running", "phase": "Copying disks",
               "progress_done": 40, "progress_total": 100, "result": {}, "error": [],
               "created_at": "2026-12-30T19:05:00-05:00", "cancellable": true}
            ]}
        """.trimIndent()
        val jobs = WvcJson.parseJobs(body)
        assertEquals(2, jobs.size)
        assertEquals("job-1", jobs[0].id)
        assertEquals("Back up a VM", jobs[0].label)
        assertEquals("failed", jobs[0].state)
        assertEquals("The target has no free space", jobs[0].error)
        assertEquals(false, jobs[0].cancellable)
        assertEquals("job-2", jobs[1].id)
        assertEquals("Copying disks", jobs[1].phase)
        assertEquals(40L, jobs[1].progressDone)
        assertEquals(100L, jobs[1].progressTotal)
        assertNull(jobs[1].username)
        assertNull(jobs[1].error)
        assertTrue(jobs[1].cancellable)
        assertTrue(JobState.isActive("running"))
        assertTrue(JobState.isProblem("failed"))
        assertFalse(JobState.isActive("succeeded"))
    }

    @Test fun parsesJobArrayAndCancelResponse() {
        val arr = """[{"id": "j", "kind": "backup.verify", "label": "Verify a backup", "state": "succeeded", "cancellable": false}]"""
        val jobs = WvcJson.parseJobs(arr)
        assertEquals(1, jobs.size)
        val one = WvcJson.parseJob("""{"id": "j", "kind": "backup.verify", "label": "Verify a backup", "state": "cancelling", "cancellable": false, "error": null}""")
        assertEquals("cancelling", one.state)
        assertNull(one.error)
    }

    @Test fun parsesBackups() {
        val body = """
            [{"uuid": "b-1", "target": "default", "instance": 2, "vm_uuid": "aaa", "vm_name": "win11",
              "compute_name": "kvm1", "created_at": "2026-12-30T10:00:00Z", "finished_at": null,
              "state": "failed", "consistency": "offline", "size": 0, "files": [], "operation": null,
              "verified_at": null, "damage": "The disk file is missing."},
             {"uuid": "b-2", "target": "backup", "instance": null, "vm_uuid": "bbb", "vm_name": "old",
              "compute_name": "kvm1", "created_at": "2026-12-29T10:00:00Z", "state": "ready",
              "consistency": "frozen", "size": 1073741824, "damage": ""}]
        """.trimIndent()
        val b = WvcJson.parseBackups(body)
        assertEquals(2, b.size)
        assertEquals("failed", b[0].state)
        assertEquals(2, b[0].instanceId)
        assertEquals("The disk file is missing.", b[0].damage)
        assertNull(b[0].sizeBytes)
        assertEquals("ready", b[1].state)
        assertNull(b[1].instanceId)
        assertEquals(1073741824L, b[1].sizeBytes)
        assertNull(b[1].damage)
    }

    @Test fun parsesStateReason() {
        val body = """{"id": 3, "compute": 2, "name": "test-vm", "uuid": "u", "status": 3,
            "state_reason": {"state": 3, "reason": 1, "text": "Paused by a disk error"}}"""
        val d = WvcJson.parseDetail(body)
        assertEquals(3, d.status)
        assertEquals("Paused by a disk error", d.stateReason)
        val ok = WvcJson.parseDetail("""{"id": 1, "compute": 1, "name": "x", "uuid": "u", "status": 1, "state_reason": null}""")
        assertNull(ok.stateReason)
    }

    @Test fun parsesComputes() {
        val body = """[{"id": 1, "name": "kvm1", "hostname": "10.22.4.3", "login": "cameron", "password": "",
            "type": 2, "details": "x86_64 host", "migration_address": "10.22.4.3", "migration_tls": false,
            "tags": ["prod"]}]"""
        val list = WvcJson.parseComputes(body)
        assertEquals(1, list.size)
        assertEquals("kvm1", list[0].name)
        assertEquals("SSH", list[0].connType)
        assertEquals("10.22.4.3", list[0].hostname)
        assertEquals(listOf("prod"), list[0].tags)
        assertEquals("TCP", WvcJson.parseComputes("""[{"id":1,"name":"a","hostname":"h","type":1}]""")[0].connType)
        assertEquals("SOCK", WvcJson.parseComputes("""[{"id":1,"name":"a","hostname":"h","type":4}]""")[0].connType)
    }

    @Test fun parsesStoragesAndPoolDetail() {
        val pools = WvcJson.parseStorages("""[{"name": "default", "status": 1, "type": "dir", "size": 107374182400, "volumes": 2},
            {"name": "isos", "status": 0, "type": "dir", "size": 0, "volumes": null}]""")
        assertEquals(2, pools.size)
        assertTrue(pools[0].active)
        assertEquals("dir", pools[0].type)
        assertEquals(2, pools[0].volumeCount)
        assertFalse(pools[1].active)
        assertNull(pools[1].sizeBytes)
        assertNull(pools[1].volumeCount)

        val d = WvcJson.parseStorageDetail("""{"state": 1, "size": 107374182400, "free": 64424509440, "status": "Running",
            "path": "/var/lib/libvirt/images", "type": "dir", "autostart": true,
            "volumes": [{"name": "debian-web.qcow2", "size": 42949672960, "allocation": 12884901888,
                         "type": "qcow2", "path": "/var/lib/libvirt/images/debian-web.qcow2"}]}""")
        assertTrue(d.active)
        assertEquals(107374182400L, d.sizeBytes)
        assertEquals(64424509440L, d.freeBytes)
        assertEquals("Running", d.status)
        assertEquals("/var/lib/libvirt/images", d.path)
        assertTrue(d.autostart)
        assertEquals(1, d.volumes.size)
        assertEquals("debian-web.qcow2", d.volumes[0].name)
        assertEquals(42949672960L, d.volumes[0].sizeBytes)
        val stopped = WvcJson.parseStorageDetail("""{"state": 0, "size": 0, "free": 0, "status": "Inactive",
            "path": "/iso", "type": "dir", "autostart": false, "volumes": null}""")
        assertFalse(stopped.active)
        assertTrue(stopped.volumes.isEmpty())
        assertNull(stopped.sizeBytes)
    }

    @Test fun parsesNetworksAndInterfaces() {
        val nets = WvcJson.parseNetworks("""[{"name": "default", "status": "True", "device": "virbr0", "forward": "nat"},
            {"name": "lan", "status": "False", "device": "br0", "forward": null}]""")
        assertEquals(2, nets.size)
        assertTrue(nets[0].active)
        assertEquals("virbr0", nets[0].device)
        assertEquals("nat", nets[0].forward)
        assertFalse(nets[1].active)
        assertNull(nets[1].forward)

        val ifs = WvcJson.parseInterfaces("""[{"name": "eth0", "type": "ethernet", "state": "up", "mac": "aa:bb:cc:dd:ee:ff"}]""")
        assertEquals(1, ifs.size)
        assertEquals("eth0", ifs[0].name)
        assertEquals("up", ifs[0].state)
        assertTrue(WvcClient.pathSegment("a b").contains("a%20b"))
    }
}
