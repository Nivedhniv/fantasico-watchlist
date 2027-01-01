package com.example.dowatch

import android.util.AtomicFile
import android.util.LruCache
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest

// Only saved titles have a disk namespace. All file calls run on IO or Glide workers.
internal object LibraryCache {
    data class Key(val owner: String, val resource: String)
    private lateinit var root: File
    private var saved = emptySet<String>()
    private val validOwner = Regex("(movie|tv)_[0-9]+")
    private val memory = object : LruCache<Key, ByteArray>(24 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: ByteArray) = value.size
    }
    @Volatile var session = 0L
        private set

    fun start(directory: File) {
        root = File(directory, "watchlist-v1")
    }

    @Synchronized fun endSession() {
        session++
        memory.evictAll()
    }

    @Synchronized fun sync(ids: List<String>) {
        val next = ids.filter(validOwner::matches).toSet()
        val removed = saved - next
        val added = next - saved
        // Ignore requests still in flight when the user deleted a title.
        if (removed.isNotEmpty()) session++
        saved = next
        root.listFiles()?.filter { it.name !in next }?.forEach { it.deleteRecursively() }
        memory.snapshot().forEach { (key, bytes) ->
            when {
                key.owner in removed || (removed.isNotEmpty() && key.owner == "search") ->
                    memory.remove(key)
                key.owner in added -> write(key, bytes)
            }
        }
    }

    private fun file(key: Key): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.resource.toByteArray())
        val name = android.util.Base64.encodeToString(hash,
            android.util.Base64.NO_WRAP or android.util.Base64.URL_SAFE)
        return File(File(root, key.owner), name)
    }

    @Synchronized fun get(key: Key): ByteArray? {
        memory.get(key)?.let { return it }
        if (key.owner !in saved) return null
        val path = file(key)
        if (!path.exists()) return null
        // Refresh TMDB metadata each day. Image URLs include the image version.
        if (!key.resource.startsWith("https://") &&
            System.currentTimeMillis() - path.lastModified() > 86_400_000L) return null
        return try {
            AtomicFile(path).readFully().also { memory.put(key, it) }
        } catch (_: IOException) { null }
    }

    @Synchronized fun put(key: Key, data: ByteArray, started: Long) {
        if (started != session || data.isEmpty()) return
        memory.put(key, data)
        if (key.owner in saved) write(key, data)
    }

    private fun write(key: Key, data: ByteArray) {
        val target = AtomicFile(file(key))
        try {
            val stream = target.startWrite()
            try {
                stream.write(data)
                target.finishWrite(stream)
            } catch (e: IOException) {
                target.failWrite(stream)
            }
        } catch (_: IOException) {
            // A full or unavailable cache must not block viewing a title.
        }
    }
}

internal class CachedTmdb(private val remote: TmdbApi) : TmdbApi {
    private val gson = Gson()
    private suspend inline fun <reified T : Any> read(
        owner: String, resource: String, crossinline fetch: suspend () -> T
    ): T = withContext(Dispatchers.IO) {
        val started = LibraryCache.session
        val key = LibraryCache.Key(owner, resource)
        LibraryCache.get(key)?.let { bytes ->
            runCatching { gson.fromJson(String(bytes), T::class.java) }.getOrNull()
                ?.let { return@withContext it }
        }
        fetch().also { LibraryCache.put(key, gson.toJson(it).toByteArray(), started) }
    }

    suspend fun refreshTrending(): TmdbSearchResponse = withContext(Dispatchers.IO) {
        val started = LibraryCache.session
        val key = LibraryCache.Key("trending", java.time.LocalDate.now().toString())
        val fresh = remote.trendingToday()
        if (fresh.results.isNullOrEmpty()) throw IOException("Empty trending response")
        LibraryCache.put(key, gson.toJson(fresh).toByteArray(), started)
        fresh
    }

    override suspend fun trendingToday() =
        read("trending", java.time.LocalDate.now().toString()) { remote.trendingToday() }

    override suspend fun searchMovies(query: String) =
        read("search", "movie:$query") { remote.searchMovies(query) }
    override suspend fun searchTvShows(query: String) =
        read("search", "tv:$query") { remote.searchTvShows(query) }
    override suspend fun getMovieDetails(id: Int) =
        read("movie_$id", "details") { remote.getMovieDetails(id) }
    override suspend fun getTvDetails(id: Int) =
        read("tv_$id", "details") { remote.getTvDetails(id) }
    override suspend fun getMovieCredits(id: Int) =
        read("movie_$id", "credits") { remote.getMovieCredits(id) }
    override suspend fun getTvCredits(id: Int) =
        read("tv_$id", "credits") { remote.getTvCredits(id) }
}
