package com.hifami.autoharvest

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class TemplateItem(
    val id: String,
    val name: String,
    val fileName: String,
    val width: Int,
    val height: Int,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val enabled: Boolean
)

object TemplateStore {
    private const val META_FILE = "templates.json"
    private const val DIR_NAME = "templates"
    private const val DEFAULT_SEED_PREF = "hifami_default_seeded_v1"
    private const val DEFAULT_ASSET_PATH = "default_templates/harvest_sickle.png"
    private const val DEFAULT_SOURCE_W = 903
    private const val DEFAULT_SOURCE_H = 2000

    fun ensureDefaultsLoaded(context: Context) {
        val prefs = context.getSharedPreferences(DEFAULT_SEED_PREF, Context.MODE_PRIVATE)
        if (prefs.getBoolean("seeded", false)) return
        if (list(context).isNotEmpty()) {
            prefs.edit().putBoolean("seeded", true).apply()
            return
        }
        try {
            val bitmap = context.assets.open(DEFAULT_ASSET_PATH).use { stream ->
                BitmapFactory.decodeStream(stream)
            }
            if (bitmap != null) {
                add(
                    context = context,
                    name = "Thu hoạch (Liềm vàng)",
                    bitmap = bitmap,
                    sourceWidth = DEFAULT_SOURCE_W,
                    sourceHeight = DEFAULT_SOURCE_H
                )
                bitmap.recycle()
                prefs.edit().putBoolean("seeded", true).apply()
            }
        } catch (_: Exception) {
            // Keep app functional even if default asset fails to load.
        }
    }

    fun list(context: Context): MutableList<TemplateItem> {
        val file = metaFile(context)
        if (!file.exists()) return mutableListOf()

        val result = mutableListOf<TemplateItem>()
        try {
            val arr = JSONArray(file.readText())
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val item = TemplateItem(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    fileName = obj.getString("fileName"),
                    width = obj.getInt("width"),
                    height = obj.getInt("height"),
                    sourceWidth = obj.optInt("sourceWidth", 0),
                    sourceHeight = obj.optInt("sourceHeight", 0),
                    enabled = obj.optBoolean("enabled", true)
                )
                if (imageFile(context, item.fileName).exists()) {
                    result.add(item)
                }
            }
        } catch (_: Exception) {
            return mutableListOf()
        }
        return result
    }

    fun add(
        context: Context,
        name: String,
        bitmap: Bitmap,
        sourceWidth: Int,
        sourceHeight: Int
    ): TemplateItem {
        val id = UUID.randomUUID().toString()
        val fileName = "$id.png"
        val outFile = imageFile(context, fileName)
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }

        val item = TemplateItem(
            id = id,
            name = name.ifBlank { "Mẫu thu hoạch" },
            fileName = fileName,
            width = bitmap.width,
            height = bitmap.height,
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            enabled = true
        )

        val current = list(context)
        current.add(item)
        saveMeta(context, current)
        return item
    }

    fun setEnabled(context: Context, id: String, enabled: Boolean) {
        val current = list(context).map {
            if (it.id == id) it.copy(enabled = enabled) else it
        }
        saveMeta(context, current)
    }

    fun delete(context: Context, id: String) {
        val current = list(context)
        val removed = current.firstOrNull { it.id == id }
        if (removed != null) {
            imageFile(context, removed.fileName).delete()
        }
        current.removeAll { it.id == id }
        saveMeta(context, current)
    }

    fun loadBitmap(context: Context, item: TemplateItem): Bitmap? {
        val file = imageFile(context, item.fileName)
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    private fun saveMeta(context: Context, items: List<TemplateItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            val obj = JSONObject()
                .put("id", item.id)
                .put("name", item.name)
                .put("fileName", item.fileName)
                .put("width", item.width)
                .put("height", item.height)
                .put("sourceWidth", item.sourceWidth)
                .put("sourceHeight", item.sourceHeight)
                .put("enabled", item.enabled)
            arr.put(obj)
        }
        metaFile(context).writeText(arr.toString())
    }

    private fun templateDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private fun metaFile(context: Context): File =
        File(templateDir(context), META_FILE)

    private fun imageFile(context: Context, fileName: String): File =
        File(templateDir(context), fileName)
}
