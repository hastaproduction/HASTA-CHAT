package com.hasta.chat

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.BitmapFactory
import android.util.Base64
import android.graphics.Typeface
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.Normalizer
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration

class DirectoryActivity : Activity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val navy = Color.rgb(20, 35, 65)
    private val blue = Color.rgb(35, 105, 220)
    private val muted = Color.rgb(125, 137, 155)
    private val page = Color.rgb(246, 248, 252)
    private lateinit var list: LinearLayout
    private lateinit var count: TextView
    private lateinit var search: EditText
    private var listener: ListenerRegistration? = null
    private data class PublicProfile(val uid: String, val name: String, val photoBase64: String?)
    private var profiles = listOf<PublicProfile>()
    // Profils de démonstration masqués de l'annuaire (les comptes Firebase restent intacts).
    private val hiddenDefaultProfiles = setOf(
        "aminata maiga",
        "saffo",
        "hasta production",
        "pablo",
        "ibrahim kone",
        "mamadou diallo",
        "parabatais"
    )

    private fun normalizeProfileName(value: String): String =
        Normalizer.normalize(value.trim(), Normalizer.Form.NFD)
            .replace("\\p{Mn}+".toRegex(), "")
            .lowercase()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (auth.currentUser == null) {
            finish()
            return
        }
        window.statusBarColor = navy
        window.navigationBarColor = Color.WHITE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(12))
            setBackgroundColor(page)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val back = TextView(this).apply {
            text = "‹"
            textSize = 36f
            setTextColor(navy)
            setPadding(0, 0, dp(18), 0)
            setOnClickListener { finish() }
        }
        val title = TextView(this).apply {
            text = "Utilisateurs HASTA CHAT"
            textSize = 22f
            setTextColor(navy)
            typeface = Typeface.DEFAULT_BOLD
        }
        header.addView(back)
        header.addView(title)
        root.addView(header)

        val subtitle = TextView(this).apply {
            text = "Retrouve les personnes inscrites sur HASTA CHAT."
            textSize = 14f
            setTextColor(muted)
            setPadding(0, dp(8), 0, dp(16))
        }
        root.addView(subtitle)

        search = EditText(this).apply {
            hint = "Rechercher un utilisateur"
            textSize = 15f
            setSingleLine(true)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setTextColor(navy)
            setHintTextColor(muted)
            background = rounded(Color.WHITE, 12)
        }
        root.addView(search, LinearLayout.LayoutParams(-1, -2))

        count = TextView(this).apply {
            textSize = 13f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(14), dp(8), dp(10))
        }
        root.addView(count)

        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderProfiles() }
            override fun afterTextChanged(s: Editable?) {}
        })
        listenForProfiles()
    }

    private fun listenForProfiles() {
        val myUid = auth.currentUser?.uid ?: return
        listener = db.collection("publicProfiles")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Toast.makeText(this, "Impossible de charger l'annuaire : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                profiles = snapshot?.documents
                    ?.mapNotNull { doc ->
                        val uid = doc.getString("uid") ?: doc.id
                        val name = doc.getString("name")?.trim().orEmpty()
                        if (uid == myUid || name.isBlank()) null
                        else PublicProfile(uid, name, doc.getString("photoBase64"))
                    }
                    ?.sortedBy { it.name.lowercase() }
                    ?: emptyList()
                renderProfiles()
            }
    }

    private fun renderProfiles() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        val query = search.text.toString().trim()
        val filtered = profiles.filter { profile ->
            normalizeProfileName(profile.name) !in hiddenDefaultProfiles &&
                profile.name.contains(query, ignoreCase = true)
        }
        count.text = if (filtered.size == 1) "1 utilisateur trouvé" else "${filtered.size} utilisateurs trouvés"

        if (filtered.isEmpty()) {
            val empty = TextView(this).apply {
                text = if (profiles.isEmpty()) {
                    "Aucun autre utilisateur n'est encore inscrit. Invite tes proches à rejoindre HASTA CHAT."
                } else {
                    "Aucun utilisateur ne correspond à cette recherche."
                }
                textSize = 15f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(36), dp(24), dp(36))
            }
            list.addView(empty, LinearLayout.LayoutParams(-1, -2))
            return
        }

        filtered.forEach { profile ->
            val uid = profile.uid
            val name = profile.name
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(14))
                background = rounded(Color.WHITE, 14)
                elevation = dp(2).toFloat()
            }
            val avatar = ImageView(this).apply {
                contentDescription = "Photo de profil de $name"
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = circle(blue)
                clipToOutline = true
                setPadding(dp(8), dp(8), dp(8), dp(8))
                val encoded = profile.photoBase64
                if (!encoded.isNullOrBlank()) {
                    try {
                        val bytes = Base64.decode(encoded, Base64.DEFAULT)
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bitmap != null) {
                            setImageBitmap(bitmap)
                            setPadding(0, 0, 0, 0)
                        } else {
                            setImageResource(android.R.drawable.ic_menu_myplaces)
                        }
                    } catch (_: Exception) {
                        setImageResource(android.R.drawable.ic_menu_myplaces)
                    }
                } else {
                    setImageResource(android.R.drawable.ic_menu_myplaces)
                }
            }
            item.addView(avatar, LinearLayout.LayoutParams(dp(48), dp(48)))
            val detail = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
            }
            val nameView = TextView(this).apply {
                text = name
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(navy)
            }
            val status = TextView(this).apply {
                text = "Utilisateur HASTA CHAT"
                textSize = 12f
                setTextColor(muted)
                setPadding(0, dp(3), 0, 0)
            }
            detail.addView(nameView)
            detail.addView(status)
            item.addView(detail, LinearLayout.LayoutParams(0, -2, 1f))
            item.setOnClickListener {
                startActivity(Intent(this, ChatActivity::class.java).apply {
                    putExtra("peer_uid", uid)
                    putExtra("peer_name", name)
                })
            }
            list.addView(item, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(9)
            })
        }
    }

    private fun rounded(color: Int, radius: Int) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun circle(color: Int) =
        android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(color)
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        listener?.remove()
        super.onDestroy()
    }
}
