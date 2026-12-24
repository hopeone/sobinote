package com.hopeone.ollibudget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.abs
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun receiptFile(context: Context, name: String) = File(File(context.filesDir, "receipts"), name)
// 한 장인 기존 파일명과 여러 장인 순서 있는 파일명 목록을 같은 컬럼에서 읽는다.
internal fun receiptNames(value: String?): List<String> =
    value.orEmpty().split('|').filter { it.isNotBlank() && it != "." && it != ".." && File(it).name == it }

private fun appendReceipts(current: String?, added: List<String>): String =
    (receiptNames(current) + added).joinToString("|")

private fun newReceiptName() = "${UUID.randomUUID()}.jpg"

@Composable
internal fun ReceiptAttachment(name: String?, enabled: Boolean, loading: (Boolean) -> Unit, showSaveNotice: Boolean = false,
    change: (String?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    var viewing by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf(false) }
    // 선택한 URI의 접근권은 일시적이므로 저장 전에 앱 전용 폴더에 원본을 복사한다.
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            loading(true)
            scope.launch {
                val created = uris.map { it to newReceiptName() }
                try {
                    withContext(Dispatchers.IO) {
                        for ((uri, filename) in created) {
                            val file = receiptFile(context, filename)
                            file.parentFile?.mkdirs()
                            val input = context.contentResolver.openInputStream(uri) ?: throw IOException()
                            input.use { stream -> file.outputStream().use { stream.copyTo(it) } }
                        }
                    }
                    change(appendReceipts(name, created.map { it.second }))
                } catch (cancelled: CancellationException) {
                    created.forEach { receiptFile(context, it.second).delete() }
                    throw cancelled
                } catch (_: Exception) {
                    created.forEach { receiptFile(context, it.second).delete() }
                    error = true
                } finally {
                    loading(false)
                }
            }
        }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        cameraFile?.let { pending ->
            val file = receiptFile(context, pending)
            if (success && file.length() > 0) change(appendReceipts(name, listOf(pending))) else file.delete()
        }
        cameraFile = null
    }
    // 첨부 동작은 한 줄에 모으고 아이콘 크기와 터치 영역은 별도로 조절한다.
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.entry_receipt_label), Modifier.width(EntryLabelWidth),
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val action = Modifier.weight(1f).heightIn(min = CompactFieldHeight)
        val padding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
        val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        val colors = ButtonDefaults.outlinedButtonColors(containerColor = MaterialTheme.colorScheme.surface)
        OutlinedButton(modifier = action, enabled = enabled, contentPadding = padding,
            shape = MaterialTheme.shapes.medium, border = border, colors = colors,
            onClick = { gallery.launch("image/*") }) {
            Icon(painterResource(R.drawable.ic_budget_photo), null, Modifier.size(18.dp))
            Text(stringResource(R.string.entry_pick_photo), Modifier.padding(start = 4.dp))
        }
        Spacer(Modifier.width(8.dp))
        OutlinedButton(modifier = action, enabled = enabled, contentPadding = padding,
            shape = MaterialTheme.shapes.medium, border = border, colors = colors, onClick = {
            val pending = newReceiptName()
            val file = receiptFile(context, pending)
            try {
                file.parentFile?.mkdirs()
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.receipts", file)
                cameraFile = pending
                camera.launch(uri)
            } catch (_: Exception) {
                cameraFile = null
                file.delete()
                error = true
            }
        }) {
            Icon(painterResource(R.drawable.ic_budget_camera), null, Modifier.size(18.dp))
            Text(stringResource(R.string.entry_take_photo), Modifier.padding(start = 4.dp))
        }
    }
    val attached = receiptNames(name)
    if (attached.isNotEmpty()) {
        if (showSaveNotice) Text(
            stringResource(R.string.receipt_editor_attached, attached.size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row {
            TextButton(onClick = { viewing = true }) { Text("첨부 사진 보기") }
            TextButton(onClick = { change(null) }, enabled = enabled) { Text("첨부 제거") }
        }
        if (viewing) ReceiptViewer(attached) { viewing = false }
    }
    if (error) AlertDialog(
        onDismissRequest = { error = false },
        title = { Text("영수증 사진을 불러올 수 없습니다.") },
        confirmButton = { TextButton(onClick = { error = false }) { Text("확인") } }
    )
}

private data class LoadedReceipt(val bitmap: Bitmap?)

@Composable
private fun receiptImage(name: String, limit: Int): State<LoadedReceipt?> {
    val context = LocalContext.current
    return produceState<LoadedReceipt?>(null, name, limit) {
        value = null
        value = withContext(Dispatchers.IO) {
            val file = receiptFile(context, name)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > limit) sample *= 2
            LoadedReceipt(BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }))
        }
    }
}

@Composable
internal fun ReceiptThumbnail(name: String, open: (() -> Unit)?) {
    // 목록의 표시 크기와 디코딩 크기를 별도로 지정한다. 원본 파일에는 기록하지 않는다.
    val bitmap by receiptImage(name, limit = 144)
    bitmap?.bitmap?.let {
        val action = if (open == null) Modifier else Modifier.clickable(role = Role.Button, onClick = open)
        Image(it.asImageBitmap(), stringResource(R.string.receipt_thumbnail),
            Modifier.fillMaxSize().then(action), contentScale = ContentScale.Crop)
    }
}

@Composable
internal fun ReceiptViewer(names: List<String>, close: () -> Unit) {
    if (names.isEmpty()) return
    val pager = rememberPagerState { names.size }
    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    BudgetIconButton(R.drawable.ic_budget_back, R.string.entry_back, action = close)
                    if (names.size > 1) Text(stringResource(R.string.receipt_page, pager.currentPage + 1, names.size),
                        Modifier.padding(end = 16.dp))
                }
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                    ReceiptPage(names[page])
                }
            }
        }
    }
}

@Composable
private fun ReceiptPage(name: String) {
    val image by receiptImage(name, limit = 4096)
    var scale by remember(name) { mutableFloatStateOf(1f) }
    var offset by remember(name) { mutableStateOf(Offset.Zero) }
    Box(
        Modifier.fillMaxSize().pointerInput(name) {
            awaitEachGesture {
                var multiTouch = false
                var verticalPan: Boolean? = null
                var movement = Offset.Zero
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    multiTouch = multiTouch || event.changes.count { it.pressed } > 1
                    val delta = event.calculatePan()
                    if (!multiTouch && scale > 1f && verticalPan == null) {
                        movement += delta
                        if (movement.getDistance() > viewConfiguration.touchSlop) {
                            verticalPan = abs(movement.y) > abs(movement.x)
                        }
                    }
                    // 두 손가락은 확대·이동, 한 손가락의 좌우 드래그는 확대 상태에서도 사진 넘기기에 사용한다.
                    if (multiTouch || verticalPan == true) {
                        scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                        val pan = offset + delta
                        val maxX = size.width * (scale - 1f) / 2
                        val maxY = size.height * (scale - 1f) / 2
                        offset = Offset(pan.x.coerceIn(-maxX, maxX), pan.y.coerceIn(-maxY, maxY))
                        event.changes.filter { it.position != it.previousPosition }.forEach { it.consume() }
                    }
                } while (event.changes.any { it.pressed })
            }
        }, contentAlignment = Alignment.Center
    ) {
        val bitmap = image?.bitmap
        if (bitmap != null) Image(
            bitmap.asImageBitmap(), stringResource(R.string.receipt_original),
            Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)
        ) else if (image != null) Text(stringResource(R.string.receipt_load_error))
    }
}
