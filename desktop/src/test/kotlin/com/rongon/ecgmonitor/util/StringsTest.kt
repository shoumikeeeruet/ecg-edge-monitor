package com.rongon.ecgmonitor.util

import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.STRING_TABLE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StringsTest {

    @Test
    fun androidTextIsUsed_andFormatsWork() {
        assertEquals("ECG Edge Monitor", Strings.get(R.string.app_name))
        assertEquals("Model confidence: 95%", Strings.get(R.string.confidence, 95))
        assertEquals("98.2% accuracy", Strings.get(R.string.model_quality_result))
        assertEquals(" (silent)", Strings.get(R.string.channel_suffix_silent))
    }

    @Test
    fun windowsWording_neverTalksAboutThisPhone() {
        assertTrue(Strings.get(R.string.about_privacy_text).contains("this PC"))
        assertTrue(STRING_TABLE.none { it.contains("this phone", ignoreCase = true) })
    }
}
