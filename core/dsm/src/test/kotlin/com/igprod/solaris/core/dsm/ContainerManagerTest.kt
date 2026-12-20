package com.igprod.solaris.core.dsm

import com.igprod.solaris.core.model.DockerCpuPriority
import com.igprod.solaris.core.model.DockerPort
import com.igprod.solaris.core.model.DockerVariable
import com.igprod.solaris.core.model.DockerVolume
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ContainerManagerTest {

    private val profile = JSONObject(
        """{"name":"web","image":"nginx:latest","cmd":"nginx -g 'daemon off;'","enable_restart_policy":false,
          "cpu_priority":50,"memory_limit":536870912,"privileged":false,
          "port_bindings":[{"host_port":8080,"container_port":80,"type":"tcp"},{"host_port":0,"container_port":53,"type":"tcp_udp"}],
          "volume_bindings":[{"host_volume_file":"/docker/web","mount_point":"/usr/share/nginx/html","type":"ro","is_directory":true}],
          "env_variables":[{"key":"TZ","value":"Europe/London"},{"key":"","value":"x"}]}""",
    )

    @Test
    fun settingsReadFromTheProfile() {
        val settings = settingsOf(profile)
        assertEquals("web", settings.name)
        assertFalse(settings.autoRestart)
        assertTrue(settings.limited)
        assertEquals(DockerCpuPriority.Medium, settings.cpuPriority)
        assertEquals(512L, settings.memoryMb)
        assertEquals(listOf(DockerPort(8080, 80, "tcp"), DockerPort(null, 53, "tcp_udp")), settings.ports)
        assertEquals(listOf(DockerVolume("/docker/web", "/usr/share/nginx/html", readOnly = true)), settings.volumes)
        assertEquals(listOf(DockerVariable("TZ", "Europe/London")), settings.variables)
    }

    @Test
    fun savedSettingsKeepEveryOtherField() {
        val changed = settingsOf(profile).copy(
            name = "site",
            autoRestart = true,
            limited = false,
            ports = listOf(DockerPort(8080, 80, "tcp"), DockerPort(8443, 443, "tcp")),
            volumes = listOf(DockerVolume("/docker/web", "/usr/share/nginx/html", readOnly = false)),
            variables = listOf(DockerVariable("TZ", "UTC")),
        )
        val out = profileWith(profile, changed)
        assertEquals("site", out.getString("name"))
        assertTrue(out.getBoolean("enable_restart_policy"))
        assertEquals(0, out.getInt("cpu_priority"))
        assertEquals(0L, out.getLong("memory_limit"))
        assertFalse(out.getBoolean("privileged"))
        val ports = out.getJSONArray("port_bindings")
        assertEquals(2, ports.length())
        assertEquals(443, ports.getJSONObject(1).getInt("container_port"))
        val volume = out.getJSONArray("volume_bindings").getJSONObject(0)
        assertEquals("rw", volume.getString("type"))
        assertTrue(volume.getBoolean("is_directory"))
        assertEquals("UTC", out.getJSONArray("env_variables").getJSONObject(0).getString("value"))
    }

    @Test
    fun theProfileGoesBackWithoutItsCommandAndWithPortsPerProtocol() {
        val sent = profileToSend(profile)
        assertFalse(sent.has("cmd"))
        val types = (0 until sent.getJSONArray("port_bindings").length()).map { sent.getJSONArray("port_bindings").getJSONObject(it).getString("type") }
        assertEquals(listOf("tcp", "tcp", "udp"), types)
        assertTrue(profile.has("cmd"))
    }

    @Test
    fun anUpdateShowsHowMuchIsPulled() {
        assertEquals(0.25f, upgradeFraction(JSONObject("""{"state":"PULLING_IMAGE","current":25,"total":100}"""))!!, 0.001f)
        assertNull(upgradeFraction(JSONObject("""{"state":"PULLING_IMAGE","current":25,"total":0}""")))
        assertNull(upgradeFraction(JSONObject("""{"state":"RECREATING_CONTAINER"}""")))
    }

    @Test
    fun containersTakeTheirUsageWhileRunning() {
        val list = JSONObject(
            """{"containers":[
              {"name":"nginx","image":"nginx:latest","status":"running","is_package":false},
              {"name":"/db","image":"postgres:16","State":{"Running":false,"Status":"exited"}},
              {"name":"synology_app","image":"x","status":"running","is_package":true}],"total":3}""",
        )
        val use = JSONObject("""{"resources":[{"name":"nginx","cpu":2.5,"memory":21106688},{"name":"db","cpu":0,"memory":0}]}""")
        val containers = containersOf(list, use)
        assertEquals(listOf("nginx", "db", "synology_app"), containers.map { it.name })
        assertTrue(containers[0].running)
        assertEquals(2.5, containers[0].cpu!!, 0.0)
        assertEquals(21_106_688L, containers[0].memory)
        assertFalse(containers[1].running)
        assertEquals("exited", containers[1].status)
        assertNull(containers[1].cpu)
        assertTrue(containers[2].fromPackage)
    }

    @Test
    fun containersWithoutUsageStillShow() {
        val containers = containersOf(JSONObject("""{"containers":[{"name":"a","status":"stopped"}]}"""), null)
        assertEquals("stopped", containers.single().status)
        assertNull(containers.single().memory)
    }

    @Test
    fun imagesKeepTheirTags() {
        val images = imagesOf(
            JSONArray("""[{"id":"sha256:1","repository":"caddy","tags":["alpine","2"],"size":50509416,"upgradable":true},{"id":"x"}]"""),
        )
        assertEquals(1, images.size)
        assertEquals(listOf("alpine", "2"), images[0].tags)
        assertEquals(50_509_416L, images[0].size)
        assertTrue(images[0].upgradable)
    }

    @Test
    fun projectsComeKeyedByTheirIds() {
        val projects = projectsOf(
            JSONObject(
                """{"b1":{"id":"b1","name":"web","status":"RUNNING","share_path":"/docker/web","containerIds":["c1","c2"]},
                "a2":{"id":"a2","name":"Agent","status":"STOPPED","path":"/volume1/docker/agent"}}""",
            ),
        )
        assertEquals(listOf("Agent", "web"), projects.map { it.name })
        assertTrue(projects[1].running)
        assertEquals(2, projects[1].containers)
        assertEquals("/volume1/docker/agent", projects[0].path)
    }

    @Test
    fun logLinesMarkStandardError() {
        val lines = logLinesOf(
            JSONArray("""[{"created":"2025-06-15T10:38:55Z","stream":"stderr","text":"failed\n"},{"stream":"stdout","text":"ok"}]"""),
        )
        assertTrue(lines[0].error)
        assertEquals("failed", lines[0].text)
        assertFalse(lines[1].error)
    }

    @Test
    fun logLinesDropTerminalCodes() {
        val lines = logLinesOf(JSONArray("""[{"stream":"stdout","text":"\u001b[32mINFO\u001b[0m ready"}]"""))
        assertEquals("INFO ready", lines[0].text)
    }
}
