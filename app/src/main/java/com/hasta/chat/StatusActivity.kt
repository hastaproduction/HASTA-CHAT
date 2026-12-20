package com.hasta.chat

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.google.firebase.auth.FirebaseAuth

class StatusActivity : Activity() {
    private val green = Color.rgb(0, 128, 105)
    private val muted = Color.rgb(102, 119, 129)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (FirebaseAuth.getInstance().currentUser == null) { finish(); return }
        window.statusBarColor = green
        window.navigationBarColor = Color.WHITE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }
        val header = TextView(this).apply {
            text = "HASTA CHAT"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(20), dp(20), dp(20), dp(20))
            setBackgroundColor(green)
        }
        root.addView(header)
        val titleView = TextView(this).apply {
            text = "Statuts"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(17, 27, 33))
            setPadding(dp(22), dp(24), dp(22), dp(8))
        }
        root.addView(titleView)
        val message = TextView(this).apply {
            text = "Partage des photos, vidéos et textes avec tes contacts."
            textSize = 14f
            setTextColor(muted)
            setPadding(dp(22), 0, dp(22), dp(20))
        }
        root.addView(message)
        val empty = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(36), dp(28), dp(36))
        }
        val symbol = TextView(this).apply {
            text = "◉"
            textSize = 48f
            gravity = Gravity.CENTER
            setTextColor(green)
        }
        empty.addView(symbol)
        val note = TextView(this).apply {
            text = "Les statuts de tes contacts apparaîtront ici. La publication et l'expiration automatique seront ajoutées dans la prochaine étape."
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(muted)
            setPadding(0, dp(12), 0, 0)
        }
        empty.addView(note)
        root.addView(empty, LinearLayout.LayoutParams(-1, 0, 1f))
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        fun tab(label: String, selected: Boolean, target: Class<*>) {
            val item = TextView(this).apply {
                text = label
                textSize = 12f
                gravity = Gravity.CENTER
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) green else muted)
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setOnClickListener { startActivity(Intent(this@StatusActivity, target)); finish() }
            }
            bottom.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        tab("Discussions", false, DiscussionsActivity::class.java)
        tab("Statuts", StatusActivity::class.java == StatusActivity::class.java, StatusActivity::class.java)
        tab("Appels", StatusActivity::class.java == CallsActivity::class.java, CallsActivity::class.java)
        tab("Contacts", false, DirectoryActivity::class.java)
        root.addView(bottom)
        setContentView(root)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
