package dev.stuntloc.copy

import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SevenPoolDrawerTest {

    @Test
    fun `deterministic seed reproduces identical draw sequence`() {
        val drawerA = SevenPoolDrawer(random = Random(42))
        val drawerB = SevenPoolDrawer(random = Random(42))

        var stateA = SevenPoolBagState()
        var stateB = SevenPoolBagState()
        repeat(30) {
            val drawA = drawerA.draw(stateA)
            val drawB = drawerB.draw(stateB)
            assertEquals(drawA.lines, drawB.lines)
            assertEquals(drawA.nextState, drawB.nextState)
            stateA = drawA.nextState
            stateB = drawB.nextState
        }
    }

    @Test
    fun `every pool traverses all entries within one cycle of its size`() {
        val drawer = SevenPoolDrawer(random = Random(7))
        val maxPoolSize = CopyPool.entries.maxOf { CopyCatalog.poolEntries(it).size }
        val seenByPool = CopyPool.entries.associateWith { mutableListOf<String>() }

        var state = SevenPoolBagState()
        repeat(maxPoolSize) {
            val result = drawer.draw(state)
            assertEquals(CopyPool.entries, result.lines.map { it.pool })
            for (line in result.lines) {
                seenByPool.getValue(line.pool).add(line.id)
            }
            state = result.nextState
        }

        for (pool in CopyPool.entries) {
            val expectedIds = CopyCatalog.poolEntries(pool).map { it.id }.toSet()
            val firstCycle = seenByPool.getValue(pool).take(expectedIds.size)
            assertEquals(expectedIds.size, firstCycle.toSet().size, "pool=$pool duplicate inside 1 cycle")
            assertEquals(expectedIds, firstCycle.toSet(), "pool=$pool missing items inside 1 cycle")
        }
    }

    @Test
    fun `zero boundary consecutive repeats and zero adjacent duplicate combinations across 200 draws`() {
        val drawer = SevenPoolDrawer(random = Random(99))
        var state = SevenPoolBagState()
        var previousLines: List<String>? = null

        repeat(200) { drawIndex ->
            val result = drawer.draw(state)
            val currentIds = result.lines.map { it.id }
            if (previousLines != null) {
                assertNotEquals(previousLines, currentIds, "adjacent 7-line combination repeated at draw=$drawIndex")
                for (i in currentIds.indices) {
                    assertNotEquals(
                        previousLines[i],
                        currentIds[i],
                        "pool=${CopyPool.entries[i]} repeated consecutively at draw=$drawIndex",
                    )
                }
            }
            previousLines = currentIds
            state = result.nextState
        }
    }

    @Test
    fun `migrates added and deleted IDs mid-cycle without losing cycle progress`() {
        val initialPools = mapOf(
            CopyPool.L to listOf(PoolCopyEntry("L1", CopyPool.L, "l1"), PoolCopyEntry("L2", CopyPool.L, "l2")),
            CopyPool.A to listOf(PoolCopyEntry("A1", CopyPool.A, "a1"), PoolCopyEntry("A2", CopyPool.A, "a2")),
            CopyPool.B to listOf(
                PoolCopyEntry("B1", CopyPool.B, "b1"),
                PoolCopyEntry("B2", CopyPool.B, "b2"),
                PoolCopyEntry("B3", CopyPool.B, "b3"),
            ),
            CopyPool.C to listOf(PoolCopyEntry("C1", CopyPool.C, "c1"), PoolCopyEntry("C2", CopyPool.C, "c2")),
            CopyPool.D to listOf(PoolCopyEntry("D1", CopyPool.D, "d1"), PoolCopyEntry("D2", CopyPool.D, "d2")),
            CopyPool.E to listOf(PoolCopyEntry("E1", CopyPool.E, "e1"), PoolCopyEntry("E2", CopyPool.E, "e2")),
            CopyPool.F to listOf(PoolCopyEntry("F1", CopyPool.F, "f1"), PoolCopyEntry("F2", CopyPool.F, "f2")),
        )
        val firstDraw = SevenPoolDrawer(initialPools, Random(1)).draw()
        val firstB = firstDraw.lines.first { it.pool == CopyPool.B }.id

        // Delete one existing remaining B item (if present) and add B4; also verify L keeps progress while adding L3.
        val updatedPools = initialPools.toMutableMap()
        val remainingB = firstDraw.nextState.pools.getValue(CopyPool.B).remainingIds
        val toDeleteB = remainingB.first()
        updatedPools[CopyPool.B] = initialPools.getValue(CopyPool.B).filterNot { it.id == toDeleteB } +
            PoolCopyEntry("B4", CopyPool.B, "b4")
        updatedPools[CopyPool.L] = initialPools.getValue(CopyPool.L) + PoolCopyEntry("L3", CopyPool.L, "l3")

        val migratedDrawer = SevenPoolDrawer(updatedPools, Random(2))
        val secondDraw = migratedDrawer.draw(firstDraw.nextState)
        val thirdDraw = migratedDrawer.draw(secondDraw.nextState)

        val drawnB = listOf(firstB, secondDraw.lines.first { it.pool == CopyPool.B }.id, thirdDraw.lines.first { it.pool == CopyPool.B }.id)
        assertTrue(toDeleteB !in drawnB.drop(1), "deleted ID must never be drawn")
        assertTrue("B4" in drawnB.drop(1), "newly added ID must be spliced into remaining cycle")

        val drawnL = listOf(
            firstDraw.lines.first { it.pool == CopyPool.L }.id,
            secondDraw.lines.first { it.pool == CopyPool.L }.id,
            thirdDraw.lines.first { it.pool == CopyPool.L }.id,
        )
        assertEquals(setOf("L1", "L2", "L3"), drawnL.toSet(), "L should finish all 3 items without repeating draw 1")
    }

    @Test
    fun `single-item pool edge case draws cleanly without hanging or failing`() {
        val singlePools = CopyPool.entries.associateWith { pool ->
            if (pool == CopyPool.B) {
                listOf(PoolCopyEntry("ONLY-B", CopyPool.B, "only b"))
            } else {
                listOf(
                    PoolCopyEntry("${pool.code}1", pool, "1"),
                    PoolCopyEntry("${pool.code}2", pool, "2"),
                )
            }
        }
        val drawer = SevenPoolDrawer(singlePools, Random(123))
        var state = SevenPoolBagState()
        var prevCombo: List<String>? = null
        repeat(20) {
            val draw = drawer.draw(state)
            val ids = draw.lines.map { it.id }
            assertEquals("ONLY-B", draw.lines.first { it.pool == CopyPool.B }.id)
            if (prevCombo != null) {
                assertNotEquals(prevCombo, ids)
            }
            prevCombo = ids
            state = draw.nextState
        }
    }

    @Test
    fun `codec round-trips state and returns null on blank or corrupted input`() {
        val drawer = SevenPoolDrawer(random = Random(314))
        val draw1 = drawer.draw()
        val draw2 = drawer.draw(draw1.nextState)

        val encoded = SevenPoolBagCodec.encode(draw2.nextState)
        val decoded = SevenPoolBagCodec.decode(encoded)
        assertEquals(draw2.nextState, decoded)

        assertNull(SevenPoolBagCodec.decode(null))
        assertNull(SevenPoolBagCodec.decode(""))
        assertNull(SevenPoolBagCodec.decode("   "))
        assertNull(SevenPoolBagCodec.decode("v2|L:rem=E001;last=;drawn=#sel="))
        assertNull(SevenPoolBagCodec.decode("corrupted-garbage"))
        assertNull(SevenPoolBagCodec.decode("v1|Z:rem=E001;last=;drawn=#sel="))
        assertNull(SevenPoolBagCodec.decode("v1|L:rem=%ZZ;last=;drawn=#sel="))
        assertNull(SevenPoolBagCodec.decode("v1|L:rem=%-1;last=;drawn=#sel="))
        assertNull(SevenPoolBagCodec.decode("v1|L:rem=%+1;last=;drawn=#sel="))
        assertNull(SevenPoolBagCodec.decode("v1|L:rem=% 1;last=;drawn=#sel="))
        assertNull(SevenPoolBagCodec.decode("v1|L:rem=E001,;last=;drawn=#sel="))
        assertNull(SevenPoolBagCodec.decode("v1|L:rem=E001;last=#sel="))
        assertNull(SevenPoolBagCodec.decode("v1|L:rem=E001;drawn=#sel="))
        assertNull(SevenPoolBagCodec.decode("v1|L:rem=E001;last=;drawn="))
        assertNull(SevenPoolBagCodec.decode("v1|L:rem=E001;last=;drawn=#sel=L=E001,"))
    }

    @Test
    fun `reserved delimiter characters in IDs round-trip cleanly`() {
        val specialId = "id|a;b,c=d:e#f%g\nh\ri"
        val state = SevenPoolBagState(
            pools = mapOf(
                CopyPool.L to PoolBagState(
                    remainingIds = listOf(specialId, "plain"),
                    lastDrawnId = specialId,
                    drawnIds = setOf(specialId),
                ),
            ),
            lastSelectionIds = mapOf(CopyPool.L to specialId),
        )
        val encoded = SevenPoolBagCodec.encode(state)
        assertEquals(state, SevenPoolBagCodec.decode(encoded))
    }

    @Test
    fun `all seven pools of size 1 draw cleanly without deadlock or crash`() {
        val allSizeOne = CopyPool.entries.associateWith { pool ->
            listOf(PoolCopyEntry("ONLY-${pool.code}", pool, "only ${pool.code}"))
        }
        val drawer = SevenPoolDrawer(allSizeOne, Random(11))
        var state = SevenPoolBagState()
        repeat(10) {
            val draw = drawer.draw(state)
            assertEquals(CopyPool.entries.map { "ONLY-${it.code}" }, draw.lines.map { it.id })
            state = draw.nextState
        }
    }

    @Test
    fun `deleting all remaining IDs and lastDrawnId mid-cycle recovers cleanly`() {
        val pools = CopyPool.entries.associateWith { pool ->
            listOf(
                PoolCopyEntry("${pool.code}1", pool, "1"),
                PoolCopyEntry("${pool.code}2", pool, "2"),
                PoolCopyEntry("${pool.code}3", pool, "3"),
            )
        }
        val staleState = SevenPoolBagState(
            pools = CopyPool.entries.associateWith { pool ->
                PoolBagState(
                    remainingIds = listOf("${pool.code}-GONE1", "${pool.code}-GONE2"),
                    lastDrawnId = "${pool.code}-GONE0",
                    drawnIds = setOf("${pool.code}-GONE0"),
                )
            },
            lastSelectionIds = CopyPool.entries.associateWith { "${it.code}-GONE0" },
        )
        val draw = SevenPoolDrawer(pools, Random(77)).draw(staleState)
        assertEquals(7, draw.lines.size)
        for (line in draw.lines) {
            assertTrue(line.id in setOf("${line.pool.code}1", "${line.pool.code}2", "${line.pool.code}3"))
        }
    }

    @Test
    fun `forced adjacent 7-line anti-repeat covers both remaining swap and empty-remaining reshuffle`() {
        val singleOtherPools = CopyPool.entries.associateWith { pool ->
            if (pool == CopyPool.L) {
                listOf(
                    PoolCopyEntry("L1", CopyPool.L, "l1"),
                    PoolCopyEntry("L2", CopyPool.L, "l2"),
                    PoolCopyEntry("L3", CopyPool.L, "l3"),
                )
            } else {
                listOf(PoolCopyEntry("ONLY-${pool.code}", pool, "only"))
            }
        }
        val drawer = SevenPoolDrawer(singleOtherPools, Random(5))

        // Branch 1: altIdx >= 0 (L would pick L1 matching lastSelectionIds, swaps with L2 in remainingIds)
        val swapState = SevenPoolBagState(
            pools = mapOf(
                CopyPool.L to PoolBagState(
                    remainingIds = listOf("L1", "L2"),
                    lastDrawnId = "L3",
                    drawnIds = setOf("L3"),
                ),
            ),
            lastSelectionIds = CopyPool.entries.associateWith { pool ->
                if (pool == CopyPool.L) "L1" else "ONLY-${pool.code}"
            },
        )
        val swapDraw = drawer.draw(swapState)
        assertEquals("L2", swapDraw.lines.first { it.pool == CopyPool.L }.id)
        assertNotEquals(swapState.lastSelectionIds, swapDraw.nextState.lastSelectionIds)

        // Branch 2: altIdx < 0 (L only has L1 remaining which matches lastSelectionIds, forces reshuffle excluding L1)
        val reshuffleState = SevenPoolBagState(
            pools = mapOf(
                CopyPool.L to PoolBagState(
                    remainingIds = listOf("L1"),
                    lastDrawnId = "L2",
                    drawnIds = setOf("L2", "L3"),
                ),
            ),
            lastSelectionIds = CopyPool.entries.associateWith { pool ->
                if (pool == CopyPool.L) "L1" else "ONLY-${pool.code}"
            },
        )
        val reshuffleDraw = drawer.draw(reshuffleState)
        val pickedL = reshuffleDraw.lines.first { it.pool == CopyPool.L }.id
        assertNotEquals("L1", pickedL)
        assertNotEquals(reshuffleState.lastSelectionIds, reshuffleDraw.nextState.lastSelectionIds)
    }

    @Test
    fun `replacing the last remaining ID finishes the existing cycle with new ID`() {
        val pools = CopyPool.entries.associateWith { pool ->
            listOf("1", "2", "4").map { suffix ->
                PoolCopyEntry("${pool.code}$suffix", pool, suffix)
            }
        }
        val previous = SevenPoolBagState(
            pools = CopyPool.entries.associateWith { pool ->
                PoolBagState(
                    remainingIds = listOf("${pool.code}3"),
                    lastDrawnId = "${pool.code}2",
                    drawnIds = setOf("${pool.code}1", "${pool.code}2"),
                )
            },
            lastSelectionIds = CopyPool.entries.associateWith { "${it.code}2" },
        )
        val drawer = SevenPoolDrawer(pools, Random(51))
        val draw = drawer.draw(previous)
        assertEquals(CopyPool.entries.map { "${it.code}4" }, draw.lines.map { it.id })
        assertTrue(draw.nextState.pools.values.all { it.remainingIds.isEmpty() })
        val following = drawer.draw(draw.nextState)
        assertTrue(following.lines.none { it.id.endsWith("4") })
    }
}
