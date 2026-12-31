#!/usr/bin/env python3
"""Apply the maintained FaziMic branding and UI patch to the upstream source archive."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else "EarMic").resolve()


def edit(rel: str, transform):
    path = ROOT / rel
    if not path.is_file():
        raise SystemExit(f"Required source file not found: {path}")
    original = path.read_text(encoding="utf-8")
    updated = transform(original)
    if updated == original:
        raise SystemExit(f"Patch made no changes to {rel}; source version may have changed")
    path.write_text(updated, encoding="utf-8")


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise SystemExit(f"Expected exactly one {label} anchor; found {count}")
    return text.replace(old, new, 1)


RGB_AND_ANIMATION = r'''    private fun showRgbDialog() {
        var red = Color.red(accent)
        var green = Color.green(accent)
        var blue = Color.blue(accent)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val preview = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
        }
        fun updatePreview() {
            val color = Color.rgb(red, green, blue)
            preview.background = GradientDrawable().apply {
                setColor(color)
                cornerRadius = dp(14).toFloat()
                setStroke(dp(2), Color.WHITE)
            }
        }
        content.addView(preview)
        fun addChannel(name: String, initial: Int, onValue: (Int) -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, dp(12), 0, 0)
            }
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val value = label("$name: $initial", 14f, Color.rgb(35, 40, 48), true).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            line.addView(value)
            row.addView(line)
            val seek = SeekBar(this).apply {
                max = 255
                progress = initial
                progressTintList = ColorStateList.valueOf(accent)
                thumbTintList = ColorStateList.valueOf(accent)
            }
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, progress: Int, fromUser: Boolean) {
                    value.text = "$name: $progress"
                    onValue(progress)
                    updatePreview()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
            row.addView(seek)
            content.addView(row)
        }
        addChannel("Red", red) { red = it }
        addChannel("Green", green) { green = it }
        addChannel("Blue", blue) { blue = it }
        updatePreview()
        AlertDialog.Builder(this)
            .setTitle("Customize RGB color")
            .setMessage("Adjust the red, green and blue channels. The selected color is used for accents, button outlines and the app glow.")
            .setView(content)
            .setPositiveButton("Apply") { _, _ ->
                prefs().edit().putInt("faziAccent", Color.rgb(red, green, blue)).apply()
                recreate()
            }
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Reset") { _, _ ->
                prefs().edit().remove("faziAccent").apply()
                recreate()
            }
            .show()
    }

'''

CUSTOM_VIEWS = r'''    private class GlowBorderView(context: Context, private val accentColor: () -> Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(context, 2.2f)
        }
        init { setLayerType(View.LAYER_TYPE_SOFTWARE, null) }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val inset = dp(context, 14f)
            val color = accentColor()
            paint.color = color
            paint.setShadowLayer(dp(context, 11f), 0f, 0f, color)
            val half = paint.strokeWidth / 2f
            val rect = RectF(inset + half, inset + half, width - inset - half, height - inset - half)
            canvas.drawRoundRect(rect, dp(context, 24f), dp(context, 24f), paint)
            if (isShown) postInvalidateDelayed(90)
        }
        companion object {
            private fun dp(context: Context, value: Float) = value * context.resources.displayMetrics.density
        }
    }

    private class AnimatedEqualizerView(context: Context, private val accentColor: () -> Int) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val count = BAR_COUNT
            val gap = width * 0.012f
            val barWidth = ((width - gap * (count - 1)) / count).coerceAtLeast(1f)
            val phase = (System.nanoTime() % 2_400_000_000L).toFloat() / 2_400_000_000f
            val mid = height / 2f
            val maxHalf = height * 0.42f
            paint.color = accentColor()
            for (i in 0 until count) {
                val wave = (sin(i * 0.57 + phase * PI * 2.0) + 1.0) / 2.0
                val secondary = (sin(i * 0.21 - phase * PI * 3.0) + 1.0) / 2.0
                val half = (height * (0.12 + 0.72 * (wave * 0.68 + secondary * 0.32))).toFloat()
                    .coerceAtMost(maxHalf)
                val left = i * (barWidth + gap)
                rect.set(left, mid - half, left + barWidth, mid + half)
                canvas.drawRoundRect(rect, barWidth / 2f, barWidth / 2f, paint)
            }
            if (isShown) postInvalidateDelayed(48)
        }
        companion object { private const val BAR_COUNT = 30 }
    }

'''


def patch_main(s: str) -> str:
    if "showRgbDialog()" in s or "AnimatedEqualizerView" in s:
        raise SystemExit("MainActivity already contains FaziMic customization")
    s = replace_once(s, "import android.content.ClipData\n", "import android.content.ClipData\nimport android.content.Context\n", "Context import")
    s = replace_once(s, "import android.graphics.Color\n", "import android.graphics.Color\nimport android.graphics.Canvas\n", "Canvas import")
    s = replace_once(s, "import android.graphics.Paint\n", "import android.graphics.Paint\nimport android.graphics.RectF\n", "RectF import")
    s = replace_once(s, "import android.view.Gravity\n", "import android.view.Gravity\nimport android.widget.FrameLayout\n", "FrameLayout import")
    s = replace_once(s, "import android.widget.TextView\n", "import android.widget.TextView\nimport kotlin.math.PI\nimport kotlin.math.sin\n", "math imports")
    s = replace_once(s, "    private val accent = Color.rgb(59, 130, 246)\n", "    private val accent: Int\n        get() = prefs().getInt(\"faziAccent\", Color.rgb(59, 130, 246))\n", "accent property")
    s = replace_once(s, "    private fun prefs() = getSharedPreferences(\"settings\", MODE_PRIVATE)\n\n", "    private fun prefs() = getSharedPreferences(\"settings\", MODE_PRIVATE)\n\n" + RGB_AND_ANIMATION, "RGB dialog insertion")
    s = replace_once(s, "    private fun tr(s: String) = L.t(this, s)\n", "    private fun tr(s: String) = L.t(this, s)\n\n" + CUSTOM_VIEWS, "custom drawing views insertion")
    s = s.replace("EarMic", "FaziMic")
    s = s.replace('"mic3"', '"fazimic_main"')
    s = s.replace('background = shape(Color.TRANSPARENT, dp(26), Color.DKGRAY)', 'background = shape(Color.TRANSPARENT, dp(26), accent)')
    s = replace_once(s, "        root.addView(header)\n", """        root.addView(header)
        val equalizer = AnimatedEqualizerView(this) { accent }.apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)).apply {
                topMargin = dp(14)
            }
            background = shape(card, dp(16), accent)
            contentDescription = "Animated equalizer decoration; visual only"
        }
        root.addView(equalizer)
        root.addView(button("Customize RGB colors") { showRgbDialog() })
""", "equalizer UI insertion")
    s = s.replace("https://github.com/ashes-remain/FaziMic/releases", "https://github.com/mfaizanmhassan2-cmyk/EarMic/releases")
    s = s.replace("https://github.com/ashes-remain/EarMic/releases", "https://github.com/mfaizanmhassan2-cmyk/EarMic/releases")
    s = s.replace("    }\n\n\n    private fun label", "    }\n\n    private fun label")
    s = replace_once(s, "        setContentView(ScrollView(this).apply { setBackgroundColor(bg); addView(root) })\n", """        val scroller = ScrollView(this).apply { setBackgroundColor(bg); addView(root) }
        val shell = FrameLayout(this).apply {
            addView(scroller, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(GlowBorderView(this@MainActivity) { accent }, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
        setContentView(shell)
""", "glow border host insertion")
    return s


edit("app/src/main/java/com/example/earmic/MainActivity.kt", patch_main)
for rel in [
    "app/src/main/java/com/example/earmic/MicService.kt",
    "app/src/main/java/com/example/earmic/MicTile.kt",
    "app/src/main/java/com/example/earmic/L.kt",
]:
    edit(rel, lambda s: s.replace("EarMic", "FaziMic").replace('"mic3"', '"fazimic_main"'))
edit("app/src/main/java/com/example/earmic/Devices.kt", lambda s: s.replace("Should this connecting device start EarMic?", "Should this connecting device start FaziMic?"))
edit("app/src/main/AndroidManifest.xml", lambda s: s.replace('android:label="EarMic"', 'android:label="FaziMic"'))

def patch_gradle(s: str) -> str:
    s = replace_once(s, 'versionCode = 1619', 'versionCode = 1621', 'version code')
    return replace_once(s, 'versionName = "2.10"', 'versionName = "3.0"', 'version name')

edit("app/build.gradle.kts", patch_gradle)
print("FaziMic source patch applied successfully")

# FaziMic 3.0 appearance controls and Bluetooth capability diagnostics.
def patch_v3(s: str) -> str:
    if "FaziMic 3.0 appearance controls" in s:
        raise SystemExit("FaziMic 3.0 patch already applied")
    s = replace_once(s,
        "    private val bg = Color.rgb(18, 19, 22)\n    private val card = Color.rgb(30, 32, 37)\n",
        """    // FaziMic 3.0 appearance controls
    private val theme: String
        get() = prefs().getString("faziTheme", "neon") ?: "neon"
    private val bg: Int
        get() = when (theme) {
            "light" -> Color.rgb(242, 246, 252)
            "dark" -> Color.rgb(15, 17, 22)
            "custom" -> prefs().getInt("faziBackground", Color.rgb(12, 14, 20))
            else -> Color.rgb(7, 10, 20)
        }
    private val card: Int
        get() = when (theme) {
            "light" -> Color.rgb(255, 255, 255)
            "dark" -> Color.rgb(29, 32, 40)
            "custom" -> prefs().getInt("faziCard", Color.rgb(25, 28, 40))
            else -> Color.rgb(17, 23, 39)
        }
    private val textColor: Int
        get() = prefs().getInt("faziTextColor",
            if (theme == "light") Color.rgb(25, 31, 45) else Color.WHITE)
    private val animationSpeed: Int
        get() = prefs().getInt("faziAnimSpeed", 3).coerceIn(1, 5)
    private val glowIntensity: Int
        get() = prefs().getInt("faziGlow", 6).coerceIn(1, 10)
""", "theme palette")
    s = replace_once(s,
        "    private fun shape(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {",
        r'''    private fun showAppearanceDialog() {
        val names = arrayOf("Cyberpunk Neon", "Dark", "Light", "Custom")
        val keys = arrayOf("neon", "dark", "light", "custom")
        val selected = keys.indexOf(theme).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("Choose FaziMic theme")
            .setSingleChoiceItems(names, selected) { dialog, which ->
                prefs().edit().putString("faziTheme", keys[which]).apply()
                dialog.dismiss()
                recreate()
            }
            .setNeutralButton("Animation & glow") { _, _ -> showMotionDialog() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showMotionDialog() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        var speed = animationSpeed
        var glow = glowIntensity
        fun addControl(name: String, initial: Int, max: Int, update: (Int) -> Unit) {
            val caption = label("$name: $initial", 14f, textColor, true)
            content.addView(caption)
            val seek = SeekBar(this).apply {
                this.max = max
                progress = initial
                progressTintList = ColorStateList.valueOf(accent)
                thumbTintList = ColorStateList.valueOf(accent)
            }
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    val v = value.coerceAtLeast(1)
                    caption.text = "$name: $v"
                    update(v)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
            content.addView(seek)
        }
        addControl("Animation speed", speed, 5) { speed = it }
        addControl("Glow intensity", glow, 10) { glow = it }
        AlertDialog.Builder(this)
            .setTitle("Motion and glow")
            .setView(content)
            .setPositiveButton("Save") { _, _ ->
                prefs().edit().putInt("faziAnimSpeed", speed).putInt("faziGlow", glow).apply()
                recreate()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showTextColorDialog() {
        var red = Color.red(textColor)
        var green = Color.green(textColor)
        var blue = Color.blue(textColor)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        val preview = label("FaziMic text preview", 20f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(16), dp(8), dp(16))
        }
        content.addView(preview)
        fun refreshPreview() {
            val color = Color.rgb(red, green, blue)
            preview.setTextColor(color)
            preview.background = shape(card, dp(12), color)
        }
        fun channel(name: String, initial: Int, update: (Int) -> Unit) {
            val caption = label("$name: $initial", 13f, textColor)
            content.addView(caption)
            val seek = SeekBar(this).apply {
                max = 255
                progress = initial
                progressTintList = ColorStateList.valueOf(accent)
                thumbTintList = ColorStateList.valueOf(accent)
            }
            seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    update(value)
                    caption.text = "$name: $value"
                    refreshPreview()
                }
                override fun onStartTrackingTouch(bar: SeekBar?) = Unit
                override fun onStopTrackingTouch(bar: SeekBar?) = Unit
            })
            content.addView(seek)
        }
        channel("Red", red) { red = it }
        channel("Green", green) { green = it }
        channel("Blue", blue) { blue = it }
        refreshPreview()
        AlertDialog.Builder(this)
            .setTitle("Customize text color")
            .setView(content)
            .setPositiveButton("Apply") { _, _ ->
                prefs().edit().putInt("faziTextColor", Color.rgb(red, green, blue)).apply()
                recreate()
            }
            .setNeutralButton("Reset") { _, _ ->
                prefs().edit().remove("faziTextColor").apply()
                recreate()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showBluetoothCapabilityDialog() {
        val manager = getSystemService(AudioManager::class.java)
        val outputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter {
            it.type == 7 || it.type == 8 || (Build.VERSION.SDK_INT >= 31 && it.type == 26)
        }
        val inputs = manager.getDevices(AudioManager.GET_DEVICES_INPUTS).filter {
            it.type == 7 || (Build.VERSION.SDK_INT >= 31 && it.type == 26)
        }
        val outputNames = outputs.map { it.productName.toString() }.distinct()
        val inputNames = inputs.map { it.productName.toString() }.distinct()
        val message = buildString {
            append("Bluetooth audio outputs visible to Android: " + outputs.size)
            if (outputNames.isNotEmpty()) append("\n" + outputNames.joinToString("\n"))
            append("\n\nBluetooth microphone inputs visible to Android: " + inputs.size)
            if (inputNames.isNotEmpty()) append("\n" + inputNames.joinToString("\n"))
            append("\n\nAndroid usually exposes one active Bluetooth communication microphone route. Two earbuds may play audio together only when the phone supports system audio sharing. Two Bluetooth microphones at the same time are not guaranteed.")
        }
        AlertDialog.Builder(this)
            .setTitle("Bluetooth capability check")
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun shape(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {''',
        "appearance and Bluetooth diagnostics methods")
    s = replace_once(s,
        "        setTextColor(color)\n        if (bold) setTypeface(null, Typeface.BOLD)",
        "        setTextColor(if (color == Color.WHITE || color == Color.LTGRAY) textColor else color)\n        if (bold) setTypeface(null, Typeface.BOLD)",
        "custom text color")
    s = replace_once(s,
        "        root.addView(button(\"Customize RGB colors\") { showRgbDialog() })",
        """        root.addView(button("Customize RGB colors") { showRgbDialog() })
        root.addView(button("Futuristic theme settings") { showAppearanceDialog() })
        root.addView(button("Customize text color") { showTextColorDialog() })
        root.addView(button("Check dual-earbud support") { showBluetoothCapabilityDialog() })""",
        "appearance buttons")
    s = replace_once(s,
        "private class GlowBorderView(context: Context, private val accentColor: () -> Int) : View(context)",
        "private class GlowBorderView(context: Context, private val accentColor: () -> Int, private val intensity: () -> Int, private val speed: () -> Int) : View(context)",
        "glow view constructor")
    s = replace_once(s,
        "            paint.setShadowLayer(dp(context, 11f), 0f, 0f, color)",
        """            val pulse = ((sin(System.nanoTime().toDouble() / 1_000_000_000.0 * speed() * 1.7) + 1.0) / 2.0)
            paint.alpha = (150 + pulse * 105).toInt().coerceIn(0, 255)
            paint.setShadowLayer(dp(context, 3f + intensity() * 1.5f), 0f, 0f, color)""",
        "animated glow intensity")
    s = replace_once(s,
        "private class AnimatedEqualizerView(context: Context, private val accentColor: () -> Int) : View(context)",
        "private class AnimatedEqualizerView(context: Context, private val accentColor: () -> Int, private val speed: () -> Int, private val intensity: () -> Int) : View(context)",
        "equalizer view constructor")
    s = replace_once(s,
        "            val phase = (System.nanoTime() % 2_400_000_000L).toFloat() / 2_400_000_000f",
        "            val phase = (System.nanoTime() % 2_400_000_000L).toFloat() / 2_400_000_000f * speed()",
        "equalizer speed")
    s = replace_once(s,
        "            paint.color = accentColor()\n            for (i in 0 until count)",
        "            paint.color = accentColor()\n            paint.alpha = (90 + intensity() * 16).coerceIn(0, 255)\n            for (i in 0 until count)",
        "equalizer glow intensity")
    s = replace_once(s,
        "        val equalizer = AnimatedEqualizerView(this) { accent }.apply {",
        "        val equalizer = AnimatedEqualizerView(this, { accent }, { animationSpeed }, { glowIntensity }).apply {",
        "equalizer construction")
    s = replace_once(s,
        "            addView(GlowBorderView(this@MainActivity) { accent }, FrameLayout.LayoutParams(",
        "            addView(GlowBorderView(this@MainActivity, { accent }, { glowIntensity }, { animationSpeed }), FrameLayout.LayoutParams(",
        "glow construction")
    return s

edit("app/src/main/java/com/example/earmic/MainActivity.kt", patch_v3)

# FaziMic 3.0: separate user preferences for communication microphone and media output.
def patch_v4_main(s: str) -> str:
    s = replace_once(s,
        '        root.addView(button("Check dual-earbud support") { showBluetoothCapabilityDialog() })',
        '''        root.addView(button("Separate Mic / Audio selection") { showRoutingDialog() })
        root.addView(button("Check dual-earbud support") { showBluetoothCapabilityDialog() })''',
        "separate routing button")
    s = replace_once(s,
        "    private fun showBluetoothCapabilityDialog() {",
        r'''    private fun showRoutingDialog() {
        val list = bondedAudio()
        if (list.isEmpty()) {
            AlertDialog.Builder(this).setTitle("No paired audio devices")
                .setMessage("Pair both Bluetooth devices in Android Bluetooth settings first.")
                .setPositiveButton("OK", null).show()
            return
        }
        fun choose(which: String, title: String, note: String) {
            val key = if (which == "mic") "micDevice" else "audioDevice"
            val current = prefs().getString(key, "") ?: ""
            val selected = list.indexOfFirst { it.address.equals(current, true) }
            AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(note)
                .setSingleChoiceItems(list.map { it.name ?: it.address }.toTypedArray(), selected) { dialog, index ->
                    prefs().edit().putString(key, list[index].address).apply()
                    dialog.dismiss()
                    pokeService()
                    refresh()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        AlertDialog.Builder(this)
            .setTitle("Independent device preferences")
            .setItems(arrayOf("Choose microphone device", "Choose audio output device", "Clear both selections")) { _, index ->
                when (index) {
                    0 -> choose("mic", "Microphone device",
                        "FaziMic will request this device for the communication microphone when Android exposes a selectable route. Android 10 may not allow an app to force a specific SCO headset.")
                    1 -> choose("audio", "Audio output device",
                        "This saves your preferred output device. Android 10 does not provide a standard app API to force other apps' media audio to a chosen Bluetooth headset; the phone's Bluetooth audio settings remain in control.")
                    2 -> {
                        prefs().edit().remove("micDevice").remove("audioDevice").apply()
                        pokeService()
                        refresh()
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showBluetoothCapabilityDialog() {''',
        "separate routing dialog")
    return s

edit("app/src/main/java/com/example/earmic/MainActivity.kt", patch_v4_main)

def patch_v4_devices(s: str) -> str:
    anchor = '        val all = Compat.routes(am).filter { isBt(it.type) && !isExcludedRoute(c, it) }\n'
    replacement = anchor + '''        val micPreferred = prefs(c).getString("micDevice", "") ?: ""
        val available = if (micPreferred.isBlank()) all else all.filter {
            it.address.equals(micPreferred, true)
        }
'''
    s = replace_once(s, anchor, replacement, "mic preferred route filter")
    s = replace_once(s,
        '        val chosen = all.filter { inSelection(c, it.address) }',
        '        val chosen = available.filter { inSelection(c, it.address) }',
        "selected route candidates")
    s = replace_once(s,
        '        val pool = if (!restricted(c)) all\n            else if (chosen.isNotEmpty()) chosen\n            else if (chosenConnected || !connectedKnown) all\n            else emptyList()',
        '''        val pool = if (micPreferred.isNotBlank()) available
            else if (!restricted(c)) all
            else if (chosen.isNotEmpty()) chosen
            else if (chosenConnected || !connectedKnown) all
            else emptyList()''',
        "mic route selection pool")
    return s

edit("app/src/main/java/com/example/earmic/Devices.kt", patch_v4_devices)
