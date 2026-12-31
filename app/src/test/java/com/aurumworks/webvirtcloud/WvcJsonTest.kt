package com.aurumworks.webvirtcloud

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
}
