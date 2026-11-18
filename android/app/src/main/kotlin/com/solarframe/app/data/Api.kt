package com.solarframe.app.data

import java.io.IOException
import java.net.HttpURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Thrown for anything the user can act on; [offline] means the server could not be reached at all. */
class ApiException(message: String, val offline: Boolean = false) : Exception(message)

/**
 * The engineering calculations, behind one interface. Two implementations answer the same calls with the same JSON:
 * [SolarApi] asks a Python server over HTTP, and LocalEngine runs the same Python inside the app on the phone.
 */
abstract class Engine {
    private val json = Json { ignoreUnknownKeys = true }

    /** Sends one request and returns the JSON (or csv / text) of a successful answer; throws [ApiException] otherwise. */
    protected abstract suspend fun request(method: String, path: String, body: String? = null): String

    protected fun errorText(text: String, code: Int): String {
        val msg = runCatching { (json.parseToJsonElement(text) as JsonObject).field("error").str() }.getOrNull()
        return if (!msg.isNullOrEmpty()) msg else "The calculation failed with error $code."
    }

    private fun parseObject(text: String): JsonObject =
        (try { json.parseToJsonElement(text) } catch (e: Exception) { throw ApiException("The app could not read the answer.") }) as? JsonObject
            ?: throw ApiException("The app could not read the answer.")

    suspend fun health(): Boolean = try {
        parseObject(request("GET", "/v1/health")).field("ok").bool()
    } catch (e: ApiException) {
        false
    }

    suspend fun site(lat: Double, lon: Double): SiteEstimate =
        parseSite(parseObject(request("GET", "/v1/site?lat=$lat&lon=$lon")))

    suspend fun evaluate(project: Project, level: Int? = null): DesignResult {
        val q = if (level != null) "?level=$level" else ""
        return parseDesign(parseObject(request("POST", "/v1/evaluate$q", project.toJson().toString())))
    }

    suspend fun shading(project: Project): ShadingResult =
        parseShading(parseObject(request("POST", "/v1/shading", project.toJson().toString())))

    /** Text of an export (BOM csv, STAAD file) to share. */
    suspend fun export(path: String): String = request("GET", path)
}

/** Client for a SolarFrame Python server (run on a PC or hosted). */
class SolarApi(var baseUrl: String) : Engine() {
    override suspend fun request(method: String, path: String, body: String?): String = withContext(Dispatchers.IO) {
        val base = baseUrl.trim().trimEnd('/')
        val conn = try {
            java.net.URI(base + path).toURL().openConnection() as HttpURLConnection
        } catch (e: ClassCastException) {
            throw ApiException("The server address must start with http:// or https://.", offline = true)
        } catch (e: Exception) {
            throw ApiException("The server address \"$base\" is not valid. Check it in Settings.", offline = true)
        }
        try {
            conn.requestMethod = method
            conn.connectTimeout = 8_000
            conn.readTimeout = 240_000
            conn.setRequestProperty("Accept", "application/json")
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            if (code !in 200..299) throw ApiException(errorText(text, code))
            text
        } catch (e: ApiException) {
            throw e
        } catch (e: IOException) {
            throw ApiException("Cannot reach the SolarFrame server at $base. Check that it is running and the address in Settings is right.", offline = true)
        } finally {
            conn.disconnect()
        }
    }
}
