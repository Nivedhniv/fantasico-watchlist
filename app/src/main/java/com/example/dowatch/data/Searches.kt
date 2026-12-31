package com.example.dowatch.data
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Index

data class Searches (
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val search: String
)