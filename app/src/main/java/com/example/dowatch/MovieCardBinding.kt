package com.example.dowatch

import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.bumptech.glide.Glide
import com.example.dowatch.data.Show

internal fun View.bindMovieCard(show: Show) {
    findViewById<TextView>(R.id.title).text = show.title
    findViewById<TextView>(R.id.yearposter).text = show.year
    val hideRating = show.status == "Upcoming" || show.status == "Plan To Watch"
    findViewById<View>(R.id.ratingbutton).visibility = if (hideRating) View.GONE else View.VISIBLE
    findViewById<TextView>(R.id.usrrating).text =
        if (hideRating) "" else ((show.myrating ?: 0f) * 2).toInt().toString()
    Glide.with(this).art(show.posterurl, show.externalId).into(findViewById<ImageView>(R.id.img))
}
