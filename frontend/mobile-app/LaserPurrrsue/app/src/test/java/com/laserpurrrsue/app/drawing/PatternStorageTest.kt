package com.laserpurrrsue.app.drawing

import android.content.Context
import com.laserpurrrsue.app.device.http.PathPoint
import com.laserpurrrsue.app.ui.drawing.PatternStorage
import com.laserpurrrsue.app.ui.drawing.SavedPattern
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PatternStorageTest {

    private lateinit var context: Context
    private lateinit var storage: PatternStorage

    private fun makePattern(name: String, vararg points: Pair<Float, Float>) = SavedPattern(
        name = name,
        points = points.map { PathPoint(it.first, it.second) }
    )

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("laser_patterns", Context.MODE_PRIVATE)
            .edit().clear().commit()
        storage = PatternStorage(context)
    }

    // ── getPatterns ───────────────────────────────────────────────────────────

    @Test
    fun `getPatterns returns empty list when nothing saved`() {
        assertTrue(storage.getPatterns().isEmpty())
    }

    // ── savePattern ───────────────────────────────────────────────────────────

    @Test
    fun `savePattern stores a pattern that can be retrieved`() {
        val pattern = makePattern("Circle", 0f to 0f, 1f to 1f)
        storage.savePattern(pattern)

        val patterns = storage.getPatterns()
        assertEquals(1, patterns.size)
        assertEquals("Circle", patterns[0].name)
    }

    @Test
    fun `savePattern preserves all points`() {
        val pattern = makePattern("Triangle", 0f to 0f, 1f to 0f, 0.5f to 1f)
        storage.savePattern(pattern)

        val loaded = storage.getPatterns()[0]
        assertEquals(3, loaded.points.size)
        assertEquals(0f, loaded.points[0].x)
        assertEquals(0f, loaded.points[0].y)
        assertEquals(1f, loaded.points[1].x)
        assertEquals(0.5f, loaded.points[2].x)
    }

    @Test
    fun `savePattern appends to existing patterns`() {
        storage.savePattern(makePattern("Pattern A", 0f to 0f))
        storage.savePattern(makePattern("Pattern B", 1f to 1f))

        val patterns = storage.getPatterns()
        assertEquals(2, patterns.size)
        assertEquals("Pattern A", patterns[0].name)
        assertEquals("Pattern B", patterns[1].name)
    }

    @Test
    fun `each saved pattern gets a unique id`() {
        storage.savePattern(makePattern("Pattern A", 0f to 0f))
        storage.savePattern(makePattern("Pattern B", 1f to 1f))

        val patterns = storage.getPatterns()
        assertNotEquals(patterns[0].id, patterns[1].id)
    }

    @Test
    fun `savePattern preserves the pattern name exactly`() {
        storage.savePattern(makePattern("My Laser Pattern #1"))
        assertEquals("My Laser Pattern #1", storage.getPatterns()[0].name)
    }

    // ── deletePattern ─────────────────────────────────────────────────────────

    @Test
    fun `deletePattern removes the correct pattern by id`() {
        val patternA = makePattern("Pattern A", 0f to 0f)
        val patternB = makePattern("Pattern B", 1f to 1f)
        storage.savePattern(patternA)
        storage.savePattern(patternB)

        storage.deletePattern(patternA.id)

        val patterns = storage.getPatterns()
        assertEquals(1, patterns.size)
        assertEquals("Pattern B", patterns[0].name)
    }

    @Test
    fun `deletePattern on unknown id does nothing`() {
        storage.savePattern(makePattern("Pattern A", 0f to 0f))
        storage.deletePattern("non-existent-id")

        assertEquals(1, storage.getPatterns().size)
    }

    @Test
    fun `deletePattern on empty storage does not throw`() {
        storage.deletePattern("any-id")
        assertTrue(storage.getPatterns().isEmpty())
    }

    @Test
    fun `after deleting all patterns list is empty`() {
        val pattern = makePattern("Pattern A", 0f to 0f)
        storage.savePattern(pattern)
        storage.deletePattern(pattern.id)

        assertTrue(storage.getPatterns().isEmpty())
    }
}
