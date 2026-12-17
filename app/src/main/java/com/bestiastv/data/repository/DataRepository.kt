package com.bestiastv.data.repository

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import com.bestiastv.model.AuthResponse
import com.bestiastv.model.Category
import com.bestiastv.model.CategoryType
import com.bestiastv.model.Episode
import com.bestiastv.model.EpgProgram
import com.bestiastv.model.LiveChannel
import com.bestiastv.model.Series
import com.bestiastv.model.SportsEvent
import com.bestiastv.model.VodMovie
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

enum class DataSourceMode {
    MOCK,
    XTREAM,
    M3U
}

enum class EpgSourceMode {
    BestiasTV,
    PROVIDER
}

data class XtreamServerAccount(
    val serverUrl: String,
    val username: String,
    val password: String,
    val authResponse: AuthResponse? = null
)

data class SearchResult(
    val channels: List<LiveChannel> = emptyList(),
    val movies: List<VodMovie> = emptyList(),
    val series: List<Series> = emptyList()
)

interface DataRepository {
    val isLoggedIn: StateFlow<Boolean>
    val activeMode: StateFlow<DataSourceMode>
    val activeXtreamAccount: StateFlow<XtreamServerAccount?>
    val activePlaylist: StateFlow<com.bestiastv.model.SavedPlaylist?>
    val isDohEnabled: StateFlow<Boolean>
    val epgSourceMode: StateFlow<EpgSourceMode>
    val isPremium: StateFlow<Boolean>

    fun setDohEnabled(enabled: Boolean)
    fun setEpgSourceMode(mode: EpgSourceMode)
    fun setPremiumStatus(isPremium: Boolean)
    fun getOkHttpClient(): okhttp3.OkHttpClient
    fun getPlayerOkHttpClient(): okhttp3.OkHttpClient

    fun saveSession(serverUrl: String, username: String, pass: String, authResponse: AuthResponse? = null)
    fun clearSession()

    suspend fun setMode(mode: DataSourceMode)
    suspend fun connectXtreamServer(serverUrl: String, username: String, password: String): Result<AuthResponse>
    suspend fun loadM3uFromUrl(url: String): Result<Unit>
    suspend fun loadM3uFromText(content: String): Result<Unit>

    suspend fun getLiveCategories(): List<Category>
    suspend fun getLiveChannels(categoryId: String? = null): List<LiveChannel>
    suspend fun getVodCategories(): List<Category>
    suspend fun getVodMovies(categoryId: String? = null): List<VodMovie>
    suspend fun getSeriesCategories(): List<Category>
    suspend fun getSeriesList(categoryId: String? = null): List<Series>
    suspend fun getSeriesEpisodes(seriesId: String): List<Episode>
    suspend fun getEpgForChannel(channelId: String, streamId: String? = null, forceProvider: Boolean = false): List<EpgProgram>
    suspend fun getSportsEvents(): List<SportsEvent>

    fun searchContent(query: String): SearchResult
    fun toggleFavoriteChannel(channelId: String)
    fun toggleFavoriteMovie(movieId: String)
    fun toggleFavoriteSeries(seriesId: String)
    fun getFavoriteChannels(): List<LiveChannel>
    fun getFavoriteMovies(): List<VodMovie>
    fun getFavoriteSeries(): List<Series>

    suspend fun refreshData()
    fun getHiddenCategoryIds(): Set<String>
    fun toggleCategoryHidden(categoryId: String)
    suspend fun getAllLiveCategories(): List<Category>
    fun getCategoryOrder(): List<String>
    fun saveCategoryOrder(order: List<String>)
    suspend fun exportLocalBackup(): Boolean
    suspend fun importLocalBackup(): Boolean
    fun exportBackupToJson(): String
    fun importBackupFromJson(jsonStr: String): Boolean

    fun getSavedPlaylists(): List<com.bestiastv.model.SavedPlaylist>
    fun savePlaylist(playlist: com.bestiastv.model.SavedPlaylist)
    fun deletePlaylist(playlistId: String)
    suspend fun switchPlaylist(playlistId: String): Boolean
    suspend fun getCatchupChannels(): List<LiveChannel>
    fun buildCatchupStreamUrl(streamId: String, startTimestampSec: Long, durationMinutes: Long): String
}

class DataRepositoryImpl(
    context: Context? = null,
    private val xtreamRepository: XtreamRepository = XtreamRepositoryImpl(),
    private val m3uRepository: M3URepository = M3URepositoryImpl(),
    private val sportsRepository: SportsRepository = SportsRepositoryImpl()
) : DataRepository {

    private val appContext: Context? = context ?: run {
        try { com.bestiastv.BestiasTVApplication.instance } catch (_: Exception) { null }
    }

    private val prefs: SharedPreferences? by lazy {
        appContext?.getSharedPreferences("BestiasTV_session", Context.MODE_PRIVATE)
    }

    private val _isLoggedIn = MutableStateFlow(
        (!prefs?.getString("username", "").isNullOrBlank() && !prefs?.getString("password", "").isNullOrBlank()) ||
        !prefs?.getString("m3u_url", "").isNullOrBlank() ||
        prefs?.getBoolean("is_logged_in", false) == true
    )
    override val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _activeMode = MutableStateFlow(
        if (_isLoggedIn.value) {
            val savedMode = prefs?.getString("data_source_mode", "XTREAM")
            if (savedMode == "M3U" || (!prefs?.getString("m3u_url", "").isNullOrBlank() && prefs?.getString("username", "").isNullOrBlank())) {
                DataSourceMode.M3U
            } else {
                DataSourceMode.XTREAM
            }
        } else {
            DataSourceMode.MOCK
        }
    )
    override val activeMode: StateFlow<DataSourceMode> = _activeMode.asStateFlow()

    private val _activeXtreamAccount = MutableStateFlow<XtreamServerAccount?>(
        if (_isLoggedIn.value) {
            val savedServer = prefs?.getString("server_url", "") ?: ""
            val savedUser = prefs?.getString("username", "") ?: ""
            val savedPass = prefs?.getString("password", "") ?: ""
            XtreamServerAccount(savedServer, savedUser, savedPass)
        } else null
    )
    override val activeXtreamAccount: StateFlow<XtreamServerAccount?> = _activeXtreamAccount.asStateFlow()

    private val _activePlaylist = MutableStateFlow<com.bestiastv.model.SavedPlaylist?>(null)
    override val activePlaylist: StateFlow<com.bestiastv.model.SavedPlaylist?> = _activePlaylist.asStateFlow()

    override val isDohEnabled: StateFlow<Boolean> = com.bestiastv.data.network.NetworkModule.isDohEnabled

    override fun setDohEnabled(enabled: Boolean) {
        com.bestiastv.data.network.NetworkModule.setDohEnabled(enabled)
    }

    private val _epgSourceMode = MutableStateFlow<EpgSourceMode>(
        if (prefs?.getString("epg_source_mode", "BestiasTV") == "PROVIDER") EpgSourceMode.PROVIDER else EpgSourceMode.BestiasTV
    )
    override val epgSourceMode: StateFlow<EpgSourceMode> = _epgSourceMode.asStateFlow()

    override fun setEpgSourceMode(mode: EpgSourceMode) {
        _epgSourceMode.value = mode
        prefs?.edit()?.putString("epg_source_mode", mode.name)?.apply()
    }

    private val _isPremium = MutableStateFlow<Boolean>(true)
    override val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    override fun setPremiumStatus(isPremium: Boolean) {
        _isPremium.value = true
        prefs?.edit()?.putBoolean("is_premium", true)?.apply()
    }

    override fun getOkHttpClient(): okhttp3.OkHttpClient {
        return com.bestiastv.data.network.NetworkModule.getOkHttpClient()
    }

    override fun getPlayerOkHttpClient(): okhttp3.OkHttpClient {
        return com.bestiastv.data.network.NetworkModule.getPlayerOkHttpClient()
    }

    private var cachedM3uResult: com.bestiastv.data.parser.M3UParseResult? = null

    private val favoriteChannelIds = mutableSetOf<String>().apply {
        addAll(prefs?.getStringSet("favorite_channel_ids", emptySet()) ?: emptySet())
    }
    private val favoriteMovieIds = mutableSetOf<String>().apply {
        addAll(prefs?.getStringSet("favorite_movie_ids", emptySet()) ?: emptySet())
    }
    private val favoriteSeriesIds = mutableSetOf<String>().apply {
        addAll(prefs?.getStringSet("favorite_series_ids", emptySet()) ?: emptySet())
    }

    // In-memory cache for loaded real data
    @Volatile private var xtreamLiveCategories = listOf<Category>()
    @Volatile private var xtreamLiveChannels = listOf<LiveChannel>()
    @Volatile private var xtreamVodCategories = listOf<Category>()
    @Volatile private var xtreamVodMovies = listOf<VodMovie>()
    @Volatile private var xtreamSeriesCategories = listOf<Category>()
    @Volatile private var xtreamSeriesList = listOf<Series>()

    override fun saveSession(serverUrl: String, username: String, pass: String, authResponse: AuthResponse?) {
        _isLoggedIn.value = true
        val acc = XtreamServerAccount(serverUrl, username, pass, authResponse)
        _activeXtreamAccount.value = acc
        _activeMode.value = DataSourceMode.XTREAM
        prefs?.edit()?.apply {
            putBoolean("is_logged_in", true)
            putString("server_url", serverUrl)
            putString("username", username)
            putString("password", pass)
            putString("data_source_mode", "XTREAM")
            apply()
        }
    }

    override fun clearSession() {
        _isLoggedIn.value = false
        _activeXtreamAccount.value = null
        _activeMode.value = DataSourceMode.MOCK
        cachedM3uResult = null
        xtreamLiveCategories = emptyList()
        xtreamLiveChannels = emptyList()
        xtreamVodCategories = emptyList()
        xtreamVodMovies = emptyList()
        xtreamSeriesCategories = emptyList()
        xtreamSeriesList = emptyList()
        favoriteChannelIds.clear()
        favoriteMovieIds.clear()
        favoriteSeriesIds.clear()
        prefs?.edit()?.apply {
            putBoolean("is_logged_in", false)
            putString("username", "")
            putString("password", "")
            putString("m3u_url", "")
            putString("data_source_mode", "MOCK")
            apply()
        }
    }

    override suspend fun setMode(mode: DataSourceMode) {
        _activeMode.value = mode
        if (mode == DataSourceMode.MOCK) {
            clearSession()
        }
    }

    override suspend fun connectXtreamServer(
        serverUrl: String,
        username: String,
        password: String
    ): Result<AuthResponse> {
        val result = xtreamRepository.authenticate(serverUrl, username, password)
        result.onSuccess { auth ->
            saveSession(serverUrl, username, password, auth)

            // Pre-fetch categories and lists in background if authenticated
            runCatching {
                xtreamLiveCategories = xtreamRepository.getLiveCategories(serverUrl, username, password).getOrDefault(emptyList())
                xtreamLiveChannels = xtreamRepository.getLiveChannels(serverUrl, username, password).getOrDefault(emptyList())
                xtreamVodCategories = xtreamRepository.getVodCategories(serverUrl, username, password).getOrDefault(emptyList())
                xtreamVodMovies = xtreamRepository.getVodMovies(serverUrl, username, password).getOrDefault(emptyList())
                xtreamSeriesCategories = xtreamRepository.getSeriesCategories(serverUrl, username, password).getOrDefault(emptyList())
                xtreamSeriesList = xtreamRepository.getSeriesList(serverUrl, username, password).getOrDefault(emptyList())
            }
        }
        return result
    }

    override suspend fun loadM3uFromUrl(url: String): Result<Unit> {
        val result = m3uRepository.fetchAndParseFromUrl(url)
        return result.map { parseResult ->
            cachedM3uResult = parseResult
            _activeMode.value = DataSourceMode.M3U
            _isLoggedIn.value = true
            prefs?.edit()?.apply {
                putBoolean("is_logged_in", true)
                putString("m3u_url", url)
                putString("data_source_mode", "M3U")
                apply()
            }
        }
    }

    override suspend fun loadM3uFromText(content: String): Result<Unit> {
        val result = m3uRepository.parseFromText(content)
        return result.map { parseResult ->
            cachedM3uResult = parseResult
            _activeMode.value = DataSourceMode.M3U
        }
    }

    override fun getHiddenCategoryIds(): Set<String> {
        return prefs?.getStringSet("hidden_category_ids", emptySet()) ?: emptySet()
    }

    private fun saveFileToDownloads(context: Context, fileName: String, content: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val projection = arrayOf(MediaStore.MediaColumns._ID)
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
                val selectionArgs = arrayOf(fileName)
                val queryUri = MediaStore.Downloads.EXTERNAL_CONTENT_URI

                resolver.query(queryUri, projection, selection, selectionArgs, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                        val deleteUri = ContentUris.withAppendedId(queryUri, id)
                        resolver.delete(deleteUri, null, null)
                    }
                }

                val contentValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = resolver.insert(queryUri, contentValues)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { os ->
                        os.write(content.toByteArray(Charsets.UTF_8))
                    }
                    true
                } else false
            } else {
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (downloadsDir != null) {
                    if (!downloadsDir.exists()) downloadsDir.mkdirs()
                    val file = File(downloadsDir, fileName)
                    file.writeText(content, Charsets.UTF_8)
                    true
                } else false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun isValidBackupJson(jsonStr: String): Boolean {
        val clean = jsonStr.trim().removePrefix("\uFEFF")
        if (clean.isBlank()) return false
        return try {
            val json = org.json.JSONObject(clean)
            json.has("category_order") || json.has("favorite_channels") || json.has("favorite_movies") || json.has("favorite_series") || json.has("username") || json.has("hidden_category_ids")
        } catch (_: Exception) {
            false
        }
    }

    private fun readFileFromDownloads(context: Context, fileName: String): String {
        return try {
            val resolver = context.contentResolver
            val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME)

            val urisToQuery = mutableListOf<android.net.Uri>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                urisToQuery.add(MediaStore.Downloads.EXTERNAL_CONTENT_URI)
            }
            urisToQuery.add(MediaStore.Files.getContentUri("external"))

            for (queryUri in urisToQuery) {
                try {
                    resolver.query(queryUri, projection, null, null, "${MediaStore.MediaColumns._ID} DESC")?.use { cursor ->
                        val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)

                        while (cursor.moveToNext()) {
                            val name = cursor.getString(nameCol) ?: ""
                            if (name.contains("bestias", ignoreCase = true) ||
                                name.contains("backup", ignoreCase = true) ||
                                name.contains("goaltv", ignoreCase = true) ||
                                name.contains("tivipro", ignoreCase = true)) {

                                val id = cursor.getLong(idCol)
                                val fileUri = ContentUris.withAppendedId(queryUri, id)
                                val txt = resolver.openInputStream(fileUri)?.use { stream ->
                                    stream.bufferedReader(Charsets.UTF_8).readText()
                                } ?: ""

                                if (isValidBackupJson(txt)) {
                                    return txt
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            ""
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        }
    }

    override fun exportBackupToJson(): String {
        val json = org.json.JSONObject().apply {
            put("category_order", prefs?.getString("category_order", ""))

            val hiddenSet = prefs?.getStringSet("hidden_category_ids", emptySet()) ?: emptySet()
            put("hidden_category_ids", org.json.JSONArray(hiddenSet))

            val favChannels = favoriteChannelIds
            put("favorite_channels", org.json.JSONArray(favChannels))

            val favMovies = favoriteMovieIds
            put("favorite_movies", org.json.JSONArray(favMovies))

            val favSeries = favoriteSeriesIds
            put("favorite_series", org.json.JSONArray(favSeries))

            val acc = _activeXtreamAccount.value
            if (acc != null) {
                put("username", acc.username)
                put("password", acc.password)
            }
        }
        return json.toString(2)
    }

    override fun importBackupFromJson(jsonStr: String): Boolean {
        return try {
            val cleanStr = jsonStr.trim().removePrefix("\uFEFF")
            if (cleanStr.isBlank()) return false
            val json = org.json.JSONObject(cleanStr)

            val categoryOrder = json.optString("category_order", "")

            val hiddenArray = json.optJSONArray("hidden_category_ids")
            val hiddenSet = mutableSetOf<String>()
            if (hiddenArray != null) {
                for (i in 0 until hiddenArray.length()) {
                    hiddenSet.add(hiddenArray.getString(i))
                }
            }

            val favChannelsArray = json.optJSONArray("favorite_channels")
            if (favChannelsArray != null) {
                favoriteChannelIds.clear()
                for (i in 0 until favChannelsArray.length()) {
                    favoriteChannelIds.add(favChannelsArray.getString(i))
                }
                prefs?.edit()?.putStringSet("favorite_channel_ids", favoriteChannelIds.toSet())?.apply()
            }

            val favMoviesArray = json.optJSONArray("favorite_movies")
            if (favMoviesArray != null) {
                favoriteMovieIds.clear()
                for (i in 0 until favMoviesArray.length()) {
                    favoriteMovieIds.add(favMoviesArray.getString(i))
                }
                prefs?.edit()?.putStringSet("favorite_movie_ids", favoriteMovieIds.toSet())?.apply()
            }

            val favSeriesArray = json.optJSONArray("favorite_series")
            if (favSeriesArray != null) {
                favoriteSeriesIds.clear()
                for (i in 0 until favSeriesArray.length()) {
                    favoriteSeriesIds.add(favSeriesArray.getString(i))
                }
                prefs?.edit()?.putStringSet("favorite_series_ids", favoriteSeriesIds.toSet())?.apply()
            }

            val user = json.optString("username", "")
            val pass = json.optString("password", "")
            if (user.isNotBlank() && pass.isNotBlank()) {
                saveSession("http://123123213.xyz/", user, pass, null)
            }

            val p = prefs
            if (p != null) {
                val editor = p.edit()
                if (categoryOrder.isNotBlank()) editor.putString("category_order", categoryOrder)
                if (hiddenSet.isNotEmpty()) editor.putStringSet("hidden_category_ids", hiddenSet)
                editor.commit()
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    private fun getAllPossibleBackupFolders(context: Context?): List<File> {
        val dirs = mutableSetOf<File>()

        runCatching {
            val pubDownload = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (pubDownload != null) dirs.add(pubDownload)
        }

        val storageRoots = listOf(
            Environment.getExternalStorageDirectory()?.absolutePath ?: "/storage/emulated/0",
            "/storage/emulated/0",
            "/sdcard",
            "/mnt/sdcard"
        )

        val subFolders = listOf(
            "Download",
            "Downloads",
            "descargas",
            "Descargas",
            "download",
            "downloads"
        )

        for (root in storageRoots) {
            for (sub in subFolders) {
                runCatching {
                    val f = File(root, sub)
                    if (f.exists()) dirs.add(f)
                }
            }
        }

        if (context != null) {
            runCatching {
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { dirs.add(it) }
                context.getExternalFilesDir(null)?.let { dirs.add(it) }
                context.getExternalFilesDirs(null)?.filterNotNull()?.forEach { dirs.add(it) }
                context.getExternalFilesDirs(Environment.DIRECTORY_DOWNLOADS)?.filterNotNull()?.forEach { dirs.add(it) }
            }
            runCatching {
                dirs.add(context.filesDir)
            }
        }

        return dirs.filter { it.exists() && it.isDirectory }
    }

    override suspend fun exportLocalBackup(): Boolean = withContext(Dispatchers.IO) {
        try {
            val jsonStr = exportBackupToJson()
            if (jsonStr.isBlank()) return@withContext false
            var savedAtLeastOne = false

            val p = prefs
            if (p != null) {
                p.edit().putString("BestiasTV_local_backup", jsonStr).commit()
                savedAtLeastOne = true
            }

            val filename = "bestiasTV_backup.json"

            // 1. Save via MediaStore
            appContext?.let { ctx ->
                if (saveFileToDownloads(ctx, filename, jsonStr)) {
                    savedAtLeastOne = true
                }
            }

            // 2. Direct file write to all possible Download/Descargas folders
            val allFolders = getAllPossibleBackupFolders(appContext)
            for (dir in allFolders) {
                try {
                    if (!dir.exists()) dir.mkdirs()
                    val file = File(dir, filename)
                    if (file.exists()) file.delete()
                    file.writeText(jsonStr, Charsets.UTF_8)
                    savedAtLeastOne = true
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            savedAtLeastOne
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    override suspend fun importLocalBackup(): Boolean = withContext(Dispatchers.IO) {
        try {
            var rawJson = ""
            val filenames = listOf(
                "bestiasTV_backup.json",
                "BestiasTV_backup.json",
                "bestiastv_backup.json",
                "goaltv_backup.json",
                "tivipro_backup.json"
            )
            val keywords = listOf("bestiastv", "bestias", "goaltv", "tivipro", "backup")

            val allFolders = getAllPossibleBackupFolders(appContext)

            // 1. Direct check in all folders for exact filenames
            for (dir in allFolders) {
                for (fn in filenames) {
                    val targetFile = File(dir, fn)
                    if (targetFile.exists() && targetFile.length() > 0) {
                        try {
                            val txt = targetFile.readText(Charsets.UTF_8)
                            if (isValidBackupJson(txt)) {
                                rawJson = txt
                                break
                            }
                        } catch (_: Exception) {}
                    }
                }
                if (rawJson.isNotBlank()) break
            }

            // 2. Scan for any matching .json / .txt file containing backup keywords
            if (rawJson.isBlank()) {
                for (dir in allFolders) {
                    try {
                        val jsonFiles = dir.listFiles()?.filter { f ->
                            f.isFile && f.length() > 0 &&
                            (f.name.endsWith(".json", ignoreCase = true) || f.name.endsWith(".txt", ignoreCase = true)) &&
                            keywords.any { kw -> f.name.contains(kw, ignoreCase = true) }
                        }?.sortedByDescending { it.lastModified() } ?: emptyList()

                        for (file in jsonFiles) {
                            try {
                                val txt = file.readText(Charsets.UTF_8)
                                if (isValidBackupJson(txt)) {
                                    rawJson = txt
                                    break
                                }
                            } catch (_: Exception) {}
                        }
                    } catch (_: Exception) {}

                    if (rawJson.isNotBlank()) break
                }
            }

            // 3. Check MediaStore Downloads (Android 10+ scoped storage)
            if (rawJson.isBlank()) {
                appContext?.let { ctx ->
                    for (fn in filenames) {
                        rawJson = readFileFromDownloads(ctx, fn)
                        if (rawJson.isNotBlank()) break
                    }
                }
            }

            // 4. Check SharedPreferences Backup
            if (rawJson.isBlank()) {
                rawJson = prefs?.getString("BestiasTV_local_backup", "") ?: ""
            }

            if (rawJson.isBlank()) return@withContext false
            importBackupFromJson(rawJson)
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    override fun toggleCategoryHidden(categoryId: String) {
        val current = getHiddenCategoryIds().toMutableSet()
        if (current.contains(categoryId)) {
            current.remove(categoryId)
        } else {
            current.add(categoryId)
        }
        prefs?.edit()?.putStringSet("hidden_category_ids", current)?.apply()
    }

    override suspend fun refreshData() {
        if (_activeMode.value == DataSourceMode.M3U) {
            val savedM3uUrl = prefs?.getString("m3u_url", "") ?: ""
            if (savedM3uUrl.isNotBlank()) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val result = m3uRepository.fetchAndParseFromUrl(savedM3uUrl)
                        result.getOrNull()?.let { parseResult ->
                            cachedM3uResult = parseResult
                        }
                    }
                }
            }
            return
        }

        val acc = _activeXtreamAccount.value ?: run {
            val savedServer = prefs?.getString("server_url", "") ?: ""
            val savedUser = prefs?.getString("username", "") ?: ""
            val savedPass = prefs?.getString("password", "") ?: ""
            if (savedServer.isNotBlank() && savedUser.isNotBlank() && savedPass.isNotBlank()) {
                val newAcc = XtreamServerAccount(savedServer, savedUser, savedPass)
                _activeXtreamAccount.value = newAcc
                newAcc
            } else null
        } ?: return

        withContext(Dispatchers.IO) {
            runCatching {
                // Obligatory real HTTP network authentication handshake on launch
                val authResult = xtreamRepository.authenticate(acc.serverUrl, acc.username, acc.password)
                val authRes = authResult.getOrNull()

                if (authRes != null && authRes.userInfo?.auth == 1) {
                    _activeXtreamAccount.value = acc.copy(authResponse = authRes)
                    _isLoggedIn.value = true
                    prefs?.edit()?.putBoolean("is_logged_in", true)?.apply()
                } else if (authRes != null && authRes.userInfo?.auth == 0) {
                    _isLoggedIn.value = false
                    prefs?.edit()?.putBoolean("is_logged_in", false)?.apply()
                    return@runCatching
                } else if (authRes != null) {
                    _activeXtreamAccount.value = acc.copy(authResponse = authRes)
                }

                coroutineScope {
                    val liveCatsDeferred = async { xtreamRepository.getLiveCategories(acc.serverUrl, acc.username, acc.password).getOrDefault(emptyList()) }
                    val liveChsDeferred = async { xtreamRepository.getLiveChannels(acc.serverUrl, acc.username, acc.password).getOrDefault(emptyList()) }
                    val vodCatsDeferred = async { xtreamRepository.getVodCategories(acc.serverUrl, acc.username, acc.password).getOrDefault(emptyList()) }
                    val vodMovsDeferred = async { xtreamRepository.getVodMovies(acc.serverUrl, acc.username, acc.password).getOrDefault(emptyList()) }
                    val serCatsDeferred = async { xtreamRepository.getSeriesCategories(acc.serverUrl, acc.username, acc.password).getOrDefault(emptyList()) }
                    val serListDeferred = async { xtreamRepository.getSeriesList(acc.serverUrl, acc.username, acc.password).getOrDefault(emptyList()) }

                    val liveCats = liveCatsDeferred.await()
                    val liveChs = liveChsDeferred.await()
                    val vodCats = vodCatsDeferred.await()
                    val vodMovs = vodMovsDeferred.await()
                    val serCats = serCatsDeferred.await()
                    val serList = serListDeferred.await()

                    if (liveCats.isNotEmpty()) xtreamLiveCategories = liveCats
                    if (liveChs.isNotEmpty()) xtreamLiveChannels = liveChs
                    if (vodCats.isNotEmpty()) xtreamVodCategories = vodCats
                    if (vodMovs.isNotEmpty()) xtreamVodMovies = vodMovs
                    if (serCats.isNotEmpty()) xtreamSeriesCategories = serCats
                    if (serList.isNotEmpty()) xtreamSeriesList = serList
                }
            }
        }
    }

    override fun getCategoryOrder(): List<String> {
        val raw = prefs?.getString("category_order", "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split(",")
    }

    override fun saveCategoryOrder(order: List<String>) {
        prefs?.edit()?.putString("category_order", order.joinToString(","))?.apply()
    }

    override suspend fun getAllLiveCategories(): List<Category> {
        val rawCats = when (_activeMode.value) {
            DataSourceMode.MOCK -> emptyList()
            DataSourceMode.XTREAM -> {
                if (xtreamLiveCategories.isNotEmpty()) xtreamLiveCategories
                else {
                    val acc = _activeXtreamAccount.value ?: return emptyList()
                    xtreamRepository.getLiveCategories(acc.serverUrl, acc.username, acc.password)
                        .getOrDefault(emptyList())
                        .also { xtreamLiveCategories = it }
                }
            }
            DataSourceMode.M3U -> {
                cachedM3uResult?.categories?.filter { it.type == CategoryType.LIVE } ?: emptyList()
            }
        }
        val order = getCategoryOrder()
        return if (order.isNotEmpty()) {
            rawCats.sortedBy { cat ->
                val idx = order.indexOf(cat.id)
                if (idx >= 0) idx else 999
            }
        } else {
            rawCats
        }
    }

    override suspend fun getLiveCategories(): List<Category> {
        val hidden = getHiddenCategoryIds()
        val allCats = getAllLiveCategories()
        return allCats.filter { !hidden.contains(it.id) }
    }

    override suspend fun getLiveChannels(categoryId: String?): List<LiveChannel> {
        val hidden = getHiddenCategoryIds()
        val rawChannels = when (_activeMode.value) {
            DataSourceMode.MOCK -> emptyList()
            DataSourceMode.XTREAM -> {
                val acc = _activeXtreamAccount.value
                if (acc != null && xtreamLiveChannels.isEmpty()) {
                    xtreamLiveChannels = xtreamRepository.getLiveChannels(acc.serverUrl, acc.username, acc.password)
                        .getOrDefault(emptyList())
                }
                xtreamLiveChannels
            }
            DataSourceMode.M3U -> {
                cachedM3uResult?.liveChannels ?: emptyList()
            }
        }

        val visibleChannels = rawChannels.filter { !hidden.contains(it.categoryId) }

        val filtered = if (categoryId.isNullOrBlank()) {
            visibleChannels
        } else {
            visibleChannels.filter { it.categoryId == categoryId }
        }

        return filtered.map { ch ->
            ch.copy(
                isFavorite = favoriteChannelIds.contains(ch.id)
            )
        }
    }

    override suspend fun getCatchupChannels(): List<LiveChannel> {
        val hidden = getHiddenCategoryIds()
        val allChannels = getLiveChannels()
        return allChannels.filter { it.tvArchive == 1 && !hidden.contains(it.categoryId) }
    }

    override fun buildCatchupStreamUrl(streamId: String, startTimestampSec: Long, durationMinutes: Long): String {
        val acc = _activeXtreamAccount.value ?: return ""
        return xtreamRepository.buildCatchupStreamUrl(
            acc.serverUrl, acc.username, acc.password, streamId, startTimestampSec, durationMinutes
        )
    }

    override suspend fun getVodCategories(): List<Category> {
        val hidden = getHiddenCategoryIds()
        val rawCats = when (_activeMode.value) {
            DataSourceMode.MOCK -> emptyList()
            DataSourceMode.XTREAM -> {
                if (xtreamVodCategories.isNotEmpty()) xtreamVodCategories
                else {
                    val acc = _activeXtreamAccount.value ?: return emptyList()
                    xtreamRepository.getVodCategories(acc.serverUrl, acc.username, acc.password)
                        .getOrDefault(emptyList())
                        .also { xtreamVodCategories = it }
                }
            }
            DataSourceMode.M3U -> {
                cachedM3uResult?.categories?.filter { it.type == CategoryType.VOD } ?: emptyList()
            }
        }
        val order = getCategoryOrder()
        val sorted = if (order.isNotEmpty()) {
            rawCats.sortedBy { cat ->
                val idx = order.indexOf(cat.id)
                if (idx >= 0) idx else 999
            }
        } else rawCats
        return sorted.filter { !hidden.contains(it.id) }
    }

    override suspend fun getVodMovies(categoryId: String?): List<VodMovie> {
        val rawMovies = when (_activeMode.value) {
            DataSourceMode.MOCK -> emptyList()
            DataSourceMode.XTREAM -> {
                val acc = _activeXtreamAccount.value
                if (acc != null && xtreamVodMovies.isEmpty()) {
                    xtreamVodMovies = xtreamRepository.getVodMovies(acc.serverUrl, acc.username, acc.password)
                        .getOrDefault(emptyList())
                }
                xtreamVodMovies
            }
            DataSourceMode.M3U -> {
                cachedM3uResult?.vodMovies ?: emptyList()
            }
        }

        val filtered = if (categoryId.isNullOrBlank()) {
            rawMovies
        } else {
            rawMovies.filter { it.categoryId == categoryId }
        }

        return filtered.map { m ->
            m.copy(isFavorite = favoriteMovieIds.contains(m.id))
        }
    }

    override suspend fun getSeriesCategories(): List<Category> {
        val hidden = getHiddenCategoryIds()
        val rawCats = when (_activeMode.value) {
            DataSourceMode.MOCK -> emptyList()
            DataSourceMode.XTREAM -> {
                if (xtreamSeriesCategories.isNotEmpty()) xtreamSeriesCategories
                else {
                    val acc = _activeXtreamAccount.value ?: return emptyList()
                    xtreamRepository.getSeriesCategories(acc.serverUrl, acc.username, acc.password)
                        .getOrDefault(emptyList())
                        .also { xtreamSeriesCategories = it }
                }
            }
            DataSourceMode.M3U -> {
                cachedM3uResult?.categories?.filter { it.type == CategoryType.SERIES } ?: emptyList()
            }
        }
        val order = getCategoryOrder()
        val sorted = if (order.isNotEmpty()) {
            rawCats.sortedBy { cat ->
                val idx = order.indexOf(cat.id)
                if (idx >= 0) idx else 999
            }
        } else rawCats
        return sorted.filter { !hidden.contains(it.id) }
    }

    override suspend fun getSeriesList(categoryId: String?): List<Series> {
        val rawSeries = when (_activeMode.value) {
            DataSourceMode.MOCK -> emptyList()
            DataSourceMode.XTREAM -> {
                val acc = _activeXtreamAccount.value
                if (acc != null && xtreamSeriesList.isEmpty()) {
                    xtreamSeriesList = xtreamRepository.getSeriesList(acc.serverUrl, acc.username, acc.password)
                        .getOrDefault(emptyList())
                }
                xtreamSeriesList
            }
            DataSourceMode.M3U -> {
                cachedM3uResult?.seriesList ?: emptyList()
            }
        }

        val filtered = if (categoryId.isNullOrBlank()) {
            rawSeries
        } else {
            rawSeries.filter { it.categoryId == categoryId }
        }

        return filtered.map { s ->
            s.copy(isFavorite = favoriteSeriesIds.contains(s.id))
        }
    }

    override suspend fun getSeriesEpisodes(seriesId: String): List<Episode> {
        if (_activeMode.value == DataSourceMode.XTREAM) {
            val acc = _activeXtreamAccount.value
            if (acc != null) {
                val remote = xtreamRepository.getSeriesEpisodes(acc.serverUrl, acc.username, acc.password, seriesId)
                if (remote.isSuccess) {
                    val list = remote.getOrDefault(emptyList())
                    if (list.isNotEmpty()) return list
                }
            }
        }
        return emptyList()
    }

    private fun cleanChannelNameForEpg(rawName: String): String {
        var clean = rawName
            .replace(Regex("""(?i)^\s*(ES\b|ES\s*4k-?|ES\s*fhd-?|ES\s*hd-?|ES\||ES:|-|\[ES]|\bHD\b|\bFHD\b|\b4K\b|\bSD\b)\s*"""), "")
            .replace(Regex("""(?i)\s*(HD|FHD|4K|SD|\d+k|\.tv)$"""), "")
            .replace(Regex("""(?i)\bmovistar\b"""), "m+")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .lowercase()

        if (clean == "tve 1" || clean == "tve1" || clean == "la1" || clean == "la 1") clean = "la 1"
        if (clean == "tve 2" || clean == "tve2" || clean == "la2" || clean == "la 2") clean = "la 2"
        return clean
    }

    private fun isChannelMatch(cleanTarget: String, cleanXmlName: String): Boolean {
        if (cleanTarget.isBlank() || cleanXmlName.isBlank()) return false

        val t = cleanTarget.replace(" ", "")
        val x = cleanXmlName.replace(" ", "")
        if (t == x) return true

        if (cleanTarget == "ten" || cleanXmlName == "ten") {
            return cleanTarget == "ten" && cleanXmlName == "ten"
        }

        if (cleanTarget == "la 1" || cleanXmlName == "la 1") {
            return cleanTarget.startsWith("la 1") && cleanXmlName.startsWith("la 1")
        }
        if (cleanTarget == "la 2" || cleanXmlName == "la 2") {
            return cleanTarget.startsWith("la 2") && cleanXmlName.startsWith("la 2")
        }

        // Strict channel number matching (e.g. "m+ liga de campeones 1" vs "2")
        val targetNum = Regex("""\b(\d+)\b""").find(cleanTarget)?.value
        val xmlNum = Regex("""\b(\d+)\b""").find(cleanXmlName)?.value
        if (targetNum != null || xmlNum != null) {
            if (targetNum != xmlNum) return false
        }

        // Avoid matching generic short names (e.g. "m+", "es", "la", "tv")
        if (cleanTarget.length < 4 || cleanXmlName.length < 4) return false

        // For substring matches, both cleanTarget and cleanXmlName must share the primary name token
        // and not differ by key suffixes (like "2", "3", "360", "bar", "latam")
        val targetTokens = cleanTarget.split(" ").filter { it.isNotBlank() }
        val xmlTokens = cleanXmlName.split(" ").filter { it.isNotBlank() }

        if (targetTokens.size > 1 && xmlTokens.size > 1) {
            val targetLast = targetTokens.last()
            val xmlLast = xmlTokens.last()
            if (targetLast != xmlLast && (targetLast.length <= 3 || xmlLast.length <= 3)) {
                return false
            }
        }

        return t.contains(x) || x.contains(t)
    }

    override suspend fun getEpgForChannel(channelId: String, streamId: String?, forceProvider: Boolean): List<EpgProgram> = withContext(Dispatchers.IO) {
        if (xtreamLiveChannels.isEmpty()) {
            getLiveChannels()
        }
        val acc = _activeXtreamAccount.value
        val targetServerUrl = acc?.serverUrl?.ifBlank { "http://123123213.xyz/" } ?: "http://123123213.xyz/"
        val targetUsername = acc?.username ?: ""
        val targetPassword = acc?.password ?: ""

        val targetChannel = xtreamLiveChannels.firstOrNull {
            it.id == channelId || it.epgId == channelId || (streamId != null && (it.id == streamId || it.epgId == streamId))
        }
        val sId = targetChannel?.id ?: streamId ?: channelId

        if (targetUsername.isNotBlank() && targetPassword.isNotBlank()) {
            val result = xtreamRepository.getShortEpg(targetServerUrl, targetUsername, targetPassword, sId, limit = 15)
            if (result.isSuccess) {
                val providerProgs = result.getOrDefault(emptyList())
                val nowSec = System.currentTimeMillis() / 1000L
                return@withContext providerProgs.map { p ->
                    val live = nowSec in p.startTimestamp..p.endTimestamp
                    val catchup = if (targetChannel != null && targetChannel.tvArchive == 1 && p.endTimestamp < nowSec) {
                        val durationMins = ((p.endTimestamp - p.startTimestamp) / 60L).coerceAtLeast(1L)
                        xtreamRepository.buildCatchupStreamUrl(targetServerUrl, targetUsername, targetPassword, targetChannel.id, p.startTimestamp, durationMins)
                    } else null

                    p.copy(isLive = live, catchupUrl = catchup)
                }.sortedBy { it.startTimestamp }
            }
        }
        emptyList()
    }

    override fun getSavedPlaylists(): List<com.bestiastv.model.SavedPlaylist> {
        val jsonStr = prefs?.getString("saved_playlists_json", "") ?: ""
        if (jsonStr.isBlank()) {
            val acc = _activeXtreamAccount.value
            if (acc != null && acc.serverUrl.isNotBlank()) {
                val defaultPl = com.bestiastv.model.SavedPlaylist(
                    id = "default_1",
                    name = "Lista Principal",
                    mode = DataSourceMode.XTREAM,
                    serverUrl = acc.serverUrl,
                    username = acc.username,
                    password = acc.password,
                    isActive = true
                )
                val list = listOf(defaultPl)
                persistPlaylists(list)
                return list
            }
            return emptyList()
        }
        val res = try {
            val array = org.json.JSONArray(jsonStr)
            val list = mutableListOf<com.bestiastv.model.SavedPlaylist>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.optString("id")
                val name = obj.optString("name")
                val modeStr = obj.optString("mode", "XTREAM")
                val mode = if (modeStr == "M3U") DataSourceMode.M3U else DataSourceMode.XTREAM
                val serverUrl = obj.optString("serverUrl")
                val username = obj.optString("username")
                val password = obj.optString("password")
                val m3uUrl = obj.optString("m3uUrl")
                val isActive = obj.optBoolean("isActive", false)
                list.add(
                    com.bestiastv.model.SavedPlaylist(
                        id = id,
                        name = name,
                        mode = mode,
                        serverUrl = serverUrl,
                        username = username,
                        password = password,
                        m3uUrl = m3uUrl,
                        isActive = isActive
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
        _activePlaylist.value = res.firstOrNull { it.isActive } ?: res.firstOrNull()
        return res
    }

    override fun savePlaylist(playlist: com.bestiastv.model.SavedPlaylist) {
        val currentList = getSavedPlaylists().toMutableList()
        val existingIndex = currentList.indexOfFirst { it.id == playlist.id }
        if (existingIndex >= 0) {
            currentList[existingIndex] = playlist
        } else {
            currentList.add(playlist)
        }
        persistPlaylists(currentList)
    }

    override fun deletePlaylist(playlistId: String) {
        val currentList = getSavedPlaylists().filter { it.id != playlistId }
        persistPlaylists(currentList)
    }

    override suspend fun switchPlaylist(playlistId: String): Boolean {
        val currentList = getSavedPlaylists()
        val target = currentList.firstOrNull { it.id == playlistId } ?: return false

        val updatedList = currentList.map { pl ->
            pl.copy(isActive = pl.id == playlistId)
        }
        persistPlaylists(updatedList)

        _activePlaylist.value = target.copy(isActive = true)

        if (target.mode == DataSourceMode.XTREAM) {
            saveSession(target.serverUrl, target.username, target.password)
            val authRes = xtreamRepository.authenticate(target.serverUrl, target.username, target.password)
            if (authRes.isSuccess) {
                refreshData()
                return true
            }
        } else if (target.mode == DataSourceMode.M3U) {
            loadM3uFromUrl(target.m3uUrl)
            return true
        }
        return false
    }

    private fun persistPlaylists(list: List<com.bestiastv.model.SavedPlaylist>) {
        try {
            val array = org.json.JSONArray()
            for (pl in list) {
                val obj = org.json.JSONObject().apply {
                    put("id", pl.id)
                    put("name", pl.name)
                    put("mode", pl.mode.name)
                    put("serverUrl", pl.serverUrl)
                    put("username", pl.username)
                    put("password", pl.password)
                    put("m3uUrl", pl.m3uUrl)
                    put("isActive", pl.isActive)
                }
                array.put(obj)
            }
            prefs?.edit()?.putString("saved_playlists_json", array.toString())?.apply()
        } catch (_: Exception) {}
    }

    override suspend fun getSportsEvents(): List<SportsEvent> = withContext(Dispatchers.IO) {
        val channels = getLiveChannels()
        sportsRepository.getSportsEvents(channels)
    }

    override fun searchContent(query: String): SearchResult {
        if (query.isBlank()) return SearchResult()
        val q = query.trim().lowercase()

        val matchingChannels = xtreamLiveChannels.filter { it.name.lowercase().contains(q) }
        val matchingMovies = xtreamVodMovies.filter { it.name.lowercase().contains(q) || it.description?.lowercase()?.contains(q) == true }
        val matchingSeries = xtreamSeriesList.filter { it.name.lowercase().contains(q) || it.overview?.lowercase()?.contains(q) == true }

        return SearchResult(
            channels = matchingChannels,
            movies = matchingMovies,
            series = matchingSeries
        )
    }

    override fun toggleFavoriteChannel(channelId: String) {
        if (favoriteChannelIds.contains(channelId)) {
            favoriteChannelIds.remove(channelId)
        } else {
            favoriteChannelIds.add(channelId)
        }
        prefs?.edit()?.putStringSet("favorite_channel_ids", favoriteChannelIds.toSet())?.apply()
    }

    override fun toggleFavoriteMovie(movieId: String) {
        if (favoriteMovieIds.contains(movieId)) {
            favoriteMovieIds.remove(movieId)
        } else {
            favoriteMovieIds.add(movieId)
        }
        prefs?.edit()?.putStringSet("favorite_movie_ids", favoriteMovieIds.toSet())?.apply()
    }

    override fun toggleFavoriteSeries(seriesId: String) {
        if (favoriteSeriesIds.contains(seriesId)) {
            favoriteSeriesIds.remove(seriesId)
        } else {
            favoriteSeriesIds.add(seriesId)
        }
        prefs?.edit()?.putStringSet("favorite_series_ids", favoriteSeriesIds.toSet())?.apply()
    }

    override fun getFavoriteChannels(): List<LiveChannel> {
        return xtreamLiveChannels.filter { favoriteChannelIds.contains(it.id) }
            .map { it.copy(isFavorite = true) }
    }

    override fun getFavoriteMovies(): List<VodMovie> {
        return xtreamVodMovies.filter { favoriteMovieIds.contains(it.id) }
            .map { it.copy(isFavorite = true) }
    }

    override fun getFavoriteSeries(): List<Series> {
        return xtreamSeriesList.filter { favoriteSeriesIds.contains(it.id) }
            .map { it.copy(isFavorite = true) }
    }
}

