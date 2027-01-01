package com.example.dowatch

import android.util.Log
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.android.awaitFrame
import kotlinx.coroutines.launch

// Fetch immediately, but leave inflation, layout and portrait requests off the opening frames.
internal fun AppCompatActivity.loadCredits(id: Int, mediaType: String, opened: Deferred<Unit>) {
    val cast = findViewById<LinearLayout>(R.id.castContainer)
    val crew = findViewById<LinearLayout>(R.id.crewContainer)
    fun visibility(hasCast: Boolean, hasCrew: Boolean) {
        val castState = if (hasCast) View.VISIBLE else View.GONE
        val crewState = if (hasCrew) View.VISIBLE else View.GONE
        findViewById<View>(R.id.castTitle).visibility = castState
        findViewById<View>(R.id.castScroll).visibility = castState
        findViewById<View>(R.id.crewTitle).visibility = crewState
        findViewById<View>(R.id.crewScroll).visibility = crewState
    }
    visibility(false, false)
    lifecycleScope.launch {
        try {
            val api = TmdbRetrofitClient.api
            val credits = if (mediaType == "tv") api.getTvCredits(id) else api.getMovieCredits(id)
            opened.await()
            awaitFrame()
            if (isFinishing || isDestroyed) return@launch
            cast.removeAllViews()
            crew.removeAllViews()
            val images = Glide.with(this@loadCredits)
            var count = 0
            suspend fun add(row: LinearLayout, name: String?, role: String, path: String?) {
                if (count++ % 3 == 2) awaitFrame()
                if (isFinishing || isDestroyed) return
                val person = layoutInflater.inflate(R.layout.roundpic, row, false)
                person.findViewById<TextView>(R.id.name).text = name
                person.findViewById<TextView>(R.id.role).text = role
                images.art(path?.let { "https://image.tmdb.org/t/p/w185$it" }, "${mediaType}_$id")
                    .placeholder(R.drawable.round_account_circle_24)
                    .error(R.drawable.round_account_circle_24)
                    .circleCrop()
                    .into(person.findViewById<ImageView>(R.id.peoplepic))
                row.addView(person)
                if (row.childCount == 1) visibility(cast.childCount > 0, crew.childCount > 0)
            }
            credits.cast.orEmpty().take(10).forEach {
                add(cast, it.name, it.character ?: "Actor", it.profile_path)
            }
            val jobs = setOf("Director", "Writer", "Screenplay", "Original Music Composer")
            credits.crew.orEmpty().filter { it.job in jobs }
                .distinctBy { it.id to it.job }.take(10).forEach {
                    add(crew, it.name, it.job ?: it.department ?: "Crew", it.profile_path)
                }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("TMDB_CREDITS", "Could not load credits", e)
        }
    }
}
