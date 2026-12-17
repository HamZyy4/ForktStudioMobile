package com.forkt.studio.ui

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.forkt.studio.data.RobloxFileEngine
import com.forkt.studio.data.model.*
import com.forkt.studio.data.roblox.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class StudioTab(val label: String) {
    EXPLORER("Explorer"),
    VIEWPORT("Viewport"),
    SCRIPT("Script"),
    PROPERTIES("Properties"),
    CLOUD("Cloud & API")
}

data class StudioLogLine(
    val timestamp: String,
    val level: String, // INFO, WARN, ERROR, CLOUD
    val message: String
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val cloudService = RobloxCloudService(application.applicationContext)

    var project by mutableStateOf(RobloxTemplates.createBaseplatePlace())
        private set

    var activeTab by mutableStateOf(StudioTab.EXPLORER)
    var selectedUid by mutableStateOf<String?>(null)
    var activeScriptUid by mutableStateOf<String?>(null)
    var explorerSearch by mutableStateOf("")
    var expandedUids by mutableStateOf<Set<String>>(emptySet())
        private set

    var statusBanner by mutableStateOf("Ready · Baseplate starter loaded")
        private set
    var isBusy by mutableStateOf(false)
        private set

    var scriptFontSizeSp by mutableFloatStateOf(13f)
    var showCreditsDialog by mutableStateOf(false)
    var showAddInstanceDialog by mutableStateOf(false)
    var addInstanceTargetParentUid by mutableStateOf<String?>(null)

    var consoleLogs by mutableStateOf<List<StudioLogLine>>(emptyList())
        private set

    // Undo / Redo Stacks (bounded to 30 snapshots)
    private val undoStack = mutableListOf<RobloxProject>()
    private val redoStack = mutableListOf<RobloxProject>()
    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    // Roblox Account & Cloud State
    var robloxSession by mutableStateOf(cloudService.loadSession())
        private set
    var avatarBitmap by mutableStateOf<Bitmap?>(null)
        private set
    var userExperiences by mutableStateOf<List<RobloxExperience>>(emptyList())
        private set
    var selectedUniverseId by mutableStateOf("")
    var selectedPlaceId by mutableStateOf("")
    var dataStores by mutableStateOf<List<RobloxDataStoreInfo>>(emptyList())
        private set
    var selectedDataStoreId by mutableStateOf("")
    var dataStoreEntries by mutableStateOf<List<RobloxDataStoreEntry>>(emptyList())
        private set
    var lastLuauResult by mutableStateOf<RobloxLuauExecutionResult?>(null)
        private set

    init {
        expandDefaultNodes(project)
        selectDefaultNodes(project)
        log("INFO", "Forkt Studio Mobile initialized · Developer @sukitovone · Pengembang By @forkt")
        if (robloxSession.isConnected) {
            loadAvatarIfAvailable(robloxSession.avatarUrl)
            if (robloxSession.userId.isNotBlank()) {
                refreshUserExperiences()
            }
        }
    }

    /** Returns a session with a valid OAuth token (auto-refreshing when it expired). */
    private suspend fun freshSession(): RobloxAccountSession {
        val updated = cloudService.ensureFreshSession(robloxSession)
        if (updated != robloxSession) robloxSession = updated
        return updated
    }

    fun selectedInstance(): RobloxInstance? = selectedUid?.let { project.findByUid(it) }

    fun activeScript(): RobloxInstance? = activeScriptUid?.let { project.findByUid(it) }
        ?: project.collectScripts().firstOrNull()

    fun toggleExpanded(uid: String) {
        expandedUids = if (uid in expandedUids) expandedUids - uid else expandedUids + uid
    }

    fun expandAll() {
        val all = mutableSetOf<String>()
        fun walk(n: RobloxInstance) {
            if (n.children.isNotEmpty()) all.add(n.uid)
            n.children.forEach { walk(it) }
        }
        project.rootInstances.forEach { walk(it) }
        expandedUids = all
    }

    fun collapseAll() {
        expandedUids = emptySet()
    }

    fun selectInstance(instance: RobloxInstance, openScriptIfScript: Boolean = false) {
        selectedUid = instance.uid
        if (instance.isScript) {
            activeScriptUid = instance.uid
            if (openScriptIfScript) {
                activeTab = StudioTab.SCRIPT
            }
        }
    }

    fun openScriptInEditor(script: RobloxInstance) {
        selectedUid = script.uid
        activeScriptUid = script.uid
        activeTab = StudioTab.SCRIPT
    }

    // ---- Project Open / Save / Templates ----

    fun loadTemplate(templateProject: RobloxProject) {
        undoStack.clear()
        redoStack.clear()
        project = templateProject
        expandDefaultNodes(templateProject)
        selectDefaultNodes(templateProject)
        statusBanner = "Loaded template: ${templateProject.displayName}"
        log("INFO", "Created new project from template '${templateProject.displayName}'")
    }

    fun importBytes(displayName: String, bytes: ByteArray, sourceUriString: String?) {
        viewModelScope.launch {
            isBusy = true
            runCatching {
                withContext(Dispatchers.IO) {
                    RobloxFileEngine.openProject(displayName, bytes, sourceUriString)
                }
            }.onSuccess { loaded ->
                undoStack.clear()
                redoStack.clear()
                project = loaded
                expandDefaultNodes(loaded)
                selectDefaultNodes(loaded)
                val count = loaded.countInstances()
                statusBanner = "Opened ${loaded.displayName} (${loaded.format.label}) · $count instances"
                log("INFO", "Opened '$displayName' [${loaded.format.name}] with $count instances (lossless DOM ready)")
            }.onFailure { err ->
                statusBanner = "Open failed: ${err.message}"
                log("ERROR", "Failed to open '$displayName': ${err.message}")
            }
            isBusy = false
        }
    }

    fun encodeProjectBytes(targetFormat: RobloxFormat = project.format): ByteArray {
        return RobloxFileEngine.encodeProject(project, targetFormat)
    }

    fun markSaved(newDisplayName: String? = null, newFormat: RobloxFormat? = null, uriString: String? = null) {
        project = project.copy(
            displayName = newDisplayName ?: project.displayName,
            format = newFormat ?: project.format,
            sourceUriString = uriString ?: project.sourceUriString,
            isDirty = false
        )
        statusBanner = "Saved ${project.displayName} cleanly (zero data loss)"
        log("INFO", "Saved '${project.displayName}' [${project.format.name}]")
    }

    // ---- Undo / Redo & Tree Mutations ----

    private fun pushUndoSnapshot() {
        lastScriptEditUid = null
        undoStack.add(project)
        if (undoStack.size > 30) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        lastScriptEditUid = null
        redoStack.add(project)
        project = undoStack.removeAt(undoStack.lastIndex)
        statusBanner = "Undo applied"
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        lastScriptEditUid = null
        undoStack.add(project)
        project = redoStack.removeAt(redoStack.lastIndex)
        statusBanner = "Redo applied"
    }

    /** Plugin: ubah satu properti bool di semua part. */
    fun setAllParts(property: String, value: Boolean) {
        pushUndoSnapshot()
        val parts = setOf("Part", "MeshPart", "WedgePart", "SpawnLocation", "Seat", "VehicleSeat", "TrussPart")
        fun apply(node: RobloxInstance): RobloxInstance {
            val next = node.copy(children = node.children.map(::apply))
            return if (node.className in parts) next.withProperty(property, RobloxPropertyValue.BoolVal(value)) else next
        }
        project = project.copy(rootInstances = project.rootInstances.map(::apply), isDirty = true)
        statusBanner = "Plugin: $property = $value"
    }

    fun importModel(roots: List<RobloxInstance>) {
        pushUndoSnapshot()
        val tag = "imp${System.nanoTime()}-"
        fun retag(n: RobloxInstance): RobloxInstance = n.copy(
            uid = java.util.UUID.randomUUID().toString(),
            referent = tag + n.referent,
            properties = n.properties.mapValues { (_, v) ->
                if (v is RobloxPropertyValue.RefVal && v.referent != null && v.referent != "null") RobloxPropertyValue.RefVal(tag + v.referent) else v
            },
            children = n.children.map(::retag)
        )
        val workspace = project.rootInstances.firstOrNull { it.className == "Workspace" }?.uid
        roots.forEach { project = project.addChild(workspace, retag(it)) }
        statusBanner = "Model di-import"
    }

    fun transformPart(uid: String, cf: RobloxPropertyValue.CFrameVal, size: RobloxPropertyValue.Vector3Val, snapshot: Boolean) {
        if (snapshot) pushUndoSnapshot()
        project = project.updateInstance(uid) { it.withProperty("CFrame", cf).withProperty("Size", size) }.copy(isDirty = true)
    }

    fun addInstance(className: String, parentUid: String?, extra: Map<String, RobloxPropertyValue> = emptyMap()) {
        pushUndoSnapshot()
        val base = RobloxTemplates.createInstance(className)
        val created = base.copy(properties = LinkedHashMap(base.properties).apply { putAll(extra) })
        project = project.addChild(parentUid, created)
        if (parentUid != null) {
            expandedUids = expandedUids + parentUid
        }
        selectedUid = created.uid
        if (created.isScript) {
            activeScriptUid = created.uid
        }
        statusBanner = "Added $className"
        log("INFO", "Added Instance <$className> '${created.name}'")
    }

    fun duplicateInstance(uid: String) {
        pushUndoSnapshot()
        val (updated, cloned) = project.duplicateInstance(uid)
        project = updated
        if (cloned != null) {
            selectedUid = cloned.uid
            statusBanner = "Duplicated '${cloned.name}'"
        }
    }

    fun deleteInstance(uid: String) {
        val target = project.findByUid(uid) ?: return
        pushUndoSnapshot()
        project = project.deleteInstance(uid)
        if (selectedUid == uid) selectedUid = project.rootInstances.firstOrNull()?.uid
        if (activeScriptUid == uid) activeScriptUid = project.collectScripts().firstOrNull()?.uid
        statusBanner = "Deleted '${target.name}'"
        log("INFO", "Deleted Instance '${target.name}' (${target.className})")
    }

    fun reparentInstance(uid: String, newParentUid: String?) {
        pushUndoSnapshot()
        project = project.reparentInstance(uid, newParentUid)
        if (newParentUid != null) expandedUids = expandedUids + newParentUid
        statusBanner = "Moved instance"
    }

    fun updateProperty(instanceUid: String, propName: String, newValue: RobloxPropertyValue) {
        pushUndoSnapshot()
        project = project.updateInstance(instanceUid) { inst ->
            inst.withProperty(propName, newValue)
        }
        statusBanner = "Updated $propName"
    }

    fun removeProperty(instanceUid: String, propName: String) {
        pushUndoSnapshot()
        project = project.updateInstance(instanceUid) { inst ->
            inst.withoutProperty(propName)
        }
        statusBanner = "Removed property $propName"
    }

    private var lastScriptEditUid: String? = null
    private var lastScriptEditAtMs: Long = 0L

    fun updateScriptSource(scriptUid: String, newSource: String) {
        val current = project.findByUid(scriptUid) ?: return
        if (current.scriptSource == newSource) return
        // Coalesce rapid keystrokes into one undo step so typing does not flood the 30-step history.
        val now = System.currentTimeMillis()
        val coalesce = lastScriptEditUid == scriptUid && now - lastScriptEditAtMs < 1500L
        if (!coalesce) pushUndoSnapshot()
        lastScriptEditUid = scriptUid
        lastScriptEditAtMs = now
        project = project.updateInstance(scriptUid) { inst ->
            inst.withProperty("Source", RobloxPropertyValue.ProtectedStringVal(newSource))
        }
        statusBanner = "Script '${current.name}' updated"
    }

    fun nudgePartPosition(uid: String, dx: Float, dy: Float, dz: Float) {
        val inst = project.findByUid(uid) ?: return
        pushUndoSnapshot()
        val updated = when (val cf = inst.properties["CFrame"]) {
            is RobloxPropertyValue.CFrameVal ->
                inst.withProperty("CFrame", cf.copy(x = cf.x + dx, y = cf.y + dy, z = cf.z + dz))
            else -> {
                val pos = (inst.properties["Position"] as? RobloxPropertyValue.Vector3Val)
                    ?: RobloxPropertyValue.Vector3Val(0f, 0f, 0f)
                inst.withProperty("Position", pos.copy(x = pos.x + dx, y = pos.y + dy, z = pos.z + dz))
            }
        }
        project = project.updateInstance(uid) { updated }
    }

    // ---- Roblox Account & Cloud Operations ----

    fun beginOAuthLogin(clientId: String, scopes: String): Uri {
        return cloudService.beginOAuthPkce(clientId, scopes)
    }

    fun handleOAuthRedirect(uri: Uri) {
        viewModelScope.launch {
            isBusy = true
            runCatching {
                cloudService.completeOAuthCallback(uri)
            }.onSuccess { session ->
                robloxSession = session
                statusBanner = "Connected to Roblox as @${session.username}"
                log("CLOUD", "OAuth 2.0 PKCE connected: @${session.username} (ID ${session.userId})")
                loadAvatarIfAvailable(session.avatarUrl)
                refreshUserExperiences()
            }.onFailure { err ->
                statusBanner = "OAuth error: ${err.message}"
                log("ERROR", "OAuth failed: ${err.message}")
            }
            isBusy = false
        }
    }

    fun connectWithApiKey(apiKey: String, usernameOrId: String) {
        viewModelScope.launch {
            isBusy = true
            runCatching {
                cloudService.connectWithApiKeyAndUsername(apiKey, usernameOrId)
            }.onSuccess { session ->
                robloxSession = session
                val label = if (session.username.isNotBlank()) "@${session.username}" else "API Key"
                statusBanner = "Connected via Open Cloud ($label)"
                log("CLOUD", "Open Cloud API Key connected for $label (ID ${session.userId.ifBlank { "N/A" }})")
                loadAvatarIfAvailable(session.avatarUrl)
                if (session.userId.isNotBlank()) refreshUserExperiences()
            }.onFailure { err ->
                statusBanner = "Connection failed: ${err.message}"
                log("ERROR", "Open Cloud connect failed: ${err.message}")
            }
            isBusy = false
        }
    }

    fun disconnectRoblox() {
        val current = robloxSession
        viewModelScope.launch {
            if (current.mode == RobloxAuthMode.OAUTH_PKCE) {
                cloudService.revokeOAuthToken(current)
            } else {
                cloudService.clearSession()
            }
            robloxSession = cloudService.loadSession()
            avatarBitmap = null
            userExperiences = emptyList()
            dataStores = emptyList()
            dataStoreEntries = emptyList()
            statusBanner = "Disconnected from Roblox account"
            log("CLOUD", "Signed out from Roblox session")
        }
    }

    fun refreshUserExperiences() {
        val uid = robloxSession.userId
        if (uid.isBlank()) return
        viewModelScope.launch {
            runCatching {
                cloudService.fetchUserExperiences(uid)
            }.onSuccess { list ->
                userExperiences = list
                if (selectedUniverseId.isBlank() && list.isNotEmpty()) {
                    selectedUniverseId = list.first().universeId
                    selectedPlaceId = list.first().rootPlaceId
                }
                log("CLOUD", "Loaded ${list.size} experiences for user $uid")
            }.onFailure { err ->
                log("WARN", "Unable to list experiences: ${err.message}")
            }
        }
    }

    fun publishCurrentPlaceToRoblox(publishLive: Boolean) {
        if (!robloxSession.isConnected) {
            statusBanner = "Connect your Roblox account or API Key first."
            return
        }
        val universeId = selectedUniverseId.trim()
        val placeId = selectedPlaceId.trim()
        if (universeId.isBlank() || placeId.isBlank()) {
            statusBanner = "Enter Universe ID and Place ID before publishing."
            return
        }
        viewModelScope.launch {
            isBusy = true
            runCatching {
                val targetFormat = if (project.format == RobloxFormat.RBXL) RobloxFormat.RBXL else RobloxFormat.RBXLX
                val bytes = withContext(Dispatchers.Default) {
                    RobloxFileEngine.encodeProject(project, targetFormat)
                }
                cloudService.publishPlaceVersion(
                    freshSession(), universeId, placeId, bytes, publishLive,
                    isXml = !targetFormat.isBinary
                )
            }.onSuccess { version ->
                statusBanner = "Published Place $placeId (v$version) to Roblox!"
                log("CLOUD", "Published '${project.displayName}' -> Universe $universeId / Place $placeId (version $version)")
            }.onFailure { err ->
                statusBanner = "Publish failed: ${err.message}"
                log("ERROR", "Place publish failed: ${err.message}")
            }
            isBusy = false
        }
    }

    fun loadDataStores() {
        val universeId = selectedUniverseId.trim()
        if (!robloxSession.isConnected || universeId.isBlank()) {
            statusBanner = "Connect to Roblox and enter a Universe ID first."
            return
        }
        viewModelScope.launch {
            isBusy = true
            runCatching {
                cloudService.listDataStores(freshSession(), universeId)
            }.onSuccess { stores ->
                dataStores = stores
                if (stores.isNotEmpty()) {
                    selectedDataStoreId = stores.first().id
                    loadDataStoreEntries(stores.first().id)
                } else {
                    dataStoreEntries = emptyList()
                }
                log("CLOUD", "Found ${stores.size} DataStores in Universe $universeId")
            }.onFailure { err ->
                statusBanner = "DataStore error: ${err.message}"
                log("ERROR", "List DataStores failed: ${err.message}")
            }
            isBusy = false
        }
    }

    fun loadDataStoreEntries(storeId: String) {
        val universeId = selectedUniverseId.trim()
        if (storeId.isBlank() || universeId.isBlank()) return
        selectedDataStoreId = storeId
        viewModelScope.launch {
            isBusy = true
            runCatching {
                cloudService.listDataStoreEntries(freshSession(), universeId, storeId)
            }.onSuccess { entries ->
                dataStoreEntries = entries
                log("CLOUD", "Loaded ${entries.size} entries from DataStore '$storeId'")
            }.onFailure { err ->
                statusBanner = "Entries error: ${err.message}"
                log("ERROR", "List entries failed: ${err.message}")
            }
            isBusy = false
        }
    }

    fun writeDataStoreEntry(storeId: String, entryKey: String, jsonValue: String) {
        val universeId = selectedUniverseId.trim()
        if (universeId.isBlank() || storeId.isBlank() || entryKey.isBlank()) return
        viewModelScope.launch {
            isBusy = true
            runCatching {
                cloudService.setDataStoreEntry(freshSession(), universeId, storeId, entryKey, jsonValue)
            }.onSuccess {
                statusBanner = "Updated DataStore entry '$entryKey'"
                log("CLOUD", "Saved DataStore '$storeId'[$entryKey]")
                loadDataStoreEntries(storeId)
            }.onFailure { err ->
                statusBanner = "DataStore write failed: ${err.message}"
                log("ERROR", "DataStore write failed: ${err.message}")
            }
            isBusy = false
        }
    }

    fun sendMessagingBroadcast(topic: String, message: String) {
        val universeId = selectedUniverseId.trim()
        if (!robloxSession.isConnected || universeId.isBlank()) {
            statusBanner = "Connect to Roblox and set Universe ID first."
            return
        }
        viewModelScope.launch {
            isBusy = true
            runCatching {
                cloudService.publishMessagingService(freshSession(), universeId, topic, message)
            }.onSuccess {
                statusBanner = "Broadcast sent to topic '$topic'"
                log("CLOUD", "MessagingService published to '$topic': $message")
            }.onFailure { err ->
                statusBanner = "Messaging error: ${err.message}"
                log("ERROR", "MessagingService failed: ${err.message}")
            }
            isBusy = false
        }
    }

    fun runScriptInRobloxCloud(scriptSource: String) {
        val universeId = selectedUniverseId.trim()
        val placeId = selectedPlaceId.trim()
        if (!robloxSession.isConnected || universeId.isBlank() || placeId.isBlank()) {
            statusBanner = "Connect to Roblox + set Universe & Place ID in Cloud tab to run remotely."
            return
        }
        viewModelScope.launch {
            isBusy = true
            statusBanner = "Executing Luau script on Roblox Cloud..."
            runCatching {
                cloudService.executeLuauScript(freshSession(), universeId, placeId, scriptSource)
            }.onSuccess { res ->
                lastLuauResult = res
                statusBanner = "Cloud Luau task ${res.state}"
                log("CLOUD", "Luau Execution state=${res.state}, logs=${res.logs.size}")
                res.logs.forEach { log("CLOUD", "  > $it") }
                if (!res.errorMessage.isNullOrBlank()) log("ERROR", "Luau Error: ${res.errorMessage}")
            }.onFailure { err ->
                statusBanner = "Luau Execution failed: ${err.message}"
                log("ERROR", "Luau Execution failed: ${err.message}")
            }
            isBusy = false
        }
    }

    fun insertDocSnippetIntoActiveScript(snippet: String) {
        val script = activeScript()
        if (script == null) {
            // Create a Script inside ServerScriptService or root if none exists
            val targetParent = project.rootInstances.firstOrNull { it.className == "ServerScriptService" }?.uid
                ?: project.rootInstances.firstOrNull()?.uid
            pushUndoSnapshot()
            val created = RobloxTemplates.createInstance("Script")
                .withProperty("Source", RobloxPropertyValue.ProtectedStringVal("$snippet\n"))
            project = project.addChild(targetParent, created)
            selectedUid = created.uid
            activeScriptUid = created.uid
            activeTab = StudioTab.SCRIPT
            statusBanner = "Created new Script with snippet"
            return
        }
        val existing = script.scriptSource.orEmpty()
        val merged = if (existing.isBlank()) "$snippet\n" else "$existing\n$snippet\n"
        updateScriptSource(script.uid, merged)
        activeScriptUid = script.uid
        selectedUid = script.uid
        activeTab = StudioTab.SCRIPT
        statusBanner = "Inserted API snippet into '${script.name}'"
    }

    // ---- Helpers ----

    private fun loadAvatarIfAvailable(url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            avatarBitmap = cloudService.loadImageBitmap(url)
        }
    }

    private fun expandDefaultNodes(proj: RobloxProject) {
        val expanded = mutableSetOf<String>()
        for (root in proj.rootInstances) {
            expanded.add(root.uid)
        }
        expandedUids = expanded
    }

    private fun selectDefaultNodes(proj: RobloxProject) {
        selectedUid = proj.rootInstances.firstOrNull()?.uid
        activeScriptUid = proj.collectScripts().firstOrNull()?.uid
    }

    fun log(level: String, message: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        consoleLogs = (consoleLogs + StudioLogLine(ts, level, message)).takeLast(120)
    }

    fun clearLogs() {
        consoleLogs = emptyList()
    }
}
