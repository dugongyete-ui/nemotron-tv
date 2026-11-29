package com.nemotron.tv.data.repo

import com.nemotron.tv.data.model.Channel

/**
 * Urutan kategori (Section 4.1):
 * FAVORIT, SEMUA, EVENT, SPORTS, INDONESIA, NEWS, KIDS, MOVIE/MOVIES,
 * DAERAH, MALAYSIA, RELIGION/KEAGAMAAN, DOCUMENTARY/KNOWLEDGE, MUSIC, sisanya alfabetis.
 */
object CategoryOrder {

    private val orderedPrefixes = listOf(
        "FAVORIT", "SEMUA", "EVENT", "SPORT", "INDONESIA", "NEWS", "KID",
        "MOVIE", "DAERAH", "MALAYSIA", "RELIGION", "KEAGAMAAN", "DOCUMENTARY", "KNOWLEDGE", "MUSIC"
    )

    fun rank(category: String): Int {
        val up = category.uppercase()
        orderedPrefixes.forEachIndexed { index, prefix ->
            if (up.startsWith(prefix)) return index
        }
        return orderedPrefixes.size
    }

    fun sortedCategories(categories: Set<String>): List<String> {
        return categories.sortedWith(
            compareBy({ rank(it) }, { it.uppercase() })
        )
    }

    /** Cari kategori event (untuk kartu event). */
    fun isEventCategory(category: String): Boolean {
        val up = category.uppercase()
        return up.contains("EVENT") || up.contains("LIVE NOW") || up.contains("PERTANDINGAN")
    }
}
