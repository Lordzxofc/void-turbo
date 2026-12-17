package com.voidturbo.v3.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.voidturbo.v3.BuildConfig
import com.voidturbo.v3.IShellService
import com.voidturbo.v3.data.AppLogger
import rikka.shizuku.Shizuku
import java.util.concurrent.CopyOnWriteArrayList

object ShizukuManager {
    private const val REQ_CODE = 3001
    private var appContext: Context? = null
    @Volatile private var shellService: IShellService? = null
    @Volatile private var binding = false
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private val args by lazy {
        val ctx = appContext!!
        Shizuku.UserServiceArgs(ComponentName(ctx.packageName, ShizukuShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("voidshell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binding = false
            shellService = IShellService.Stub.asInterface(service)
            AppLogger.info("Shizuku UserService conectado")
            notifyListeners()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binding = false
            shellService = null
            AppLogger.warn("Shizuku UserService desconectado")
            notifyListeners()
        }
    }

    private val binderReceived = Shizuku.OnBinderReceivedListener {
        AppLogger.info("Shizuku binder recebido")
        if (hasPermission()) bindServiceIfNeeded()
        notifyListeners()
    }

    private val binderDead = Shizuku.OnBinderDeadListener {
        binding = false
        shellService = null
        AppLogger.warn("Shizuku binder encerrado")
        notifyListeners()
    }

    private val permListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQ_CODE) {
            if (grantResult == PackageManager.PERMISSION_GRANTED) {
                AppLogger.info("Permissão Shizuku concedida")
                bindServiceIfNeeded()
            } else {
                AppLogger.warn("Permissão Shizuku negada")
            }
            notifyListeners()
        }
    }

    fun init(context: Context) {
        if (appContext != null) return
        appContext = context.applicationContext
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceived)
            Shizuku.addBinderDeadListener(binderDead)
            Shizuku.addRequestPermissionResultListener(permListener)
        }.onFailure {
            AppLogger.error("Falha ao registrar listeners Shizuku", it)
        }
    }

    fun addStatusListener(cb: () -> Unit) {
        if (!listeners.contains(cb)) listeners.add(cb)
    }

    fun removeStatusListener(cb: () -> Unit) {
        listeners.remove(cb)
    }

    private fun notifyListeners() {
        listeners.forEach { runCatching { it() } }
    }

    fun isBinderAlive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun hasPermission(): Boolean = runCatching {
        isBinderAlive() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun isReady(): Boolean = isBinderAlive() && hasPermission() && shellService != null

    fun statusLabel(): String = when {
        !isBinderAlive() -> "SHIZUKU OFF"
        !hasPermission() -> "AUTORIZAR SHIZUKU"
        shellService == null -> "CONECTANDO..."
        else -> "SHIZUKU ATIVO"
    }

    fun requestPermissionOrBind() {
        if (!isBinderAlive()) {
            AppLogger.warn("Shizuku não está em execução")
            return
        }
        if (!hasPermission()) {
            runCatching { Shizuku.requestPermission(REQ_CODE) }
                .onFailure { AppLogger.error("Erro ao pedir permissão Shizuku", it) }
        } else {
            bindServiceIfNeeded()
        }
    }

    fun bindServiceIfNeeded() {
        if (appContext == null || shellService != null || binding) return
        if (!isBinderAlive() || !hasPermission()) return
        binding = true
        runCatching {
            Shizuku.bindUserService(args, connection)
        }.onFailure {
            binding = false
            AppLogger.error("Falha ao conectar Shizuku UserService", it)
        }
    }

    fun exec(command: String): String {
        if (!isReady()) {
            bindServiceIfNeeded()
            return ""
        }
        return runCatching {
            shellService?.execCommand(command).orEmpty()
        }.onFailure {
            AppLogger.error("Falha exec Shizuku: ${command.take(40)}", it)
        }.getOrDefault("")
    }

    fun execCode(command: String): Int {
        if (!isReady()) {
            bindServiceIfNeeded()
            return -1
        }
        return runCatching {
            shellService?.execExitCode(command) ?: -1
        }.onFailure {
            AppLogger.error("Falha execCode Shizuku: ${command.take(40)}", it)
        }.getOrDefault(-1)
    }
}
