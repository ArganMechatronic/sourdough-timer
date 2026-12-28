package com.sourdough.timer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UiFlatStyleContractTest {

    @Test
    fun allProductionUiFilesHaveZeroOutlinedBoxesOrBorders() {
        val uiDir = File(locateAppMainDir(), "java/com/sourdough/timer/ui")
        assertTrue("UI directory must exist: $uiDir", uiDir.isDirectory)

        val requiredTargets = listOf(
            File(uiDir, "AlarmActivity.kt"),
            File(uiDir, "MainActivity.kt")
        ) + File(uiDir, "screens").listFiles { f -> f.isFile && f.extension == "kt" }.orEmpty().toList() +
            File(uiDir, "components").listFiles { f -> f.isFile && f.extension == "kt" }.orEmpty().toList()

        assertTrue("Expected production UI files under $uiDir", requiredTargets.size >= 8)

        val allUiKtFiles = uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .toList()
        val filesToCheck = (requiredTargets + allUiKtFiles).distinctBy { it.canonicalPath }

        val forbiddenTokens = listOf(
            "BorderStroke",
            "OutlinedCard",
            "OutlinedButton",
            "OutlinedTextField",
            "OutlinedTextFieldDefaults",
            ".border("
        )

        for (file in filesToCheck) {
            assertTrue("Expected UI file to exist: ${file.path}", file.exists())
            val source = file.readText()
            for (token in forbiddenTokens) {
                assertFalse(
                    "Forbidden outlined/border token '$token' found in ${file.relativeTo(uiDir).path}",
                    source.contains(token)
                )
            }
        }
    }

    @Test
    fun primaryUiScreensAndHeaderUseHorizontalDividers() {
        val uiDir = File(locateAppMainDir(), "java/com/sourdough/timer/ui")
        val dividerRequiredRelativePaths = listOf(
            "screens/TimerScreen.kt",
            "screens/RecipeScreen.kt",
            "screens/StatsScreen.kt",
            "screens/SocialScreen.kt",
            "components/HeaderAndTabs.kt"
        )

        for (relPath in dividerRequiredRelativePaths) {
            val file = File(uiDir, relPath)
            assertTrue("Expected UI file $relPath to exist", file.isFile)
            val source = file.readText()
            assertTrue(
                "Expected active HorizontalDivider( usage in $relPath",
                source.contains("HorizontalDivider(")
            )
        }
    }

    private fun locateAppMainDir(): File {
        val candidates = listOf(
            File("src/main"),
            File("app/src/main"),
            File("/home/argan/sourdough/app/src/main")
        )
        return candidates.firstOrNull { it.isDirectory && File(it, "AndroidManifest.xml").exists() }
            ?: error("Unable to locate app/src/main from user.dir=${System.getProperty("user.dir")}")
    }
}
