package io.github.stevelinux.splsense

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID

/** A level measured at one spot; [x] and [y] run from 0 to 1 across the picture. */
data class PlanPoint(
    val x: Float,
    val y: Float,
    val laeq: Double,
    val lceq: Double,
    val lafMax: Double,
    val seconds: Int,
    val atMillis: Long,
    val note: String = "",
)

data class Plan(val id: String, val name: String, val points: List<PlanPoint> = emptyList())

/** Floor plans as a picture and a JSON file each, in private storage. */
class PlanStore(private val context: Context) {
    private val directory get() = File(context.filesDir, "plans").apply { mkdirs() }
    private fun pictureFile(id: String) = File(directory, "$id.jpg")
    private fun dataFile(id: String) = File(directory, "$id.json")

    fun list(): List<Plan> = directory.listFiles { f -> f.extension == "json" }.orEmpty()
        .sortedByDescending { it.lastModified() }
        .mapNotNull { file ->
            try {
                read(file.nameWithoutExtension, JSONObject(file.readText()))
            } catch (_: IOException) {
                null
            } catch (_: JSONException) {
                null
            }
        }

    /** Copies the picture, scaled down if very large. Null if it cannot be read. */
    fun create(name: String, uri: Uri): Plan? {
        val picture = try {
            decode(uri)
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } ?: return null
        return create(name, picture)
    }

    fun create(name: String, picture: Bitmap): Plan? {
        val plan = Plan(UUID.randomUUID().toString(), name)
        return try {
            pictureFile(plan.id).outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            save(plan)
            plan
        } catch (_: IOException) {
            delete(plan)
            null
        }
    }

    @Throws(IOException::class)
    fun save(plan: Plan) {
        val points = JSONArray()
        plan.points.forEach {
            points.put(
                JSONObject().put("x", it.x.toDouble()).put("y", it.y.toDouble())
                    .put("laeq", it.laeq).put("lceq", it.lceq).put("lafmax", it.lafMax)
                    .put("seconds", it.seconds).put("at", it.atMillis).put("note", it.note),
            )
        }
        // Written aside first, so a crash cannot leave half a file.
        val file = dataFile(plan.id)
        val draft = File(directory, "${plan.id}.tmp")
        draft.writeText(JSONObject().put("name", plan.name).put("points", points).toString())
        if (!draft.renameTo(file)) throw IOException("Cannot replace ${file.name}")
    }

    fun delete(plan: Plan) {
        pictureFile(plan.id).delete()
        dataFile(plan.id).delete()
    }

    fun picture(plan: Plan): Bitmap? = BitmapFactory.decodeFile(pictureFile(plan.id).path)

    private fun read(id: String, json: JSONObject): Plan {
        val points = json.getJSONArray("points")
        return Plan(
            id, json.getString("name"),
            List(points.length()) { i ->
                val p = points.getJSONObject(i)
                PlanPoint(
                    p.getDouble("x").toFloat(), p.getDouble("y").toFloat(),
                    p.getDouble("laeq"), p.getDouble("lceq"), p.getDouble("lafmax"),
                    p.getInt("seconds"), p.getLong("at"), p.optString("note"),
                )
            },
        )
    }

    private fun decode(uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                // JPEG has no transparency, and a transparent drawing would turn black.
                decoder.setPostProcessor { canvas ->
                    canvas.drawColor(android.graphics.Color.WHITE, android.graphics.PorterDuff.Mode.DST_OVER)
                    android.graphics.PixelFormat.OPAQUE
                }
                val largest = maxOf(info.size.width, info.size.height)
                if (largest > MAX_SIZE) {
                    decoder.setTargetSize(
                        (info.size.width * MAX_SIZE / largest).coerceAtLeast(1),
                        (info.size.height * MAX_SIZE / largest).coerceAtLeast(1),
                    )
                }
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_SIZE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return null
        val opaque = Bitmap.createBitmap(decoded.width, decoded.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(opaque).apply {
            drawColor(android.graphics.Color.WHITE)
            drawBitmap(decoded, 0f, 0f, null)
        }
        return opaque
    }

    private companion object {
        const val MAX_SIZE = 2400
    }
}
