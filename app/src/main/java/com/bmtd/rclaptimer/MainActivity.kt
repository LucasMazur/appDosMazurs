package com.bmtd.rclaptimer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.content.Intent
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

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var status: TextView
    private lateinit var currentLap: TextView
    private lateinit var lastLap: TextView
    private lateinit var lapList: ListView
    private lateinit var startButton: Button
    private lateinit var resetButton: Button
    private lateinit var cameraExecutor: ExecutorService
    private lateinit var visualMatcher: CarVisualMatcher

    private var running = false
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
        cameraExecutor = Executors.newSingleThreadExecutor()
        visualMatcher = CarVisualMatcher(this, GarageDb(this))

        findViewById<Button>(R.id.garageButton).setOnClickListener {
            startActivity(Intent(this, GarageActivity::class.java))
        }
        findViewById<Button>(R.id.familyMembersButton).setOnClickListener {
            startActivity(Intent(this, FamilyMembersActivity::class.java))
        }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, laps)
        lapList.adapter = adapter

        startButton.setOnClickListener {
            running = !running
            if (running) {
                lapStart = SystemClock.elapsedRealtime()
                lapNumber = 0
                startButton.text = "PAUSAR"
                currentLap.text = "CORRIDA EM ANDAMENTO"
                status.text = "Reconhecimento visual ativo • carrinhos da garagem"
            } else {
                startButton.text = "RETOMAR"
                currentLap.text = "CORRIDA PAUSADA"
                status.text = "Cronômetro pausado"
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
            status.text = "Pronto • reconhecimento visual pela garagem"
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), 41)
    }

    override fun onResume() {
        super.onResume()
        // Refresh the reference-photo set after returning from the garage.
        if (::visualMatcher.isInitialized) visualMatcher = CarVisualMatcher(this, GarageDb(this))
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
                    if (running && visualMatcher.detectPassage(image)) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastTrigger > 1800) {
                            lastTrigger = now
                            // Classify on the analyzer thread while the camera frame is available.
                            val match = visualMatcher.identify(image)
                            runOnUiThread { recordLap(now, match) }
                        }
                    }
                } catch (_: Exception) {
                    // Keep camera analysis alive if a frame cannot be processed.
                } finally {
                    image.close()
                }
            }
            try {
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                status.text = "Câmera ativa • aguardando passagem na linha"
            } catch (e: Exception) {
                status.text = "Falha ao abrir câmera: ${e.localizedMessage}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun recordLap(now: Long, match: CarVisualMatcher.Match) {
        if (!running) return
        lapNumber++
        val lapMs = now - lapStart
        lapStart = now
        val formatted = formatTime(lapMs)
        val carLabel = "${match.name} (${match.color})"
        laps.add(0, "Volta $lapNumber • $carLabel • $formatted")
        adapter.notifyDataSetChanged()
        currentLap.text = formatted
        status.text = "Carrinho identificado: ${match.name} • distância visual: ${String.format(Locale.US, "%.3f", match.distance)}"
        val best = laps.mapNotNull { it.substringAfterLast("•").trim().toLapMs() }.minOrNull()
        lastLap.text = "Última volta: $formatted   |   Melhor: ${best?.let { formatTime(it) } ?: formatted}"
    }

    private fun String.toLapMs(): Long? {
        val parts = split(":")
        if (parts.size != 2) return null
        return parts[0].toLongOrNull()?.times(60000)
            ?.plus((parts[1].replace(",", ".").toDoubleOrNull()?.times(1000))?.toLong() ?: 0)
    }

    private fun formatTime(ms: Long): String =
        String.format(Locale.US, "%02d:%06.3f", ms / 60000, (ms % 60000) / 1000.0)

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
