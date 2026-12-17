package com.lordzx.voidturbo.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.lordzx.voidturbo.BuildConfig
import com.lordzx.voidturbo.data.AppLogger
import com.lordzx.voidturbo.data.AppPrefs
import com.lordzx.voidturbo.data.ShizukuState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

data class ShellResult(
    val exitCode: Int,
    val output: String
) {
    val isOk: Boolean get() = exitCode == 0
}

object ShizukuManager {
    private const val SHIZUKU_PKG = "moe.shizuku.privileged.api"
    private const val REQ_CODE = 2002

    private var appContext: Context? = null
    @Volatile
    private var shellService: IShellService? = null
    private var isBinding = false
    private var listenersRegistered = false

    private val _state = MutableStateFlow(ShizukuState.NOT_INSTALLED)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val serviceArgs: Shizuku.UserServiceArgs?
        get() {
            val ctx = appContext ?: return null
            return Shizuku.UserServiceArgs(ComponentName(ctx.packageName, ShizukuShellService::class.java.name))
                .daemon(false)
                .processNameSuffix("shizuku_shell")
                .debuggable(BuildConfig.DEBUG)
                .version(BuildConfig.VERSION_CODE)
        }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            isBinding = false
            shellService = IShellService.Stub.asInterface(service)
            AppLogger.info("Shizuku", "UserService conectado (UID 2000)")
            refreshState()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            isBinding = false
            shellService = null
            AppLogger.warn("Shizuku", "UserService desconectado")
            refreshState()
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        AppLogger.info("Shizuku", "Binder recebido")
        refreshState()
        if (AppPrefs.getTheme().shizukuEnabled && hasPermission()) {
            bindServiceIfNeeded()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellService = null
        isBinding = false
        AppLogger.warn("Shizuku", "Binder do Shizuku encerrado")
        refreshState()
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQ_CODE) {
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            AppLogger.info("Shizuku", "Permissão Shizuku: granted=$granted")
            refreshState()
            if (granted) bindServiceIfNeeded()
        }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!listenersRegistered) {
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionListener)
                listenersRegistered = true
            }.onFailure {
                AppLogger.error("Shizuku", "Falha ao registrar listeners", it)
            }
        }
        refreshState()
        if (AppPrefs.getTheme().shizukuEnabled && isBinderAlive() && hasPermission()) {
            bindServiceIfNeeded()
        }
    }

    fun isInstalled(): Boolean {
        val ctx = appContext ?: return false
        return runCatching {
            ctx.packageManager.getPackageInfo(SHIZUKU_PKG, 0)
            true
        }.getOrDefault(false)
    }

    private fun isBinderAlive(): Boolean {
        return runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    }

    fun hasPermission(): Boolean {
        return runCatching {
            if (!isBinderAlive()) return false
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
    }

    fun isActive(): Boolean {
        return AppPrefs.getTheme().shizukuEnabled && isBinderAlive() && hasPermission() && shellService != null
    }

    fun refreshState(): ShizukuState {
        val newState = when {
            !AppPrefs.getTheme().shizukuEnabled -> ShizukuState.DISABLED
            !isInstalled() -> ShizukuState.NOT_INSTALLED
            !isBinderAlive() -> ShizukuState.NOT_RUNNING
            !hasPermission() -> ShizukuState.NO_PERMISSION
            shellService == null -> {
                if (isBinding) ShizukuState.CONNECTING else {
                    bindServiceIfNeeded()
                    ShizukuState.CONNECTING
                }
            }
            else -> ShizukuState.ACTIVE
        }
        _state.value = newState
        return newState
    }

    fun requestPermissionOrConnect() {
        refreshState()
        if (!isInstalled()) {
            AppLogger.warn("Shizuku", "Shizuku não está instalado")
            return
        }
        if (!isBinderAlive()) {
            AppLogger.warn("Shizuku", "Abra o Shizuku e inicie o serviço pela Depuração sem fio")
            return
        }
        if (!hasPermission()) {
            runCatching { Shizuku.requestPermission(REQ_CODE) }
                .onFailure { AppLogger.error("Shizuku", "Erro ao pedir permissão", it) }
        } else {
            bindServiceIfNeeded()
        }
    }

    fun bindServiceIfNeeded() {
        if (!AppPrefs.getTheme().shizukuEnabled || !isBinderAlive() || !hasPermission()) return
        if (shellService != null || isBinding) return
        val args = serviceArgs ?: return
        runCatching {
            isBinding = true
            _state.value = ShizukuState.CONNECTING
            Shizuku.bindUserService(args, serviceConnection)
        }.onFailure {
            isBinding = false
            AppLogger.error("Shizuku", "Erro no bindUserService", it)
            refreshState()
        }
    }

    suspend fun exec(command: String, timeoutMs: Long = 12_000L): ShellResult = withContext(Dispatchers.IO) {
        if (!AppPrefs.getTheme().shizukuEnabled) {
            return@withContext ShellResult(-1, "Shizuku desativado nas configurações")
        }
        val svc = shellService ?: run {
            bindServiceIfNeeded()
            return@withContext ShellResult(-1, "Serviço Shizuku ainda não conectado")
        }
        return@withContext try {
            val payload = "__TIMEOUT__:$timeoutMs\n$command"
            val raw = svc.exec(payload) ?: ""
            val nl = raw.indexOf('\n')
            if (raw.startsWith("EXIT:") && nl > 5) {
                val code = raw.substring(5, nl).toIntOrNull() ?: -1
                ShellResult(code, raw.substring(nl + 1))
            } else {
                ShellResult(-1, raw)
            }
        } catch (t: Throwable) {
            AppLogger.error("Shizuku", "Erro executando comando: $command", t)
            shellService = null
            refreshState()
            ShellResult(-1, t.message ?: "Erro remoto")
        }
    }

    private fun sanitizePkg(pkg: String): String? {
        val clean = pkg.trim()
        val regex = Regex("^[a-zA-Z0-9._]+$")
        return if (clean.isNotEmpty() && regex.matches(clean)) clean else null
    }

    suspend fun forceStop(pkg: String): ShellResult {
        val safe = sanitizePkg(pkg) ?: return ShellResult(-1, "Pacote inválido")
        return exec("am force-stop $safe")
    }

    suspend fun whitelistSelf(): ShellResult {
        val myPkg = appContext?.packageName ?: return ShellResult(-1, "Sem contexto")
        return exec("dumpsys deviceidle whitelist +$myPkg")
    }

    suspend fun setGameMode(pkg: String, mode: String): ShellResult {
        val safe = sanitizePkg(pkg) ?: return ShellResult(-1, "Pacote inválido")
        val safeMode = when (mode) {
            "performance", "standard", "battery" -> mode
            else -> "standard"
        }
        return exec("cmd game mode $safeMode $safe")
    }

    suspend fun getSystemSetting(key: String): String {
        val safeKey = sanitizePkg(key) ?: return ""
        val res = exec("settings get system $safeKey")
        return if (res.isOk && res.output != "null") res.output.trim() else ""
    }

    suspend fun putSystemSetting(key: String, value: String): ShellResult {
        val safeKey = sanitizePkg(key) ?: return ShellResult(-1, "Chave inválida")
        val safeVal = value.trim().filter { it.isLetterOrDigit() || it == '.' || it == '-' }
        if (safeVal.isEmpty()) return ShellResult(-1, "Valor inválido")
        return exec("settings put system $safeKey $safeVal")
    }

    suspend fun deleteSystemSetting(key: String): ShellResult {
        val safeKey = sanitizePkg(key) ?: return ShellResult(-1, "Chave inválida")
        return exec("settings delete system $safeKey")
    }

    suspend fun compileSpeed(pkg: String): ShellResult {
        val safe = sanitizePkg(pkg) ?: return ShellResult(-1, "Pacote inválido")
        return exec("cmd package compile -m speed -f $safe", timeoutMs = 60_000L)
    }
}
