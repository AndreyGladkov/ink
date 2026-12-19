package io.github.andreygladkov.inkcalculator

import android.app.Activity
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.LinearLayout.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
import io.github.andreygladkov.ink.shared.SharedSettings
import io.github.andreygladkov.ink.ui.InkWindow
import io.github.andreygladkov.inkcalculator.settings.SettingsActivity
import io.github.andreygladkov.ink.R as InkR

class MainActivity : Activity() {
    private lateinit var look: List<Any>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        look = SharedSettings.look(this)
        InkWindow.setContent(this, LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val screen = CalculatorScreen(this@MainActivity)
            screen.tape.setPageNumberAction(InkR.drawable.ic_settings, getString(InkR.string.settings)) {
                startActivity(SettingsActivity.intent(this@MainActivity))
            }
            val pageRow = screen.tape.detachFooter()
            addView(screen, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(pageRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
    }

    override fun onResume() {
        super.onResume()
        if (SharedSettings.look(this) != look) recreate()
    }
}
