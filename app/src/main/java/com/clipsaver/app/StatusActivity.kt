package com.clipsaver.app

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.util.Size
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.clipsaver.app.ui.AppBg
import com.clipsaver.app.ui.ClipSaverTheme
import com.clipsaver.app.ui.SurfaceCardBg
import com.clipsaver.app.ui.TextPrimary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Status(val uri: Uri, val name: String, val mime: String)

/** حالات الواتساب التي شاهدتها: تُقرأ من مجلد ‎.Statuses‎ بعد ما تعطي الإذن. */
class StatusActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { ClipSaverTheme { StatusScreen() } }
    }
}

@Composable
private fun StatusScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("statuses", Context.MODE_PRIVATE) }
    var folder by remember { mutableStateOf(prefs.getString("tree", null)?.let(Uri::parse)) }
    var items by remember { mutableStateOf(emptyList<Status>()) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!DocumentsContract.getTreeDocumentId(uri).endsWith(".Statuses")) {
            Toast.makeText(context, "اختر مجلد ‎.Statuses‎ نفسه", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        prefs.edit().putString("tree", uri.toString()).apply()
        folder = uri
    }

    fun pick(pkg: String, app: String) {
        picker.launch(
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Android/media/$pkg/$app/Media/.Statuses"
            )
        )
    }

    LaunchedEffect(folder) {
        items = folder?.let { withContext(Dispatchers.IO) { listStatuses(context, it) } }.orEmpty()
    }

    Column(Modifier.fillMaxSize().background(AppBg).systemBarsPadding().padding(12.dp)) {
        Text("حالات الواتساب (شاهد الحالة بالواتساب أولاً)", color = TextPrimary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { pick("com.whatsapp", "WhatsApp") }) { Text("واتساب") }
            Button(onClick = { pick("com.whatsapp.w4b", "WhatsApp Business") }) { Text("واتساب أعمال") }
        }
        if (folder != null && items.isEmpty()) Text("ماكو حالات حالياً", color = TextPrimary)
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(items, key = { it.uri.toString() }) { status ->
                val thumb by produceState<Bitmap?>(null, status.uri) {
                    value = withContext(Dispatchers.IO) {
                        runCatching {
                            context.contentResolver.loadThumbnail(status.uri, Size(300, 300), null)
                        }.getOrNull()
                    }
                }
                Box(
                    Modifier.aspectRatio(1f).background(SurfaceCardBg).clickable {
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                runCatching { saveStatus(context, status) }.isSuccess
                            }
                            Toast.makeText(
                                context,
                                if (ok) "انحفظت في التنزيلات / ClipSaver / WhatsApp" else "تعذر الحفظ",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    contentAlignment = Alignment.BottomCenter
                ) {
                    thumb?.let {
                        Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Text(if (status.mime.startsWith("video")) "▶ حفظ" else "حفظ", color = TextPrimary)
                }
            }
        }
    }
}

private fun listStatuses(context: Context, tree: Uri): List<Status> {
    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    val columns = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE
    )
    return runCatching {
        context.contentResolver.query(children, columns, null, null, null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val mime = c.getString(2) ?: continue
                    if (mime.startsWith("image/") || mime.startsWith("video/")) {
                        add(Status(DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)), c.getString(1), mime))
                    }
                }
            }
        }
    }.getOrNull().orEmpty()
}

private fun saveStatus(context: Context, status: Status) {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, status.name)
        put(MediaStore.MediaColumns.MIME_TYPE, status.mime)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/ClipSaver/WhatsApp")
    }
    val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("insert")
    resolver.openInputStream(status.uri)!!.use { input ->
        resolver.openOutputStream(target)!!.use { input.copyTo(it) }
    }
}
