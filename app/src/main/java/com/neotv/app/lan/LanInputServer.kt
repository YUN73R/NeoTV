package com.neotv.app.lan

import android.os.Handler
import android.os.Looper
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom

/** 手机填写页场景：文案随电视端弹层类型变化 */
enum class LanInputKind {
    LIVE_SOURCE,
    CUSTOM_SOURCE,
}

/**
 * 电视端临时局域网输入服务：配合手机浏览器填写长地址（如 m3u/m3u8 链接或播放源接口地址）。
 * 仅绑定电视的局域网 IPv4 + 随机端口，携带一次性 token；弹层关闭时立即停止。
 * 不常驻、不请求外网、不依赖额外库。
 */
class LanInputServer(
    private val onReceive: (name: String, url: String) -> Unit,
    private val kind: LanInputKind = LanInputKind.LIVE_SOURCE,
) {
    /** 供电视端显示/生成二维码的完整地址（含一次性 token） */
    var address: String? = null
        private set

    @Volatile
    private var running = false
    private var serverSocket: ServerSocket? = null
    private var worker: Thread? = null
    private val token: String = buildToken()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun start(): Boolean {
        if (running) return true
        val ip = findLanIp() ?: return false
        return try {
            // 只绑定局域网地址，不监听 0.0.0.0；端口由系统随机分配，避免与电视其它服务冲突
            val socket = ServerSocket(0, 4, InetAddress.getByName(ip))
            socket.reuseAddress = true
            serverSocket = socket
            address = "http://$ip:${socket.localPort}/?t=$token"
            running = true
            worker = Thread({ acceptLoop(socket) }, "NeoTV-LanInput").apply {
                isDaemon = true
                start()
            }
            true
        } catch (_: IOException) {
            stop()
            false
        }
    }

    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        worker = null
        address = null
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running) {
            try {
                val client = socket.accept()
                handleClient(client)
            } catch (_: IOException) {
                if (running) Thread.sleep(50)
            } catch (_: Exception) {
                if (running) Thread.sleep(50)
            }
        }
    }

    private fun handleClient(socket: Socket) {
        socket.soTimeout = 6000
        socket.use { s ->
            try {
                val reader = BufferedReader(InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) return
                val method = parts[0]
                val path = parts[1]

                var contentLength = 0
                var headerBytes = requestLine.length
                while (true) {
                    val line = reader.readLine() ?: break
                    headerBytes += line.length + 2
                    if (headerBytes > 16384) return
                    if (line.isEmpty()) break
                    if (line.startsWith("Content-Length:", ignoreCase = true)) {
                        contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                    }
                }
                if (contentLength < 0 || contentLength > 8192) return

                val body = CharArray(contentLength)
                var read = 0
                while (read < contentLength) {
                    val n = reader.read(body, read, contentLength - read)
                    if (n < 0) break
                    read += n
                }

                val response = when {
                    method == "GET" && path.startsWith("/") -> {
                        val ok = path.substringAfter("t=", "").takeWhile { it != '&' } == token
                        if (ok) pageHtml(token) else errorPage("链接已失效，请重新在电视上打开「${copy.title}」")
                    }
                    method == "POST" && path.startsWith("/submit") -> {
                        val form = parseForm(String(body, 0, read))
                        if (form["t"] != token) {
                            errorPage("校验失败，请重新在电视上打开「${copy.title}」")
                        } else {
                            val name = form["name"].orEmpty().trim().take(100)
                            val url = form["url"].orEmpty().trim().take(2048)
                            if (name.isEmpty() || url.isEmpty()) {
                                errorPage("名称和地址都不能为空")
                            } else {
                                mainHandler.post { onReceive(name, url) }
                                successPage(name)
                            }
                        }
                    }
                    else -> errorPage("不支持的请求")
                }
                val bytes = response.toByteArray(StandardCharsets.UTF_8)
                val out = s.getOutputStream()
                out.write(
                    ("HTTP/1.1 200 OK\r\n" +
                        "Content-Type: text/html; charset=utf-8\r\n" +
                        "Content-Length: ${bytes.size}\r\n" +
                        "Cache-Control: no-store\r\n" +
                        "Connection: close\r\n\r\n").toByteArray(StandardCharsets.US_ASCII)
                )
                out.write(bytes)
                out.flush()
            } catch (_: Exception) {
                // 手机端中断连接 / 超时属正常情况，忽略即可
            }
        }
    }

    private fun parseForm(body: String): Map<String, String> {
        val result = HashMap<String, String>()
        for (pair in body.split('&')) {
            if (pair.isEmpty()) continue
            val eq = pair.indexOf('=')
            if (eq < 0) continue
            val key = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
            val value = runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
            result[key] = value
        }
        return result
    }

    private val copy: Copy
        get() = when (kind) {
            LanInputKind.LIVE_SOURCE -> Copy(
                title = "添加直播源",
                desc = "在手机上粘贴名称和 m3u / m3u8 地址，点「发送到电视」会自动填入电视上的添加窗口。",
                urlLabel = "完整 m3u / m3u8 地址",
                urlPlaceholder = "https://example.com/playlist.m3u",
                successDesc = "已填入电视的添加直播源窗口，请在电视上核对后按确认键保存。",
            )
            LanInputKind.CUSTOM_SOURCE -> Copy(
                title = "添加自定义播放源",
                desc = "在手机上粘贴名称和接口地址，点「发送到电视」会自动填入电视上的添加窗口。",
                urlLabel = "接口地址（不要带 /api.php）",
                urlPlaceholder = "https://your-domain.example",
                successDesc = "已填入电视的添加自定义播放源窗口，请在电视上核对后按确认键保存。",
            )
        }

    private fun pageHtml(token: String): String {
        val c = copy
        return """<!DOCTYPE html>
<html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>NeoTV · ${c.title}</title><style>$PHONE_CSS</style></head>
<body><div class="card">
<div class="hd"><span class="bar"></span><h1>${c.title}</h1></div>
<p class="desc">${c.desc}</p>
<label for="name">源名称</label>
<input id="name" type="text" placeholder="例如：我的源" autocomplete="off">
<label for="url">${c.urlLabel}</label>
<textarea id="url" placeholder="${c.urlPlaceholder}" autocapitalize="off" autocomplete="off" spellcheck="false"></textarea>
<p id="tip" class="tip"></p>
<button id="send">发送到电视</button>
<p class="foot">仅在电视打开「${c.title}」时可用 · 需连接同一局域网</p>
</div><script>
var token = "$token";
var btn = document.getElementById('send');
var tip = document.getElementById('tip');
btn.addEventListener('click', function () {
  var name = document.getElementById('name').value.trim();
  var url = document.getElementById('url').value.trim();
  if (!name || !url) { tip.textContent = '请填写名称和地址'; return; }
  btn.disabled = true; btn.textContent = '发送中…'; tip.textContent = '';
  var body = new URLSearchParams({ t: token, name: name, url: url }).toString();
  fetch('/submit', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: body
  }).then(function (r) { return r.text(); }).then(function (html) {
    document.body.innerHTML = html;
  }).catch(function () {
    tip.textContent = '发送失败，请确认手机与电视在同一 Wi-Fi';
    btn.disabled = false; btn.textContent = '发送到电视';
  });
});
</script></body></html>"""
    }

    private fun successPage(name: String): String = htmlShell(
        "<div class=\"card\"><div class=\"ok\">✓</div><h1>已发送到电视</h1>" +
            "<p class=\"desc\">「${escapeHtml(name)}」${copy.successDesc}</p></div>"
    )

    private fun errorPage(message: String): String = htmlShell(
        "<div class=\"card\"><h1>无法提交</h1><p class=\"desc\">${escapeHtml(message)}</p></div>"
    )

    private fun htmlShell(content: String): String =
        "<!DOCTYPE html><html lang=\"zh-CN\"><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">" +
            "<title>NeoTV · ${copy.title}</title><style>$PHONE_CSS</style></head><body>$content</body></html>"

    private data class Copy(
        val title: String,
        val desc: String,
        val urlLabel: String,
        val urlPlaceholder: String,
        val successDesc: String,
    )

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")

    companion object {
        private fun buildToken(): String {
            val bytes = ByteArray(8)
            SecureRandom().nextBytes(bytes)
            return bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
        }

        /** 优先常见家用网段，避开虚拟网卡与链路本地地址 */
        private fun findLanIp(): String? {
            val candidates = ArrayList<Pair<Int, String>>()
            for (ni in NetworkInterface.getNetworkInterfaces()) {
                if (!ni.isUp || ni.isLoopback || ni.isVirtual) continue
                for (addr in ni.inetAddresses) {
                    if (addr !is Inet4Address || addr.isLoopbackAddress || addr.isLinkLocalAddress) continue
                    val ip = addr.hostAddress ?: continue
                    val p = ip.split(".").mapNotNull { it.toIntOrNull() }
                    if (p.size != 4) continue
                    val priority = when {
                        p[0] == 192 && p[1] == 168 -> 0
                        p[0] == 10 -> 1
                        p[0] == 172 && p[1] in 16..31 -> 2
                        else -> 3
                    }
                    candidates.add(priority to ip)
                }
            }
            return candidates.minByOrNull { it.first }?.second
        }

        private val PHONE_CSS = """
            *{box-sizing:border-box}body{margin:0;min-height:100vh;padding:24px 16px;
            background:#120a12;color:#f5eef5;font:15px/1.6 -apple-system,BlinkMacSystemFont,"PingFang SC","Microsoft YaHei",sans-serif;
            display:flex;align-items:center;justify-content:center}
            .card{width:100%;max-width:440px;background:#1e1420;border:1px solid rgba(255,255,255,.12);
            border-radius:18px;padding:22px 20px;box-shadow:0 16px 40px rgba(0,0,0,.4)}
            .hd{display:flex;align-items:center;gap:10px}.bar{width:4px;height:18px;border-radius:2px;background:#ff2e63}
            h1{margin:0;font-size:18px;font-weight:700}.desc{margin:10px 0 18px;color:#b9a8bc;font-size:13px}
            label{display:block;margin:14px 0 6px;color:#d8c9da;font-size:13px;font-weight:600}
            input,textarea{width:100%;border:1px solid rgba(255,255,255,.16);border-radius:10px;
            background:#2a1c2d;color:#fff;padding:11px 12px;font:15px/1.5 inherit;outline:none}
            input:focus,textarea:focus{border-color:#ff2e63}textarea{resize:vertical;min-height:76px}
            button{margin-top:18px;width:100%;border:0;border-radius:10px;padding:13px;
            background:linear-gradient(90deg,#ff2e63,#ff6b8a);color:#fff;font-size:15px;font-weight:700;cursor:pointer}
            button:disabled{opacity:.55}.tip{min-height:20px;margin:10px 0 0;font-size:13px;color:#ff8fa8}
            .foot{margin:14px 0 0;text-align:center;color:#8c7d90;font-size:11px}
            .ok{width:44px;height:44px;line-height:44px;text-align:center;border-radius:50%;
            background:rgba(255,46,99,.18);color:#ff5c8a;font-size:24px;margin-bottom:12px}
        """.trimIndent()
    }
}
