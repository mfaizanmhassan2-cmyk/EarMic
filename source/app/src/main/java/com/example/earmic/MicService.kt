package com.example.earmic

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.Icon
import android.media.*
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.View
import android.view.WindowManager

class MicService : Service() {
    companion object {
        var running = false
        var lastEngage = "not tried"
        var badgeInfo = "not tried"
    }

    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val handler = Handler(Looper.getMainLooper())
    private var track: AudioTrack? = null
    private var dot: View? = null
    private var dotBg: GradientDrawable? = null
    private var dotParams: WindowManager.LayoutParams? = null
    private var engaged = false
    private var watching = false
    private var recActive = false
    private var recOnBt = false
    private var commReady = false
    private var wasReady = false
    private var wasRec = false
    private var noteKey = ""
    private var postedKey = ""
    private var retries = 0
    private var ownMode = false
    private var scoReg = false
    private var dotAt = 0L
    private val ignored = setOf(8, 1997, 1998, 1999)
    private val yellow = Color.rgb(255, 193, 7)
    private val green = Color.rgb(46, 160, 67)

    private fun isBt(type: Int) = Devices.isBt(type)

    private val off = Runnable { disengage() }
    private val ready = Runnable { commReady = true; updateDot() }
    private val retry = object : Runnable {
        override fun run() {
            if (running && Mode.get(this@MicService) == Mode.ON && !engaged && !engage() && retries++ < 5)
                handler.postDelayed(this, 2000)
        }
    }

    private fun keepAlive() = getSharedPreferences("settings", MODE_PRIVATE).getBoolean("keepAlive", true)

    // After earphones come or go: release the mic if they are gone, take it again if they are back
    private val recheck = Runnable {
        if (running) {
            val present = if (Compat.legacy) Devices.connectedNow(this) else Devices.pick(this, audio) != null
            if (engaged && !present) { Diag.add(this, "earphones gone: released the mic"); disengage() }
            if (!engaged && present && Mode.get(this) == Mode.ON) engage()
            refreshNote()
            updateDot()
        }
    }

    private fun scheduleRecheck() {
        handler.removeCallbacks(recheck)
        handler.postDelayed(recheck, 1500)
    }

    // Android 12+ only. Built lazily so older Android never loads this class.
    private val commListener: Any by lazy {
        AudioManager.OnCommunicationDeviceChangedListener { dev ->
            if (engaged && dev != null && isBt(dev.type)) { commReady = true; updateDot() }
        }
    }

    // Older Android: the phone tells us when the earphone call-audio link is up
    private val scoReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val st = i.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1)
            if (engaged && st == AudioManager.SCO_AUDIO_STATE_CONNECTED) { commReady = true; updateDot() }
        }
    }

    // Older Android: if the mic is still not on the earphones a few seconds into a recording,
    // use call mode for the rest of that recording
    private val modeFallback = Runnable {
        if (engaged && Compat.legacy && recActive && !recOnBt && !ownMode && audio.mode == AudioManager.MODE_NORMAL) {
            try {
                audio.mode = AudioManager.MODE_IN_COMMUNICATION
                ownMode = true
                Diag.add(this, "old Android: mic not on earphones yet, using call mode")
            } catch (e: Exception) { Diag.add(this, "call mode failed: $e") }
        }
    }

    private val watcher = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>) {
            val prefs = getSharedPreferences("settings", MODE_PRIVATE)
            val skipVideo = prefs.getBoolean("ignoreVideo", false)
            val real = configs.filter {
                it.clientAudioSource !in ignored &&
                    !(skipVideo && it.clientAudioSource == MediaRecorder.AudioSource.CAMCORDER)
            }
            recActive = real.isNotEmpty() && (audio.mode == AudioManager.MODE_NORMAL || ownMode)
            recOnBt = recActive && real.any { c -> c.audioDevice?.let { isBt(it.type) } == true }
            handler.removeCallbacks(off)
            if (recActive != wasRec) {
                wasRec = recActive
                if (recActive) rebuildDot()
                Diag.add(this@MicService, if (recActive) "recording started, on earphones: $recOnBt" else "recording stopped")
            }
            if (recActive) { if (!engaged) engage() }
            else if (engaged) handler.postDelayed(off, prefs.getLong("stopDelay", 500))
            updateDot()
        }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Diag.add(this, "service start command")
        return try { begin(intent) } catch (e: Throwable) {
            Diag.add(this, "start error: $e")
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun buildNote(): Notification {
        val current = Mode.get(this)
        fun act(code: Int, name: String, action: String, active: Boolean): Notification.Action {
            val shown = L.t(this, name)
            val title = SpannableString(if (active) "\u25CF $shown" else shown)
            if (active) title.setSpan(StyleSpan(Typeface.BOLD), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            return Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_mic), title,
                PendingIntent.getService(this, code, Intent(this, MicService::class.java).setAction(action),
                    PendingIntent.FLAG_IMMUTABLE)).build()
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val earName = Devices.activeName(this) ?: Devices.nameOf(this, Devices.pick(this, audio))
        noteKey = "$current|$earName|${L.isAr(this)}"
        val b = Notification.Builder(this, "mic3")
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return b
            .setOngoing(true)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(L.t(this, if (Mode.get(this) == Mode.ON) "EarMic: always on" else "EarMic: auto"))
            .setContentText(earName ?: L.t(this, "Waiting for earphones"))
            .setContentIntent(open)
            .addAction(act(1, "Off", "MODE_OFF", false))
            .addAction(act(2, "Auto", "MODE_AUTO", current == Mode.AUTO))
            .addAction(act(3, "Always on", "MODE_ON", current == Mode.ON))
            .build()
    }

    private val devCb = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) { refreshNote(); refreshConnected(); scheduleRecheck() }
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) { refreshNote(); refreshConnected(); scheduleRecheck() }
    }

    private fun refreshConnected() {
        try { Devices.refreshConnected(this) { refreshNote() } } catch (e: Exception) { }
    }

    private fun refreshNote() {
        if (!running) return
        try {
            val n = buildNote()
            // Only post when something visible changed, so the notification does not keep refreshing
            if (noteKey == postedKey) return
            postedKey = noteKey
            getSystemService(NotificationManager::class.java).notify(1, n)
        } catch (e: Exception) { }
    }

    private fun begin(intent: Intent?): Int {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        when (intent?.action) {
            "STOP", "MODE_OFF" -> {
                prefs.edit().putString("mode", Mode.OFF).apply()
                stopSelf()
                MicTile.refresh(this)
                return START_NOT_STICKY
            }
            "MODE_AUTO" -> prefs.edit().putString("mode", Mode.AUTO).apply()
            "MODE_ON" -> prefs.edit().putString("mode", Mode.ON).apply()
        }
        MicTile.refresh(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("mic3", "EarMic (silent, no status bar icon)", NotificationManager.IMPORTANCE_MIN))
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, buildNote(), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        else startForeground(1, buildNote())
        postedKey = noteKey
        refreshConnected()
        if (!running) {
            running = true
            if (!Compat.legacy)
                audio.addOnCommunicationDeviceChangedListener(mainExecutor,
                    commListener as AudioManager.OnCommunicationDeviceChangedListener)
            else try {
                registerReceiver(scoReceiver, IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED))
                scoReg = true
            } catch (e: Exception) { Diag.add(this, "sco listener failed: $e") }
            audio.registerAudioDeviceCallback(devCb, handler)
        }
        retries = 0
        applyMode()
        scheduleRecheck()
        return if (keepAlive()) START_STICKY else START_NOT_STICKY
    }

    private fun applyMode() {
        handler.removeCallbacks(off)
        handler.removeCallbacks(retry)
        rebuildDot()
        when (Mode.get(this)) {
            Mode.ON -> {
                stopWatching()
                if (!engage()) handler.postDelayed(retry, 2000)
            }
            Mode.AUTO -> {
                disengage()
                startWatching()
            }
            else -> stopSelf()
        }
        updateDot()
    }

    private fun startWatching() {
        if (watching) return
        audio.registerAudioRecordingCallback(watcher, handler)
        watching = true
        watcher.onRecordingConfigChanged(audio.activeRecordingConfigurations)
    }

    private fun stopWatching() {
        if (!watching) return
        audio.unregisterAudioRecordingCallback(watcher)
        watching = false
        recActive = false
        recOnBt = false
    }

    // Android 11 and older: open the earphones' call-audio link directly
    @Suppress("DEPRECATION")
    private fun engageLegacy(): Boolean {
        if (!(Devices.connectedNow(this) || !Devices.connectedKnown)) {
            lastEngage = "no earphones found"
            Diag.add(this, "switch failed: $lastEngage")
            return false
        }
        try {
            audio.startBluetoothSco()
            audio.isBluetoothScoOn = true
        } catch (e: Exception) {
            lastEngage = "Android refused: $e"
            Diag.add(this, "switch failed: $lastEngage")
            return false
        }
        lastEngage = "ok, old Android method"
        Diag.add(this, "switched to earphones (old method)")
        playSilence()
        engaged = true
        commReady = false
        handler.postDelayed(ready, 2500)
        handler.postDelayed(modeFallback, 3500)
        updateDot()
        return true
    }

    private fun engage(): Boolean {
        if (engaged) return true
        if (Compat.legacy) return engageLegacy()
        val buds = Devices.pick(this, audio)
        if (buds == null || !audio.setCommunicationDevice(buds)) {
            lastEngage = if (buds == null) "no earphones found" else "Android refused the earphones"
            Diag.add(this, "switch failed: $lastEngage")
            return false
        }
        lastEngage = "ok, device type " + buds.type
        Diag.add(this, "switched to earphones")
        playSilence()
        engaged = true
        commReady = false
        handler.postDelayed(ready, 1500)
        updateDot()
        return true
    }

    private fun disengage() {
        if (!engaged) return
        handler.removeCallbacks(ready)
        handler.removeCallbacks(modeFallback)
        track?.release()
        track = null
        if (Compat.legacy) stopLegacy() else audio.clearCommunicationDevice()
        engaged = false
        commReady = false
        updateDot()
    }

    @Suppress("DEPRECATION")
    private fun stopLegacy() {
        try { audio.stopBluetoothSco(); audio.isBluetoothScoOn = false } catch (e: Exception) { }
        if (ownMode) {
            try { audio.mode = AudioManager.MODE_NORMAL } catch (e: Exception) { }
            ownMode = false
        }
    }

    // Small status dot: yellow = switching, green = ready to talk
    private fun showDot() {
        if (!Settings.canDrawOverlays(this)) { badgeInfo = "no permission"; return }
        val d = resources.displayMetrics.density
        val size = (22 * d).toInt()
        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(yellow)
            setStroke((2 * d).toInt(), Color.WHITE)
        }
        val view = View(this).apply { background = bg; visibility = View.INVISIBLE }
        val params = WindowManager.LayoutParams(size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT).apply { alpha = 0.8f }
        place(params)
        getSystemService(WindowManager::class.java).addView(view, params)
        dotParams = params
        dotAt = SystemClock.uptimeMillis()
        dot = view
        dotBg = bg
        badgeInfo = "ready"
    }

    private fun place(p: WindowManager.LayoutParams) {
        val d = resources.displayMetrics.density
        val side = (12 * d).toInt()
        val bottom = (88 * d).toInt()
        val top = (8 * d).toInt()
        when (getSharedPreferences("settings", MODE_PRIVATE).getString("pos", "bottom")) {
            "top_right" -> { p.gravity = Gravity.TOP or Gravity.END; p.x = side; p.y = top }
            "top_center" -> { p.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; p.x = 0; p.y = top }
            "bottom_left" -> { p.gravity = Gravity.BOTTOM or Gravity.START; p.x = side; p.y = bottom }
            "top_left" -> { p.gravity = Gravity.TOP or Gravity.START; p.x = side; p.y = top }
            "bottom_right" -> { p.gravity = Gravity.BOTTOM or Gravity.END; p.x = side; p.y = bottom }
            else -> { p.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL; p.x = 0; p.y = bottom }
        }
    }

    private fun moveDot() {
        val v = dot ?: return
        val p = dotParams ?: return
        place(p)
        try { getSystemService(WindowManager::class.java).updateViewLayout(v, p) }
        catch (e: Exception) { Diag.add(this, "dot move failed: $e") }
    }

    // Always a fresh dot window: the phone can leave a dead one that still looks attached
    private fun rebuildDot() {
        dot?.let { try { getSystemService(WindowManager::class.java).removeView(it) } catch (e: Exception) { } }
        dot = null
        try { showDot() } catch (e: Exception) { badgeInfo = "error: ${e.message}" }
    }

    // The phone can silently drop the dot window. Check it is still there and rebuild it if not.
    private fun ensureDot() {
        if (Mode.get(this) == Mode.OFF) return
        val v = dot
        if (v != null && (v.isAttachedToWindow || SystemClock.uptimeMillis() - dotAt < 3000)) return
        if (!Settings.canDrawOverlays(this)) return
        if (v != null) {
            try { getSystemService(WindowManager::class.java).removeView(v) } catch (e: Exception) { }
            dot = null
            Diag.add(this, "status dot was missing, rebuilding")
        }
        try { showDot() } catch (e: Exception) { badgeInfo = "error: ${e.message}" }
    }

    private fun updateDot() {
        val always = Mode.get(this) == Mode.ON
        val show = engaged && (always || recActive)
        val isReady = recOnBt || commReady
        val nowReady = show && isReady
        if (nowReady && !wasReady) Haptics.buzz(this, Haptics.level(this))
        wasReady = nowReady
        ensureDot()
        val view = dot ?: return
        dotBg?.setColor(if (isReady) green else yellow)
        view.visibility = if (show && !always) View.VISIBLE else View.INVISIBLE
    }

    // Android drops the earphone route after a few seconds unless the app has call audio active
    private fun playSilence() {
        val data = ShortArray(16000)
        track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(16000)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(data.size * 2)
            .build().apply {
                write(data, 0, data.size)
                setLoopPoints(0, data.size, -1)
                play()
            }
    }

    override fun onDestroy() {
        Diag.add(this, "service destroyed")
        handler.removeCallbacksAndMessages(null)
        try { stopWatching() } catch (e: Exception) { }
        if (!Compat.legacy)
            try { audio.removeOnCommunicationDeviceChangedListener(
                commListener as AudioManager.OnCommunicationDeviceChangedListener) } catch (e: Exception) { }
        if (scoReg) { try { unregisterReceiver(scoReceiver) } catch (e: Exception) { }; scoReg = false }
        try { audio.unregisterAudioDeviceCallback(devCb) } catch (e: Exception) { }
        disengage()
        dot?.let { try { getSystemService(WindowManager::class.java).removeView(it) } catch (e: Exception) { } }
        dot = null
        running = false
        // Never leave a dead notification on screen
        try { stopForeground(STOP_FOREGROUND_REMOVE) } catch (e: Exception) { }
        try { getSystemService(NotificationManager::class.java).cancel(1) } catch (e: Exception) { }
        MicTile.refresh(this)
    }
}
