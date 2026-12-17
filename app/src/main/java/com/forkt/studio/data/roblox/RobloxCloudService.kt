package com.forkt.studio.data.roblox

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

class RobloxCloudService(context: Context) {

    private val prefs = context.getSharedPreferences("forkt_roblox_session", Context.MODE_PRIVATE)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    // ---- Session Persistence ----

    fun loadSession(): RobloxAccountSession {
        val modeName = prefs.getString("mode", RobloxAuthMode.NONE.name) ?: RobloxAuthMode.NONE.name
        val mode = runCatching { RobloxAuthMode.valueOf(modeName) }.getOrDefault(RobloxAuthMode.NONE)
        return RobloxAccountSession(
            mode = mode,
            userId = prefs.getString("userId", "") ?: "",
            username = prefs.getString("username", "") ?: "",
            displayName = prefs.getString("displayName", "") ?: "",
            profileUrl = prefs.getString("profileUrl", "") ?: "",
            avatarUrl = prefs.getString("avatarUrl", "") ?: "",
            oauthClientId = prefs.getString("oauthClientId", "") ?: "",
            oauthScopes = prefs.getString("oauthScopes", RobloxAccountSession.DEFAULT_OAUTH_SCOPES)
                ?: RobloxAccountSession.DEFAULT_OAUTH_SCOPES,
            accessToken = prefs.getString("accessToken", "") ?: "",
            refreshToken = prefs.getString("refreshToken", "") ?: "",
            apiKey = prefs.getString("apiKey", "") ?: "",
            expiresAtEpochMs = prefs.getLong("expiresAtEpochMs", 0L)
        )
    }

    fun saveSession(session: RobloxAccountSession) {
        prefs.edit()
            .putString("mode", session.mode.name)
            .putString("userId", session.userId)
            .putString("username", session.username)
            .putString("displayName", session.displayName)
            .putString("profileUrl", session.profileUrl)
            .putString("avatarUrl", session.avatarUrl)
            .putString("oauthClientId", session.oauthClientId)
            .putString("oauthScopes", session.oauthScopes)
            .putString("accessToken", session.accessToken)
            .putString("refreshToken", session.refreshToken)
            .putString("apiKey", session.apiKey)
            .putLong("expiresAtEpochMs", session.expiresAtEpochMs)
            .apply()
    }

    fun clearSession() {
        val clientId = prefs.getString("oauthClientId", "") ?: ""
        val scopes = prefs.getString("oauthScopes", RobloxAccountSession.DEFAULT_OAUTH_SCOPES)
            ?: RobloxAccountSession.DEFAULT_OAUTH_SCOPES
        prefs.edit().clear()
            .putString("oauthClientId", clientId)
            .putString("oauthScopes", scopes)
            .apply()
    }

    // ---- OAuth 2.0 Authorization Code + PKCE ----

    fun beginOAuthPkce(clientId: String, scopes: String): Uri {
        val cleanClientId = clientId.trim()
        val cleanScopes = scopes.trim().ifBlank { RobloxAccountSession.DEFAULT_OAUTH_SCOPES }
        val verifier = generateCodeVerifier()
        val challenge = generateCodeChallenge(verifier)
        val state = generateRandomUrlSafe(24)

        prefs.edit()
            .putString("pending_verifier", verifier)
            .putString("pending_state", state)
            .putString("oauthClientId", cleanClientId)
            .putString("oauthScopes", cleanScopes)
            .apply()

        val url = Uri.parse("https://apis.roblox.com/oauth/v1/authorize")
            .buildUpon()
            .appendQueryParameter("client_id", cleanClientId)
            .appendQueryParameter("redirect_uri", RobloxAccountSession.REDIRECT_URI)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", cleanScopes)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", state)
            .build()
        return url
    }

    suspend fun completeOAuthCallback(callbackUri: Uri): RobloxAccountSession = withContext(Dispatchers.IO) {
        val oauthError = callbackUri.getQueryParameter("error")
        if (!oauthError.isNullOrBlank()) {
            val desc = callbackUri.getQueryParameter("error_description") ?: oauthError
            error("Roblox OAuth denied: $desc")
        }
        val code = callbackUri.getQueryParameter("code")
            ?: error("Missing authorization code in callback URI.")
        val returnedState = callbackUri.getQueryParameter("state")
        val expectedState = prefs.getString("pending_state", null)
        if (expectedState.isNullOrBlank() || returnedState != expectedState) {
            error("OAuth state mismatch. Please retry login.")
        }
        val verifier = prefs.getString("pending_verifier", null)
            ?: error("Missing PKCE code_verifier. Please restart OAuth flow.")
        val clientId = prefs.getString("oauthClientId", "") ?: ""
        val scopes = prefs.getString("oauthScopes", RobloxAccountSession.DEFAULT_OAUTH_SCOPES)
            ?: RobloxAccountSession.DEFAULT_OAUTH_SCOPES
        if (clientId.isBlank()) error("Missing Roblox OAuth Client ID.")

        val form = FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", clientId)
            .add("code", code)
            .add("redirect_uri", RobloxAccountSession.REDIRECT_URI)
            .add("code_verifier", verifier)
            .build()

        val tokenReq = Request.Builder()
            .url("https://apis.roblox.com/oauth/v1/token")
            .post(form)
            .build()

        val tokenJson = executeJson(tokenReq)
        val accessToken = tokenJson.getString("access_token")
        val refreshToken = tokenJson.optString("refresh_token", "")
        val expiresIn = tokenJson.optLong("expires_in", 900L)

        // Fetch OIDC UserInfo
        val userReq = Request.Builder()
            .url("https://apis.roblox.com/oauth/v1/userinfo")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        val userJson = executeJson(userReq)

        val session = RobloxAccountSession(
            mode = RobloxAuthMode.OAUTH_PKCE,
            userId = userJson.optString("sub", ""),
            username = userJson.optString("preferred_username", ""),
            displayName = userJson.optString("name", userJson.optString("nickname", "")),
            profileUrl = userJson.optString("profile", ""),
            avatarUrl = userJson.optString("picture", ""),
            oauthClientId = clientId,
            oauthScopes = scopes,
            accessToken = accessToken,
            refreshToken = refreshToken,
            apiKey = loadSession().apiKey,
            expiresAtEpochMs = System.currentTimeMillis() + expiresIn * 1000L
        )
        saveSession(session)
        prefs.edit().remove("pending_verifier").remove("pending_state").apply()
        session
    }

    /**
     * Roblox OAuth access tokens live only ~15 minutes. Returns a session whose access token is
     * valid, refreshing it with the stored refresh token when it is (about to be) expired.
     */
    suspend fun ensureFreshSession(session: RobloxAccountSession): RobloxAccountSession =
        withContext(Dispatchers.IO) {
            if (session.mode != RobloxAuthMode.OAUTH_PKCE) return@withContext session
            val stillValid = session.expiresAtEpochMs - System.currentTimeMillis() > 60_000L
            if (stillValid || session.refreshToken.isBlank() || session.oauthClientId.isBlank()) {
                return@withContext session
            }
            val form = FormBody.Builder()
                .add("grant_type", "refresh_token")
                .add("client_id", session.oauthClientId)
                .add("refresh_token", session.refreshToken)
                .build()
            val req = Request.Builder()
                .url("https://apis.roblox.com/oauth/v1/token")
                .post(form)
                .build()
            val json = executeJson(req)
            val refreshed = session.copy(
                accessToken = json.getString("access_token"),
                refreshToken = json.optString("refresh_token", session.refreshToken)
                    .ifBlank { session.refreshToken },
                expiresAtEpochMs = System.currentTimeMillis() + json.optLong("expires_in", 900L) * 1000L
            )
            saveSession(refreshed)
            refreshed
        }

    suspend fun revokeOAuthToken(session: RobloxAccountSession) = withContext(Dispatchers.IO) {
        if (session.accessToken.isNotBlank() && session.oauthClientId.isNotBlank()) {
            val form = FormBody.Builder()
                .add("token", session.accessToken)
                .add("client_id", session.oauthClientId)
                .build()
            val req = Request.Builder()
                .url("https://apis.roblox.com/oauth/v1/token/revoke")
                .post(form)
                .build()
            runCatching { client.newCall(req).execute().close() }
        }
        clearSession()
    }

    // ---- Open Cloud API Key + Roblox Public Users API ----

    suspend fun connectWithApiKeyAndUsername(
        apiKey: String,
        usernameOrId: String
    ): RobloxAccountSession = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanUser = usernameOrId.trim()
        if (cleanKey.isBlank()) error("Open Cloud API Key cannot be empty.")

        var userId = ""
        var username = ""
        var displayName = ""
        var avatarUrl = ""
        var profileUrl = ""

        if (cleanUser.isNotBlank()) {
            val numericId = cleanUser.toLongOrNull()
            if (numericId != null) {
                val uReq = Request.Builder()
                    .url("https://users.roblox.com/v1/users/$numericId")
                    .get()
                    .build()
                val uJson = executeJson(uReq)
                userId = uJson.optLong("id", numericId).toString()
                username = uJson.optString("name", cleanUser)
                displayName = uJson.optString("displayName", username)
            } else {
                val body = JSONObject()
                    .put("usernames", JSONArray().put(cleanUser))
                    .put("excludeBannedUsers", true)
                    .toString()
                    .toRequestBody("application/json".toMediaType())
                val uReq = Request.Builder()
                    .url("https://users.roblox.com/v1/usernames/users")
                    .post(body)
                    .build()
                val res = executeJson(uReq)
                val dataArr = res.optJSONArray("data")
                if (dataArr != null && dataArr.length() > 0) {
                    val item = dataArr.getJSONObject(0)
                    userId = item.optLong("id").toString()
                    username = item.optString("name", cleanUser)
                    displayName = item.optString("displayName", username)
                } else {
                    error("Roblox user '$cleanUser' not found.")
                }
            }

            if (userId.isNotBlank()) {
                profileUrl = "https://www.roblox.com/users/$userId/profile"
                val thumbReq = Request.Builder()
                    .url("https://thumbnails.roblox.com/v1/users/avatar-headshot?userIds=$userId&size=150x150&format=Png&isCircular=false")
                    .get()
                    .build()
                val thumbRes = runCatching { executeJson(thumbReq) }.getOrNull()
                avatarUrl = thumbRes?.optJSONArray("data")?.optJSONObject(0)?.optString("imageUrl") ?: ""
            }
        }

        val session = RobloxAccountSession(
            mode = RobloxAuthMode.API_KEY,
            userId = userId,
            username = username,
            displayName = displayName.ifBlank { "Open Cloud Developer" },
            profileUrl = profileUrl,
            avatarUrl = avatarUrl,
            oauthClientId = loadSession().oauthClientId,
            oauthScopes = loadSession().oauthScopes,
            apiKey = cleanKey
        )
        saveSession(session)
        session
    }

    suspend fun fetchUserExperiences(userId: String): List<RobloxExperience> = withContext(Dispatchers.IO) {
        if (userId.isBlank()) return@withContext emptyList()
        val req = Request.Builder()
            .url("https://games.roblox.com/v2/users/$userId/games?accessFilter=2&limit=50&sortOrder=Desc")
            .get()
            .build()
        val json = executeJson(req)
        val arr = json.optJSONArray("data") ?: return@withContext emptyList()
        val result = mutableListOf<RobloxExperience>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val rootPlace = obj.optJSONObject("rootPlace")
            result.add(
                RobloxExperience(
                    universeId = obj.optLong("id").toString(),
                    rootPlaceId = rootPlace?.optLong("id")?.toString() ?: "",
                    name = obj.optString("name", "Untitled Experience"),
                    description = obj.optString("description", ""),
                    visits = obj.optLong("placeVisits", 0L),
                    updated = obj.optString("updated", "")
                )
            )
        }
        result
    }

    suspend fun fetchUniverseInfo(session: RobloxAccountSession, universeId: String): JSONObject =
        withContext(Dispatchers.IO) {
            val req = applyAuth(
                Request.Builder().url("https://apis.roblox.com/cloud/v2/universes/${encodePath(universeId)}").get(),
                session
            ).build()
            executeJson(req)
        }

    /**
     * Publishes a .rbxl or .rbxlx place file via Roblox Open Cloud Place Publishing API.
     */
    suspend fun publishPlaceVersion(
        session: RobloxAccountSession,
        universeId: String,
        placeId: String,
        placeBytes: ByteArray,
        publishImmediately: Boolean = true,
        isXml: Boolean = false
    ): Long = withContext(Dispatchers.IO) {
        val versionType = if (publishImmediately) "Published" else "Saved"
        val url = "https://apis.roblox.com/universes/v1/${encodePath(universeId)}/places/${encodePath(placeId)}/versions?versionType=$versionType"
        // Roblox expects application/xml for .rbxlx and application/octet-stream for .rbxl
        val mime = if (isXml) "application/xml" else "application/octet-stream"
        val body = placeBytes.toRequestBody(mime.toMediaType())
        val req = applyAuth(
            Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .post(body),
            session
        ).build()
        val json = executeJson(req)
        json.optLong("versionNumber", -1L)
    }

    // ---- Open Cloud DataStores v2 ----

    suspend fun listDataStores(session: RobloxAccountSession, universeId: String): List<RobloxDataStoreInfo> =
        withContext(Dispatchers.IO) {
            val url = "https://apis.roblox.com/cloud/v2/universes/${encodePath(universeId)}/data-stores?maxPageSize=50"
            val req = applyAuth(Request.Builder().url(url).get(), session).build()
            val json = executeJson(req)
            val arr = json.optJSONArray("dataStores") ?: return@withContext emptyList()
            List(arr.length()) { i ->
                val item = arr.getJSONObject(i)
                RobloxDataStoreInfo(
                    id = item.optString("id"),
                    path = item.optString("path")
                )
            }
        }

    suspend fun listDataStoreEntries(
        session: RobloxAccountSession,
        universeId: String,
        dataStoreId: String
    ): List<RobloxDataStoreEntry> = withContext(Dispatchers.IO) {
        val url = "https://apis.roblox.com/cloud/v2/universes/${encodePath(universeId)}/data-stores/${encodePath(dataStoreId)}/entries?maxPageSize=30"
        val req = applyAuth(Request.Builder().url(url).get(), session).build()
        val json = executeJson(req)
        val arr = json.optJSONArray("dataStoreEntries") ?: return@withContext emptyList()
        List(arr.length()) { i ->
            val item = arr.getJSONObject(i)
            RobloxDataStoreEntry(
                id = item.optString("id"),
                path = item.optString("path"),
                valueJson = item.opt("value")?.toString() ?: "null",
                etag = item.optString("etag", "")
            )
        }
    }

    suspend fun setDataStoreEntry(
        session: RobloxAccountSession,
        universeId: String,
        dataStoreId: String,
        entryId: String,
        rawJsonValue: String
    ): RobloxDataStoreEntry = withContext(Dispatchers.IO) {
        val url = "https://apis.roblox.com/cloud/v2/universes/${encodePath(universeId)}/data-stores/${encodePath(dataStoreId)}/entries/${encodePath(entryId)}?allowMissing=true"
        val parsedVal: Any = runCatching {
            val trimmed = rawJsonValue.trim()
            when {
                trimmed.startsWith("{") -> JSONObject(trimmed)
                trimmed.startsWith("[") -> JSONArray(trimmed)
                trimmed == "true" -> true
                trimmed == "false" -> false
                trimmed == "null" -> JSONObject.NULL
                trimmed.toLongOrNull() != null -> trimmed.toLong()
                trimmed.toDoubleOrNull() != null -> trimmed.toDouble()
                else -> rawJsonValue
            }
        }.getOrDefault(rawJsonValue)

        val payload = JSONObject().put("value", parsedVal).toString()
        val req = applyAuth(
            Request.Builder()
                .url(url)
                .patch(payload.toRequestBody("application/json".toMediaType())),
            session
        ).build()
        val res = executeJson(req)
        RobloxDataStoreEntry(
            id = res.optString("id", entryId),
            path = res.optString("path", ""),
            valueJson = res.opt("value")?.toString() ?: rawJsonValue,
            etag = res.optString("etag", "")
        )
    }

    // ---- Open Cloud Messaging Service ----

    suspend fun publishMessagingService(
        session: RobloxAccountSession,
        universeId: String,
        topic: String,
        message: String
    ) = withContext(Dispatchers.IO) {
        val url = "https://apis.roblox.com/cloud/v2/universes/${encodePath(universeId)}:publishMessage"
        val payload = JSONObject()
            .put("topic", topic)
            .put("message", message)
            .toString()
        val req = applyAuth(
            Request.Builder()
                .url(url)
                .post(payload.toRequestBody("application/json".toMediaType())),
            session
        ).build()
        executeJson(req)
        Unit
    }

    // ---- Open Cloud Luau Execution v2 ----

    suspend fun executeLuauScript(
        session: RobloxAccountSession,
        universeId: String,
        placeId: String,
        scriptSource: String
    ): RobloxLuauExecutionResult = withContext(Dispatchers.IO) {
        val createUrl = "https://apis.roblox.com/cloud/v2/universes/${encodePath(universeId)}/places/${encodePath(placeId)}/luau-execution-session-tasks"
        val payload = JSONObject().put("script", scriptSource).toString()
        val createReq = applyAuth(
            Request.Builder()
                .url(createUrl)
                .post(payload.toRequestBody("application/json".toMediaType())),
            session
        ).build()
        var taskObj = executeJson(createReq)
        val taskPath = taskObj.optString("path")
        var state = taskObj.optString("state", "PROCESSING")

        var attempts = 0
        while ((state == "PROCESSING" || state == "QUEUED" || state == "STATE_UNSPECIFIED") && attempts < 20 && taskPath.isNotBlank()) {
            delay(1200)
            attempts++
            val pollReq = applyAuth(
                Request.Builder().url("https://apis.roblox.com/cloud/v2/$taskPath").get(),
                session
            ).build()
            taskObj = executeJson(pollReq)
            state = taskObj.optString("state", state)
        }

        val logs = mutableListOf<String>()
        if (taskPath.isNotBlank()) {
            runCatching {
                val logsReq = applyAuth(
                    Request.Builder().url("https://apis.roblox.com/cloud/v2/$taskPath/logs").get(),
                    session
                ).build()
                val logsJson = executeJson(logsReq)
                val arr = logsJson.optJSONArray("luauExecutionSessionTaskLogs")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val msgs = arr.getJSONObject(i).optJSONArray("messages")
                        if (msgs != null) {
                            for (j in 0 until msgs.length()) {
                                logs.add(msgs.optString(j))
                            }
                        }
                    }
                }
            }
        }

        val errorObj = taskObj.optJSONObject("error")
        val outputObj = taskObj.optJSONObject("output")
        RobloxLuauExecutionResult(
            taskPath = taskPath,
            state = state,
            logs = logs,
            outputJson = outputObj?.toString(2),
            errorMessage = errorObj?.optString("message")
        )
    }

    suspend fun loadImageBitmap(url: String): Bitmap? = withContext(Dispatchers.IO) {
        if (url.isBlank()) return@withContext null
        runCatching {
            val req = Request.Builder().url(url).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                resp.body?.byteStream()?.use { BitmapFactory.decodeStream(it) }
            }
        }.getOrNull()
    }

    // ---- HTTP Helpers ----

    private fun applyAuth(builder: Request.Builder, session: RobloxAccountSession): Request.Builder {
        return when {
            session.mode == RobloxAuthMode.OAUTH_PKCE && session.accessToken.isNotBlank() ->
                builder.header("Authorization", "Bearer ${session.accessToken}")
            session.apiKey.isNotBlank() ->
                builder.header("x-api-key", session.apiKey)
            session.accessToken.isNotBlank() ->
                builder.header("Authorization", "Bearer ${session.accessToken}")
            else -> error("Not connected to Roblox. Connect via OAuth 2.0 or Open Cloud API Key first.")
        }
    }

    private fun executeJson(request: Request): JSONObject {
        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val msg = runCatching {
                    val err = JSONObject(raw)
                    err.optString("message").ifBlank {
                        err.optString("error_description").ifBlank { err.optString("error") }
                    }
                }.getOrDefault("")
                error("HTTP ${response.code}: ${msg.ifBlank { raw.take(240) }}")
            }
            if (raw.isBlank()) return JSONObject()
            return JSONObject(raw)
        }
    }

    private fun encodePath(segment: String): String =
        URLEncoder.encode(segment.trim(), "UTF-8").replace("+", "%20")

    private fun generateCodeVerifier(): String = generateRandomUrlSafe(48)

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
