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
