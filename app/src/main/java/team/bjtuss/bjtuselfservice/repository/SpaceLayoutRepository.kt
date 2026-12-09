package team.bjtuss.bjtuselfservice.repository

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import org.json.JSONArray
import org.json.JSONObject
import team.bjtuss.bjtuselfservice.MainApplication
import team.bjtuss.bjtuselfservice.screen.SpaceCatalog
import team.bjtuss.bjtuselfservice.screen.SpaceEntry
import team.bjtuss.bjtuselfservice.screen.SpaceLayout

private val Context.spaceLayoutStore by preferencesDataStore(name = "space_layout")
private val SPACE_LAYOUT_KEY = stringPreferencesKey("layout_json")
private val EXIT_CANCEL_EXECUTES_KEY = booleanPreferencesKey("exit_cancel_executes")

object SpaceLayoutRepository {
    @Volatile
    private var cachedLayout: SpaceLayout? = null

    fun cachedLayout(): SpaceLayout = cachedLayout ?: defaultLayout()

    fun getLayout(): Flow<SpaceLayout> =
        MainApplication.appContext.spaceLayoutStore.data.map { preferences ->
            decode(preferences[SPACE_LAYOUT_KEY])
        }.onEach { cachedLayout = it }

    suspend fun saveLayout(layout: SpaceLayout) {
        cachedLayout = layout
        MainApplication.appContext.spaceLayoutStore.edit { preferences ->
            preferences[SPACE_LAYOUT_KEY] = encode(layout)
        }
    }

    fun getExitCancelExecutes(): Flow<Boolean> =
        MainApplication.appContext.spaceLayoutStore.data.map {
            it[EXIT_CANCEL_EXECUTES_KEY] ?: true
        }

    suspend fun setExitCancelExecutes(enabled: Boolean) {
        MainApplication.appContext.spaceLayoutStore.edit {
            it[EXIT_CANCEL_EXECUTES_KEY] = enabled
        }
    }

    fun defaultLayout(): SpaceLayout = SpaceCatalog.defaultLayout()

    private fun encode(layout: SpaceLayout): String {
        val array = JSONArray()
        layout.slots.forEach { entry ->
            if (entry == null) {
                array.put(JSONObject.NULL)
                return@forEach
            }
            val json = JSONObject()
            when (entry) {
                is SpaceEntry.App -> {
                    json.put("type", "app")
                    json.put("id", entry.id)
                }
                is SpaceEntry.Folder -> {
                    json.put("type", "folder")
                    json.put("id", entry.id)
                    json.put("name", entry.name)
                    json.put("apps", JSONArray(entry.appIds))
                }
            }
            array.put(json)
        }
        return JSONObject().put("entries", array).toString()
    }

    private fun decode(raw: String?): SpaceLayout {
        if (raw.isNullOrBlank()) return normalize(SpaceCatalog.defaultLayout())
        return runCatching {
            val array = JSONObject(raw).optJSONArray("entries") ?: JSONArray()
            val slots = mutableListOf<SpaceEntry?>()
            for (i in 0 until array.length()) {
                if (array.isNull(i)) {
                    slots += null
                    continue
                }
                val item = array.optJSONObject(i) ?: continue
                when (item.optString("type")) {
                    "app" -> slots += SpaceEntry.App(item.optString("id"))
                    "folder" -> {
                        val ids = item.optJSONArray("apps")?.let { apps ->
                            buildList {
                                for (j in 0 until apps.length()) {
                                    if (apps.isNull(j)) {
                                        add(null)
                                    } else {
                                        apps.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                                    }
                                }
                            }
                        }.orEmpty()
                        slots += SpaceEntry.Folder(
                            id = item.optString("id").ifBlank { "folder_" + i },
                            name = item.optString("name").ifBlank { "文件夹" },
                            appIds = ids,
                        )
                    }
                }
            }
            normalize(SpaceLayout(slots))
        }.getOrDefault(normalize(SpaceCatalog.defaultLayout()))
    }

    private fun normalize(layout: SpaceLayout): SpaceLayout {
        val seenApps = mutableSetOf<String>()
        val seenEntries = mutableSetOf<String>()
        val result = mutableListOf<SpaceEntry?>()
        layout.slots.forEach { entry ->
            when (entry) {
                null -> result += null
                is SpaceEntry.App -> {
                    result += if (SpaceCatalog.app(entry.id) != null && seenApps.add(entry.id)) {
                        SpaceEntry.App(entry.id)
                    } else null
                }
                is SpaceEntry.Folder -> {
                    val folderId = entry.id.ifBlank { "folder_" + result.size }
                    if (!seenEntries.add(folderId)) {
                        result += null
                        return@forEach
                    }
                    val ids = entry.appIds.filter { appId ->
                        appId != null && SpaceCatalog.app(appId) != null && seenApps.add(appId)
                    }
                    result += SpaceEntry.Folder(folderId, entry.name.ifBlank { "文件夹" }, ids)
                }
            }
        }
        SpaceCatalog.apps.forEach { app ->
            if (seenApps.add(app.id)) {
                val empty = result.indexOfFirst { it == null }
                if (empty >= 0) result[empty] = SpaceEntry.App(app.id)
                else result += SpaceEntry.App(app.id)
            }
        }
        return SpaceLayout(result)
    }
}
