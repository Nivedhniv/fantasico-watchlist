package com.example.dowatch

import com.bumptech.glide.Priority
import com.bumptech.glide.RequestManager
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.Options
import com.bumptech.glide.load.data.DataFetcher
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.model.ModelLoader
import com.bumptech.glide.load.model.ModelLoaderFactory
import com.bumptech.glide.load.model.MultiModelLoaderFactory
import com.bumptech.glide.signature.ObjectKey
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream

// Keep Glide's transforms and lifecycle cancellation, but give each title an
// independently removable cache instead of Glide's opaque shared disk keys.
internal fun RequestManager.art(url: String?, owner: String) =
    load(url?.takeIf { it.isNotBlank() }?.let { LibraryCache.Key(owner, it) })
        .diskCacheStrategy(DiskCacheStrategy.NONE).skipMemoryCache(true)

internal class Artwork : ModelLoader<LibraryCache.Key, InputStream>,
    ModelLoaderFactory<LibraryCache.Key, InputStream> {
    private val http = OkHttpClient()
    override fun build(multiFactory: MultiModelLoaderFactory) = this
    override fun teardown() = Unit
    override fun handles(model: LibraryCache.Key) =
        model.resource.startsWith("https://image.tmdb.org/")

    override fun buildLoadData(model: LibraryCache.Key, width: Int, height: Int, options: Options) =
        ModelLoader.LoadData(ObjectKey(model), Fetch(model))

    private inner class Fetch(val key: LibraryCache.Key) : DataFetcher<InputStream> {
        private val call = http.newCall(Request.Builder().url(key.resource).build())
        private val started = LibraryCache.session
        override fun loadData(priority: Priority, callback: DataFetcher.DataCallback<in InputStream>) {
            try {
                val bytes = LibraryCache.get(key) ?: call.execute().use { response ->
                    if (!response.isSuccessful) throw IOException("Image HTTP ${response.code}")
                    val data = response.body?.bytes() ?: throw IOException("Empty artwork")
                    LibraryCache.put(key, data, started)
                    data
                }
                if (!call.isCanceled()) callback.onDataReady(ByteArrayInputStream(bytes))
            } catch (e: IOException) {
                callback.onLoadFailed(e)
            }
        }
        override fun cancel() = call.cancel()
        override fun cleanup() = Unit
        override fun getDataClass() = InputStream::class.java
        override fun getDataSource() = DataSource.REMOTE
    }
}
