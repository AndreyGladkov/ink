package io.github.andreygladkov.inkcalculator

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams.MATCH_PARENT
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.InkFloatingBar
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkcalculator.settings.SettingsActivity
import io.github.andreygladkov.ink.R as InkR

class MainActivity : Activity() {
    private lateinit var style: InkStyle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        style = InkStyle.of(this)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(CalculatorScreen(this@MainActivity), LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(InkFloatingBar(this@MainActivity).apply {
                add(InkR.drawable.ic_settings, getString(InkR.string.settings)) { startActivity(SettingsActivity.intent(this@MainActivity)) }
            }, InkFloatingBar.layoutParams(this@MainActivity))
        })
    }

    override fun onResume() {
        super.onResume()
        if (InkStyle.of(this) != style) recreate()
    }
}
