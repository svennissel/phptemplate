package it.nissel.einkauf.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.scale
import it.nissel.einkauf.R
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Quadratischer Ausschnitt in Bildpunkten: Mitte und Vergrößerung gegenüber dem größtmöglichen Quadrat. */
data class CropArea(val center: Offset, val zoom: Float) {
    fun size(width: Int, height: Int): Float = min(width, height) / zoom

    /** Verschiebt und vergrößert, ohne dass der Ausschnitt über den Bildrand ragt. */
    fun move(pan: Offset, zoomChange: Float, width: Int, height: Int): CropArea {
        val zoom = (zoom * zoomChange).coerceIn(1f, MAX_ZOOM)
        val half = min(width, height) / zoom / 2
        return CropArea(
            Offset(
                (center.x - pan.x).coerceIn(half, max(half, width - half)),
                (center.y - pan.y).coerceIn(half, max(half, height - half)),
            ),
            zoom,
        )
    }

    companion object {
        const val MAX_ZOOM = 8f
        fun full(width: Int, height: Int) = CropArea(Offset(width / 2f, height / 2f), 1f)
    }
}

private const val MAX_SIDE = 2048
private const val RESULT_SIDE = 512

private suspend fun loadBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        // ImageDecoder berücksichtigt die Ausrichtung der Kamera.
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_SIDE) {
                val scale = MAX_SIDE.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
            }
        }
    }.getOrNull()
}

private suspend fun cut(bitmap: Bitmap, area: CropArea): ByteArray = withContext(Dispatchers.Default) {
    val size = area.size(bitmap.width, bitmap.height).roundToInt().coerceIn(1, min(bitmap.width, bitmap.height))
    val x = (area.center.x - size / 2f).roundToInt().coerceIn(0, bitmap.width - size)
    val y = (area.center.y - size / 2f).roundToInt().coerceIn(0, bitmap.height - size)
    val result = Bitmap.createBitmap(bitmap, x, y, size, size).scale(RESULT_SIDE, RESULT_SIDE)
    ByteArrayOutputStream().also { result.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CropScreen(uri: Uri, close: () -> Unit, upload: suspend (ByteArray) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var area by remember { mutableStateOf<CropArea?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    BackHandler(onBack = close)
    LaunchedEffect(uri) {
        val loaded = loadBitmap(context, uri)
        if (loaded == null) error = "Das Bild lässt sich nicht öffnen."
        area = loaded?.let { CropArea.full(it.width, it.height) }
        bitmap = loaded
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Bild zuschneiden") },
                navigationIcon = { IconButton(close) { Icon(painterResource(R.drawable.ic_back), "Abbrechen") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).padding(16.dp).fillMaxSize(),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterHorizontally,
        ) {
            val image = bitmap
            val current = area
            if (image == null || current == null) {
                if (error == null) CircularProgressIndicator()
            } else {
                CropCanvas(image, current) { area = it }
                // Ersatz für die Zwei-Finger-Geste
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    FilledTonalIconButton({ area = current.move(Offset.Zero, 1 / 1.25f, image.width, image.height) }, enabled = current.zoom > 1f) {
                        Icon(painterResource(R.drawable.ic_remove), "Verkleinern")
                    }
                    FilledTonalIconButton({ area = current.move(Offset.Zero, 1.25f, image.width, image.height) }, enabled = current.zoom < CropArea.MAX_ZOOM) {
                        Icon(painterResource(R.drawable.ic_add), "Vergrößern")
                    }
                }
                Button({
                    scope.launch {
                        busy = true
                        error = null
                        try {
                            upload(cut(image, area!!))
                            close()
                        } catch (e: Exception) {
                            if (e is CancellationException) throw e
                            error = userMessage(e)
                        } finally {
                            busy = false
                        }
                    }
                }, Modifier.fillMaxWidth(), enabled = !busy) { Text(if (busy) "Speichern …" else "Speichern") }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun CropCanvas(bitmap: Bitmap, area: CropArea, onChange: (CropArea) -> Unit) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var side by remember { mutableFloatStateOf(1f) }
    val latest = remember { mutableStateOf(area) }
    latest.value = area
    Box(Modifier.widthIn(max = 480.dp).fillMaxWidth().aspectRatio(1f).clipToBounds()) {
        Canvas(
            Modifier.fillMaxSize()
                .semantics { contentDescription = "Ausschnitt, mit zwei Fingern vergrößern" }
                .pointerInput(bitmap) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val pixels = latest.value.size(bitmap.width, bitmap.height) / side
                        latest.value = latest.value.move(pan * pixels, zoom, bitmap.width, bitmap.height)
                        onChange(latest.value)
                    }
                },
        ) {
            side = size.width
            val source = area.size(bitmap.width, bitmap.height)
            drawImage(
                image,
                srcOffset = IntOffset((area.center.x - source / 2).roundToInt(), (area.center.y - source / 2).roundToInt()),
                srcSize = IntSize(source.roundToInt(), source.roundToInt()),
                dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
            )
            // Außerhalb des Kreises abdunkeln, so wie das Bild später erscheint.
            val shade = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, Size(size.width, size.height)))
                addOval(Rect(Offset.Zero, Size(size.width, size.height)))
            }
            drawPath(shade, Color.Black.copy(alpha = 0.5f))
        }
    }
}
