package com.tumbuhsehat.posyandu.data.local

import android.content.Context
import android.content.SharedPreferences

class SessionManager(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "tumbuhsehat_session"
        private const val KEY_TOKEN = "jwt_token"
        private const val KEY_KADER_ID = "kader_id"
        private const val KEY_KADER_NAMA = "kader_nama"
        private const val KEY_KADER_EMAIL = "kader_email"
        private const val KEY_POSYANDU_ID = "posyandu_id"
        private const val KEY_POSYANDU_NAMA = "posyandu_nama"
        private const val KEY_WILAYAH_DESA = "wilayah_desa"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_SERVER_HOST = "custom_server_host"
        private const val KEY_SERVER_PORT = "custom_server_port"
    }

    fun saveSession(
        token: String,
        kaderId: Int,
        kaderNama: String,
        posyanduId: Int,
        posyanduNama: String,
        kaderEmail: String = "",
        wilayahDesa: String = "Desa Dringu"
    ) {
        prefs.edit().apply {
            putString(KEY_TOKEN, token)
            putInt(KEY_KADER_ID, kaderId)
            putString(KEY_KADER_NAMA, kaderNama)
            if (kaderEmail.isNotBlank()) putString(KEY_KADER_EMAIL, kaderEmail)
            putInt(KEY_POSYANDU_ID, posyanduId)
            putString(KEY_POSYANDU_NAMA, posyanduNama)
            putString(KEY_WILAYAH_DESA, wilayahDesa)
            putBoolean(KEY_IS_LOGGED_IN, true)
            apply()
        }
    }

    fun clearSession() {
        val savedHost = serverHost
        val savedPort = serverPort
        prefs.edit().clear().apply()
        serverHost = savedHost
        serverPort = savedPort
    }

    val isLoggedIn: Boolean
        get() = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    val token: String?
        get() = prefs.getString(KEY_TOKEN, null)

    val bearerToken: String?
        get() = token?.let { "Bearer $it" }

    val kaderId: Int
        get() = prefs.getInt(KEY_KADER_ID, -1)

    val kaderNama: String
        get() = prefs.getString(KEY_KADER_NAMA, "Kader") ?: "Kader"

    val kaderEmail: String
        get() = prefs.getString(KEY_KADER_EMAIL, "kader@tumbuhsehat.id") ?: "kader@tumbuhsehat.id"

    val posyanduId: Int
        get() = prefs.getInt(KEY_POSYANDU_ID, -1)

    val posyanduNama: String
        get() = prefs.getString(KEY_POSYANDU_NAMA, "Posyandu Mawar 1") ?: "Posyandu Mawar 1"

    val wilayahDesa: String
        get() = prefs.getString(KEY_WILAYAH_DESA, "Desa Dringu") ?: "Desa Dringu"

    var serverHost: String
        get() = prefs.getString(KEY_SERVER_HOST, "192.168.100.199") ?: "192.168.100.199"
        set(value) {
            prefs.edit().putString(KEY_SERVER_HOST, value.trim()).apply()
        }

    var serverPort: String
        get() = prefs.getString(KEY_SERVER_PORT, "3000") ?: "3000"
        set(value) {
            prefs.edit().putString(KEY_SERVER_PORT, value.trim()).apply()
        }

    val customBaseUrl: String
        get() = "http://${serverHost}:${serverPort}/api/v1/"
}
