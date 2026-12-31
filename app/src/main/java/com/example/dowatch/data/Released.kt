package com.example.dowatch.data
import androidx.room.PrimaryKey

data class Released(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val externalId: String,
    val title: String,
    val posterurl: String,
    val status: String,
    val releaseDate:String? = null
)
