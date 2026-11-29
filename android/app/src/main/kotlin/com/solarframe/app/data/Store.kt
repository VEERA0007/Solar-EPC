package com.solarframe.app.data

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Keeps the current project and the server address on the phone. Nothing leaves the device except calls to your own server. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("solarframe", Context.MODE_PRIVATE)

    fun loadProject(): Project = runCatching {
        val text = prefs.getString("project", null) ?: return Project()
        Project.fromJson(Json.parseToJsonElement(text) as JsonObject)
    }.getOrDefault(Project())

    fun saveProject(p: Project) {
        prefs.edit().putString("project", p.toJson().toString()).apply()
    }

    fun loadServer(): String = prefs.getString("server", DEFAULT_SERVER) ?: DEFAULT_SERVER

    fun saveServer(url: String) {
        prefs.edit().putString("server", url.trim()).apply()
    }

    /** false (default): calculate on this phone. true: ask the Python server whose address is saved. */
    fun loadUseServer(): Boolean = prefs.getBoolean("useServer", false)

    fun saveUseServer(on: Boolean) {
        prefs.edit().putBoolean("useServer", on).apply()
    }

    /** Ticked survey / inspection steps and the day the survey was signed off. */
    fun loadChecks(): Set<String> = prefs.getStringSet("checks", emptySet())?.toSet() ?: emptySet()

    fun saveChecks(c: Set<String>) {
        prefs.edit().putStringSet("checks", c.toSet()).apply()
    }

    fun loadCompletedAt(): String? = prefs.getString("completedAt", null)

    fun saveCompletedAt(v: String?) {
        prefs.edit().putString("completedAt", v).apply()
    }

    companion object {
        /** 10.0.2.2 is the host computer as seen from the Android emulator. On a real phone, use the computer's address. */
        const val DEFAULT_SERVER = "http://10.0.2.2:8080"
    }
}
