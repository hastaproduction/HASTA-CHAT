package com.hasta.chat

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Date

class StatusActivity : Activity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val green = Color.rgb(0, 128, 105)
    private val muted = Color.rgb(102, 119, 129)
    private lateinit var list: LinearLayout
    private var listener: ListenerRegistration? = null
    private data class StatusRow(val name: String, val text: String, val createdAt: Timestamp?, val ownerId: String)
    private var statuses = listOf<StatusRow>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (auth.currentUser == null) { finish(); return }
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
            setPadding(dp(20), dp(18), dp(20), dp(18))
            setBackgroundColor(green)
        }
        root.addView(header)
        val title = TextView(this).apply {
            text = "Statuts"
            textSize = 23f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(17, 27, 33))
            setPadding(dp(18), dp(18), dp(18), dp(8))
        }
        root.addView(title)
        val add = TextView(this).apply {
            text = "＋  Ajouter un statut texte"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(green)
            setPadding(dp(18), dp(12), dp(18), dp(12))
            setOnClickListener { showCreateDialog() }
        }
        root.addView(add)
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(12))
        }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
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
        tab("Statuts", true, StatusActivity::class.java)
        tab("Appels", false, CallsActivity::class.java)
        tab("Contacts", false, DirectoryActivity::class.java)
        root.addView(bottom)
        setContentView(root)
        listenForStatuses()
    }

    private fun showCreateDialog() {
        val input = EditText(this).apply {
            hint = "Que veux-tu partager ?"
            minLines = 2
            maxLines = 5
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        AlertDialog.Builder(this)
            .setTitle("Nouveau statut")
            .setView(input)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Publier") { _, _ -> publishStatus(input.text.toString().trim()) }
            .show()
    }

    private fun publishStatus(text: String) {
        if (text.isBlank()) {
            Toast.makeText(this, "Écris ton statut avant de publier.", Toast.LENGTH_SHORT).show()
            return
        }
        if (text.length > 700) {
            Toast.makeText(this, "Le statut est limité à 700 caractères.", Toast.LENGTH_SHORT).show()
            return
        }
        val user = auth.currentUser ?: return
        db.collection("publicProfiles").document(user.uid).get()
            .addOnSuccessListener { profile ->
                val name = profile.getString("name")?.takeIf { it.isNotBlank() } ?: user.displayName ?: "Utilisateur HASTA CHAT"
                val now = System.currentTimeMillis()
                val data = hashMapOf(
                    "ownerId" to user.uid,
                    "ownerName" to name,
                    "text" to text,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "expiresAt" to Timestamp(Date(now + 24L * 60L * 60L * 1000L))
                )
                db.collection("statuses").add(data)
                    .addOnSuccessListener { Toast.makeText(this, "Statut publié pour 24 heures.", Toast.LENGTH_SHORT).show() }
                    .addOnFailureListener { error -> Toast.makeText(this, "Publication impossible : ${error.localizedMessage}", Toast.LENGTH_LONG).show() }
            }
            .addOnFailureListener { error -> Toast.makeText(this, "Profil inaccessible : ${error.localizedMessage}", Toast.LENGTH_LONG).show() }
    }

    private fun listenForStatuses() {
        listener = db.collection("statuses")
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Toast.makeText(this, "Chargement des statuts impossible : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                val now = Date()
                statuses = snapshot?.documents.orEmpty().mapNotNull { doc ->
                    val expires = doc.getTimestamp("expiresAt")?.toDate()
                    val text = doc.getString("text") ?: return@mapNotNull null
                    if (expires != null && expires.before(now)) return@mapNotNull null
                    StatusRow(
                        doc.getString("ownerName") ?: "Utilisateur HASTA CHAT",
                        text,
                        doc.getTimestamp("createdAt"),
                        doc.getString("ownerId").orEmpty()
                    )
                }
                renderStatuses()
            }
    }

    private fun renderStatuses() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        if (statuses.isEmpty()) {
            val empty = TextView(this).apply {
                text = "Aucun statut récent. Publie le premier statut de ton réseau !"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(muted)
                setPadding(dp(22), dp(40), dp(22), dp(40))
            }
            list.addView(empty)
            return
        }
        statuses.forEach { status ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(Color.rgb(248, 250, 249))
                    cornerRadius = dp(12).toFloat()
                }
            }
            val name = TextView(this).apply {
                text = if (status.ownerId == auth.currentUser?.uid) "Mon statut" else status.name
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(green)
            }
            val body = TextView(this).apply {
                text = status.text
                textSize = 16f
                setTextColor(Color.rgb(30, 40, 44))
                setPadding(0, dp(7), 0, dp(5))
            }
            val time = TextView(this).apply {
                text = status.createdAt?.toDate()?.let { android.text.format.DateFormat.format("dd/MM à HH:mm", it).toString() } ?: "À l'instant"
                textSize = 11f
                setTextColor(muted)
            }
            card.addView(name)
            card.addView(body)
            card.addView(time)
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        listener?.remove()
        super.onDestroy()
    }
}
