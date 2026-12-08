package com.litertime.android.settings

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImeSettingsStoreTest {
    @Test
    fun roundTripsAndClampsTraditionalInputSettings() {
        val dir = Files.createTempDirectory("ime-settings-test").toFile()
        try {
            val store = ImeSettingsStore(dir)
            assertEquals(1000, store.getSettings().handwritingFadeDelayMs)
            assertTrue(store.getSettings().handwritingAutoCommitFirst)
            assertFalse(store.getSettings().handwritingShowGrid)
            assertTrue(store.getSettings().handwritingDualBoxEnabled)

            store.saveSettings(
                ImeSettings(
                    handwritingFadeDelayMs = 1500,
                    handwritingAutoCommitFirst = false,
                    handwritingStrokeWidthDp = 7.5f,
                    handwritingInkColor = HandwritingInkColor.SKY_BLUE,
                    handwritingShowGrid = true,
                    handwritingDualBoxEnabled = false,
                    handwritingPanelHeightDp = 300,
                    keyboardHeightDp = 260,
                    keyboardShowNumberRow = true,
                    keyboardHapticEnabled = false,
                    keyboardKeyPopupEnabled = false,
                    keyboardAutoCapsEnabled = false,
                    keyboardDoubleSpacePeriod = false,
                    accentColor1 = 0xFF88BBDD.toInt(),
                    accentColor2 = 0xFFEE99AA.toInt(),
                    backgroundColor = 0xFF101820.toInt(),
                    recentEmojis = "😀\u001F🎉",
                ),
            )

            // Fresh store instance reads persisted properties file from disk
            val reloaded = ImeSettingsStore(dir).getSettings()
            assertEquals(1500, reloaded.handwritingFadeDelayMs)
            assertFalse(reloaded.handwritingAutoCommitFirst)
            assertEquals(7.5f, reloaded.handwritingStrokeWidthDp, 0.01f)
            assertEquals(HandwritingInkColor.SKY_BLUE, reloaded.handwritingInkColor)
            assertTrue(reloaded.handwritingShowGrid)
            assertFalse(reloaded.handwritingDualBoxEnabled)
            assertEquals(300, reloaded.handwritingPanelHeightDp)
            assertEquals(260, reloaded.keyboardHeightDp)
            assertTrue(reloaded.keyboardShowNumberRow)
            assertFalse(reloaded.keyboardHapticEnabled)
            assertFalse(reloaded.keyboardKeyPopupEnabled)
            assertFalse(reloaded.keyboardAutoCapsEnabled)
            assertFalse(reloaded.keyboardDoubleSpacePeriod)
            assertEquals(0xFF88BBDD.toInt(), reloaded.accentColor1)
            assertEquals(0xFFEE99AA.toInt(), reloaded.accentColor2)
            assertEquals(0xFF101820.toInt(), reloaded.backgroundColor)
            assertTrue(reloaded.hasCustomKeyboardColors)
            assertEquals(listOf("😀", "🎉"), reloaded.recentEmojiList())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun roundTripsCustomPolishSlotsAndClampsNamesAndCount() {
        val dir = Files.createTempDirectory("ime-settings-custom-polish").toFile()
        try {
            val store = ImeSettingsStore(dir)
            assertFalse(store.getSettings().customPolishEnabled)
            assertEquals(0, store.getSettings().customPolishCount)
            assertEquals(CustomPolishSlot.MAX_SLOTS, store.getSettings().customPolishSlots.size)

            val slots = listOf(
                CustomPolishSlot(
                    name = "摘要",
                    systemPrompt = "自定义系统提示词",
                    customModelEnabled = true,
                    baseUrl = "https://example.com/v1",
                    apiKey = "sk-test",
                    modelName = "test-model",
                ),
                CustomPolishSlot(name = "一二三四五六七"),
                CustomPolishSlot(name = "翻译"),
                CustomPolishSlot(name = "邮件"),
            )
            store.saveSettings(
                ImeSettings(
                    customPolishEnabled = true,
                    customPolishCount = 9,
                    customPolishSlots = slots,
                ),
            )

            val reloaded = ImeSettingsStore(dir).getSettings()
            assertTrue(reloaded.customPolishEnabled)
            assertEquals(CustomPolishSlot.MAX_SLOTS, reloaded.customPolishCount)
            assertEquals(4, reloaded.effectiveCustomPolishCount)
            val first = reloaded.customPolishSlot(0)
            assertEquals("摘要", first.name)
            assertEquals("自定义系统提示词", first.systemPrompt)
            assertEquals("https://example.com/v1", first.baseUrl)
            assertEquals("sk-test", first.apiKey)
            assertEquals("test-model", first.modelName)
            assertTrue(first.customModelEnabled)
            assertTrue(first.hasExplicitOnlineModel)
            // Names are truncated to six code points.
            assertEquals("一二三四五六", reloaded.customPolishSlot(1).name)

            val updated = reloaded.withCustomPolishCount(2)
                .withCustomPolishSlot(0, first.copy(name = "一二三四五六七八"))
            assertEquals(2, updated.effectiveCustomPolishCount)
            assertEquals("一二三四五六", updated.customPolishSlot(0).name)
            assertEquals(CustomPolishSlot.DEFAULT_NAME, CustomPolishSlot.sanitizeName("   "))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun customSlotOnlineConfigInheritsBlankFieldsFromTheUnifiedConfig() {
        val settings = ImeSettings(
            onlineBaseUrl = "https://unified.example/v1",
            onlineApiKey = "unified-key",
            onlineModelName = "unified-model",
            customPolishSlots = listOf(
                CustomPolishSlot(customModelEnabled = true, modelName = "slot-model"),
                CustomPolishSlot(
                    customModelEnabled = true,
                    baseUrl = "https://slot.example/v1",
                ),
                CustomPolishSlot(),
                CustomPolishSlot(),
            ),
        )

        val modelOnly = settings.onlineConfigForCustomSlot(settings.customPolishSlot(0))
        assertEquals("https://unified.example/v1", modelOnly.baseUrl)
        assertEquals("unified-key", modelOnly.apiKey)
        assertEquals("slot-model", modelOnly.modelName)
        assertTrue(settings.customPolishSlot(0).hasExplicitOnlineModel)

        val endpointOnly = settings.onlineConfigForCustomSlot(settings.customPolishSlot(1))
        assertEquals("https://slot.example/v1", endpointOnly.baseUrl)
        assertEquals("unified-model", endpointOnly.modelName)
        assertTrue(settings.customPolishSlot(1).hasExplicitOnlineModel)

        val inherited = settings.onlineConfigForCustomSlot(settings.customPolishSlot(2))
        assertEquals("https://unified.example/v1", inherited.baseUrl)
        assertEquals("unified-model", inherited.modelName)
        assertFalse(settings.customPolishSlot(2).hasExplicitOnlineModel)
    }
}
