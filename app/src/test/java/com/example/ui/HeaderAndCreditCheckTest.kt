package com.example.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class HeaderAndCreditCheckTest {

    private fun resolveProjectRoot(): File {
        val candidates = listOf(File("."), File(".."), File("../.."))
        return candidates.firstOrNull { File(it, "app/src/main/res/values/strings.xml").exists() }
            ?: File(".").absoluteFile
    }

    @Test
    fun stringsXmlContainsExactDeveloperCreditAndNoForbiddenLabels() {
        val root = resolveProjectRoot()
        val stringsFile = File(root, "app/src/main/res/values/strings.xml")
        assertTrue("strings.xml not found at ${stringsFile.absolutePath}", stringsFile.exists())
        val content = stringsFile.readText()

        assertTrue(
            "Exact developer credit missing",
            content.contains(">Developed by AHAMMED ULLAH NASIM<"),
        )
        assertFalse("Should not contain Bangla locale text", content.any { it in '\u0980'..'\u09FF' })
        assertFalse("Should not contain soon_label", content.contains("name=\"soon_label\""))
        assertFalse("Should not contain coming_soon", content.contains("coming_soon"))
        assertFalse("Should not contain WIP", Regex("\\bWIP\\b").containsMatchIn(content))
        assertFalse("Should not contain TODO", Regex("\\bTODO\\b").containsMatchIn(content))
        assertFalse("Should not contain Phase labels", Regex("Phase\\s+[0-9]", RegexOption.IGNORE_CASE).containsMatchIn(content))
    }

    @Test
    fun banglaValuesDirectoryIsRemoved() {
        val root = resolveProjectRoot()
        val bnFile = File(root, "app/src/main/res/values-bn/strings.xml")
        assertFalse("Bangla strings.xml must remain deleted", bnFile.exists())
    }

    @Test
    fun settingsGearPresentOnAllPrimaryAndGameScreens() {
        val root = resolveProjectRoot()
        val checks = listOf(
            "app/src/main/java/com/example/ui/screens/SetupScreens.kt" to "settings_icon_button",
            "app/src/main/java/com/example/ui/screens/SetupScreens.kt" to "mode_settings_icon_button",
            "app/src/main/java/com/example/ui/screens/SetupScreens.kt" to "players_settings_icon_button",
            "app/src/main/java/com/example/ui/screens/NearbyScreen.kt" to "SettingsGearButton",
            "app/src/main/java/com/example/ui/screens/LobbyScreen.kt" to "SettingsGearButton",
            "app/src/main/java/com/example/ui/screens/DotsAndBoxesScreen.kt" to "SettingsGearButton",
            "app/src/main/java/com/example/ui/screens/LudoScreen.kt" to "SettingsGearButton",
            "app/src/main/java/com/example/ui/screens/SholoGutiScreen.kt" to "SettingsGearButton",
            "app/src/main/java/com/example/ui/screens/CarromScreen.kt" to "carrom_settings_icon_button",
            "app/src/main/java/com/example/ui/screens/ChessScreen.kt" to "chess_settings_icon_button",
            "app/src/main/java/com/example/ui/screens/OverlayAndSettingsScreens.kt" to "result_settings_icon_button",
        )
        for ((relPath, marker) in checks) {
            val file = File(root, relPath)
            assertTrue("Missing file $relPath", file.exists())
            assertTrue("Missing $marker in $relPath", file.readText().contains(marker))
        }
    }

    @Test
    fun splashHomeAndSettingsShowDeveloperCredit() {
        val root = resolveProjectRoot()
        val setup = File(root, "app/src/main/java/com/example/ui/screens/SetupScreens.kt").readText()
        val overlay = File(root, "app/src/main/java/com/example/ui/screens/OverlayAndSettingsScreens.kt").readText()
        assertTrue(setup.contains("splash_developer_credit"))
        assertTrue(setup.contains("home_developer_credit"))
        assertTrue(overlay.contains("developer_credit"))
    }
}
