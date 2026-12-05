
package com.hasta.chat

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.rgb(240, 246, 255))
            setPadding(30, 30, 30, 30)
        }

        val title = TextView(this).apply {
            text = "HASTA CHAT"
            textSize = 34f
            setTextColor(Color.rgb(30, 105, 220))
            gravity = Gravity.CENTER
        }

        val subtitle = TextView(this).apply {
            text = "Connectés partout, proches à tout moment."
            textSize = 16f
            setTextColor(Color.DKGRAY)
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 40)
        }

        val welcome = TextView(this).apply {
            text = "Bienvenue dans votre espace de communication."
            textSize = 18f
            setTextColor(Color.BLACK)
            gravity = Gravity.CENTER
        }

        layout.addView(title)
        layout.addView(subtitle)
        layout.addView(welcome)

        setContentView(layout)
    }
}
