package io.github.stevelinux.splsense

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import io.github.stevelinux.splsense.core.RoomFrame
import io.github.stevelinux.splsense.core.RoomItem
import io.github.stevelinux.splsense.core.RoomObject
import io.github.stevelinux.splsense.core.RoomSketch
import io.github.stevelinux.splsense.core.Spot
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

/** A room drawn in the app, and the part of it that the picture of the plan shows. */
data class DrawnRoom(val sketch: RoomSketch, val frame: RoomFrame = RoomFrame.around(sketch.corners))

data class Plan(
    val id: String,
    val name: String,
    val points: List<PlanPoint> = emptyList(),
    /** Null if the plan is an image chosen by the user. */
    val room: DrawnRoom? = null,
) {
    /** Changes the drawing; what has been measured stays where it was in the room. */
    fun redrawn(sketch: RoomSketch): Plan {
        val before = room ?: return this
        val spots = points.map { before.frame.spot(it.x.toDouble(), it.y.toDouble()) }
        val frame = RoomFrame.around(sketch.corners + spots)
        return copy(
            points = points.zip(spots) { point, spot ->
                val (x, y) = frame.fractions(spot)
                point.copy(x = x.toFloat(), y = y.toFloat())
            },
            room = DrawnRoom(sketch, frame),
        )
    }
}

/** Floor plans as a JSON file each, with a picture if they were not drawn in the app, in private storage. */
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

    /** A new room to draw. */
    fun create(name: String, sketch: RoomSketch): Plan? {
        val plan = Plan(UUID.randomUUID().toString(), name, room = DrawnRoom(sketch))
        return try {
            save(plan)
            plan
        } catch (_: IOException) {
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
        draft.writeText(JSONObject().put("name", plan.name).put("points", points).put("room", plan.room?.let(::write)).toString())
        if (!draft.renameTo(file)) throw IOException("Cannot replace ${file.name}")
    }

    fun delete(plan: Plan) {
        pictureFile(plan.id).delete()
        dataFile(plan.id).delete()
    }

    fun picture(plan: Plan): Bitmap? = BitmapFactory.decodeFile(pictureFile(plan.id).path)

    private fun write(room: DrawnRoom): JSONObject {
        fun pair(a: Double, b: Double) = JSONArray().put(a).put(b)
        val sketch = room.sketch
        val corners = JSONArray()
        sketch.corners.forEach { corners.put(pair(it.x, it.y)) }
        val objects = JSONArray()
        sketch.objects.forEach {
            objects.put(
                JSONObject().put("item", it.item.name).put("at", pair(it.at.x, it.at.y)).put("size", pair(it.width, it.depth))
                    .put("degrees", it.degrees).put("text", it.text),
            )
        }
        return JSONObject().put("corners", corners).put("objects", objects).put("free", sketch.freeCorners)
            .put("frame", pair(room.frame.x, room.frame.y).put(room.frame.width).put(room.frame.height))
    }

    private fun readRoom(json: JSONObject): DrawnRoom {
        fun spot(pair: JSONArray) = Spot(pair.getDouble(0), pair.getDouble(1))
        val corners = json.getJSONArray("corners")
        val objects = json.getJSONArray("objects")
        val frame = json.getJSONArray("frame")
        val sketch = RoomSketch(
            List(corners.length()) { spot(corners.getJSONArray(it)) },
            // A newer version may know objects that this one does not.
            List(objects.length()) { objects.getJSONObject(it) }.mapNotNull { thing ->
                val item = RoomItem.entries.find { it.name == thing.getString("item") } ?: return@mapNotNull null
                val size = spot(thing.getJSONArray("size"))
                RoomObject(item, spot(thing.getJSONArray("at")), size.x, size.y, thing.getDouble("degrees"), thing.optString("text"))
            },
            json.optBoolean("free"),
        )
        return DrawnRoom(sketch, RoomFrame(frame.getDouble(0), frame.getDouble(1), frame.getDouble(2), frame.getDouble(3)))
    }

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
            json.optJSONObject("room")?.let(::readRoom),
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
