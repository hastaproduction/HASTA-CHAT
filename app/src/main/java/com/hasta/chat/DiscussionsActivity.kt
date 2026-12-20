package com.hasta.chat

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.BitmapFactory
import android.util.Base64
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.text.Normalizer

class DiscussionsActivity : Activity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val navy = Color.rgb(17, 27, 33)
    private val blue = Color.rgb(0, 168, 132)
    private val muted = Color.rgb(102, 119, 129)
    private val page = Color.rgb(255, 255, 255)
    private lateinit var list: LinearLayout
    private lateinit var search: EditText
    private var listener: ListenerRegistration? = null
    private var rows = listOf<Row>()
    // Les profils de démonstration sont masqués ; les discussions des autres comptes restent affichées.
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

    private data class Row(
        val id: String,
        val peerUid: String,
        val peerName: String,
        val lastMessage: String,
        val updatedAt: Timestamp?,
        val lastSenderId: String,
        val unreadCount: Int,
        val photoBase64: String?
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (auth.currentUser == null) { finish(); return }
        window.statusBarColor = navy
        window.navigationBarColor = Color.WHITE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 0)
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
            text = "HASTA CHAT"
            textSize = 21f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(navy)
        }
        header.addView(back)
        header.addView(title)
        root.addView(header)

        val subtitle = TextView(this).apply {
            text = "Reste connecté avec tes proches"
            textSize = 14f
            setTextColor(muted)
            setPadding(dp(18), dp(3), dp(18), dp(12))
        }
        root.addView(subtitle)

        search = EditText(this).apply {
            hint = "Rechercher une discussion"
            textSize = 15f
            setSingleLine(true)
            setTextColor(navy)
            setHintTextColor(muted)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(Color.WHITE, 13)
        }
        root.addView(search, LinearLayout.LayoutParams(-1, -2))

        val scroll = ScrollView(this)
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(12))
        }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.WHITE)
            elevation = dp(8).toFloat()
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        fun tab(label: String, selected: Boolean, action: () -> Unit) {
            val item = TextView(this).apply {
                text = label
                textSize = 12f
                gravity = Gravity.CENTER
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) blue else muted)
                setPadding(dp(4), dp(8), dp(4), dp(8))
                setOnClickListener { action() }
            }
            bottom.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        tab("Discussions", true) { }
        tab("Statuts", false) { startActivity(Intent(this, StatusActivity::class.java)) }
        tab("Appels", false) { startActivity(Intent(this, CallsActivity::class.java)) }
        tab("Contacts", false) { startActivity(Intent(this, DirectoryActivity::class.java)) }
        root.addView(bottom)
        setContentView(root)

        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { render() }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })
        listen()
    }

    private fun listen() {
        val uid = auth.currentUser?.uid ?: return
        listener = db.collection("conversations")
            .whereArrayContains("participants", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Toast.makeText(this, "Erreur de chargement : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                val documents = snapshot?.documents.orEmpty()
                if (documents.isEmpty()) {
                    rows = emptyList()
                    render()
                    return@addSnapshotListener
                }
                val pending = java.util.concurrent.atomic.AtomicInteger(documents.size)
                val loaded = java.util.Collections.synchronizedList(mutableListOf<Row>())
                documents.forEach { doc ->
                    val participantIds = (doc.get("participants") as? List<*>)?.filterIsInstance<String>().orEmpty()
                    val peerUid = participantIds.firstOrNull { it != uid }
                    if (peerUid.isNullOrBlank()) {
                        if (pending.decrementAndGet() == 0) finishLoading(loaded)
                        return@forEach
                    }
                    db.collection("publicProfiles").document(peerUid).get()
                        .addOnSuccessListener { profile ->
                            val name = profile.getString("name")?.takeIf { it.isNotBlank() } ?: "Utilisateur HASTA CHAT"
                            val photoBase64 = profile.getString("photoBase64")
                            loadUnreadCount(doc.id, peerUid) { unread ->
                                loaded.add(
                                    Row(
                                        doc.id, peerUid, name,
                                        doc.getString("lastMessage").orEmpty(),
                                        doc.getTimestamp("updatedAt"),
                                        doc.getString("lastSenderId").orEmpty(),
                                        unread,
                                        photoBase64
                                    )
                                )
                                if (pending.decrementAndGet() == 0) finishLoading(loaded)
                            }
                        }
                        .addOnFailureListener {
                            if (pending.decrementAndGet() == 0) finishLoading(loaded)
                        }
                }
                if (documents.isEmpty()) finishLoading(loaded)
            }
    }

    private fun loadUnreadCount(conversationId: String, peerUid: String, done: (Int) -> Unit) {
        val uid = auth.currentUser?.uid ?: run { done(0); return }
        db.collection("conversations").document(conversationId)
            .collection("reads").document(uid).get()
            .addOnSuccessListener { readDoc ->
                val lastReadAt = readDoc.getTimestamp("lastReadAt")
                db.collection("conversations").document(conversationId)
                    .collection("messages")
                    .whereEqualTo("senderId", peerUid)
                    .get()
                    .addOnSuccessListener { messages ->
                        val unreadMessages = messages.documents.filter { message ->
                            val sentAt = message.getTimestamp("createdAt")
                            lastReadAt == null || (sentAt != null && sentAt > lastReadAt)
                        }
                        unreadMessages.forEach { message ->
                            val receipt = db.collection("conversations").document(conversationId)
                                .collection("messageReceipts").document(message.id)
                            receipt.get().addOnSuccessListener { existing ->
                                if (!existing.exists()) {
                                    receipt.set(
                                        mapOf(
                                            "recipientId" to uid,
                                            "deliveredAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                                        )
                                    )
                                }
                            }
                        }
                        done(unreadMessages.size)
                    }
                    .addOnFailureListener { done(0) }
            }
            .addOnFailureListener { done(0) }
    }

    private fun finishLoading(loaded: List<Row>) {
        runOnUiThread {
            rows = loaded
                .filterNot { normalizeProfileName(it.peerName) in hiddenDefaultProfiles }
                .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            render()
        }
    }

    private fun render() {
        if (!::list.isInitialized) return
        list.removeAllViews()
        val query = search.text.toString().trim()
        val filtered = rows.filter { it.peerName.contains(query, true) || it.lastMessage.contains(query, true) }
        if (filtered.isEmpty()) {
            val empty = TextView(this).apply {
                text = if (rows.isEmpty()) "Aucune discussion pour le moment. Ouvre l’onglet Contacts pour commencer une conversation." else "Aucune discussion ne correspond à cette recherche."
                textSize = 14f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(dp(22), dp(38), dp(22), dp(38))
            }
            list.addView(empty)
            return
        }
        filtered.forEach { row ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(13), dp(13), dp(13), dp(13))
                background = rounded(Color.WHITE, 15)
                elevation = dp(1).toFloat()
            }
            val avatar = ImageView(this).apply {
                contentDescription = "Photo de profil de ${row.peerName}"
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = circle(Color.rgb(223, 240, 235))
                clipToOutline = true
                val encoded = row.photoBase64
                if (!encoded.isNullOrBlank()) {
                    try {
                        val bytes = Base64.decode(encoded, Base64.DEFAULT)
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bitmap != null) setImageBitmap(bitmap)
                        else setImageResource(android.R.drawable.ic_menu_myplaces)
                    } catch (_: Exception) {
                        setImageResource(android.R.drawable.ic_menu_myplaces)
                    }
                } else {
                    setImageResource(android.R.drawable.ic_menu_myplaces)
                }
            }
            item.addView(avatar, LinearLayout.LayoutParams(dp(48), dp(48)))
            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
            }
            val name = TextView(this).apply {
                text = row.peerName
                textSize = 15f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(navy)
            }
            val preview = TextView(this).apply {
                text = when {
                    row.lastMessage.isBlank() -> "Aucun message pour le moment"
                    row.lastSenderId == auth.currentUser?.uid -> "Vous : ${row.lastMessage}"
                    else -> row.lastMessage
                }
                textSize = 13f
                setTextColor(muted)
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setPadding(0, dp(4), 0, 0)
            }
            details.addView(name)
            details.addView(preview)
            item.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            val right = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
            }
            val time = TextView(this).apply {
                text = row.updatedAt?.toDate()?.let { formatTime(it) }.orEmpty()
                textSize = 11f
                setTextColor(muted)
                gravity = Gravity.END
            }
            right.addView(time)
            if (row.unreadCount > 0) {
                val unread = TextView(this).apply {
                    text = if (row.unreadCount > 99) "99+" else row.unreadCount.toString()
                    textSize = 11f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = circle(blue)
                    minWidth = dp(22)
                    minHeight = dp(22)
                    setPadding(dp(5), dp(2), dp(5), dp(2))
                }
                right.addView(unread, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(6) })
                preview.typeface = Typeface.DEFAULT_BOLD
                preview.setTextColor(navy)
            }
            item.addView(right)
            item.setOnClickListener {
                startActivity(Intent(this, ChatActivity::class.java).apply {
                    putExtra("peer_uid", row.peerUid)
                    putExtra("peer_name", row.peerName)
                })
            }
            list.addView(item, LinearLayout.LayoutParams(-1, -2))
            val separator = View(this).apply { setBackgroundColor(Color.rgb(238, 242, 244)) }\n            list.addView(separator, LinearLayout.LayoutParams(-1, dp(1)).apply { leftMargin = dp(76) })
        }
    }

    private fun formatTime(date: Date): String {
        val now = Date()
        val sameDay = SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(date) ==
            SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(now)
        return if (sameDay) SimpleDateFormat("HH:mm", Locale.getDefault()).format(date)
        else SimpleDateFormat("dd/MM", Locale.getDefault()).format(date)
    }

    private fun rounded(color: Int, radius: Int) =
        android.graphics.drawable.GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun circle(color: Int) =
        android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(color) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        listener?.remove()
        super.onDestroy()
    }
}
