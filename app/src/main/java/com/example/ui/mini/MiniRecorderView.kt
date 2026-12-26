package com.example.ui.mini

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.example.R
import com.example.data.LauncherPrefs
import com.example.ui.KitCompat
import com.example.ui.KitIcon
import com.example.ui.SystemInsets
import com.example.ui.VectorIconDrawable
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Redesigned responsive Voice Recorder mini-app (API 19 KitKat through API 37).
 * Replaces the fake-slider line with a crisp animated multi-bar Canvas waveform visualizer,
 * polishes the permission pill and centered timer, and adapts cleanly to phones & landscape tablets.
 */
class MiniRecorderView(
    private val activity: Activity,
    private val prefs: LauncherPrefs,
    private val onClose: () -> Unit
) : LinearLayout(activity), MiniAppScreen {

    private val c = MiniApps.colors(prefs)
    private val cardBg = if (c.isDark) 0xFF14111F.toInt() else Color.WHITE
    private val cardBorder = if (c.isDark) KitCompat.withAlpha(c.accent, 0x38) else 0x1F000000

    private val handler = Handler(Looper.getMainLooper())
    private val recDir: File = prefs.getRecordingsDir()

    private var recorder: MediaRecorder? = null
    private var recordingFile: File? = null
    private var isRecording = false
    private var recordStartMs = 0L

    private var player: MediaPlayer? = null
    private var playingPath: String? = null

    private var useTwoColumns = false
    private var isTabletPortrait = false
    private var rebuildPending = false

    private val contentHost = FrameLayout(activity)
    private var statusBadge: TextView? = null
    private var timerText: TextView? = null
    private var waveformView: WaveformView? = null
    private var recordBtn: FrameLayout? = null
    private var recordDot: View? = null
    private var permPill: TextView? = null
    private var listContainer: LinearLayout? = null
    private var countBadge: TextView? = null

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (isRecording) {
                val elapsedSec = ((SystemClock.elapsedRealtime() - recordStartMs) / 1000L).toInt()
                timerText?.text = formatDuration(elapsedSec)
                val amp = try {
                    recorder?.maxAmplitude ?: 0
                } catch (_: Throwable) {
                    0
                }
                val ratio = (amp / 20000f).coerceIn(0.06f, 1f)
                waveformView?.pushAmplitude(ratio, active = true)
                handler.postDelayed(this, 75L)
            } else if (player != null) {
                renderList()
                handler.postDelayed(this, 400L)
            }
        }
    }

    init {
        orientation = LinearLayout.VERTICAL
        isClickable = true
        isFocusable = true
        setBackgroundColor(c.bg)
        layoutParams = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        )

        addView(
            MiniApps.createHeader(
                activity,
                activity.getString(R.string.mini_recorder_title),
                c,
                onBack = {
                    stopAll()
                    onClose()
                }
            )
        )

        contentHost.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        addView(contentHost)

        buildLayout()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val wideNow = w >= KitCompat.dp(activity, 640) && w > h
        val tabPortNow = w >= KitCompat.dp(activity, 560) && !wideNow
        if (wideNow != useTwoColumns || tabPortNow != isTabletPortrait) {
            useTwoColumns = wideNow
            isTabletPortrait = tabPortNow
            if (!rebuildPending) {
                rebuildPending = true
                post {
                    rebuildPending = false
                    buildLayout()
                }
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    private fun buildLayout() {
        contentHost.removeAllViews()
        val deck = buildRecorderDeck()
        val listPanel = buildRecordingsPanel()

        if (useTwoColumns) {
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(KitCompat.dp(activity, 24), KitCompat.dp(activity, 8), KitCompat.dp(activity, 24), KitCompat.dp(activity, 20))
                layoutParams = FrameLayout.LayoutParams(
                    KitCompat.dp(activity, 980).coerceAtMost(resources.displayMetrics.widthPixels),
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER
                )
            }
            val leftWrap = FrameLayout(activity).apply {
                layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f).apply {
                    rightMargin = KitCompat.dp(activity, 18)
                }
            }
            leftWrap.addView(deck, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

            listPanel.layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1.05f)
            row.addView(leftWrap)
            row.addView(listPanel)
            contentHost.addView(row)
        } else {
            val col = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(KitCompat.dp(activity, 16), KitCompat.dp(activity, 6), KitCompat.dp(activity, 16), KitCompat.dp(activity, 16))
                layoutParams = FrameLayout.LayoutParams(
                    if (isTabletPortrait) KitCompat.dp(activity, 560) else FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER_HORIZONTAL
                )
            }
            deck.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = KitCompat.dp(activity, 18)
            }
            listPanel.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            col.addView(deck)
            col.addView(listPanel)
            contentHost.addView(col)
        }

        styleRecordButton()
        renderList()
    }

    private fun buildRecorderDeck(): LinearLayout {
        val deck = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(
                KitCompat.dp(activity, 20),
                KitCompat.dp(activity, 22),
                KitCompat.dp(activity, 20),
                KitCompat.dp(activity, 22)
            )
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRoundRectDrawable(cardBg, KitCompat.dpF(activity, 24f), KitCompat.dp(activity, 1), cardBorder)
            )
        }

        // Centered status pill
        val status = TextView(activity).apply {
            text = activity.getString(R.string.mini_rec_ready)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            setPadding(KitCompat.dp(activity, 14), KitCompat.dp(activity, 5), KitCompat.dp(activity, 14), KitCompat.dp(activity, 5))
        }
        statusBadge = status
        deck.addView(status)

        // Large crisp elapsed timer
        val timer = TextView(activity).apply {
            text = if (isRecording) {
                formatDuration(((SystemClock.elapsedRealtime() - recordStartMs) / 1000L).toInt())
            } else {
                "00:00"
            }
            setTextColor(c.fg)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, if (useTwoColumns) 54f else 48f)
            typeface = KitCompat.thinTypeface()
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
            if (Build.VERSION.SDK_INT >= 21) {
                fontFeatureSettings = "tnum"
            }
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = KitCompat.dp(activity, 10)
                bottomMargin = KitCompat.dp(activity, 14)
            }
        }
        timerText = timer
        deck.addView(timer)

        // Live animated multi-bar audio waveform visualizer
        val wave = WaveformView(activity, c.accent, c.muted).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, KitCompat.dp(activity, 64)).apply {
                bottomMargin = KitCompat.dp(activity, 20)
            }
        }
        waveformView = wave
        deck.addView(wave)

        // Concentric glowing Record / Stop button
        val outerSz = KitCompat.dp(activity, 84)
        val btn = FrameLayout(activity).apply {
            isClickable = true
            isFocusable = true
            contentDescription = activity.getString(R.string.mini_recorder_title)
            layoutParams = LayoutParams(outerSz, outerSz)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createCircleDrawable(0x18EF4444, KitCompat.dp(activity, 3), 0xCCEF4444.toInt())
            )
            setOnClickListener {
                if (isRecording) stopRecording(save = true) else tryStartRecording()
            }
        }
        val dot = View(activity)
        btn.addView(dot)
        recordBtn = btn
        recordDot = dot
        deck.addView(btn)

        // Clean centered permission pill (only shown when mic permission is missing)
        val perm = TextView(activity).apply {
            text = "${activity.getString(R.string.mini_rec_perm_needed)} • ${activity.getString(R.string.mini_rec_grant)}"
            setTextColor(c.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = KitCompat.boldTypeface()
            gravity = Gravity.CENTER
            isClickable = true
            isFocusable = true
            minimumHeight = KitCompat.dp(activity, 48)
            visibility = if (hasMicPermission()) View.GONE else View.VISIBLE
            setPadding(KitCompat.dp(activity, 16), 0, KitCompat.dp(activity, 16), 0)
            KitCompat.setBackgroundCompat(
                this,
                KitCompat.createRippleOrSelector(
                    activity,
                    KitCompat.createRoundRectDrawable(
                        KitCompat.withAlpha(c.accent, 0x1F),
                        KitCompat.dpF(activity, 14f),
                        KitCompat.dp(activity, 1),
                        KitCompat.withAlpha(c.accent, 0x55)
                    ),
                    cornerRadiusDp = 14f
                )
            )
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, KitCompat.dp(activity, 48)).apply {
                topMargin = KitCompat.dp(activity, 16)
            }
            setOnClickListener { requestMicPermission() }
        }
        permPill = perm
        deck.addView(perm)

        return deck
    }

    private fun buildRecordingsPanel(): LinearLayout {
        val panel = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }

        val headerRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(KitCompat.dp(activity, 4), KitCompat.dp(activity, 2), KitCompat.dp(activity, 4), KitCompat.dp(activity, 10))
        }
        headerRow.addView(TextView(activity).apply {
            text = "ЗАПИСИ"
            setTextColor(c.accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = KitCompat.boldTypeface()
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        })
        val badge = TextView(activity).apply {
            setTextColor(c.muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = KitCompat.boldTypeface()
        }
        countBadge = badge
        headerRow.addView(badge)
        panel.addView(headerRow)

        val scroll = ScrollView(activity).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = false
            isFillViewport = true
        }
        val list = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, KitCompat.dp(activity, 16))
        }
        listContainer = list
        scroll.addView(list)
        panel.addView(scroll)
        return panel
    }

    private fun hasMicPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= 23) {
            activity.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestMicPermission() {
        if (Build.VERSION.SDK_INT >= 23) {
            activity.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
        }
    }

    override fun onPermissionResult(requestCode: Int, granted: Boolean) {
        if (requestCode != REQ_RECORD_AUDIO) return
        permPill?.visibility = if (granted) View.GONE else View.VISIBLE
        if (granted) {
            tryStartRecording()
        } else {
            Toast.makeText(activity, R.string.mini_rec_perm_needed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun styleRecordButton() {
        val dot = recordDot ?: return
        val sz = KitCompat.dp(activity, if (isRecording) 28 else 58)
        dot.layoutParams = FrameLayout.LayoutParams(sz, sz, Gravity.CENTER)
        KitCompat.setBackgroundCompat(
            dot,
            if (isRecording) {
                KitCompat.createRoundRectDrawable(0xFFEF4444.toInt(), KitCompat.dpF(activity, 7f))
            } else {
                KitCompat.createCircleDrawable(0xFFEF4444.toInt(), 0, Color.TRANSPARENT)
            }
        )
        statusBadge?.apply {
            if (isRecording) {
                text = "● ${activity.getString(R.string.mini_rec_recording)}"
                setTextColor(0xFFFF6B6B.toInt())
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(0x28EF4444, KitCompat.dpF(activity, 12f))
                )
            } else {
                text = activity.getString(R.string.mini_rec_ready)
                setTextColor(c.muted)
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(KitCompat.withAlpha(c.accent, 0x1A), KitCompat.dpF(activity, 12f))
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun tryStartRecording() {
        if (!hasMicPermission()) {
            requestMicPermission()
            return
        }
        stopPlayback()
        try {
            if (!recDir.exists()) recDir.mkdirs()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outFile = File(recDir, "Запись_$stamp.m4a")
            val mr = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(activity) else MediaRecorder()
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(44100)
            mr.setAudioEncodingBitRate(96000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()

            recorder = mr
            recordingFile = outFile
            isRecording = true
            recordStartMs = SystemClock.elapsedRealtime()
            styleRecordButton()
            handler.removeCallbacks(tickRunnable)
            handler.post(tickRunnable)
        } catch (_: Throwable) {
            releaseRecorderQuietly()
            recordingFile?.delete()
            recordingFile = null
            isRecording = false
            styleRecordButton()
            Toast.makeText(activity, R.string.mini_rec_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopRecording(save: Boolean) {
        if (!isRecording) return
        isRecording = false
        handler.removeCallbacks(tickRunnable)
        val file = recordingFile
        recordingFile = null
        try {
            recorder?.stop()
        } catch (_: Throwable) {
            if (file != null && file.exists()) file.delete()
        }
        releaseRecorderQuietly()
        if (!save && file != null && file.exists()) {
            file.delete()
        } else if (file != null && file.exists() && file.length() > 0L) {
            Toast.makeText(activity, R.string.mini_rec_saved, Toast.LENGTH_SHORT).show()
        }
        timerText?.text = "00:00"
        waveformView?.resetIdle()
        styleRecordButton()
        renderList()
    }

    private fun releaseRecorderQuietly() {
        try { recorder?.reset() } catch (_: Throwable) {}
        try { recorder?.release() } catch (_: Throwable) {}
        recorder = null
    }

    private fun togglePlayback(file: File) {
        if (playingPath == file.absolutePath && player != null) {
            stopPlayback()
            renderList()
            return
        }
        stopPlayback()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    renderList()
                }
                prepare()
                start()
            }
            player = mp
            playingPath = file.absolutePath
            handler.removeCallbacks(tickRunnable)
            handler.post(tickRunnable)
            renderList()
        } catch (_: Throwable) {
            stopPlayback()
            Toast.makeText(activity, R.string.mini_rec_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopPlayback() {
        try { player?.stop() } catch (_: Throwable) {}
        try { player?.release() } catch (_: Throwable) {}
        player = null
        playingPath = null
    }

    private fun stopAll() {
        if (isRecording) stopRecording(save = true)
        stopPlayback()
        handler.removeCallbacks(tickRunnable)
    }

    private fun listRecordings(): List<File> {
        val files = recDir.listFiles { f ->
            f.isFile && (f.name.endsWith(".m4a", true) || f.name.endsWith(".mp4", true) || f.name.endsWith(".3gp", true))
        } ?: return emptyList()
        return files.sortedByDescending { it.lastModified() }
    }

    private fun readDurationSec(file: File): Int {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(file.absolutePath)
            val ms = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            (ms / 1000L).toInt()
        } catch (_: Throwable) {
            0
        } finally {
            try { mmr.release() } catch (_: Throwable) {}
        }
    }

    private fun renderList() {
        val container = listContainer ?: return
        container.removeAllViews()
        val files = listRecordings()
        countBadge?.text = if (files.isEmpty()) "" else "${files.size}"

        if (files.isEmpty()) {
            val emptyCard = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(KitCompat.dp(activity, 20), KitCompat.dp(activity, 32), KitCompat.dp(activity, 20), KitCompat.dp(activity, 32))
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(cardBg, KitCompat.dpF(activity, 20f), KitCompat.dp(activity, 1), cardBorder)
                )
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
            }
            emptyCard.addView(ImageView(activity).apply {
                setImageDrawable(VectorIconDrawable(KitIcon.MUSIC, KitCompat.withAlpha(c.accent, 0xBB)))
                val sz = KitCompat.dp(activity, 34)
                layoutParams = LayoutParams(sz, sz).apply {
                    bottomMargin = KitCompat.dp(activity, 10)
                }
            })
            emptyCard.addView(TextView(activity).apply {
                text = activity.getString(R.string.mini_rec_empty)
                setTextColor(c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
                gravity = Gravity.CENTER
            })
            container.addView(emptyCard)
            return
        }

        val dateFmt = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        for (file in files) {
            val isPlaying = playingPath == file.absolutePath && player != null
            val durSec = if (isPlaying) {
                try { (player!!.duration / 1000) } catch (_: Throwable) { readDurationSec(file) }
            } else {
                readDurationSec(file)
            }
            val posSec = if (isPlaying) {
                try { (player!!.currentPosition / 1000) } catch (_: Throwable) { 0 }
            } else 0

            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(KitCompat.dp(activity, 10), KitCompat.dp(activity, 8), KitCompat.dp(activity, 4), KitCompat.dp(activity, 8))
                KitCompat.setBackgroundCompat(
                    this,
                    KitCompat.createRoundRectDrawable(
                        cardBg,
                        KitCompat.dpF(activity, 16f),
                        KitCompat.dp(activity, 1),
                        if (isPlaying) c.accent else cardBorder
                    )
                )
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = KitCompat.dp(activity, 8)
                }
            }

            val playBtn = FrameLayout(activity).apply {
                isClickable = true
                isFocusable = true
                contentDescription = file.name
                val sz = KitCompat.dp(activity, 48)
                layoutParams = LayoutParams(sz, sz)
                addView(View(activity).apply {
                    val inner = KitCompat.dp(activity, 38)
                    layoutParams = FrameLayout.LayoutParams(inner, inner, Gravity.CENTER)
                    KitCompat.setBackgroundCompat(
                        this,
                        KitCompat.createCircleDrawable(
                            if (isPlaying) c.accent else KitCompat.withAlpha(c.accent, 0x24),
                            0,
                            Color.TRANSPARENT
                        )
                    )
                })
                addView(TextView(activity).apply {
                    text = if (isPlaying) "■" else "▶"
                    setTextColor(if (isPlaying) c.accentText else c.accent)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, if (isPlaying) 14f else 15f)
                    gravity = Gravity.CENTER
                    layoutParams = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
                })
                setOnClickListener { togglePlayback(file) }
            }

            val infoCol = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                isClickable = true
                isFocusable = true
                layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = KitCompat.dp(activity, 6)
                }
                setOnClickListener { showRenameDialog(file) }
            }
            infoCol.addView(TextView(activity).apply {
                text = file.nameWithoutExtension
                setTextColor(c.fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                typeface = KitCompat.boldTypeface()
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            val timeLabel = if (isPlaying) {
                "${formatDuration(posSec)} / ${formatDuration(durSec)}"
            } else {
                "${dateFmt.format(Date(file.lastModified()))} • ${formatDuration(durSec)}"
            }
            infoCol.addView(TextView(activity).apply {
                text = timeLabel
                setTextColor(if (isPlaying) c.accent else c.muted)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                maxLines = 1
            })

            val deleteBtn = FrameLayout(activity).apply {
                isClickable = true
                isFocusable = true
                contentDescription = activity.getString(R.string.mini_notes_delete)
                val sz = KitCompat.dp(activity, 48)
                layoutParams = LayoutParams(sz, sz)
                addView(ImageView(activity).apply {
                    setImageDrawable(VectorIconDrawable(KitIcon.TRASH, 0xFFEF5350.toInt()))
                    val iSz = KitCompat.dp(activity, 18)
                    layoutParams = FrameLayout.LayoutParams(iSz, iSz, Gravity.CENTER)
                })
                setOnClickListener { confirmDelete(file) }
            }

            row.addView(playBtn)
            row.addView(infoCol)
            row.addView(deleteBtn)
            container.addView(row)
        }
    }

    private fun showRenameDialog(file: File) {
        val input = EditText(activity).apply {
            setText(file.nameWithoutExtension)
            setSelection(file.nameWithoutExtension.length)
            isSingleLine = true
            setPadding(KitCompat.dp(activity, 16), KitCompat.dp(activity, 12), KitCompat.dp(activity, 16), KitCompat.dp(activity, 12))
        }
        val themeRes = if (c.isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(activity, themeRes)
            .setTitle(R.string.mini_rec_rename)
            .setView(input)
            .setPositiveButton(R.string.option_ok) { _, _ ->
                val raw = input.text?.toString()?.trim().orEmpty()
                    .replace(Regex("[/\\\\:*?\"<>|]"), "_")
                if (raw.isNotEmpty()) {
                    val target = File(recDir, "$raw.${file.extension.ifEmpty { "m4a" }}")
                    if (file.renameTo(target)) {
                        if (playingPath == file.absolutePath) playingPath = target.absolutePath
                        renderList()
                    }
                }
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun confirmDelete(file: File) {
        val themeRes = if (c.isDark) AlertDialog.THEME_DEVICE_DEFAULT_DARK else AlertDialog.THEME_DEVICE_DEFAULT_LIGHT
        AlertDialog.Builder(activity, themeRes)
            .setTitle(file.nameWithoutExtension)
            .setMessage(R.string.mini_notes_delete)
            .setPositiveButton(R.string.mini_notes_delete) { _, _ ->
                if (playingPath == file.absolutePath) stopPlayback()
                if (file.delete()) {
                    Toast.makeText(activity, R.string.mini_rec_deleted, Toast.LENGTH_SHORT).show()
                    renderList()
                }
            }
            .setNegativeButton(R.string.option_cancel, null)
            .show()
    }

    private fun formatDuration(totalSec: Int): String {
        val m = (totalSec / 60).coerceAtLeast(0)
        val s = (totalSec % 60).coerceAtLeast(0)
        return String.format(Locale.US, "%02d:%02d", m, s)
    }

    override fun applyInsets(insets: SystemInsets) {
        setPadding(insets.left, insets.top, insets.right, insets.bottom)
    }

    override fun onPauseHost() {
        stopAll()
    }

    override fun onRelease() {
        stopAll()
    }

    /** Clean animated multi-bar Canvas waveform equalizer (API 1+). */
    private class WaveformView(
        context: android.content.Context,
        private val accentColor: Int,
        private val idleColor: Int
    ) : View(context) {

        private val barCount = 28
        private val levels = FloatArray(barCount) { 0.12f }
        private var isActive = false
        private val barRect = RectF()
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }

        fun pushAmplitude(value: Float, active: Boolean) {
            isActive = active
            for (i in 0 until barCount - 1) {
                levels[i] = levels[i + 1]
            }
            levels[barCount - 1] = value.coerceIn(0.08f, 1f)
            invalidate()
        }

        fun resetIdle() {
            isActive = false
            for (i in 0 until barCount) {
                levels[i] = 0.12f
            }
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val step = w / barCount
            val barW = (step * 0.52f).coerceAtLeast(3f)
            val centerY = h / 2f
            val maxBarH = h * 0.86f
            val minBarH = KitCompat.dpF(context, 5f)
            val radius = barW / 2f

            for (i in 0 until barCount) {
                val lvl = levels[i]
                // Subtle center envelope when idle so it looks like a refined audio dock
                val idleWave = 0.12f + 0.10f * Math.abs(Math.sin(i * 0.45)).toFloat()
                val eff = if (isActive) lvl else idleWave
                val barH = (eff * maxBarH).coerceAtLeast(minBarH)
                val cx = (i + 0.5f) * step
                barPaint.color = if (isActive) {
                    if (eff > 0.65f) 0xFFEF4444.toInt() else accentColor
                } else {
                    KitCompat.withAlpha(idleColor, 0x44)
                }
                barRect.set(cx - barW / 2f, centerY - barH / 2f, cx + barW / 2f, centerY + barH / 2f)
                canvas.drawRoundRect(barRect, radius, radius, barPaint)
            }
        }
    }

    companion object {
        const val REQ_RECORD_AUDIO = 2001
    }
}
