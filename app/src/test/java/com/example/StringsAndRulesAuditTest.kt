package com.example

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StringsAndRulesAuditTest {

    private fun readProjectFile(relativePath: String): String {
        val f1 = File(relativePath)
        val f2 = File("../$relativePath")
        val target = if (f1.exists()) f1 else f2
        assertTrue("Missing file: $relativePath", target.exists())
        return target.readText()
    }

    @Test
    fun stringsXml_obeysEnglishOnlyCreditAndNoForbiddenLabels() {
        val strings = readProjectFile("app/src/main/res/values/strings.xml")
        assertTrue(strings.contains("Developed by AHAMMED ULLAH NASIM"))

        // Zero Bangla unicode characters
        val hasBangla = strings.any { it.code in 0x0980..0x09FF }
        assertFalse("strings.xml must be English-only", hasBangla)

        val forbidden = listOf("Phase ", "WIP", "TODO", "Same Wi-Fi", "Scan QR", "18/18", "12/34")
        for (term in forbidden) {
            assertFalse("Forbidden label found in strings.xml: $term", strings.contains(term, ignoreCase = true))
        }
    }

    @Test
    fun androidManifest_isBluetoothOnlyZeroInternetWithFileProvider() {
        val manifest = readProjectFile("app/src/main/AndroidManifest.xml")
        assertFalse(manifest.contains("android.permission.INTERNET"))
        assertFalse(manifest.contains("android.permission.NEARBY_WIFI_DEVICES"))
        assertFalse(manifest.contains("android.permission.ACCESS_WIFI_STATE"))
        assertFalse(manifest.contains("android.permission.CHANGE_WIFI_STATE"))
        assertFalse(manifest.contains("android.permission.CAMERA"))
        assertTrue(manifest.contains("androidx.core.content.FileProvider"))
    }
}
