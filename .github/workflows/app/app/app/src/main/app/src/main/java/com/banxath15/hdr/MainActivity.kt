package com.banxath15.hdr

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.RgbAdjustment
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer

@UnstableApi
class MainActivity : AppCompatActivity() {

    private var videoUri: Uri? = null
    private var audioUri: Uri? = null

    private lateinit var statusText: TextView
    private lateinit var exposureSeek: SeekBar

    private val pickVideo = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            videoUri = uri
            statusText.text = "Video dipilih: ${uri.lastPathSegment}"
        }
    }

    private val pickAudio = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            audioUri = uri
            statusText.text = "Audio dipilih: ${uri.lastPathSegment}"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 80, 48, 48)
        }

        statusText = TextView(this).apply {
            text = "Pilih video HDR10, opsional audio, lalu ekspor."
            textSize = 16f
        }

        val btnVideo = Button(this).apply {
            text = "Pilih Video HDR10"
            setOnClickListener { pickVideo.launch(arrayOf("video/*")) }
        }

        val btnAudio = Button(this).apply {
            text = "Pilih Sound / Musik (Opsional)"
            setOnClickListener { pickAudio.launch(arrayOf("audio/*")) }
        }

        val labelExposure = TextView(this).apply {
            text = "Grading (RGB Scale 0.5x - 1.5x)"
            setPadding(0, 32, 0, 8)
        }

        exposureSeek = SeekBar(this).apply {
            max = 100
            progress = 50
        }

        val btnExport = Button(this).apply {
            text = "Export Tetap HDR10"
            setOnClickListener { exportHdr10() }
        }

        root.addView(statusText)
        root.addView(btnVideo)
        root.addView(btnAudio)
        root.addView(labelExposure)
        root.addView(exposureSeek)
        root.addView(btnExport)
        setContentView(root)
    }

    private fun exportHdr10() {
        val srcVideo = videoUri
        if (srcVideo == null) {
            Toast.makeText(this, "Pilih video HDR10 dulu", Toast.LENGTH_SHORT).show()
            return
        }

        val scale = 0.5f + (exposureSeek.progress / 100f)
        val effects: List<Effect> = listOf(
            RgbAdjustment.Builder()
                .setRedScale(scale)
                .setGreenScale(scale)
                .setBlueScale(scale)
                .build()
        )

        val videoEditedItem = EditedMediaItem.Builder(MediaItem.fromUri(srcVideo))
            .setEffects(
                androidx.media3.transformer.Effects(
                    emptyList(),
                    effects
                )
            )
            .build()

        val sequences = mutableListOf<EditedMediaItemSequence>()
        sequences.add(EditedMediaItemSequence(listOf(videoEditedItem)))

        audioUri?.let { music ->
            val audioItem = EditedMediaItem.Builder(MediaItem.fromUri(music)).build()
            sequences.add(EditedMediaItemSequence(listOf(audioItem)))
        }

        val composition = Composition.Builder(sequences)
            .setHdrMode(Composition.HDR_MODE_KEEP_HDR)
            .build()

        val outputFile = createPendingVideoUri("HDR10_Export_${System.currentTimeMillis()}.mp4")
        if (outputFile == null) {
            statusText.text = "Gagal membuat file output di Movies."
            return
        }

        statusText.text = "Sedang memproses HDR10..."

        val transformer = Transformer.Builder(this)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    publishPendingVideo(outputFile)
                    runOnUiThread {
                        statusText.text = "Selesai! Tersimpan di Movies (HDR10)."
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    deletePendingVideo(outputFile)
                    runOnUiThread {
                        statusText.text = "Gagal export: ${exportException.message}"
                    }
                }
            })
            .build()

        transformer.start(composition, outputFile.path ?: return)
    }

    private fun createPendingVideoUri(displayName: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/HDR10Grader")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        return contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
    }

    private fun publishPendingVideo(uri: Uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.IS_PENDING, 0)
            }
            contentResolver.update(uri, values, null, null)
        }
    }

    private fun deletePendingVideo(uri: Uri) {
        contentResolver.delete(uri, null, null)
    }
}
