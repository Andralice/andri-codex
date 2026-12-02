package com.codexserver.mobile

/** Documents only: callbacks, Activities and live DOM remain owned by the chat view store. */
internal object InlinePageDocumentCache {
    private val documents = LinkedHashMap<String, String>(16, .75f, true)
    private var characters = 0
    @Synchronized fun get(key: String): String? = documents[key]
    @Synchronized fun remove(key: String) { documents.remove(key)?.let { characters -= it.length } }
    @Synchronized fun put(key: String, html: String) {
        remove(key)
        if (html.length > 2_000_000) return
        documents[key] = html
        characters += html.length
        while (characters > 2_000_000 || documents.size > 64) remove(documents.keys.first())
    }
    @Synchronized fun clear() { documents.clear(); characters = 0 }
}
