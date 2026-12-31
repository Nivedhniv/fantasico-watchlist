package com.example.dowatch

import com.example.dowatch.data.Show

internal data class CarouselItem(
    val key: String,
    val title: String,
    val poster: String,
    val summary: String,
    val release: Show? = null
)

internal fun carouselItems(releases: List<Show>, trending: List<TmdbSearchResult>): List<CarouselItem> {
    val personal = releases.sortedByDescending { it.releaseDate }.map {
        CarouselItem(it.externalId, it.title, it.posterurl, "", it)
    }
    val seen = personal.mapTo(mutableSetOf()) { it.key }
    val popular = trending.asSequence().mapNotNull { item ->
        val title = when (item.media_type) {
            "movie" -> item.title
            "tv" -> item.name
            else -> null
        }
        val path = item.poster_path
        val overview = item.overview
        if (title.isNullOrBlank() || path.isNullOrBlank() || overview.isNullOrBlank()) return@mapNotNull null
        val key = "${item.media_type}_${item.id}"
        if (!seen.add(key)) return@mapNotNull null
        CarouselItem(key, title, "https://image.tmdb.org/t/p/w500$path",
            overview.trim().replace(Regex("\\s+"), " "))
    }.take(10)
    return personal + popular
}
