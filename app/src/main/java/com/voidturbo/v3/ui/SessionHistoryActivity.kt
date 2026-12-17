package com.voidturbo.v3.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.voidturbo.v3.core.ImageUtils
import com.voidturbo.v3.core.ThemeManager
import com.voidturbo.v3.data.AppPrefs
import com.voidturbo.v3.model.SessionRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SessionHistoryActivity : AppCompatActivity() {

    private val dateFmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hideSystemBars()
        buildUi(intent.getStringExtra("pkg"))
    }

    private fun buildUi(filterPkg: String?) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(ThemeManager.BG)
        }
        val subtitle = if (filterPkg != null) ImageUtils.loadAppLabel(this, filterPkg) else "Todas as sessões"
        root.addView(UiFactory.topBar(this, "Histórico & Gráficos", subtitle) { finish() })

        val sessions = AppPrefs.getSessions().let { all ->
            if (filterPkg.isNullOrBlank()) all else all.filter { it.packageName == filterPkg }
        }

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(ImageUtils.dp(this@SessionHistoryActivity, 18), ImageUtils.dp(this@SessionHistoryActivity, 12), ImageUtils.dp(this@SessionHistoryActivity, 18), ImageUtils.dp(this@SessionHistoryActivity, 18))
        }

        if (sessions.isEmpty()) {
            val emptyCard = UiFactory.card(this)
            emptyCard.addView(TextView(this).apply {
                text = "Nenhuma sessão registrada ainda.\nInicie um jogo pelo VOID Turbo para gravar FPS, temperatura e RAM."
                setTextColor(ThemeManager.TEXT_SECONDARY)
                gravity = Gravity.CENTER
                setPadding(0, ImageUtils.dp(this@SessionHistoryActivity, 28), 0, ImageUtils.dp(this@SessionHistoryActivity, 28))
            })
            content.addView(emptyCard)
        } else {
            val topActions = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = ImageUtils.dp(this@SessionHistoryActivity, 10)
                }
            }
            topActions.addView(UiFactory.actionBtn(this, "LIMPAR HISTÓRICO") {
                AppPrefs.clearSessions()
                buildUi(filterPkg)
            })
            content.addView(topActions)

            sessions.forEach { rec ->
                content.addView(buildSessionCard(rec))
            }
        }

        scroll.addView(content)
        root.addView(scroll)
        setContentView(root)
    }

    private fun buildSessionCard(r: SessionRecord): LinearLayout {
        val card = UiFactory.card(this)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = "${r.gameLabel}  •  ${r.presetLabel} (${r.refreshModeLabel})"
            setTextColor(ThemeManager.TEXT_PRIMARY)
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        header.addView(TextView(this).apply {
            text = dateFmt.format(Date(r.startTimeMs))
            typeface = Typeface.MONOSPACE
            setTextColor(ThemeManager.TEXT_MUTED)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
        })
        card.addView(header)

        val stats = TextView(this).apply {
            text = "Média: ${r.avgFps.toInt()} FPS  |  1% Low: ${r.minFps.toInt()}  |  Pico: ${r.maxFps.toInt()}  |  °C Máx: ${"%.1f".format(r.maxTempC)}°C  |  RAM Pico: ${r.maxRamPct}%  |  ${r.durationSec / 60}m${r.durationSec % 60}s"
            typeface = Typeface.MONOSPACE
            setTextColor(ThemeManager.accent())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setPadding(0, ImageUtils.dp(this@SessionHistoryActivity, 6), 0, ImageUtils.dp(this@SessionHistoryActivity, 8))
        }
        card.addView(stats)

        val graph = SessionGraphView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ImageUtils.dp(this@SessionHistoryActivity, 120))
        }
        graph.setData(r.fpsSamples, r.tempSamples)
        card.addView(graph)

        val copyBtn = UiFactory.actionBtn(this, "COPIAR RESUMO") {
            val txt = "${r.gameLabel} [${r.presetLabel} / ${r.refreshModeLabel}] — Méd ${r.avgFps.toInt()} FPS | 1% Low ${r.minFps.toInt()} | Pico ${r.maxFps.toInt()} | Máx ${"%.1f".format(r.maxTempC)}°C | RAM ${r.maxRamPct}% | ${r.durationSec}s"
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("VOID Sessão", txt))
            Toast.makeText(this, "Resumo copiado!", Toast.LENGTH_SHORT).show()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ImageUtils.dp(this@SessionHistoryActivity, 8)
            }
        }
        card.addView(copyBtn)
        return card
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).let { c ->
            c.hide(WindowInsetsCompat.Type.systemBars())
            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }
}
