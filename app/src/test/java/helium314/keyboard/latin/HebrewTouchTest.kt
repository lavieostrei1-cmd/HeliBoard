// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin

import helium314.keyboard.latin.touch.HebrewTouchDecoder
import helium314.keyboard.latin.touch.HebrewTouchProfiles
import helium314.keyboard.latin.touch.HebrewLongContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertNull

/** Pure JVM checks for the model used by the physical tap dispatch path. */
class HebrewTouchTest {
    private val decoder = HebrewTouchDecoder().apply {
        setGeometry(arrayOf(
            HebrewTouchDecoder.Geometry('ת'.code, 0f, 0f, 1f, 1f),
            HebrewTouchDecoder.Geometry('ץ'.code, 1f, 0f, 1f, 1f),
        ))
    }

    @Test fun preservesDeliberateAndNonHebrewInput() {
        assertEquals('ץ'.code, decoder.decode('ץ'.code, 1f, 0f, "כתב", true, null))
        assertEquals('ץ'.code, decoder.decode('ץ'.code, .51f, 0f, "", true, null))
        assertEquals('ץ'.code, decoder.decode('ץ'.code, .51f, 0f, "ab", true, null))
        assertEquals('ץ'.code, decoder.decode('ץ'.code, Float.NaN, 0f, "כתב", true, null))
    }

    @Test fun contextualBoundaryCorrectionKeepsIntentionalFinalLetter() {
        // Synthetic physical boundary: precise ץ remains ץ, a marginal tap
        // consistent with the prefix can be decoded as ת.
        assertEquals('ת'.code, decoder.decode('ץ'.code, .53f, 0f, "כתב", true, null))
        assertEquals('ץ'.code, decoder.decode('ץ'.code, 1f, 0f, "כתב", true, null))
        decoder.decode('ץ'.code, .56f, 0f, "כתב", true, null)
        assertTrue(setOf(decoder.alternative(0), decoder.alternative(1)).containsAll(listOf('ת'.code, 'ץ'.code)))
    }

    @Test fun aggregatesAreBoundedAndResettable() {
        val profiles = HebrewTouchProfiles()
        repeat(11) { decoder.observeConfirmed('ת'.code, .2f, 0f) }
        assertNull(decoder.exportAggregate(true))
        assertFalse(profiles.save("a", decoder))
        assertEquals("", profiles.diskRecord())
        decoder.observeConfirmed('ת'.code, .2f, 0f)
        assertTrue(profiles.save("a", decoder))
        val stored = profiles.diskRecord()
        assertFalse(stored.contains('ת'))
        val other = HebrewTouchProfiles()
        other.loadDisk(stored)
        assertTrue(other.restore("a", decoder))
        assertEquals(stored, other.diskRecord())
        other.clear()
        assertFalse(other.restore("a", decoder))
    }

    @Test fun longContextMatchesExportAndLeavesIntentionalTapAlone() {
        val model = HebrewLongContext()
        val tokens = IntArray(12) { 28 }
        tokens[8] = 'כ'.code - 'א'.code
        tokens[9] = 'ת'.code - 'א'.code
        tokens[10] = 'ב'.code - 'א'.code
        tokens[11] = 27
        val logits = model.inferTokens(tokens)
        assertEquals(1.3483478f, logits[0], 0.0001f)
        assertEquals(1.7127712f, logits[1], 0.0001f)
        model.clear()
        assertEquals('ץ'.code, decoder.decodeWithLongContext(
            'ץ'.code, 1f, 0f, "כתב", true, null, "אני", "היום", null))
    }

    @Test fun resetRemovesLearnedTransientState() {
        repeat(20) { decoder.observeConfirmed('ת'.code, .3f, 0f) }
        decoder.clearLearning()
        assertEquals('ת'.code, decoder.decode('ת'.code, 0f, 0f, "כתב", true, null))
        assertEquals(0, decoder.alternative(1))
    }
}
