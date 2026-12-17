package com.lordzx.voidturbo.shizuku

import android.content.Context
import androidx.annotation.Keep
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Executa comandos shell como UID 2000 (ADB) dentro do processo privilegiado do Shizuku.
 * Não usa APIs privadas como Shizuku.newProcess().
 */
@Keep
class ShizukuShellService : IShellService.Stub {

    @Keep
    constructor()

    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context)

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String): String {
        var timeoutMs = 12_000L
        var actualCmd = command
        if (command.startsWith("__TIMEOUT__:")) {
            val nl = command.indexOf('\n')
            if (nl > 12) {
                timeoutMs = command.substring(12, nl).toLongOrNull()?.coerceIn(2_000L, 120_000L) ?: 12_000L
                actualCmd = command.substring(nl + 1)
            }
        }

        return try {
            val process = ProcessBuilder("sh", "-c", actualCmd)
                .redirectErrorStream(true)
                .start()

            val outputBuilder = StringBuilder()
            val readerThread = Thread {
                try {
                    BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                        var line = reader.readLine()
                        while (line != null) {
                            if (outputBuilder.length < 32_768) {
                                outputBuilder.append(line).append('\n')
                            }
                            line = reader.readLine()
                        }
                    }
                } catch (_: Throwable) {
                }
            }
            readerThread.start()

            val finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS)
            if (!finished) {
                process.destroyForcibly()
                readerThread.join(500)
                return "EXIT:-2\nTIMEOUT após ${timeoutMs}ms"
            }

            readerThread.join(1_000)
            val exitCode = process.exitValue()
            "EXIT:$exitCode\n${outputBuilder.toString().trimEnd()}"
        } catch (t: Throwable) {
            "EXIT:-1\n${t.javaClass.simpleName}: ${t.message}"
        }
    }
}
