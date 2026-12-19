package com.bmtd.rclaptimer

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var status: TextView
    private lateinit var currentLap: TextView
    private lateinit var lastLap: TextView
    private lateinit var lapList: ListView
    private lateinit var startButton: Button
    private lateinit var resetButton: Button
    private lateinit var colorSpinner: Spinner
    private lateinit var cameraExecutor: ExecutorService

    private val colors = listOf("Vermelho", "Azul", "Verde", "Amarelo", "Laranja", "Roxo")
    private val hsv = FloatArray(3)
    private var selectedHue = 0f
    private var running = false
    private var startTime = 0L
    private var lastTrigger = 0L
    private var lapStart = 0L
    private var lapNumber = 0
    private val laps = mutableListOf<String>()
    private lateinit var adapter: ArrayAdapter<String>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        previewView = findViewById(R.id.preview)
        status = findViewById(R.id.status)
        currentLap = findViewById(R.id.currentLap)
        lastLap = findViewById(R.id.lastLap)
        lapList = findViewById(R.id.lapList)
        startButton = findViewById(R.id.startButton)
        resetButton = findViewById(R.id.resetButton)
        colorSpinner = findViewById(R.id.colorSpinner)
        cameraExecutor = Executors.newSingleThreadExecutor()

        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, laps)
        lapList.adapter = adapter
        colorSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, colors)
        colorSpinner.setSelection(0)
        colorSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) {}
            override fun onItemSelected(parent: AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                selectedHue = when(position) {
                    0 -> 0f       // red
                    1 -> 210f     // blue
                    2 -> 120f     // green
                    3 -> 55f      // yellow
                    4 -> 25f      // orange
                    else -> 275f  // purple
                }
                status.text = "Detectando cor: ${colors[position]} • ajuste o enquadramento"
            }
        }
        startButton.setOnClickListener {
            running = !running
            if (running) {
                startTime = SystemClock.elapsedRealtime()
                lapStart = startTime
                lapNumber = 0
                startButton.text = "PAUSAR"
                currentLap.text = "CORRIDA EM ANDAMENTO"
            } else {
                startButton.text = "RETOMAR"
                currentLap.text = "CORRIDA PAUSADA"
            }
        }
        resetButton.setOnClickListener {
            running = false
            lapNumber = 0
            laps.clear()
            adapter.notifyDataSetChanged()
            startButton.text = "INICIAR"
            currentLap.text = "PRONTO PARA INICIAR"
            lastLap.text = "Última volta: —   |   Melhor: —"
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 41)
        }
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val provider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(cameraExecutor) { image ->
                try {
                    if (running && detectTargetColorAtLine(image)) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastTrigger > 1800) {
                            lastTrigger = now
                            runOnUiThread { recordLap(now) }
                        }
                    }
                } finally {
                    image.close()
                }
            }
            try {
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                status.text = "Câmera ativa • linha vermelha no centro da imagem"
            } catch (e: Exception) {
                status.text = "Falha ao abrir câmera: ${e.localizedMessage}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    // Samples pixels in a narrow vertical band centered on the virtual finish line.
    // The threshold is intentionally a first-pass heuristic; lighting and track colors affect it.
    private fun detectTargetColorAtLine(image: ImageProxy): Boolean {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val width = image.width
        val height = image.height
        val centerY = height / 2
        val band = (height * 0.035f).toInt().coerceAtLeast(4)
        var matches = 0
        var samples = 0
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        val yRow = yPlane.rowStride
        val yPixel = yPlane.pixelStride
        val uRow = uPlane.rowStride
        val uPixel = uPlane.pixelStride
        val vRow = vPlane.rowStride
        val vPixel = vPlane.pixelStride

        // Walk the horizontal virtual finish line across the image; skip pixels for speed.
        for (x in 0 until width step 4) {
            for (y in (centerY - band).coerceAtLeast(0) until (centerY + band).coerceAtMost(height) step 4) {
                val yi = y * yRow + x * yPixel
                val uvX = x / 2
                val uvY = y / 2
                val ui = uvY * uRow + uvX * uPixel
                val vi = uvY * vRow + uvX * vPixel
                if (yi >= yBuffer.limit() || ui >= uBuffer.limit() || vi >= vBuffer.limit()) continue
                val yy = (yBuffer.get(yi).toInt() and 0xff)
                val uu = (uBuffer.get(ui).toInt() and 0xff) - 128
                val vv = (vBuffer.get(vi).toInt() and 0xff) - 128
                val r = (yy + 1.402 * vv).toInt().coerceIn(0,255)
                val g = (yy - 0.344136 * uu - 0.714136 * vv).toInt().coerceIn(0,255)
                val b = (yy + 1.772 * uu).toInt().coerceIn(0,255)
                Color.RGBToHSV(r, g, b, hsv)
                val hueDiff = abs(hsv[0] - selectedHue).let { minOf(it, 360f - it) }
                val saturated = hsv[1] > 0.42f
                val bright = hsv[2] > 0.22f
                val hueMatch = hueDiff < if (selectedHue == 0f) 28f else 24f
                if (saturated && bright && hueMatch) matches++
                samples++
            }
        }
        return samples > 0 && matches >= 14 && matches.toFloat() / samples > 0.012f
    }

    private fun recordLap(now: Long) {
        if (!running) return
        lapNumber++
        val lapMs = now - lapStart
        lapStart = now
        val formatted = formatTime(lapMs)
        val name = colors[colorSpinner.selectedItemPosition]
        laps.add(0, "Volta $lapNumber • $name • $formatted")
        adapter.notifyDataSetChanged()
        currentLap.text = formatted
        val best = laps.mapNotNull { it.substringAfter("• ").substringAfter("• ").trim().toLapMs() }.minOrNull()
        lastLap.text = "Última volta: $formatted   |   Melhor: ${best?.let { formatTime(it) } ?: formatted}"
    }

    private fun String.toLapMs(): Long? {
        val parts = split(":")
        if (parts.size != 2) return null
        return parts[0].toLongOrNull()?.times(60000)?.plus((parts[1].replace(",", ".").toDoubleOrNull()?.times(1000))?.toLong() ?: 0)
    }

    private fun formatTime(ms: Long): String {
        val minutes = ms / 60000
        val seconds = (ms % 60000) / 1000.0
        return String.format(Locale.US, "%02d:%06.3f", minutes, seconds)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) startCamera()
        else status.text = "Permissão da câmera necessária para cronometrar"
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
    }
}
