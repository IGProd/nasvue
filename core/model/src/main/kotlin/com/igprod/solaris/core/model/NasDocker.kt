package com.igprod.solaris.core.model

/** A container of Container Manager; [cpu] (percent) and [memory] (bytes) while it runs. */
data class DockerContainer(
    val name: String,
    val image: String,
    val running: Boolean,
    /** DSM's own word for its state: running, stopped, exited, restarting, paused… */
    val status: String,
    /** Made by a Synology package, which keeps it: the app does not delete it. */
    val fromPackage: Boolean = false,
    val cpu: Double? = null,
    val memory: Long? = null,
)

/** An image on the NAS: [repository] and its [tags]; [upgradable] when the registry has a newer one. */
data class DockerImage(
    val id: String,
    val repository: String,
    val tags: List<String>,
    val size: Long?,
    val upgradable: Boolean,
)

/** A Compose project of Container Manager. */
data class DockerProject(
    val id: String,
    val name: String,
    /** DSM's word: RUNNING, STOPPED, ERROR, BUILDING… */
    val status: String,
    val path: String,
    val containers: Int,
) {
    val running: Boolean get() = status.equals("RUNNING", ignoreCase = true)
}

/** One line a container wrote; [error] for its standard error. */
data class DockerLogLine(val time: String, val text: String, val error: Boolean)

/** Container Manager's CPU priorities, with the values its settings window gives them. */
enum class DockerCpuPriority(val value: Int) { Low(10), Medium(50), High(90) }

/**
 * A port of the NAS ([host], null when Docker picks one) that leads to [container] in the container, over
 * [protocol]: `tcp`, `udp`, or `tcp_udp` for both.
 */
data class DockerPort(val host: Int?, val container: Int, val protocol: String = "tcp")

/**
 * A NAS folder or file mounted in the container at [mountPath]. [nasPath] is a path in a shared folder
 * (`/docker/app`), or an absolute path on the NAS when [absolute] (DSM's window hides those).
 */
data class DockerVolume(val nasPath: String, val mountPath: String, val readOnly: Boolean, val absolute: Boolean = false)

/** An environment variable of a container. */
data class DockerVariable(val key: String, val value: String)

/**
 * What Nasvue lets the owner change in a container, as Container Manager's settings window shows it:
 * the name, restart on failure, the resource limit (a CPU priority and memory in MB, or none), ports,
 * volumes and environment variables.
 */
data class DockerSettings(
    val name: String,
    val autoRestart: Boolean,
    val limited: Boolean,
    val cpuPriority: DockerCpuPriority,
    val memoryMb: Long,
    val ports: List<DockerPort>,
    val volumes: List<DockerVolume>,
    val variables: List<DockerVariable>,
)
