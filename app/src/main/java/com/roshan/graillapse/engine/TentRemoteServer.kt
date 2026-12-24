package com.roshan.graillapse.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.random.Random

/**
 * Ultra-lightweight, 100% offline LAN monitor & remote controller (v4.1.0).
 * - Pure java.net.ServerSocket blocking accept() -> 0.0% CPU idle, <200 KB RAM
 * - Zero thumbnail encoding during capture! Decodes latest JPEG (inSampleSize=4)
 *   ONLY when the 2nd phone manually taps Refresh (~35 KB JPEG, immediately recycled).
 * - Two-way remote actions: Start / Pause / Stop, EV -/+ nudge, Interval & Shot Target updates.
 * - Protected by a random 4-digit PIN query parameter (?k=XXXX).
 */
class TentRemoteServer(private val port: Int = 8080) {

    interface RemoteCommandListener {
        fun onStartCapture()
        fun onTogglePause()
        fun onStopCapture()
        fun onNudgeEv(steps: Int)
        fun onUpdateSettings(intervalMs: Long?, targetShots: Int?)
    }

    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var listener: RemoteCommandListener? = null

    val pin: String = String.format("%04d", Random.nextInt(1000, 9999))
    private val latestJson = AtomicReference(
        "{\"shots\":0,\"target\":450,\"intMs\":4000,\"running\":false,\"paused\":false,\"ev\":\"+0.00\",\"shutter\":\"--\",\"iso\":100,\"luma\":0,\"bat\":100,\"freeMb\":0,\"late\":0,\"eta\":\"--\",\"bump\":false,\"status\":\"Ready\",\"file\":\"\"}"
    )
    private val latestFrameFile = AtomicReference<File?>(null)

    val isRunning: Boolean
        get() = running.get()

    fun buildAccessUrl(): String {
        val ip = findLocalIpv4() ?: "192.168.43.1"
        return "http://$ip:$port/?k=$pin"
    }

    fun updateSnapshot(
        shots: Int,
        target: Int,
        evShift: Float,
        shutter: String,
        iso: Int,
        luma: Float,
        batteryPct: Int,
        freeMb: Long,
        lateCount: Int,
        etaText: String,
        tripodBumped: Boolean,
        status: String,
        frameFile: File?,
        intervalMs: Long = 4000L,
        isCapturing: Boolean = true,
        isPaused: Boolean = false
    ) {
        if (frameFile != null) latestFrameFile.set(frameFile)
        val safeStatus = status.replace("\"", "'").take(64)
        val safeFile = (frameFile?.name ?: "").replace("\"", "")
        val evStr = String.format(java.util.Locale.US, "%+.2f", evShift)
        latestJson.set(
            "{\"shots\":$shots,\"target\":$target,\"intMs\":$intervalMs,\"running\":$isCapturing,\"paused\":$isPaused,\"ev\":\"$evStr\",\"shutter\":\"$shutter\",\"iso\":$iso,\"luma\":${luma.toInt()},\"bat\":$batteryPct,\"freeMb\":$freeMb,\"late\":$lateCount,\"eta\":\"$etaText\",\"bump\":$tripodBumped,\"status\":\"$safeStatus\",\"file\":\"$safeFile\"}"
        )
    }

    fun start(): String {
        if (running.getAndSet(true)) return buildAccessUrl()
        acceptThread = Thread({
            try {
                val ss = ServerSocket(port)
                ss.reuseAddress = true
                serverSocket = ss
                while (running.get()) {
                    val client = try {
                        ss.accept()
                    } catch (_: Exception) {
                        break
                    }
                    handleClient(client)
                }
            } catch (_: Exception) {
                running.set(false)
            }
        }, "GrailLapse-TentRemote").apply {
            isDaemon = true
            start()
        }
        return buildAccessUrl()
    }

    fun stop() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
        acceptThread = null
    }

    private fun parseQueryParam(query: String, key: String): String? {
        return query.split("&")
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter("$key=")
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 4_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
            val requestLine = reader.readLine() ?: return
            var line = reader.readLine()
            while (!line.isNullOrEmpty()) {
                line = reader.readLine()
            }

            val parts = requestLine.split(" ")
            val fullPath = if (parts.size >= 2) parts[1] else "/"
            val path = fullPath.substringBefore("?")
            val query = fullPath.substringAfter("?", "")
            val hasValidPin = parseQueryParam(query, "k") == pin

            val out = BufferedOutputStream(socket.getOutputStream())
            if (!hasValidPin) {
                writeResponse(out, "403 Forbidden", "text/plain; charset=utf-8", "Invalid PIN".toByteArray())
                return
            }

            when (path) {
                "/status.json" -> {
                    writeResponse(out, "200 OK", "application/json; charset=utf-8", latestJson.get().toByteArray())
                }
                "/thumb.jpg" -> {
                    val thumbBytes = buildOnDemandThumbnail()
                    if (thumbBytes != null) {
                        writeResponse(out, "200 OK", "image/jpeg", thumbBytes)
                    } else {
                        writeResponse(out, "404 Not Found", "text/plain; charset=utf-8", "No frame yet".toByteArray())
                    }
                }
                "/cmd" -> {
                    val action = parseQueryParam(query, "action") ?: ""
                    val cb = listener
                    if (cb != null) {
                        mainHandler.post {
                            when (action) {
                                "start" -> cb.onStartCapture()
                                "pause" -> cb.onTogglePause()
                                "stop" -> cb.onStopCapture()
                                "ev_up" -> cb.onNudgeEv(1)
                                "ev_down" -> cb.onNudgeEv(-1)
                            }
                        }
                    }
                    writeResponse(out, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}".toByteArray())
                }
                "/set" -> {
                    val intMs = parseQueryParam(query, "int")?.toLongOrNull()
                    val target = parseQueryParam(query, "shots")?.toIntOrNull()
                    val cb = listener
                    if (cb != null) {
                        mainHandler.post {
                            cb.onUpdateSettings(intMs, target)
                        }
                    }
                    writeResponse(out, "200 OK", "application/json; charset=utf-8", "{\"ok\":true}".toByteArray())
                }
                else -> {
                    val html = DASHBOARD_HTML.replace("__PIN__", pin).toByteArray(Charsets.UTF_8)
                    writeResponse(out, "200 OK", "text/html; charset=utf-8", html)
                }
            }
        } catch (_: Exception) {
            // Silently ignore client disconnects
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun buildOnDemandThumbnail(): ByteArray? {
        val file = latestFrameFile.get() ?: return null
        if (!file.exists() || file.length() <= 0L) return null
        return try {
            val opts = BitmapFactory.Options().apply {
                inSampleSize = 4
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
            val baos = ByteArrayOutputStream(40_000)
            bmp.compress(Bitmap.CompressFormat.JPEG, 72, baos)
            bmp.recycle()
            baos.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    private fun writeResponse(out: BufferedOutputStream, status: String, contentType: String, body: ByteArray) {
        val header = (
            "HTTP/1.1 $status\r\n" +
                "Content-Type: $contentType\r\n" +
                "Content-Length: ${body.size}\r\n" +
                "Cache-Control: no-store\r\n" +
                "Connection: close\r\n\r\n"
            ).toByteArray(Charsets.US_ASCII)
        out.write(header)
        out.write(body)
        out.flush()
    }

    private fun findLocalIpv4(): String? {
        return try {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
            var fallback: String? = null
            for (ni in ifaces) {
                if (!ni.isUp || ni.isLoopback) continue
                for (addr in ni.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ip.startsWith("192.168.")) return ip
                        if (fallback == null) fallback = ip
                    }
                }
            }
            fallback
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val DASHBOARD_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>GrailLapse Remote</title>
<style>
body{margin:0;background:#050507;color:#e5e7eb;font-family:-apple-system,BlinkMacSystemFont,sans-serif;padding:14px}
.wrap{max-width:440px;margin:0 auto;display:flex;flex-direction:column;gap:11px}
.top{display:flex;justify-content:space-between;align-items:center}
h1{font-size:15px;margin:0;color:#fff}
.sub{font-size:11px;color:#71717a;margin-top:2px}
button{background:rgba(255,77,26,.18);border:1px solid rgba(255,77,26,.55);color:#ff784d;border-radius:10px;padding:9px 12px;font-weight:700;font-size:12px;cursor:pointer}
.btn-start{background:#16a34a;border-color:#22c55e;color:#fff}
.btn-stop{background:#dc2626;border-color:#ef4444;color:#fff}
.btn-muted{background:#18181b;border-color:rgba(255,255,255,.14);color:#e4e4e7}
.card{background:#0d0e13;border:1px solid rgba(255,255,255,.09);border-radius:14px;padding:12px}
.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:8px;text-align:center}
.row2{display:grid;grid-template-columns:repeat(2,1fr);gap:8px}
.lbl{font-size:9px;text-transform:uppercase;color:#71717a;letter-spacing:.06em}
.val{font-size:13px;font-weight:700;color:#f4f4f5;margin-top:3px;font-variant-numeric:tabular-nums}
.accent{color:#ff5a29}
.alert{display:none;background:#450a0a;border:1px solid #ef4444;color:#fecaca;border-radius:10px;padding:8px 10px;font-size:11px;font-weight:600}
img{width:100%;height:auto;border-radius:10px;display:block;background:#000;min-height:110px}
input{width:100%;box-sizing:border-box;background:#060608;border:1px solid rgba(255,255,255,.15);border-radius:8px;color:#fff;padding:8px;font-size:12px;margin-top:4px}
.bar{height:3px;background:rgba(255,255,255,.1);border-radius:9px;overflow:hidden;margin-top:8px}
.fill{height:100%;background:#ff4d1a;width:0%}
.foot{text-align:center;font-size:10px;color:#52525b}
</style>
</head>
<body>
<div class="wrap">
  <div class="top">
    <div><h1>GrailLapse Remote</h1><div class="sub" id="checked">Offline LAN • Ready</div></div>
    <button onclick="pull()">&#8635; Refresh</button>
  </div>
  <div class="alert" id="alert">Tripod bumped! Check preview framing.</div>
  <div class="card" style="padding:8px"><img id="img" alt="Latest frame preview"/><div class="sub" id="fname" style="margin:6px 4px 0">Waiting for frame...</div></div>
  <div class="card">
    <div style="display:flex;justify-content:space-between;align-items:flex-end">
      <div><div class="lbl">Frames</div><div class="val accent" style="font-size:24px" id="shots">0 / 450</div></div>
      <div style="text-align:right"><div class="lbl">ETA</div><div class="val" id="eta">--</div></div>
    </div>
    <div class="bar"><div class="fill" id="fill"></div></div>
  </div>
  <div class="card grid">
    <div><div class="lbl">Shutter</div><div class="val" id="shutter">--</div></div>
    <div><div class="lbl">ISO</div><div class="val" id="iso">--</div></div>
    <div><div class="lbl">EV Ramp</div><div class="val accent" id="ev">+0.00</div></div>
  </div>
  <div class="card row2">
    <button class="btn-start" onclick="cmd('start')">&#9654; START</button>
    <button class="btn-stop" onclick="cmd('stop')">&#9632; STOP &amp; SAVE</button>
    <button class="btn-muted" onclick="cmd('pause')">&#10074;&#10074; PAUSE / RESUME</button>
    <div style="display:flex;gap:6px">
      <button class="btn-muted" style="flex:1" onclick="cmd('ev_down')">EV -</button>
      <button class="btn-muted" style="flex:1" onclick="cmd('ev_up')">EV +</button>
    </div>
  </div>
  <div class="card">
    <div class="row2">
      <div><div class="lbl">Interval (sec)</div><input id="inInt" type="number" step="0.5" min="1" value="4"/></div>
      <div><div class="lbl">Target Shots</div><input id="inShots" type="number" min="10" max="9999" value="450"/></div>
    </div>
    <button class="btn-muted" style="width:100%;margin-top:8px" onclick="applySettings()">Apply Settings</button>
  </div>
  <div class="card grid">
    <div><div class="lbl">Battery</div><div class="val" id="bat">--</div></div>
    <div><div class="lbl">Free</div><div class="val" id="free">--</div></div>
    <div><div class="lbl">Late</div><div class="val" id="late">0</div></div>
  </div>
  <div class="foot" id="status">100% offline • On-demand pull • Zero stream</div>
</div>
<script>
const K="__PIN__";
async function cmd(a){
  await fetch('/cmd?k='+K+'&action='+a+'&t='+Date.now());
  setTimeout(pull,600);
}
async function applySettings(){
  const iv=Math.round((parseFloat(document.getElementById('inInt').value)||4)*1000);
  const sh=parseInt(document.getElementById('inShots').value)||450;
  await fetch('/set?k='+K+'&int='+iv+'&shots='+sh+'&t='+Date.now());
  document.getElementById('checked').textContent='Settings sent!';
  setTimeout(pull,500);
}
async function pull(){
  try{
    const r=await fetch('/status.json?k='+K+'&t='+Date.now());
    const d=await r.json();
    document.getElementById('shots').textContent=d.shots+' / '+(d.target||'∞');
    document.getElementById('eta').textContent=d.eta||'--';
    document.getElementById('shutter').textContent=d.shutter;
    document.getElementById('iso').textContent=d.iso;
    document.getElementById('ev').textContent=d.ev;
    document.getElementById('bat').textContent=d.bat+'%';
    document.getElementById('free').textContent=d.freeMb>=1024?(d.freeMb/1024).toFixed(1)+' GB':d.freeMb+' MB';
    document.getElementById('late').textContent=d.late;
    document.getElementById('fname').textContent=(d.file||'No frame yet')+(d.luma>0?' • Luma '+d.luma:'');
    document.getElementById('status').textContent=d.status;
    document.getElementById('alert').style.display=d.bump?'block':'none';
    const pct=d.target>0?Math.min(100,(d.shots/d.target)*100):0;
    document.getElementById('fill').style.width=pct+'%';
    document.getElementById('img').src='/thumb.jpg?k='+K+'&t='+Date.now();
    document.getElementById('checked').textContent='Updated '+new Date().toLocaleTimeString();
  }catch(e){
    document.getElementById('checked').textContent='Offline — check hotspot connection';
  }
}
pull();
</script>
</body>
</html>"""
    }
}
