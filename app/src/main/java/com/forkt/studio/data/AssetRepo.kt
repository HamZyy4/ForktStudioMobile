package com.forkt.studio.data

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.window.*
import androidx.compose.ui.text.font.FontWeight
import java.net.URL
import java.net.HttpURLConnection
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.GZIPInputStream
import com.forkt.studio.ui.theme.ForktColors

object AssetRepo {
    /** assetId -> segitiga (9 float per segitiga) dalam kotak -0.5..0.5 */
    val meshes = mutableStateMapOf<String, FloatArray>()
    var apiKey = ""  // hanya disimpan selama app berjalan

    init {
        /** Bentuk putar: daftar (tinggi, radius) mengelilingi sumbu. */
        fun lathe(rings: List<Pair<Float, Float>>, alongX: Boolean = false): FloatArray {
            val out = ArrayList<Float>()
            val n = 12
            fun add(r: Pair<Float, Float>, i: Int) {
                val a = i * 2 * Math.PI / n
                val x = (r.second * kotlin.math.cos(a)).toFloat()
                val z = (r.second * kotlin.math.sin(a)).toFloat()
                if (alongX) out.addAll(listOf(r.first, x, z)) else out.addAll(listOf(x, r.first, z))
            }
            for (j in 0 until rings.size - 1) for (i in 0 until n) {
                add(rings[j], i); add(rings[j], i + 1); add(rings[j + 1], i + 1)
                add(rings[j], i); add(rings[j + 1], i + 1); add(rings[j + 1], i)
            }
            return out.toFloatArray()
        }
        meshes["head"] = lathe(listOf(-.5f to 0f, -.5f to .34f, -.34f to .5f, .34f to .5f, .5f to .34f, .5f to 0f))
        meshes["cyl"] = lathe(listOf(-.5f to 0f, -.5f to .5f, .5f to .5f, .5f to 0f), true)
        meshes["ball"] = lathe((0..8).map { val a = Math.PI * it / 8; (-.5 * kotlin.math.cos(a)).toFloat() to (.5 * kotlin.math.sin(a)).toFloat() })
        val v = listOf("-- -", "+- -", "+- +", "-- +", "-+ +", "++ +")
        meshes["wedge"] = listOf(0,1,2, 0,2,3, 3,2,5, 3,5,4, 0,1,5, 0,5,4, 0,3,4, 1,2,5).flatMap { i ->
            val c = v[i]
            listOf(if (c[0] == '+') .5f else -.5f, if (c[1] == '+') .5f else -.5f, if (c[3] == '+') .5f else -.5f)
        }.toFloatArray()
    }

    private fun get(url: String, key: String?): ByteArray {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        if (key != null) c.setRequestProperty("x-api-key", key)
        check(c.responseCode == 200) { "HTTP ${c.responseCode} (cek API key, scope legacy-asset:manage, dan Asset ID)" }
        val b = c.inputStream.use { it.readBytes() }
        return if (b.size > 2 && b[0] == 0x1f.toByte() && b[1] == 0x8b.toByte()) GZIPInputStream(b.inputStream()).readBytes() else b
    }

    fun download(id: String, key: String): ByteArray {
        val json = org.json.JSONObject(String(get("https://apis.roblox.com/asset-delivery-api/v1/assetId/$id", key)))
        return get(json.getString("location"), null)
    }

    /** Mesh biner versi 2.00 - 5.00. */
    fun parseMesh(data: ByteArray): FloatArray {
        val version = String(data, 8, 4).toFloat()
        require(version >= 2f && version < 6f) { "Versi mesh $version belum didukung" }
        val b = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val h = b.getShort(13).toInt()
        var stride = 40
        var skin = 0
        var lods = 0
        val nv: Int
        val nf: Int
        if (version < 4f) {
            stride = data[15].toInt()
            val o = if (version < 3f) 17 else 21
            if (version >= 3f) lods = b.getShort(19).toInt()
            nv = b.getInt(o)
            nf = b.getInt(o + 4)
        } else {
            nv = b.getInt(17)
            nf = b.getInt(21)
            lods = b.getShort(25).toInt()
            if (b.getShort(27) > 0) skin = nv * 8
        }
        val verts = 13 + h
        val faces = verts + nv * stride + skin
        val count = if (lods > 1) b.getInt(faces + nf * 12 + 4).coerceIn(1, nf) else nf
        val pos = FloatArray(nv * 3) { b.getFloat(verts + (it / 3) * stride + (it % 3) * 4) }
        val lo = FloatArray(3) { a -> (0 until nv).minOf { pos[it * 3 + a] } }
        val span = FloatArray(3) { a -> ((0 until nv).maxOf { pos[it * 3 + a] } - lo[a]).coerceAtLeast(0.0001f) }
        val step = (count + 1199) / 1200
        val out = ArrayList<Float>()
        for (f in 0 until count step step) for (k in 0..2) {
            val v = b.getInt(faces + f * 12 + k * 4)
            for (a in 0..2) out.add((pos[v * 3 + a] - lo[a]) / span[a] - 0.5f)
        }
        return out.toFloatArray()
    }
}
