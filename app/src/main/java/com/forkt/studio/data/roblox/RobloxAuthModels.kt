package com.forkt.studio.data.roblox

enum class RobloxAuthMode(val label: String) {
    NONE("Disconnected"),
    OAUTH_PKCE("OAuth 2.0 (PKCE)"),
    API_KEY("Open Cloud API Key")
}

data class RobloxAccountSession(
    val mode: RobloxAuthMode = RobloxAuthMode.NONE,
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val profileUrl: String = "",
    val avatarUrl: String = "",
    val oauthClientId: String = "",
    val oauthScopes: String = DEFAULT_OAUTH_SCOPES,
    val accessToken: String = "",
    val refreshToken: String = "",
    val apiKey: String = "",
    val expiresAtEpochMs: Long = 0L
) {
    val isConnected: Boolean
        get() = when (mode) {
            RobloxAuthMode.OAUTH_PKCE -> accessToken.isNotBlank()
            RobloxAuthMode.API_KEY -> apiKey.isNotBlank()
            RobloxAuthMode.NONE -> false
        }

    companion object {
        const val REDIRECT_URI = "forktstudio://oauth/callback"
        const val DEFAULT_OAUTH_SCOPES =
            "openid profile universe:write universe-places:write universe-datastores.objects:read universe-datastores.objects:write universe-messaging-service:publish"
    }
}

data class RobloxExperience(
    val universeId: String,
    val rootPlaceId: String,
    val name: String,
    val description: String,
    val visits: Long,
    val updated: String
)

data class RobloxDataStoreInfo(
    val id: String,
    val path: String
)

data class RobloxDataStoreEntry(
    val id: String,
    val path: String,
    val valueJson: String,
    val etag: String
)

data class RobloxLuauExecutionResult(
    val taskPath: String,
    val state: String,
    val logs: List<String>,
    val outputJson: String?,
    val errorMessage: String?
)
