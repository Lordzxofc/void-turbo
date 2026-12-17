package com.voidturbo.v3.shizuku

import com.voidturbo.v3.IShellService
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

class ShizukuShellService : IShellService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun execCommand(command: String?): String {
        if (command.isNullOrBlank()) return ""
        return runShell(command).first
    }

    override fun execExitCode(command: String?): Int {
        if (command.isNullOrBlank()) return -1
        return runShell(command).second
    }

    private fun runShell(command: String): Pair<String, Int> {
        var process: Process? = null
        return try {
            process = ProcessBuilder("sh", "-c", command)
                .redirectErrorStream(true)
                .start()

            val timeoutSec = if (command.contains("cmd package compile")) 90L else 10L
            val sb = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line = reader.readLine()
                var count = 0
                while (line != null && count < 400) {
                    sb.append(line).append('\n')
                    count++
                    line = reader.readLine()
                }
            }
            val finished = process.waitFor(timeoutSec, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return Pair("TIMEOUT", -2)
            }
            Pair(sb.toString().trim(), process.exitValue())
        } catch (t: Throwable) {
            process?.destroyForcibly()
            Pair("ERR: ${t.message}", -1)
        }
    }
}
