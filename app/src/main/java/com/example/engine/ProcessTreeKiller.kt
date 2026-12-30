package com.example.engine

import android.os.Build
import java.io.File
import java.lang.reflect.Field

/**
 * Best-effort child process tree killer addressing the upstream bug in youtubedl-android 0.18.1
 * where YoutubeDL.destroyChildProcesses(id) invokes `pstree -p <stringId>` instead of a numeric PID.
 */
object ProcessTreeKiller {

    data class KillReport(
        val parentPid: Long?,
        val killedChildPids: List<Long>,
        val confirmedTerminated: Boolean,
        val method: String,
    )

    fun findDescendantPids(rootPid: Long, procDir: File = File("/proc")): List<Long> {
        if (rootPid <= 0L || !procDir.isDirectory) return emptyList()
        val childrenByParent = mutableMapOf<Long, MutableList<Long>>()

        procDir.listFiles()?.forEach { entry ->
            val pid = entry.name.toLongOrNull() ?: return@forEach
            val statFile = File(entry, "stat")
            val ppid = readPpidFromStat(statFile) ?: return@forEach
            childrenByParent.getOrPut(ppid) { mutableListOf() }.add(pid)
        }

        val descendants = mutableListOf<Long>()
        val queue = ArrayDeque<Long>()
        queue.add(rootPid)
        val visited = mutableSetOf(rootPid)

        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            childrenByParent[current]?.forEach { child ->
                if (visited.add(child)) {
                    descendants.add(child)
                    queue.add(child)
                }
            }
        }
        // Kill deepest descendants first (e.g., ffmpeg before python wrapper).
        return descendants.reversed()
    }

    internal fun parsePpidFromStatLine(statLine: String): Long? {
        val closeParen = statLine.lastIndexOf(')')
        if (closeParen < 0 || closeParen + 2 >= statLine.length) return null
        val rest = statLine.substring(closeParen + 2).trim()
        val tokens = rest.split(' ').filter { it.isNotEmpty() }
        // tokens[0] = state, tokens[1] = ppid
        return tokens.getOrNull(1)?.toLongOrNull()
    }

    private fun readPpidFromStat(statFile: File): Long? = try {
        if (statFile.canRead()) parsePpidFromStatLine(statFile.readText()) else null
    } catch (_: Throwable) {
        null
    }

    fun terminateProcessTree(process: Process): KillReport {
        val rootPid = extractNumericPid(process)
        if (rootPid == null || rootPid <= 0L) {
            return try {
                process.destroy()
                val stopped = waitForExit(process, 800L)
                KillReport(
                    parentPid = null,
                    killedChildPids = emptyList(),
                    confirmedTerminated = stopped,
                    method = "process.destroy_only",
                )
            } catch (_: Throwable) {
                KillReport(null, emptyList(), false, "process.destroy_failed")
            }
        }

        val descendants = findDescendantPids(rootPid)
        // Send SIGTERM first
        descendants.forEach { sendSignal(it, 15) }
        try {
            process.destroy()
        } catch (_: Throwable) {
        }

        val exitedGracefully = waitForExit(process, 1200L) && descendants.all { !isPidAlive(it) }
        if (!exitedGracefully) {
            // Escalate to SIGKILL for stubborn FFmpeg/yt-dlp children.
            descendants.filter { isPidAlive(it) }.forEach { sendSignal(it, 9) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                try {
                    process.destroyForcibly()
                } catch (_: Throwable) {
                }
            }
        }

        val allDead = waitForExit(process, 1000L) && descendants.none { isPidAlive(it) }
        return KillReport(
            parentPid = rootPid,
            killedChildPids = descendants,
            confirmedTerminated = allDead,
            method = "proc_tree_signal",
        )
    }

    private fun extractNumericPid(process: Process): Long? {
        return try {
            val clazz = process.javaClass
            val pidField: Field? = listOf("pid", "mPid").firstNotNullOfOrNull { name ->
                try {
                    clazz.getDeclaredField(name).apply { isAccessible = true }
                } catch (_: NoSuchFieldException) {
                    null
                }
            }
            when (val value = pidField?.get(process)) {
                is Int -> value.toLong()
                is Long -> value
                else -> {
                    val m = Regex("""pid=(\d+)""").find(process.toString())
                    m?.groupValues?.get(1)?.toLongOrNull()
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun isPidAlive(pid: Long): Boolean {
        val procEntry = File("/proc/$pid")
        return procEntry.exists()
    }

    private fun sendSignal(pid: Long, signal: Int) {
        try {
            android.os.Process.sendSignal(pid.toInt(), signal)
        } catch (_: Throwable) {
        }
    }

    private fun waitForExit(process: Process, timeoutMs: Long): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val alive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                process.isAlive
            } else {
                try {
                    process.exitValue()
                    false
                } catch (_: IllegalThreadStateException) {
                    true
                }
            }
            if (!alive) return true
            try {
                Thread.sleep(60L)
            } catch (_: InterruptedException) {
                return false
            }
        }
        return false
    }

    /**
     * Reads YoutubeDL.idProcessMap via reflection (matching verified 0.18.1 field name)
     * so we can terminate the exact numeric process tree for a single task ID without touching others.
     */
    @Suppress("UNCHECKED_CAST")
    fun lookupYoutubeDlProcess(processId: String): Process? {
        return try {
            val cls = Class.forName("com.yausername.youtubedl_android.YoutubeDL")
            val field = cls.getDeclaredField("idProcessMap").apply { isAccessible = true }
            val map = field.get(null) as? Map<String, Process>
            map?.get(processId)
        } catch (_: Throwable) {
            null
        }
    }
}
