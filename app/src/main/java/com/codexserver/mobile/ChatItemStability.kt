package com.codexserver.mobile

/** Protocol snapshots/completion events can omit metadata already received live. */
internal fun retainChatItemDetails(incoming: ChatLine, previous: ChatLine?): ChatLine {
    if (previous == null) return incoming
    return incoming.copy(
        phase = incoming.phase.ifBlank { previous.phase },
        images = incoming.images.ifEmpty { previous.images },
        questions = incoming.questions.ifEmpty { previous.questions },
        answers = incoming.answers.ifEmpty { previous.answers },
        toolType = incoming.toolType.ifBlank { previous.toolType },
        origin = incoming.origin.ifBlank { previous.origin },
        originSummary = incoming.originSummary.ifBlank { previous.originSummary },
        monitorEventId = incoming.monitorEventId.ifBlank { previous.monitorEventId }
    )
}

/** Insert cached rows around surviving neighbours, never after the whole turn by default.
 * Incoming history retains its own order, including newly discovered items.
 */
internal fun insertMissingChatRows(history: List<ChatLine>, missing: List<ChatLine>, previous: List<ChatLine>): List<ChatLine> {
    if (missing.isEmpty()) return history
    val historyIds = history.mapTo(HashSet()) { it.id }
    val nextByTurn = mutableMapOf<String, String>()
    val nextAnchor = mutableMapOf<String, String>()
    previous.asReversed().forEach { row ->
        if (row.id in historyIds) nextByTurn[row.turnId] = row.id
        else nextByTurn[row.turnId]?.let { nextAnchor[row.id] = it }
    }
    val previousByTurn = mutableMapOf<String, String>()
    val previousAnchor = mutableMapOf<String, String>()
    previous.forEach { row ->
        if (row.id in historyIds) previousByTurn[row.turnId] = row.id
        else previousByTurn[row.turnId]?.let { previousAnchor[row.id] = it }
    }
    val lastByTurn = history.associate { it.turnId to it.id }
    val before = mutableMapOf<String, MutableList<ChatLine>>()
    val after = mutableMapOf<String, MutableList<ChatLine>>()
    val unanchored = mutableListOf<ChatLine>()
    missing.forEach { row ->
        val next = nextAnchor[row.id]
        if (next != null) before.getOrPut(next) { mutableListOf() }.add(row)
        else {
            val anchor = previousAnchor[row.id] ?: lastByTurn[row.turnId]
            if (anchor != null) after.getOrPut(anchor) { mutableListOf() }.add(row)
            else unanchored.add(row)
        }
    }
    return buildList(history.size + missing.size) {
        history.forEach { row ->
            addAll(before[row.id].orEmpty())
            add(row)
            addAll(after[row.id].orEmpty())
        }
        addAll(unanchored)
    }
}
