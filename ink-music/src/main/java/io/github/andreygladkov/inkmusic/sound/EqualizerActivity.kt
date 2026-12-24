package io.github.andreygladkov.inkmusic.sound

import android.content.Context
import android.content.Intent
import android.view.View
import io.github.andreygladkov.ink.ui.InkChoiceRow
import io.github.andreygladkov.ink.ui.InkHeader
import io.github.andreygladkov.ink.ui.InkPagedActivity
import io.github.andreygladkov.ink.ui.InkPagedItems
import io.github.andreygladkov.ink.ui.InkSettings
import io.github.andreygladkov.inkmusic.R
import io.github.andreygladkov.ink.R as InkR

/** A band's level and the preset's name change in place, since the whole page redrawn on every tap would flash the e-ink panel. */
class EqualizerActivity : InkPagedActivity() {
    private val spec by lazy { EqualizerSpec.of(this) }
    private var panel: EqualizerPanel? = null
    private var presetSwitch: PresetSwitch? = null

    override fun startAction(): View = InkHeader.back(this, ::finish)

    override fun outsideState(): Any = Sound.of(this).let { listOf(it.isOn, it.preset) }

    override fun InkPagedItems.build() {
        val activity = this@EqualizerActivity
        val spec = spec ?: return item { InkSettings.hint(activity, getString(R.string.equalizer_unsupported)) }
        item {
            OnOffSwitch(activity, getString(R.string.equalizer), Sound.of(activity).isOn) { isOn ->
                Sound.save(activity, Sound.of(activity).copy(isOn = isOn))
                rebuild()
            }
        }
        item { InkSettings.hint(activity, getString(R.string.equalizer_books)) }
        if (!Sound.of(activity).isOn) return
        item { panel(spec) }
        if (spec.hasBass) {
            item {
                InkChoiceRow(activity, getString(R.string.bass_boost),
                    Sound.BASS_STEPS.map { it to if (it == 0) getString(InkR.string.off) else it.toString() },
                    Sound.of(activity).bass,
                ) { step -> Sound.save(activity, Sound.of(activity).copy(bass = step)) }
            }
        }
        item { presetSwitch(spec) }
    }

    private fun panel(spec: EqualizerSpec) = EqualizerPanel(this, spec.bandsHz, spec.levels).apply {
        levels = spec.levelsOf(Sound.of(this@EqualizerActivity))
        contentDescription = describe(spec, levels)
        onLevel = { band, level -> setLevel(spec, band, level) }
        setPadding(0, dp(PANEL_GAP_DP), 0, 0)
        panel = this
    }

    private fun setLevel(spec: EqualizerSpec, band: Int, level: Int) {
        val current = Sound.of(this)
        val next = current.withLevel(spec.levelsOf(current), band, level, spec.levels)
        Sound.save(this, next)
        panel?.levels = next.custom
        panel?.contentDescription = describe(spec, next.custom)
        presetSwitch?.preset = Sound.CUSTOM
    }

    private fun presetSwitch(spec: EqualizerSpec): PresetSwitch {
        val presets = spec.presets.mapIndexed { index, preset -> index to SoundLabels.preset(this, preset.name) } +
            (Sound.CUSTOM to getString(R.string.equalizer_custom))
        return PresetSwitch(this, presets, Sound.of(this).preset) { preset -> choosePreset(spec, preset) }.also { presetSwitch = it }
    }

    private fun choosePreset(spec: EqualizerSpec, preset: Int) {
        val next = Sound.of(this).copy(preset = preset)
        Sound.save(this, next)
        panel?.levels = spec.levelsOf(next)
        panel?.contentDescription = describe(spec, spec.levelsOf(next))
    }

    private fun describe(spec: EqualizerSpec, levels: List<Int>) = spec.bandsHz.indices.joinToString(", ") { band ->
        "${SoundLabels.frequency(this, spec.bandsHz[band])} ${SoundLabels.level(this, levels[band])}"
    }

    private fun dp(value: Float) = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val PANEL_GAP_DP = 8f

        fun intent(context: Context) = Intent(context, EqualizerActivity::class.java)
    }
}
