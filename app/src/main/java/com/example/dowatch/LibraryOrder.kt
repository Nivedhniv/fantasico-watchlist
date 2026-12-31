package com.example.dowatch

import com.example.dowatch.data.Show
import java.time.LocalDate

internal fun List<Show>.inLibraryOrder(status: String): List<Show> = when (status) {
    "Upcoming" -> sortedWith(compareBy<Show> { it.releaseDay() ?: LocalDate.MAX }.thenBy { it.id })
    "Completed", "Dropped" -> sortedByDescending { it.id }
    else -> sortedBy { it.id }
}
