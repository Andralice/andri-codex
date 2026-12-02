package com.codexserver.mobile

/** A preview can look like a real name; only explicit server/local names stop automatic naming. */
internal fun needsGeneratedThreadTitle(thread: CodexThread?, knownName: String? = null): Boolean =
    thread?.titleIsFallback == true && knownName.isNullOrBlank()

/** A list/snapshot started before a rename must not restore its old preview or name. */
internal fun CodexThread.withKnownTitle(name: String?): CodexThread =
    if (name.isNullOrBlank()) this else copy(title = name.take(120), titleIsFallback = false)

/** Main-thread coordinator: refreshes cannot duplicate a request or permanently suppress retries. */
internal class ThreadTitleGenerator {
    private val inFlight = mutableSetOf<String>()

    suspend fun generate(
        id: String,
        canWrite: () -> Boolean,
        createTitle: suspend () -> String,
        saveTitle: suspend (String) -> Unit
    ) {
        if (!canWrite() || !inFlight.add(id)) return
        try {
            val title = createTitle()
            if (canWrite()) saveTitle(title)
        } finally {
            inFlight.remove(id)
        }
    }
}
