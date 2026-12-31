package io.github.stevelinux.splsense.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.stevelinux.splsense.R
import io.github.stevelinux.splsense.SavedSession
import io.github.stevelinux.splsense.SessionPhoto
import io.github.stevelinux.splsense.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Pictures of a session, numbered like their marks on the curve. */
@Composable
fun PhotoStrip(session: SavedSession, store: SessionStore, onRemove: (SessionPhoto) -> Unit) {
    var open by remember { mutableStateOf<Int?>(null) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(session.photos, key = { _, photo -> photo.file.name }) { i, photo ->
            Column(Modifier.clickable(role = Role.Button) { open = i }) {
                Box(Modifier.size(96.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    picture(photo.file, 300)?.let {
                        Image(
                            it.asImageBitmap(), stringResource(R.string.photo_description, i + 1),
                            Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        )
                    }
                }
                Text(
                    stringResource(R.string.photo_mark, i + 1) + " · " + duration(photo.second),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                )
            }
        }
    }

    val index = open?.takeIf { it < session.photos.size } ?: return
    val photo = session.photos[index]
    val context = LocalContext.current
    Dialog({ open = null }, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
            val how = if (photo.automatic) " · " + stringResource(R.string.photo_automatic) else ""
            Text(
                stringResource(R.string.photo_mark, index + 1) + " · " + duration(photo.second) + how,
                Modifier.padding(16.dp), color = Color.White,
            )
            Box(Modifier.weight(1f).fillMaxWidth()) {
                picture(photo.file, 1600)?.let {
                    Image(it.asImageBitmap(), stringResource(R.string.photo_description, index + 1), Modifier.fillMaxSize())
                }
            }
            Row(Modifier.fillMaxWidth().padding(8.dp), Arrangement.SpaceBetween) {
                val accent = Color(0xFF7FE3D4)
                TextButton({ open = null }) { Text(stringResource(R.string.camera_close), color = accent) }
                TextButton({ open = null; onRemove(photo) }) { Text(stringResource(R.string.photo_remove), color = accent) }
                TextButton({ context.startActivity(store.sharePhoto(photo)) }) {
                    Text(stringResource(R.string.camera_share), color = accent)
                }
            }
        }
    }
}

/** Null until it is loaded, or if the file cannot be read. */
@Composable
private fun picture(file: File, size: Int): Bitmap? = produceState<Bitmap?>(null, file, size) {
    value = withContext(Dispatchers.IO) { loadPicture(file, size) }
}.value

/** Decoded at no less than [size] pixels on the longer side, if it has that many. */
internal fun loadPicture(file: File, size: Int): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= size) sample *= 2
    return BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
}
