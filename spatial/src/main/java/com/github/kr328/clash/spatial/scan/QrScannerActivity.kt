package com.github.kr328.clash.spatial.scan

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.util.Size
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.github.kr328.clash.R
import com.github.kr328.clash.common.log.Log
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.CancellationException
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/** Result of [QrScannerActivity]. */
sealed interface ScanResult {
    data class Success(val text: String) : ScanResult
    data object Canceled : ScanResult
    data object NoPermission : ScanResult
    data class Error(val message: String) : ScanResult
}

class ScanQrCode : ActivityResultContract<Unit, ScanResult>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(context, QrScannerActivity::class.java)

    override fun parseResult(resultCode: Int, intent: Intent?): ScanResult {
        if (resultCode != Activity.RESULT_OK || intent == null) return ScanResult.Canceled
        intent.getStringExtra(EXTRA_TEXT)?.let { return ScanResult.Success(it) }
        if (intent.getBooleanExtra(EXTRA_NO_PERMISSION, false)) return ScanResult.NoPermission
        return ScanResult.Error(intent.getStringExtra(EXTRA_ERROR) ?: "unknown error")
    }
}

private const val EXTRA_TEXT = "text"
private const val EXTRA_NO_PERMISSION = "no_permission"
private const val EXTRA_ERROR = "error"

/**
 * Camera preview plus QR detection (CameraX + bundled ML Kit), with digital zoom.
 *
 * Swan's Android camera is a passthrough camera with fixed focus and no zoom. The
 * phone-app scanner used before (quickie) analysed 1280x720 frames, so a QR code had to
 * fill much of the view; here frames are analysed at 1920x1080, and zooming (one-hand drag
 * or scroll, up to 5x) crops the centre of the frame (preview and analysis alike) and
 * scales it up for ML Kit, so a code can be scanned without leaning in.
 */
class QrScannerActivity : ComponentActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var zoomLabel: TextView
    private lateinit var analysisExecutor: ExecutorService
    private val scanner: BarcodeScanner by lazy {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        )
    }
    private val prefs by lazy { getSharedPreferences("qr_scanner", MODE_PRIVATE) }

    /** Digital zoom; preview and analysis both show the centre 1/zoom of the frame. */
    @Volatile
    private var zoom = DEFAULT_ZOOM

    // One-pointer drag zoom (main thread).
    private var dragStartY = 0f
    private var dragStartZoom = DEFAULT_ZOOM
    private var dragging = false

    @Volatile
    private var startedAt = 0L
    @Volatile
    private var delivered = false
    @Volatile
    private var framesAnalysed = 0 // written on the analysis thread only

    // Reused for every frame, on the analysis thread.
    private var frame: Bitmap? = null
    private var zoomed: Bitmap? = null
    private val filter = Paint(Paint.FILTER_BITMAP_FLAG)

    private val cameraPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) startCamera() else finishWith(Intent().putExtra(EXTRA_NO_PERMISSION, true))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        analysisExecutor = Executors.newSingleThreadExecutor()
        setContentView(createContent())
        setZoom(prefs.getFloat(KEY_ZOOM, DEFAULT_ZOOM))

        val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) startCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!delivered) {
            // Back button or window closed: no result, which reads as "canceled".
            Log.i("QR scanner: closed after ${SystemClock.elapsedRealtime() - startedAt} ms at ${zoom}x, $framesAnalysed frames")
        }
        // Closing the scanner cancels a frame still being decoded; queue it behind that frame
        // on the analysis thread instead.
        analysisExecutor.execute { scanner.close() }
        analysisExecutor.shutdown()
    }

    private fun createContent(): FrameLayout {
        previewView = PreviewView(this).apply {
            // FIT_CENTER: the whole analysed frame is visible at 1x, so what is shown can be scanned.
            scaleType = PreviewView.ScaleType.FIT_CENTER
            // TextureView instead of SurfaceView, so the view can be scaled for the zoom.
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        // Clips the scaled preview to the window, and takes the zoom gestures.
        val previewFrame = FrameLayout(this).apply {
            addView(previewView, FrameLayout.LayoutParams(MATCH, MATCH))
            setOnTouchListener { view, event -> onZoomTouch(view.height, event) }
            setOnGenericMotionListener { _, event -> onZoomScroll(event) }
        }
        zoomLabel = TextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 20f
            setBackgroundColor(0x99000000.toInt())
            setPadding(24, 8, 24, 8)
        }

        val hint = TextView(this).apply {
            setText(R.string.qr_scan_hint)
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 16f
            gravity = Gravity.CENTER
        }

        // Small and in a corner: a full-width button along the bottom was hit by pinches meant
        // for the zoom drag (seen on a Swan).
        val cancel = Button(this).apply {
            setText(R.string.cancel)
            textSize = 20f
            minWidth = 220
            minHeight = 100
            setOnClickListener { finishWith(null) }
        }

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(0x99000000.toInt())
            setPadding(32, 24, 32, 24)
            addView(hint)
        }

        return FrameLayout(this).apply {
            setBackgroundColor(0xFF000000.toInt())
            addView(previewFrame, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(zoomLabel, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
            addView(cancel, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP or Gravity.END).apply {
                setMargins(0, 24, 24, 0)
            })
            addView(bottom, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM))
        }
    }

    /**
     * One-hand pinch (or poke) and drag: up zooms in, down zooms out. Dragging half the
     * preview's height doubles or halves the zoom. A second pointer ends the drag.
     */
    private fun onZoomTouch(height: Int, event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragStartY = event.y
                dragStartZoom = zoom
                dragging = true
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                dragging = false
                saveZoom()
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging && height > 0) {
                    val up = dragStartY - event.y
                    setZoom(dragStartZoom * 2f.pow(up / (height / 2f)))
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                saveZoom()
            }
        }
        return true
    }

    /** Scroll wheel or controller joystick: each step zooms by 15 %. */
    private fun onZoomScroll(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_SCROLL) return false

        val steps = event.getAxisValue(MotionEvent.AXIS_VSCROLL)
        if (steps == 0f) return false
        setZoom(zoom * 1.15f.pow(steps))
        saveZoom()
        return true
    }

    private fun setZoom(level: Float) {
        val clamped = level.coerceIn(MIN_ZOOM, MAX_ZOOM)
        zoom = clamped

        previewView.scaleX = clamped
        previewView.scaleY = clamped
        zoomLabel.text = String.format(Locale.ROOT, "%.1f×", clamped)
    }

    private fun saveZoom() {
        prefs.edit().putFloat(KEY_ZOOM, zoom).apply()
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = try {
                providerFuture.get()
            } catch (e: Exception) {
                finishWith(Intent().putExtra(EXTRA_ERROR, e.toString()))
                return@addListener
            }

            // The camera is EXTERNAL level: next to a preview stream, CameraX allows analysis
            // frames up to 1080p. 1920x1440 (4:3) is out of reach, and 4:3 falls back to
            // 1280x960; 16:9 1920x1080 gives 1.5x the pixels per degree of that (seen on a
            // Swan), trading some field of view across the short side.
            val largest = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(
                    ResolutionStrategy(
                        Size(1920, 1080),
                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER,
                    )
                )
                .build()

            val preview = Preview.Builder()
                .setResolutionSelector(largest)
                .build()
                .also { it.surfaceProvider = previewView.surfaceProvider }

            // RGBA, so the zoom can crop and scale with Canvas.
            val analysis = ImageAnalysis.Builder()
                .setResolutionSelector(largest)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            analysis.setAnalyzer(analysisExecutor, ::analyse)

            try {
                provider.unbindAll()
                startedAt = SystemClock.elapsedRealtime()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                Log.i("QR scanner: analysis ${analysis.resolutionInfo?.resolution}, preview ${preview.resolutionInfo?.resolution}, ${zoom}x")
            } catch (e: Exception) {
                Log.w("QR scanner: bind camera: $e", e)
                finishWith(Intent().putExtra(EXTRA_ERROR, e.toString()))
            }
        }, ContextCompat.getMainExecutor(this))
    }

    /** Runs on [analysisExecutor], one frame at a time. */
    private fun analyse(image: ImageProxy) {
        if (delivered) {
            image.close()
            return
        }

        val rotation = image.imageInfo.rotationDegrees
        val source = try {
            copyFrame(image)
        } finally {
            image.close()
        }
        val level = zoom
        val input = zoomIn(source, level)

        val codes = try {
            Tasks.await(scanner.process(InputImage.fromBitmap(input, rotation)))
        } catch (e: ExecutionException) {
            Log.w("QR scanner: ${e.cause ?: e}", e)
            return
        } catch (e: CancellationException) {
            return // scanner closed
        } catch (e: InterruptedException) {
            return
        }
        framesAnalysed++

        val text = codes.firstNotNullOfOrNull { it.rawValue } ?: return
        Log.i(
            "QR scanner: found after ${SystemClock.elapsedRealtime() - startedAt} ms, " +
                "$framesAnalysed frames of ${source.width}x${source.height} at ${level}x"
        )
        runOnUiThread { finishWith(Intent().putExtra(EXTRA_TEXT, text)) }
    }

    private fun copyFrame(image: ImageProxy): Bitmap {
        val plane = image.planes[0]
        if (plane.pixelStride != 4 || plane.rowStride != image.width * 4) {
            return image.toBitmap() // padded rows: let CameraX copy them
        }

        val bitmap = frame?.takeIf { it.width == image.width && it.height == image.height }
            ?: Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888).also { frame = it }
        plane.buffer.rewind()
        bitmap.copyPixelsFromBuffer(plane.buffer)
        return bitmap
    }

    /** Centre 1/[level] of [source], scaled back up to its size with bilinear filtering. */
    private fun zoomIn(source: Bitmap, level: Float): Bitmap {
        if (level <= 1f) return source

        val out = zoomed?.takeIf { it.width == source.width && it.height == source.height }
            ?: Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).also { zoomed = it }
        val width = (source.width / level).roundToInt()
        val height = (source.height / level).roundToInt()
        val left = (source.width - width) / 2
        val top = (source.height - height) / 2
        Canvas(out).drawBitmap(
            source,
            Rect(left, top, left + width, top + height),
            Rect(0, 0, out.width, out.height),
            filter,
        )
        return out
    }

    private fun finishWith(result: Intent?) {
        if (delivered) return
        delivered = true

        if (result == null) {
            Log.i("QR scanner: canceled after ${SystemClock.elapsedRealtime() - startedAt} ms at ${zoom}x")
            setResult(RESULT_CANCELED)
        } else {
            setResult(RESULT_OK, result)
        }
        finish()
    }

    private companion object {
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

        const val KEY_ZOOM = "zoom"
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 5f
        const val DEFAULT_ZOOM = 3f
    }
}
