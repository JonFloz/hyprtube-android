package dev.jon.hyprtube.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LameQualityParseTest {

    @Test
    fun parsesV0AsPureVbrWithXingTag() {
        val (br, vbr) = LameEncoder.parseQuality("V0")
        assertEquals(0, br)
        assertEquals(0, vbr)
        assertTrue(LameEncoder.needsVbrTagPatch(vbr))
    }

    @Test
    fun parses240kAsAbrWithXingTag() {
        val (br, mode) = LameEncoder.parseQuality("240K")
        assertEquals(240, br)
        assertEquals(LameEncoder.MODE_ABR, mode)
        assertTrue(LameEncoder.needsVbrTagPatch(mode))
    }

    @Test
    fun parsesStandardCbrBitratesWithoutVbrTag() {
        listOf("320K" to 320, "192k" to 192, "128k" to 128).forEach { (raw, expected) ->
            val (br, mode) = LameEncoder.parseQuality(raw)
            assertEquals(expected, br)
            assertEquals(LameEncoder.MODE_CBR, mode)
            assertFalse(LameEncoder.needsVbrTagPatch(mode))
        }
    }
}
