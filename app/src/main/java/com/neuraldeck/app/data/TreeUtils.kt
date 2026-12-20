package com.neuraldeck.app.data

import com.neuraldeck.app.model.BrainstormSession
import com.neuraldeck.app.model.FilterMode
import com.neuraldeck.app.model.GraveyardEntry
import com.neuraldeck.app.model.IdeaCard
import com.neuraldeck.app.model.IdeaRatings
import com.neuraldeck.app.model.QuadrantLabel

data class CardMetaMaps(
    val subtreeCounts: Map<String, Int>,
    val titleById: Map<String, String>
)

data class BanishResult(
    val cards: List<IdeaCard>,
    val graveyard: List<GraveyardEntry>,
    val removedIds: Set<String>
)

data class ReviveResult(
    val cards: List<IdeaCard>,
    val graveyard: List<GraveyardEntry>,
    val revivedCount: Int
)

fun findCardById(cards: List<IdeaCard>, cardId: String?): IdeaCard? {
    if (cardId == null) return null
    return cards.find { it.id == cardId }
}

fun getAncestorPath(cards: List<IdeaCard>, cardId: String): List<IdeaCard> {
    val path = mutableListOf<IdeaCard>()
    val visited = mutableSetOf<String>()
    var current = findCardById(cards, cardId)
    while (current != null && !visited.contains(current.id)) {
        visited.add(current.id)
        path.add(0, current)
        current = current.parentId?.let { findCardById(cards, it) }
    }
    return path
}

fun getExistingChildTitles(cards: List<IdeaCard>, parentId: String): List<String> {
    return cards
        .filter { it.parentId == parentId }
        .map { it.title.trim() }
        .filter { it.isNotEmpty() }
}

private fun groupCardsByParent(cards: List<IdeaCard>): Pair<List<IdeaCard>, Map<String, List<IdeaCard>>> {
    val cardIds = cards.map { it.id }.toSet()
    val childrenMap = mutableMapOf<String, MutableList<IdeaCard>>()
    val roots = mutableListOf<IdeaCard>()

    for (card in cards) {
        if (card.parentId == null || !cardIds.contains(card.parentId)) {
            roots.add(card)
        } else {
            childrenMap.getOrPut(card.parentId) { mutableListOf() }.add(card)
        }
    }
    return roots to childrenMap
}

fun buildCardMetaMaps(cards: List<IdeaCard>): CardMetaMaps {
    val titleById = cards.associate { it.id to it.title }
    val (_, childrenMap) = groupCardsByParent(cards)
    val subtreeCounts = mutableMapOf<String, Int>()
    val visiting = mutableSetOf<String>()

    fun countNode(id: String): Int {
        subtreeCounts[id]?.let { return it }
        if (!visiting.add(id)) return 0
        var total = 0
        childrenMap[id]?.forEach { kid ->
            total += 1 + countNode(kid.id)
        }
        visiting.remove(id)
        subtreeCounts[id] = total
        return total
    }

    cards.forEach { countNode(it.id) }
    return CardMetaMaps(subtreeCounts = subtreeCounts, titleById = titleById)
}

fun collectSubtreeIds(cards: List<IdeaCard>, rootId: String): Set<String> {
    val out = mutableSetOf<String>()
    val root = findCardById(cards, rootId) ?: return out
    out.add(root.id)

    fun visit(parentId: String) {
        for (c in cards) {
            if (c.parentId == parentId && out.add(c.id)) {
                visit(c.id)
            }
        }
    }
    visit(rootId)
    return out
}

fun normalizeTag(raw: String): String {
    return raw.trim()
        .replace(Regex("^#+"), "")
        .uppercase()
        .replace(Regex("\\s+"), "_")
}

fun parseTagsInput(raw: String): List<String> {
    val seen = LinkedHashSet<String>()
    for (piece in raw.split(Regex("[,\\n]+"))) {
        val norm = normalizeTag(piece)
        if (norm.isNotEmpty()) seen.add(norm)
    }
    return seen.toList()
}

fun buildFullOrderedTree(cards: List<IdeaCard>): List<IdeaCard> {
    val (roots, childrenMap) = groupCardsByParent(cards)
    val out = mutableListOf<IdeaCard>()
    val visited = mutableSetOf<String>()

    fun appendAll(parentId: String, depth: Int) {
        val kids = childrenMap[parentId] ?: return
        for (kid in kids) {
            if (!visited.add(kid.id)) continue
            out.add(kid.copy(depth = depth))
            appendAll(kid.id, depth + 1)
        }
    }

    for (root in roots) {
        if (!visited.add(root.id)) continue
        out.add(root.copy(depth = 0))
        appendAll(root.id, 1)
    }
    return out
}

fun buildVisibleTree(
    cards: List<IdeaCard>,
    filterMode: FilterMode,
    searchQuery: String = "",
    activeTag: String? = null
): List<IdeaCard> {
    val q = searchQuery.trim().lowercase()
    val tagTarget = activeTag?.let { normalizeTag(it) }?.takeIf { it.isNotEmpty() }

    fun matchesCriteria(c: IdeaCard): Boolean {
        if (tagTarget != null) {
            val cardTags = c.tags.map { normalizeTag(it) }
            if (!cardTags.contains(tagTarget)) return false
        }
        if (q.isNotEmpty()) {
            val haystack = buildString {
                append(c.title).append(' ')
                append(c.summary).append(' ')
                append(c.rationale).append(' ')
                append(c.skillBadge).append(' ')
                c.tags.forEach { append(it).append(' ') }
            }.lowercase()
            if (!haystack.contains(q)) return false
        }
        return true
    }

    if (filterMode == FilterMode.STARRED) {
        return cards.filter { it.starred && matchesCriteria(it) }
    }
    if (filterMode == FilterMode.ROOTS) {
        val cardIds = cards.map { it.id }.toSet()
        return cards.filter { (it.parentId == null || !cardIds.contains(it.parentId)) && matchesCriteria(it) }
    }

    if (q.isNotEmpty() || tagTarget != null) {
        return buildFullOrderedTree(cards).filter(::matchesCriteria)
    }

    val (roots, childrenMap) = groupCardsByParent(cards)
    val ordered = mutableListOf<IdeaCard>()
    val visited = mutableSetOf<String>()

    fun appendVisibleChildren(parentId: String, depth: Int) {
        val kids = childrenMap[parentId] ?: return
        for (kid in kids) {
            if (!visited.add(kid.id)) continue
            ordered.add(kid.copy(depth = depth))
            if (!kid.collapsed) {
                appendVisibleChildren(kid.id, depth + 1)
            }
        }
    }

    for (root in roots) {
        if (!visited.add(root.id)) continue
        ordered.add(root.copy(depth = 0))
        if (!root.collapsed) {
            appendVisibleChildren(root.id, 1)
        }
    }
    return ordered
}

fun getActiveGraveyardEntries(session: BrainstormSession): List<GraveyardEntry> {
    return session.graveyard.filter { it.activeInPrompts }
}

fun createGraveyardEntry(
    card: IdeaCard,
    reasonTag: String,
    customRule: String,
    archivedSubtree: List<IdeaCard> = emptyList()
): GraveyardEntry {
    val cleanTag = reasonTag.trim().ifEmpty { "REJECTED_DIRECTION" }
    val antiPatternRule = if (customRule.trim().isNotEmpty()) {
        customRule.trim()
    } else {
        val snippet = if (card.summary.length > 110) {
            "${card.summary.take(107)}..."
        } else {
            card.summary
        }
        "Avoid ideas resembling \"${card.title}\" ($cleanTag): $snippet"
    }

    return GraveyardEntry(
        id = generateId(),
        reasonTag = cleanTag,
        antiPatternRule = antiPatternRule,
        activeInPrompts = true,
        banishedAt = System.currentTimeMillis(),
        archivedCard = card,
        archivedSubtree = archivedSubtree.takeIf { it.isNotEmpty() }
    )
}

fun banishCardSubtree(
    session: BrainstormSession,
    card: IdeaCard,
    reasonCode: String,
    customRule: String
): BanishResult {
    val removedIds = collectSubtreeIds(session.cards, card.id)
    val descendants = session.cards.filter { removedIds.contains(it.id) && it.id != card.id }
    val remaining = session.cards.filter { !removedIds.contains(it.id) }

    val nextGrave = if (reasonCode != "DELETE_ONLY") {
        val entry = createGraveyardEntry(card, reasonCode, customRule, descendants)
        listOf(entry) + session.graveyard
    } else {
        session.graveyard
    }

    return BanishResult(cards = remaining, graveyard = nextGrave, removedIds = removedIds)
}

fun reviveGraveyardEntry(session: BrainstormSession, entryId: String): ReviveResult {
    val entry = session.graveyard.find { it.id == entryId }
        ?: return ReviveResult(session.cards, session.graveyard, 0)

    val nextGrave = session.graveyard.filter { it.id != entryId }
    val archivedCard = entry.archivedCard
        ?: return ReviveResult(session.cards, nextGrave, 0)

    val existingParent = archivedCard.parentId?.let { findCardById(session.cards, it) }
    val restoredRoot = archivedCard.copy(
        parentId = existingParent?.id,
        depth = if (existingParent != null) existingParent.depth + 1 else 0,
        collapsed = false
    )

    val depthDelta = restoredRoot.depth - archivedCard.depth
    val restoredChildren = (entry.archivedSubtree ?: emptyList()).map { child ->
        child.copy(depth = maxOf(1, child.depth + depthDelta))
    }

    val restoredBlock = listOf(restoredRoot) + restoredChildren
    val nextCards = session.cards.toMutableList()
    if (existingParent != null) {
        val idx = nextCards.indexOfFirst { it.id == existingParent.id }
        if (idx >= 0) {
            nextCards[idx] = nextCards[idx].copy(collapsed = false)
            nextCards.addAll(idx + 1, restoredBlock)
        } else {
            nextCards.addAll(0, restoredBlock)
        }
    } else {
        nextCards.addAll(0, restoredBlock)
    }

    return ReviveResult(cards = nextCards, graveyard = nextGrave, revivedCount = restoredBlock.size)
}

fun classifyQuadrant(ratings: IdeaRatings?): QuadrantLabel? {
    if (ratings == null) return null
    return when {
        ratings.impact >= 4 && ratings.effort <= 2 -> QuadrantLabel.QUICK_WIN
        ratings.impact >= 4 && ratings.effort >= 3 -> QuadrantLabel.BIG_BET
        ratings.impact <= 3 && ratings.effort <= 2 -> QuadrantLabel.INCREMENTAL
        else -> QuadrantLabel.RECONSIDER
    }
}

fun sessionToMarkdown(session: BrainstormSession): String {
    val lines = mutableListOf<String>()
    lines.add("# ${session.title}\n")
    if (session.seedPrompt.isNotBlank()) {
        lines.add("> **Seed Prompt:** ${session.seedPrompt.trim()}\n")
    }
    if (session.sessionConstraints.isNotBlank()) {
        lines.add("> **Session Constraints:** ${session.sessionConstraints.trim()}\n")
    }

    val fullTree = buildFullOrderedTree(session.cards)
    lines.add("## Idea Tree (${fullTree.size} nodes)\n")
    for (c in fullTree) {
        val indent = "  ".repeat(c.depth)
        val star = if (c.starred) " ★" else ""
        val authorTag = if (c.author == "human") " (Human)" else ""
        lines.add("$indent- **[${c.skillBadge}] ${c.title}**$authorTag$star")
        if (c.summary.isNotBlank()) {
            c.summary.trim().lines().forEach { line -> lines.add("$indent  $line") }
        }
        if (c.rationale.isNotBlank()) {
            lines.add("$indent  _Why:_ ${c.rationale.trim()}")
        }
        if (!c.splicedFrom.isNullOrEmpty()) {
            lines.add("$indent  _Spliced from:_ ${c.splicedFrom.joinToString(" + ") { it.title }}")
        }
        c.ratings?.let { ratings ->
            val quad = classifyQuadrant(ratings)
            val quadSuffix = quad?.let { " (${it.label})" } ?: ""
            lines.add("$indent  _Rating:_ Impact ${ratings.impact}/5, Effort ${ratings.effort}/5$quadSuffix")
        }
    }

    session.brief?.let { brief ->
        lines.add("\n## Decision Brief: ${brief.title}\n")
        lines.add("> ${brief.verdict.trim()}\n")
        for (sec in brief.sections) {
            lines.add("### ${sec.heading}\n${sec.body.trim()}\n")
        }
        if (brief.nextActions.isNotEmpty()) {
            lines.add("### Immediate Next Actions")
            brief.nextActions.forEach { act -> lines.add("- $act") }
            lines.add("")
        }
    }

    if (session.graveyard.isNotEmpty()) {
        lines.add("\n## Anti-Pattern Graveyard (${session.graveyard.size} banished)\n")
        for (g in session.graveyard) {
            val state = if (g.activeInPrompts) "Active" else "Muted"
            lines.add("- **[${g.reasonTag} · $state]** ${g.antiPatternRule.trim()}")
        }
    }

    return lines.joinToString("\n") + "\n"
}
