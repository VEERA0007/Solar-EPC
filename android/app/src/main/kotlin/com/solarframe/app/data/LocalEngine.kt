package com.solarframe.app.data

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Runs the Python engines inside the app (Chaquopy), so no server and no internet are needed.
 * The Python side is solarframe/bridge.py, the same code the server uses.
 */
class LocalEngine(private val context: Context) : Engine() {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun request(method: String, path: String, body: String?): String = withContext(Dispatchers.Default) {
        val answer = try {
            if (!Python.isStarted()) Python.start(AndroidPlatform(context.applicationContext))
            Python.getInstance().getModule("solarframe.bridge").callAttr("call", method, path, body ?: "").toString()
        } catch (e: Exception) {
            throw ApiException("The calculation engine on this phone failed: ${e.message}")
        }
        val o = json.parseToJsonElement(answer) as JsonObject
        val status = o.field("status").int(500)
        val text = o.field("body").str()
        if (status !in 200..299) throw ApiException(errorText(text, status))
        text
    }
}
