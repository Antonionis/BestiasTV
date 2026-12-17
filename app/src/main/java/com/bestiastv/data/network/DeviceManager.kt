package com.bestiastv.data.network

import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.util.UUID

data class DeviceLicenseStatus(
    val isBlocked: Boolean = false,
    val isPremium: Boolean = true,
    val deviceId: String = ""
)

data class QrCredentialsResult(
    val status: String = "",
    val metodo: String = "xtream",
    val url: String = "http://123123213.xyz/",
    val usuario: String = "",
    val password: String = ""
)

object DeviceManager {

    const val CONFIG_WEB_URL = "https://tivipro.duckdns.org/bestiastv/config.php"

    /**
     * Obtiene o genera el ID único de instalación asociado a este dispositivo (6 caracteres).
     */
    fun getDeviceId(context: Context): String {
        val prefs = context.getSharedPreferences("BestiasTV_device_prefs", Context.MODE_PRIVATE)
        var id = prefs.getString("device_id", "")
        if (id.isNullOrBlank() || id.length != 6) {
            val androidId = try {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            } catch (_: Exception) { null }

            val rawSeed = if (!androidId.isNullOrBlank() && androidId != "9774d56d682e549c") {
                androidId
            } else {
                UUID.randomUUID().toString().replace("-", "")
            }

            val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            val hash = kotlin.math.abs(rawSeed.hashCode().toLong())
            val sb = StringBuilder()
            var seed = hash
            for (i in 0 until 6) {
                val idx = ((seed + i * 31) % chars.length).toInt()
                sb.append(chars[idx])
                seed /= 7
            }
            id = sb.toString().uppercase()
            prefs.edit().putString("device_id", id).apply()
        }
        return id.uppercase()
    }

    /**
     * Devuelve el estado de licencia directamente como Premium activo sin consultar BD.
     */
    suspend fun verificarDispositivo(context: Context): DeviceLicenseStatus = withContext(Dispatchers.IO) {
        val deviceId = getDeviceId(context)
        DeviceLicenseStatus(
            isBlocked = false,
            isPremium = true,
            deviceId = deviceId
        )
    }

    /**
     * Consulta a la web config.php las credenciales enviadas por el usuario por QR.
     * Petición: https://tivipro.duckdns.org/bestiastv/config.php?id=[DEVICE_ID]&action=get
     */
    suspend fun pollQrLoginCredentials(context: Context): QrCredentialsResult? = withContext(Dispatchers.IO) {
        val deviceId = getDeviceId(context)
        val urlApi = "$CONFIG_WEB_URL?id=$deviceId&action=get"

        try {
            val client = NetworkModule.getOkHttpClient()
            val requestBuilder = Request.Builder()
                .url(urlApi)
                .get()
                .header("User-Agent", "BestiasTV-App")

            client.newCall(requestBuilder.build()).execute().use { response ->
                val responseText = response.body?.string() ?: ""
                val firstBrace = responseText.indexOf('{')
                val lastBrace = responseText.lastIndexOf('}')

                if (firstBrace >= 0 && lastBrace > firstBrace) {
                    val jsonStr = responseText.substring(firstBrace, lastBrace + 1)
                    val json = JSONObject(jsonStr)

                    val status = json.optString("status", "")
                    if ("success".equals(status, ignoreCase = true)) {
                        val usuario = json.optString("usuario", json.optString("username", "")).trim()
                        val password = json.optString("password", json.optString("pass", "")).trim()
                        val url = json.optString("url", "http://123123213.xyz/").trim()

                        if (usuario.isNotBlank() && password.isNotBlank()) {
                            return@withContext QrCredentialsResult(
                                status = "success",
                                metodo = "xtream",
                                url = if (url.isNotBlank()) url else "http://123123213.xyz/",
                                usuario = usuario,
                                password = password
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        null
    }

    /**
     * No envía datos a ninguna BD.
     */
    suspend fun pingManagementServer(
        context: Context,
        customUrl: String = ""
    ): Boolean = true
}
