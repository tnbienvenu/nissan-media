package com.exemple.lecteuraudio.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Pochettes choisies par l'utilisateur (depuis la galerie), pour un titre, un album ou un dossier.
 * Les images sont copiées, réduites, dans la mémoire privée de l'application :
 * les fichiers audio ne sont jamais modifiés.
 */
object CoverStore {
    enum class Scope { TRACK, ALBUM, FOLDER, PLAYLIST }

    private var dir: File? = null
    private class Info(val albumId: Long, val folderPath: String)
    private val index = ConcurrentHashMap<String, Info>()

    private val _version = MutableStateFlow(0)
    /** Change à chaque ajout ou suppression : les images affichées se mettent à jour. */
    val version: StateFlow<Int> = _version

    fun init(context: Context) {
        if (dir == null) dir = File(context.filesDir, "pochettes").apply { mkdirs() }
    }

    /** Associe chaque titre à son album et à son dossier (appelé au chargement de la bibliothèque). */
    fun index(tracks: List<Track>) {
        for (t in tracks) index[t.uri.toString()] = Info(t.albumId, t.path.substringBeforeLast('/', t.folder))
    }

    fun keyFor(scope: Scope, t: Track): String = when (scope) {
        Scope.TRACK -> t.uri.toString()
        Scope.ALBUM -> t.albumId.toString()
        Scope.FOLDER -> t.path.substringBeforeLast('/', t.folder)
        Scope.PLAYLIST -> t.uri.toString()
    }

    private fun file(scope: Scope, key: String): File? {
        val d = dir ?: return null
        val h = MessageDigest.getInstance("SHA-1").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(d, "${scope.name.lowercase()}_$h.jpg")
    }

    /** Pochette personnalisée applicable à ce fichier (titre, puis album, puis dossier). */
    fun customFor(uri: Uri): File? {
        val k = uri.toString()
        file(Scope.TRACK, k)?.takeIf { it.exists() }?.let { return it }
        val info = index[k] ?: return null
        file(Scope.ALBUM, info.albumId.toString())?.takeIf { it.exists() }?.let { return it }
        return file(Scope.FOLDER, info.folderPath)?.takeIf { it.exists() }
    }

    /** Dossier du fichier, s'il est connu. */
    fun folderOf(uri: Uri): String? = index[uri.toString()]?.folderPath?.takeIf { it.startsWith("/") }

    /** Image enregistrée pour ce titre, album, dossier ou liste (null s'il n'y en a pas). */
    fun fileFor(scope: Scope, key: String): File? = file(scope, key)?.takeIf { it.exists() }

    fun has(scope: Scope, key: String) = file(scope, key)?.exists() == true

    /** Copie l'image choisie (réduite à 1200 px, JPEG) comme pochette. */
    suspend fun save(context: Context, source: Uri, scope: Scope, key: String): Boolean = withContext(Dispatchers.IO) {
        val target = file(scope, key) ?: return@withContext false
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1200) sample *= 2
            val bmp = context.contentResolver.openInputStream(source)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching false
            // Recadrage carré centré, comme une pochette
            val side = minOf(bmp.width, bmp.height)
            val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
            target.outputStream().use { square.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            _version.value++
            true
        }.getOrDefault(false)
    }

    fun remove(scope: Scope, key: String) {
        if (file(scope, key)?.delete() == true) _version.value++
    }
}
