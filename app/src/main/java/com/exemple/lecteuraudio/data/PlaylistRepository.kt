package com.exemple.lecteuraudio.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class PlaylistKind { AUDIO, VIDEO }

/** Une liste de lecture : suite d'identifiants MediaStore (titres audio ou vidéos). */
data class Playlist(
    val id: Long,
    val name: String,
    val kind: PlaylistKind,
    val itemIds: List<Long>,
)

/** Listes de lecture enregistrées dans un fichier JSON privé de l'application. */
object PlaylistRepository {

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists

    private var file: File? = null

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        val f = File(context.applicationContext.filesDir, "listes_de_lecture.json")
        file = f
        _playlists.value = runCatching {
            if (!f.exists()) emptyList() else {
                val arr = JSONArray(f.readText())
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    val items = o.getJSONArray("items")
                    Playlist(
                        id = o.getLong("id"),
                        name = o.getString("name"),
                        kind = PlaylistKind.valueOf(o.getString("kind")),
                        itemIds = (0 until items.length()).map { items.getLong(it) },
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    @Synchronized
    private fun commit(list: List<Playlist>) {
        _playlists.value = list
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("name", p.name)
                put("kind", p.kind.name)
                put("items", JSONArray(p.itemIds))
            })
        }
        runCatching { file?.writeText(arr.toString()) }
    }

    private fun edit(id: Long, change: (Playlist) -> Playlist) =
        commit(_playlists.value.map { if (it.id == id) change(it) else it })

    fun create(name: String, kind: PlaylistKind, items: List<Long> = emptyList()): Playlist {
        val p = Playlist(System.currentTimeMillis(), name.trim().ifEmpty { "Nouvelle liste" }, kind, items)
        commit(_playlists.value + p)
        return p
    }

    fun rename(id: Long, name: String) = edit(id) { it.copy(name = name.trim().ifEmpty { it.name }) }

    fun delete(id: Long) = commit(_playlists.value.filterNot { it.id == id })

    fun addItems(id: Long, ids: List<Long>) = edit(id) { it.copy(itemIds = it.itemIds + ids) }

    fun removeAt(id: Long, index: Int) = edit(id) { p ->
        p.copy(itemIds = p.itemIds.toMutableList().also { if (index in it.indices) it.removeAt(index) })
    }

    /** Remplace le contenu (tri, vidage). */
    fun setItems(id: Long, ids: List<Long>) = edit(id) { it.copy(itemIds = ids) }

    /** Ajoute en ignorant les éléments déjà présents ; renvoie le nombre réellement ajouté. */
    fun addNew(id: Long, ids: List<Long>): Int {
        val p = _playlists.value.find { it.id == id } ?: return 0
        val fresh = ids.distinct().filterNot { it in p.itemIds }
        if (fresh.isNotEmpty()) addItems(id, fresh)
        return fresh.size
    }

    fun move(id: Long, from: Int, to: Int) = edit(id) { p ->
        if (from !in p.itemIds.indices || to !in p.itemIds.indices) p
        else p.copy(itemIds = p.itemIds.toMutableList().also { it.add(to, it.removeAt(from)) })
    }
}
