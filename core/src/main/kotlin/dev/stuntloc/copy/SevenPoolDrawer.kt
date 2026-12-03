package dev.stuntloc.copy

import kotlin.random.Random

/**
 * Per-pool shuffle-bag persistence state.
 *
 * [drawnIds] records entries already served in the current cycle so catalog additions mid-cycle can be spliced into
 * [remainingIds] without re-inserting previously drawn entries.
 */
data class PoolBagState(
    val remainingIds: List<String> = emptyList(),
    val lastDrawnId: String? = null,
    val drawnIds: Set<String> = emptySet(),
)

/** Combined persistence state across all 7 pools plus the previous 7-line combination IDs. */
data class SevenPoolBagState(
    val pools: Map<CopyPool, PoolBagState> = emptyMap(),
    val lastSelectionIds: Map<CopyPool, String> = emptyMap(),
)

/** Result of a single 7-line draw in display order (`L, A, B, C, D, E, F`). */
data class SevenLineDraw(
    val lines: List<PoolCopyEntry>,
    val nextState: SevenPoolBagState,
)

/**
 * Draws one entry from each of the 7 pools (`L, A, B, C, D, E, F`) using independent shuffle bags (U17 §3).
 *
 * - Reconciles catalog additions/deletions without resetting in-flight cycle progress.
 * - Refills and reshuffles a pool only when its remaining bag is exhausted.
 * - Guards against consecutive repeats across a reshuffle boundary (`next[0] != lastDrawnId` when pool size > 1).
 * - Guards against identical adjacent 7-line combinations whenever any pool has more than 1 entry.
 */
class SevenPoolDrawer(
    private val pools: Map<CopyPool, List<PoolCopyEntry>> = CopyCatalog.poolsByKind,
    private val random: Random = Random.Default,
) {

    fun draw(state: SevenPoolBagState = SevenPoolBagState()): SevenLineDraw {
        val nextPools = linkedMapOf<CopyPool, PoolBagState>()
        val pickedByPool = linkedMapOf<CopyPool, PoolCopyEntry>()

        for (pool in CopyPool.entries) {
            val catalogEntries = pools[pool].orEmpty()
            if (catalogEntries.isEmpty()) continue
            val (entry, poolState) = drawFromPool(
                catalogEntries = catalogEntries,
                existing = state.pools[pool],
            )
            pickedByPool[pool] = entry
            nextPools[pool] = poolState
        }

        // Prevent identical adjacent 7-line combinations when at least one pool has size > 1.
        val prevSelection = state.lastSelectionIds
        if (pickedByPool.isNotEmpty() &&
            prevSelection.isNotEmpty() &&
            pickedByPool.all { (pool, entry) -> prevSelection[pool] == entry.id }
        ) {
            val adjustablePool = CopyPool.entries.firstOrNull { (pools[it]?.size ?: 0) > 1 && it in pickedByPool }
            if (adjustablePool != null) {
                val catalogEntries = pools[adjustablePool].orEmpty()
                val entryById = catalogEntries.associateBy { it.id }
                val currentPoolState = nextPools.getValue(adjustablePool)
                val currentPicked = pickedByPool.getValue(adjustablePool)
                val forbiddenId = prevSelection[adjustablePool]
                val altIdx = currentPoolState.remainingIds.indexOfFirst { it != forbiddenId }
                if (altIdx >= 0) {
                    val altId = currentPoolState.remainingIds[altIdx]
                    val updatedRemaining = currentPoolState.remainingIds.toMutableList()
                    updatedRemaining[altIdx] = currentPicked.id
                    val updatedDrawn = (currentPoolState.drawnIds - currentPicked.id) + altId
                    pickedByPool[adjustablePool] = entryById.getValue(altId)
                    nextPools[adjustablePool] = currentPoolState.copy(
                        remainingIds = updatedRemaining,
                        lastDrawnId = altId,
                        drawnIds = updatedDrawn,
                    )
                } else {
                    val refilled = shuffledAvoidingFirst(catalogEntries.map { it.id }, forbiddenId)
                    val altId = refilled.first()
                    pickedByPool[adjustablePool] = entryById.getValue(altId)
                    nextPools[adjustablePool] = PoolBagState(
                        remainingIds = refilled.drop(1),
                        lastDrawnId = altId,
                        drawnIds = setOf(altId),
                    )
                }
            }
        }

        val orderedLines = CopyPool.entries.mapNotNull { pickedByPool[it] }
        val nextSelectionIds = orderedLines.associate { it.pool to it.id }
        return SevenLineDraw(
            lines = orderedLines,
            nextState = SevenPoolBagState(
                pools = nextPools,
                lastSelectionIds = nextSelectionIds,
            ),
        )
    }

    private fun drawFromPool(
        catalogEntries: List<PoolCopyEntry>,
        existing: PoolBagState?,
    ): Pair<PoolCopyEntry, PoolBagState> {
        val entryById = catalogEntries.associateBy { it.id }
        val catalogIds = catalogEntries.map { it.id }
        val catalogSet = catalogIds.toSet()

        if (existing == null) {
            val shuffled = catalogIds.shuffled(random)
            val pickedId = shuffled.first()
            return entryById.getValue(pickedId) to PoolBagState(
                remainingIds = shuffled.drop(1),
                lastDrawnId = pickedId,
                drawnIds = setOf(pickedId),
            )
        }

        val validRemaining = existing.remainingIds.filter { it in catalogSet }.distinct().toMutableList()
        val validLastDrawn = existing.lastDrawnId?.takeIf { it in catalogSet }
        val validDrawn = (existing.drawnIds + listOfNotNull(validLastDrawn))
            .filter { it in catalogSet && it !in validRemaining }
            .toMutableSet()

        if (validRemaining.isEmpty()) {
            val refilled = shuffledAvoidingFirst(catalogIds, validLastDrawn)
            val pickedId = refilled.first()
            return entryById.getValue(pickedId) to PoolBagState(
                remainingIds = refilled.drop(1),
                lastDrawnId = pickedId,
                drawnIds = setOf(pickedId),
            )
        }

        // Splice any newly added catalog IDs into the active bag without disturbing already-drawn history.
        val newlyAdded = catalogIds.filter { it !in validRemaining && it !in validDrawn }
        for (newId in newlyAdded) {
            val insertPos = random.nextInt(validRemaining.size + 1)
            validRemaining.add(insertPos, newId)
        }

        val pickedId = validRemaining.removeAt(0)
        validDrawn.add(pickedId)
        return entryById.getValue(pickedId) to PoolBagState(
            remainingIds = validRemaining,
            lastDrawnId = pickedId,
            drawnIds = validDrawn,
        )
    }

    private fun shuffledAvoidingFirst(catalogIds: List<String>, forbiddenFirst: String?): List<String> {
        val shuffled = catalogIds.shuffled(random).toMutableList()
        if (shuffled.size > 1 && forbiddenFirst != null && shuffled[0] == forbiddenFirst) {
            val swapIdx = 1 + random.nextInt(shuffled.size - 1)
            val tmp = shuffled[0]
            shuffled[0] = shuffled[swapIdx]
            shuffled[swapIdx] = tmp
        }
        return shuffled
    }
}

/**
 * Compact, dependency-free string codec for [SevenPoolBagState].
 *
 * Returns `null` on blank or malformed inputs so callers can recover cleanly with a fresh bag.
 */
object SevenPoolBagCodec {
    private const val VERSION = "v1"

    fun encode(state: SevenPoolBagState): String {
        val poolSegments = CopyPool.entries.mapNotNull { pool ->
            val bag = state.pools[pool] ?: return@mapNotNull null
            val rem = bag.remainingIds.joinToString(",") { escape(it) }
            val last = bag.lastDrawnId?.let(::escape).orEmpty()
            val drawn = bag.drawnIds.joinToString(",") { escape(it) }
            "${pool.code}:rem=$rem;last=$last;drawn=$drawn"
        }
        val lastSel = CopyPool.entries.mapNotNull { pool ->
            val id = state.lastSelectionIds[pool] ?: return@mapNotNull null
            "${pool.code}=${escape(id)}"
        }.joinToString(",")
        return buildString {
            append(VERSION)
            append('|')
            append(poolSegments.joinToString("|"))
            append("#sel=")
            append(lastSel)
        }
    }

    fun decode(raw: String?): SevenPoolBagState? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val hashIdx = text.indexOf("#sel=")
        if (hashIdx < 0) return null
        val mainPart = text.substring(0, hashIdx)
        val selPart = text.substring(hashIdx + 5)

        val parts = mainPart.split('|')
        if (parts.isEmpty() || parts[0] != VERSION) return null

        val pools = linkedMapOf<CopyPool, PoolBagState>()
        for (i in 1 until parts.size) {
            val segment = parts[i]
            if (segment.isEmpty()) continue
            val colonIdx = segment.indexOf(':')
            if (colonIdx <= 0) return null
            val code = segment.substring(0, colonIdx)
            val pool = CopyPool.entries.firstOrNull { it.code == code } ?: return null
            val fields = segment.substring(colonIdx + 1).split(';')
            var rem: List<String>? = null
            var last: String? = null
            var hasLast = false
            var drawn: Set<String>? = null
            for (field in fields) {
                val eqIdx = field.indexOf('=')
                if (eqIdx <= 0) return null
                val key = field.substring(0, eqIdx)
                val value = field.substring(eqIdx + 1)
                when (key) {
                    "rem" -> rem = decodeList(value) ?: return null
                    "last" -> {
                        hasLast = true
                        last = if (value.isEmpty()) null else unescape(value) ?: return null
                    }
                    "drawn" -> drawn = (decodeList(value) ?: return null).toSet()
                    else -> return null
                }
            }
            if (rem == null || !hasLast || drawn == null) return null
            pools[pool] = PoolBagState(
                remainingIds = rem,
                lastDrawnId = last,
                drawnIds = drawn,
            )
        }

        val lastSelectionIds = linkedMapOf<CopyPool, String>()
        if (selPart.isNotEmpty()) {
            for (pair in selPart.split(',')) {
                val eqIdx = pair.indexOf('=')
                if (eqIdx <= 0) return null
                val code = pair.substring(0, eqIdx)
                val pool = CopyPool.entries.firstOrNull { it.code == code } ?: return null
                val id = unescape(pair.substring(eqIdx + 1)) ?: return null
                if (id.isEmpty()) return null
                lastSelectionIds[pool] = id
            }
        }

        return SevenPoolBagState(
            pools = pools,
            lastSelectionIds = lastSelectionIds,
        )
    }

    private fun decodeList(raw: String): List<String>? {
        if (raw.isEmpty()) return emptyList()
        return raw.split(',').map { token ->
            val unescaped = unescape(token) ?: return null
            if (unescaped.isEmpty()) return null
            unescaped
        }
    }

    private fun escape(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '%', '|', ';', ',', '=', ':', '#', '\n', '\r' -> {
                    append('%')
                    append(ch.code.toString(16).uppercase().padStart(2, '0'))
                }
                else -> append(ch)
            }
        }
    }

    private fun isHexDigit(ch: Char): Boolean =
        ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F'

    private fun unescape(value: String): String? = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '%') {
                if (i + 2 >= value.length) return null
                val hi = value[i + 1]
                val lo = value[i + 2]
                if (!isHexDigit(hi) || !isHexDigit(lo)) return null
                val code = value.substring(i + 1, i + 3).toInt(16)
                append(code.toChar())
                i += 3
            } else {
                append(ch)
                i++
            }
        }
    }
}
