package it.affarituoi.famiglia

import android.app.Activity
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.LinearLayout
import android.widget.TextView
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : Activity() {
    private var server: GameServer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        server = GameServer(this).also { it.start() }
        val ip = localIp()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 30, 22, 20)
        }

        root.addView(TextView(this).apply {
            text = "AFFARI TUOI FAMIGLIA\n\nCollega telefono e Smart TV alla stessa rete Wi-Fi.\n\nSULLA TV apri:\nhttp://$ip:8765/tv\n\nSUL TELEFONO usa il telecomando qui sotto."
            textSize = 17f
        })

        val web = WebView(this).apply {
            settings.javaScriptEnabled = true
            webViewClient = WebViewClient()
            loadUrl("http://127.0.0.1:8765/play")
        }

        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    override fun onDestroy() {
        server?.stop()
        super.onDestroy()
    }

    private fun localIp(): String = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
            ?.hostAddress ?: "IP-DEL-TELEFONO"
    } catch (_: Exception) {
        "IP-DEL-TELEFONO"
    }
}
