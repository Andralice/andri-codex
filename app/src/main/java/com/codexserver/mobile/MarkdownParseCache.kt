package com.codexserver.mobile

import org.commonmark.node.Node

/** Parsed narration is independent of views, fonts and link callbacks. Render fresh spans per
 * reader so cached links never retain a disposed message's Activity or navigation callback. */
internal class MarkdownParseCache(private val maxEntries: Int = 128, private val maxCharacters: Int = 256_000) {
    private val documents = LinkedHashMap<String, Node>(16, .75f, true)
    private var characters = 0

    init { require(maxEntries > 0 && maxCharacters > 0) }

    @Synchronized
    fun getOrParse(source: String, parse: () -> Node): Node {
        documents[source]?.let { return it }
        val document = parse()
        if (source.length > maxCharacters) return document
        documents[source] = document
        characters += source.length
        while (documents.size > maxEntries || characters > maxCharacters) {
            val oldest = documents.entries.first()
            characters -= oldest.key.length
            documents.remove(oldest.key)
        }
        return document
    }

    @Synchronized
    fun clear() { documents.clear(); characters = 0 }
}

/** Native narration supports ordinary links and task lists. Images and footnotes still need
 * the full reader; retain the existing rich-syntax rules for all other constructs. */
internal fun progressNeedsWebReader(source: String): Boolean =
    "![" in source || "[^" in source || requiresRichMarkdown(source.replace("[", ""))
