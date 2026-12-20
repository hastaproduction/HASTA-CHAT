package com.hasta.chat

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.bumptech.glide.Glide
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.storage.FirebaseStorage
import java.util.Date
import java.util.UUID

class StatusActivity : Activity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val storage by lazy { FirebaseStorage.getInstance() }
    private val green = Color.rgb(0, 128, 105)
    private val muted = Color.rgb(102, 119, 129)
    private lateinit var list: LinearLayout
    private var listener: ListenerRegistration? = null
    private data class StatusRow(
        val name: String,
        val text: String,
        val createdAt: Timestamp?,
        val ownerId: String,
        val type: String,
        val mediaUrl: String?
    )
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

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(4), dp(10), dp(8))
        }
        fun action(label: String, callback: () -> Unit) {
            val item = TextView(this).apply {
                text = label
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setTextColor(green)
                setPadding(dp(8), dp(12), dp(8), dp(12))
                setOnClickListener { callback() }
        }
            actions.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        action("＋ Texte") { showCreateDialog() }
        action("📷 Photo") { chooseMedia("image/*") }
        action("▶ Vidéo") { chooseMedia("video/*") }
        root.addView(actions)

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
            .setPositiveButton("Publier") { _, _ -> publishTextStatus(input.text.toString().trim()) }
            .show()
    }

    private fun profileName(onReady: (String) -> Unit) {
        val user = auth.currentUser ?: return
        db.collection("publicProfiles").document(user.uid).get()
            .addOnSuccessListener { profile ->
                onReady(profile.getString("name")?.takeIf { it.isNotBlank() }
                    ?: user.displayName?.takeIf { it.isNotBlank() }
                    ?: "Utilisateur HASTA CHAT")
            }
            .addOnFailureListener { error ->
                Toast.makeText(this, "Profil inaccessible : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
            }
    }

    private fun expiryData(name: String, text: String, type: String): HashMap<String, Any> {
        val user = auth.currentUser!!
        val now = System.currentTimeMillis()
        return hashMapOf(
            "ownerId" to user.uid,
            "ownerName" to name,
            "text" to text,
            "type" to type,
            "createdAt" to FieldValue.serverTimestamp(),
            "expiresAt" to Timestamp(Date(now + 24L * 60L * 60L * 1000L))
        )
    }

    private fun publishTextStatus(text: String) {
        if (text.isBlank()) {
            Toast.makeText(this, "Écris ton statut avant de publier.", Toast.LENGTH_SHORT).show()
            return
        }
        if (text.length > 700) {
            Toast.makeText(this, "Le statut est limité à 700 caractères.", Toast.LENGTH_SHORT).show()
            return
        }
        profileName { name ->
            db.collection("statuses").add(expiryData(name, text, "text"))
                .addOnSuccessListener { Toast.makeText(this, "Statut publié pour 24 heures.", Toast.LENGTH_SHORT).show() }
                .addOnFailureListener { error -> Toast.makeText(this, "Publication impossible : ${error.localizedMessage}", Toast.LENGTH_LONG).show() }
        }
    }

    private fun chooseMedia(mimeType: String) {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = mimeType
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        try {
            startActivityForResult(Intent.createChooser(intent, "Choisir un média"), REQUEST_MEDIA)
        } catch (_: Exception) {
            Toast.makeText(this, "Aucune application de galerie disponible.", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Use of startActivityForResult for compatibility with this Activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_MEDIA || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val mime = contentResolver.getType(uri) ?: ""
        val type = when {
            mime.startsWith("image/") -> "image"
            mime.startsWith("video/") -> "video"
            else -> {
                Toast.makeText(this, "Format non pris en charge.", Toast.LENGTH_LONG).show()
                return
            }
        }
        uploadStatusMedia(uri, mime, type)
    }

    private fun uploadStatusMedia(uri: Uri, mime: String, type: String) {
        val user = auth.currentUser ?: return
        val fileName = "${UUID.randomUUID()}"
        val reference = storage.reference.child("statuses/${user.uid}/${fileName}")
        Toast.makeText(this, "Envoi du média en cours…", Toast.LENGTH_SHORT).show()
        reference.putFile(uri)
            .continueWithTask { task ->
                if (!task.isSuccessful) throw task.exception ?: Exception("Échec de l'envoi")
                reference.downloadUrl
            }
            .addOnSuccessListener { downloadUri ->
                profileName { name ->
                    val data = expiryData(name, "", type).apply {
                        put("mediaUrl", downloadUri.toString())
                        put("mediaType", mime)
                    }
                    db.collection("statuses").add(data)
                        .addOnSuccessListener { Toast.makeText(this, "Média publié pour 24 heures.", Toast.LENGTH_LONG).show() }
                        .addOnFailureListener { error ->
                            reference.delete()
                            Toast.makeText(this, "Publication impossible : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                }
            }
            .addOnFailureListener { error ->
                Toast.makeText(this, "Envoi impossible : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
            }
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
                    if (expires != null && expires.before(now)) return@mapNotNull null
                    val type = doc.getString("type") ?: "text"
                    val text = doc.getString("text").orEmpty()
                    val mediaUrl = doc.getString("mediaUrl")
                    if (type == "text" && text.isBlank()) return@mapNotNull null
                    if (type != "text" && mediaUrl.isNullOrBlank()) return@mapNotNull null
                    StatusRow(
                        doc.getString("ownerName") ?: "Utilisateur HASTA CHAT",
                        text,
                        doc.getTimestamp("createdAt"),
                        doc.getString("ownerId").orEmpty(),
                        type,
                        mediaUrl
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
            card.addView(name)
            if (status.type == "image" && status.mediaUrl != null) {
                val image = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    contentDescription = "Photo du statut"
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(Color.LTGRAY)
                        cornerRadius = dp(10).toFloat()
                    }
                }
                card.addView(image, LinearLayout.LayoutParams(-1, dp(220)).apply {
                    topMargin = dp(9); bottomMargin = dp(6)
                })
                Glide.with(this).load(status.mediaUrl).centerCrop().into(image)
            } else if (status.type == "video" && status.mediaUrl != null) {
                val play = TextView(this).apply {
                    text = "▶  Lire la vidéo"
                    textSize = 16f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setPadding(dp(18), dp(35), dp(18), dp(35))
                    background = android.graphics.drawable.GradientDrawable().apply {
                        setColor(Color.rgb(35, 45, 48))
                        cornerRadius = dp(10).toFloat()
                    }
                    setOnClickListener {
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(Uri.parse(status.mediaUrl), status.mediaUrl.let { "video/*" })
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        try { startActivity(viewIntent) }
                        catch (_: Exception) { Toast.makeText(this@StatusActivity, "Aucun lecteur vidéo disponible.", Toast.LENGTH_LONG).show() }
                    }
                }
                card.addView(play, LinearLayout.LayoutParams(-1, dp(110)).apply { topMargin = dp(9) })
            }
            if (status.text.isNotBlank()) {
                val body = TextView(this).apply {
                    text = status.text
                    textSize = 16f
                    setTextColor(Color.rgb(30, 40, 44))
                    setPadding(0, dp(7), 0, dp(5))
                }
                card.addView(body)
            }
            val time = TextView(this).apply {
                text = status.createdAt?.toDate()?.let { android.text.format.DateFormat.format("dd/MM à HH:mm", it).toString() } ?: "À l'instant"
                textSize = 11f
                setTextColor(muted)
                setPadding(0, dp(7), 0, 0)
            }
            card.addView(time)
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(9) })
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        listener?.remove()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_MEDIA = 4207
    }
}
