package app.cobre.mobile

/** Keep all files when one source has several candidates for the same song. */
internal fun <T, K> mergeCatalogSources(items: List<T>, source: (T) -> String, key: (T) -> K): List<T> {
    val identities = items.map(key)
    val seenPerSource = HashSet<Pair<K, String>>()
    val ambiguous = HashSet<K>()
    items.forEachIndexed { index, item ->
        val id = identities[index]
        if (!seenPerSource.add(id to source(item))) ambiguous.add(id)
    }
    val seen = HashSet<K>()
    return items.filterIndexed { index, _ -> identities[index] in ambiguous || seen.add(identities[index]) }
}

internal data class CatalogSong(
    val albumArtist: String, val album: String, val year: Int, val artist: String,
    val title: String, val disc: Int, val number: Int, val seconds: Long,
) {
    fun normalized() = copy(albumArtist = albumArtist.trim().lowercase(), album = album.trim().lowercase(),
        artist = artist.trim().lowercase(), title = title.trim().lowercase())
}

/** Match complete editions across sources. Keep partial or ambiguous metadata separate. */
internal fun catalogAlbumSignature(tracks: List<CatalogSong>): List<CatalogSong>? {
    if (tracks.isEmpty() || tracks.any { it.year <= 0 || it.number <= 0 || it.seconds <= 0 }) return null
    if (tracks.map { it.disc to it.number }.toSet().size != tracks.size) return null
    return tracks.sortedWith(compareBy({ it.disc }, { it.number }))
}
