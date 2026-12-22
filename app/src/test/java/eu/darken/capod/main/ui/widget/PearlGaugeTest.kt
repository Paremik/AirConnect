package eu.darken.capod.main.ui.widget

import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Test
import testhelpers.BaseTest

class PearlGaugeTest : BaseTest() {
    @Test
    fun `AMOLED and Ice enable battery gauge and preserve resolved color`() {
        val color = 0xFF18CA80.toInt()
        for (preset in listOf(WidgetTheme.Preset.AMOLED, WidgetTheme.Preset.ICE)) {
            val theme = WidgetTheme(backgroundColor = preset.presetBg, foregroundColor = preset.presetFg)
            WidgetRenderState.previewDualPod(theme = theme, iconColor = color).gaugeColor shouldBe color
            WidgetRenderState.previewSinglePod(theme = theme, iconColor = color).gaugeColor shouldBe color
            val config = WidgetConfig(theme = theme)
            val restored = Json.decodeFromString(WidgetConfig.serializer(), Json.encodeToString(WidgetConfig.serializer(), config))
            WidgetTheme.matchPreset(restored.theme) shouldBe preset
        }
    }

    @Test
    fun `other themes preserve legacy widget display`() {
        for (preset in WidgetTheme.Preset.entries.filterNot { it == WidgetTheme.Preset.AMOLED || it == WidgetTheme.Preset.ICE }) {
            val theme = WidgetTheme(backgroundColor = preset.presetBg, foregroundColor = preset.presetFg)
            WidgetRenderState.previewDualPod(theme = theme).gaugeColor shouldBe null
            WidgetRenderState.previewSinglePod(theme = theme).gaugeColor shouldBe null
        }
    }
}
