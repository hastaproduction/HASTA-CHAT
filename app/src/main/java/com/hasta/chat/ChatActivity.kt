package com.hasta.chat

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.BitmapFactory
import android.util.Base64
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.text.Editable
import android.text.TextWatcher
import android.os.Handler
import android.os.Looper
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatActivity : Activity() {
    private val db by lazy { FirebaseFirestore.getInstance() }
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val navy = Color.rgb(17, 27, 33)
    private val blue = Color.rgb(0, 168, 132)
    private val page = Color.rgb(239, 234, 226)
    private val muted = Color.rgb(102, 119, 129)

    private lateinit var peerUid: String
    private lateinit var peerName: String
    private lateinit var conversationId: String
    private lateinit var messagesContainer: LinearLayout
    private lateinit var messageInput: EditText
    private lateinit var sendButton: TextView
    private lateinit var scroll: ScrollView
    private var messageListener: ListenerRegistration? = null
    private var receiptListener: ListenerRegistration? = null
    private var typingListener: ListenerRegistration? = null
    private lateinit var subtitleView: TextView
    private lateinit var peerAvatarView: ImageView
    private val typingHandler = Handler(Looper.getMainLooper())
    private var typingOnRunnable: Runnable? = null
    private var typingOffRunnable: Runnable? = null
    private val messageStatusViews = mutableMapOf<String, TextView>()
    private var ready = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val me = auth.currentUser
        peerUid = intent.getStringExtra("peer_uid").orEmpty()
        peerName = intent.getStringExtra("peer_name").orEmpty()
        if (me == null || peerUid.isBlank() || peerName.isBlank() || me.uid == peerUid) {
            finish()
            return
        }
        conversationId = makeConversationId(me.uid, peerUid)
        buildScreen()
        prepareConversation()
    }

    private fun buildScreen() {
        window.statusBarColor = navy
        window.navigationBarColor = Color.WHITE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(page)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            setBackgroundColor(navy)
        }
        val back = TextView(this).apply {
            text = "‹"
            textSize = 34f
            setTextColor(Color.WHITE)
            setPadding(0, 0, dp(18), 0)
            setOnClickListener { finish() }
        }
        peerAvatarView = ImageView(this).apply {
            contentDescription = "Photo de profil de $peerName"
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = circle(blue)
            clipToOutline = true
            setImageResource(android.R.drawable.ic_menu_myplaces)
        }
        header.addView(peerAvatarView, LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(12) })
        val titleBlock = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val title = TextView(this).apply {
            text = peerName
            textSize = 18f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        subtitleView = TextView(this).apply {
            text = "Conversation privée"
            textSize = 12f
            setTextColor(Color.LTGRAY)
        }
        titleBlock.addView(title)
        titleBlock.addView(subtitleView)
        header.addView(back)
        header.addView(titleBlock, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)

        scroll = ScrollView(this).apply {
            isFillViewport = true
            setPadding(dp(10), dp(12), dp(10), dp(12))
        }
        messagesContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        scroll.addView(messagesContainer)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // Espace supplémentaire en bas pour éloigner la saisie des boutons système.
            setPadding(dp(10), dp(8), dp(10), dp(24))
            setBackgroundColor(Color.WHITE)
        }
        messageInput = EditText(this).apply {
            hint = "Écrire un message…"
            textSize = 15f
            minLines = 1
            maxLines = 4
            setTextColor(navy)
            setHintTextColor(muted)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = rounded(Color.WHITE, 24)
        }
        messageInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                scheduleTypingUpdate(!s.isNullOrBlank())
            }
            override fun afterTextChanged(s: Editable?) {}
        })
        composer.addView(messageInput, LinearLayout.LayoutParams(0, -2, 1f))
        sendButton = TextView(this).apply {
            text = "➤"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(Color.rgb(0, 168, 132), 24)
            setPadding(dp(15), dp(10), dp(15), dp(10))
            setOnClickListener { sendMessage() }
        }
        composer.addView(sendButton, LinearLayout.LayoutParams(-2, -2).apply {
            leftMargin = dp(8)
        })
        root.addView(composer)
        setContentView(root)
    }

    private fun prepareConversation() {
        val myUid = auth.currentUser?.uid ?: return
        val participants = listOf(myUid, peerUid).sorted()
        val data = hashMapOf<String, Any>(
            "participants" to participants,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        db.collection("conversations").document(conversationId)
            .set(data, SetOptions.merge())
            .addOnSuccessListener {
                ready = true
                updateReadMarker()
                listenForMessages()
                listenForReceipts()
                listenForTyping()
                loadPeerProfilePhoto()
            }
            .addOnFailureListener { error ->
                Toast.makeText(this, "Impossible d'ouvrir la conversation : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
            }
    }

    private fun loadPeerProfilePhoto() {
        db.collection("publicProfiles").document(peerUid).get()
            .addOnSuccessListener { profile ->
                val encoded = profile.getString("photoBase64")
                if (!encoded.isNullOrBlank()) {
                    try {
                        val bytes = Base64.decode(encoded, Base64.DEFAULT)
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bitmap != null) peerAvatarView.setImageBitmap(bitmap)
                    } catch (_: Exception) {
                        peerAvatarView.setImageResource(android.R.drawable.ic_menu_myplaces)
                    }
                }
            }
    }

    private fun listenForMessages() {
        messageListener = db.collection("conversations").document(conversationId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Toast.makeText(this, "Erreur de chargement : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                    return@addSnapshotListener
                }
                messagesContainer.removeAllViews()
                messageStatusViews.clear()
                val docs = snapshot?.documents.orEmpty()
                if (docs.any { it.getString("senderId") != auth.currentUser?.uid }) {
                    updateReadMarker()
                }
                if (docs.isEmpty()) {
                    val empty = TextView(this).apply {
                        text = "Aucun message. Envoie le premier !"
                        textSize = 14f
                        setTextColor(muted)
                        gravity = Gravity.CENTER
                        setPadding(dp(16), dp(28), dp(16), dp(28))
                    }
                    messagesContainer.addView(empty)
                }
                docs.forEach { doc ->
                    val text = doc.getString("text").orEmpty()
                    val sender = doc.getString("senderId").orEmpty()
                    val timestamp = doc.getTimestamp("createdAt")
                    val mine = sender == auth.currentUser?.uid
                    addMessageBubble(doc.id, text, mine, timestamp)
                    if (!mine) markMessageRead(doc.id)
                }
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
    }

    private fun addMessageBubble(messageId: String, text: String, mine: Boolean, timestamp: Timestamp?) {
        val line = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = if (mine) Gravity.END else Gravity.START
            setPadding(0, dp(3), 0, dp(3))
        }
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(9), dp(12), dp(7))
            background = rounded(if (mine) Color.rgb(217, 253, 211) else Color.WHITE, 10)
            elevation = dp(1).toFloat()
        }
        val body = TextView(this).apply {
            this.text = text
            textSize = 15f
            setTextColor(navy)
        }
        bubble.addView(body)
        bubble.setOnLongClickListener {
            if (mine) showOwnMessageOptions(messageId, text)
            else copyMessageToClipboard(text)
            true
        }
        val time = TextView(this).apply {
            this.text = timestamp?.toDate()?.let {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)
            } ?: "Envoi…"
            textSize = 10f
            setTextColor(muted)
            gravity = Gravity.END
            setPadding(0, dp(4), 0, 0)
        }
        bubble.addView(time)
        if (mine) {
            val status = TextView(this).apply {
                this.text = "✓✓"
                textSize = 10f
                setTextColor(muted)
                gravity = Gravity.END
            }
            bubble.addView(status)
            messageStatusViews[messageId] = status
        }
        body.maxWidth = resources.displayMetrics.widthPixels * 3 / 4
        line.addView(bubble, LinearLayout.LayoutParams(-2, -2))
        messagesContainer.addView(line, LinearLayout.LayoutParams(-1, -2))
    }

    private fun showOwnMessageOptions(messageId: String, currentText: String) {
        AlertDialog.Builder(this)
            .setTitle("Options du message")
            .setItems(arrayOf("Copier", "Modifier", "Supprimer")) { _, which ->
                when (which) {
                    0 -> copyMessageToClipboard(currentText)
                    1 -> showEditMessageDialog(messageId, currentText)
                    2 -> confirmDeleteMessage(messageId)
                }
            }
            .show()
    }

    private fun copyMessageToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Message HASTA CHAT", text))
        Toast.makeText(this, "Message copié.", Toast.LENGTH_SHORT).show()
    }

    private fun showEditMessageDialog(messageId: String, currentText: String) {
        val input = EditText(this).apply {
            setText(currentText)
            setSelection(text.length)
            setPadding(dp(18), dp(12), dp(18), dp(12))
            minLines = 1
            maxLines = 5
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Modifier le message")
            .setView(input)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Enregistrer", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val updatedText = input.text.toString().trim()
                if (updatedText.isBlank()) {
                    input.error = "Le message ne peut pas être vide"
                    return@setOnClickListener
                }
                if (updatedText.length > 4000) {
                    input.error = "Maximum 4 000 caractères"
                    return@setOnClickListener
                }
                val uid = auth.currentUser?.uid ?: return@setOnClickListener
                db.collection("conversations").document(conversationId)
                    .collection("messages").document(messageId)
                    .update(
                        mapOf(
                            "text" to updatedText,
                            "editedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .addOnSuccessListener {
                        dialog.dismiss()
                        Toast.makeText(this, "Message modifié.", Toast.LENGTH_SHORT).show()
                        db.collection("conversations").document(conversationId)
                            .get()
                            .addOnSuccessListener { conversation ->
                                if (conversation.getString("lastMessage") == currentText &&
                                    conversation.getString("lastSenderId") == uid
                                ) {
                                    conversation.reference.update(
                                        mapOf(
                                            "lastMessage" to updatedText,
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        )
                                    )
                                }
                            }
                    }
                    .addOnFailureListener { error ->
                        Toast.makeText(this, "Modification impossible : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
            }
        }
        dialog.show()
    }

    private fun confirmDeleteMessage(messageId: String) {
        AlertDialog.Builder(this)
            .setTitle("Supprimer le message ?")
            .setMessage("Ce message sera retiré définitivement de cette conversation.")
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Supprimer") { _, _ ->
                db.collection("conversations").document(conversationId)
                    .collection("messages").document(messageId)
                    .delete()
                    .addOnSuccessListener {
                        Toast.makeText(this, "Message supprimé.", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { error ->
                        Toast.makeText(this, "Suppression impossible : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
            }
            .show()
    }

    private fun scheduleTypingUpdate(isTyping: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        typingOnRunnable?.let { typingHandler.removeCallbacks(it) }
        typingOffRunnable?.let { typingHandler.removeCallbacks(it) }
        if (isTyping) {
            val on = Runnable { updateTypingState(uid, true) }
            typingOnRunnable = on
            typingHandler.postDelayed(on, 350)
            val off = Runnable { updateTypingState(uid, false) }
            typingOffRunnable = off
            typingHandler.postDelayed(off, 1800)
        } else {
            updateTypingState(uid, false)
        }
    }

    private fun updateTypingState(uid: String, isTyping: Boolean) {
        db.collection("conversations").document(conversationId)
            .collection("typing").document(uid)
            .set(mapOf("isTyping" to isTyping, "updatedAt" to FieldValue.serverTimestamp()))
    }

    private fun listenForTyping() {
        typingListener = db.collection("conversations").document(conversationId)
            .collection("typing").document(peerUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val active = snapshot?.getBoolean("isTyping") == true
                subtitleView.text = if (active) "écrit…" else "Conversation privée"
                subtitleView.setTextColor(if (active) Color.rgb(120, 220, 170) else Color.LTGRAY)
            }
    }

    private fun listenForReceipts() {
        receiptListener = db.collection("conversations").document(conversationId)
            .collection("messageReceipts")
            .whereEqualTo("recipientId", peerUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                snapshot?.documents.orEmpty().forEach { receipt ->
                    val statusView = messageStatusViews[receipt.id] ?: return@forEach
                    val isRead = receipt.getTimestamp("readAt") != null
                    statusView.text = "✓✓"
                    statusView.setTextColor(if (isRead) Color.rgb(52, 183, 241) else Color.rgb(102, 119, 129))
                }
            }
    }

    private fun markMessageRead(messageId: String) {
        val uid = auth.currentUser?.uid ?: return
        db.collection("conversations").document(conversationId)
            .collection("messageReceipts").document(messageId)
            .set(
                mapOf(
                    "recipientId" to uid,
                    "deliveredAt" to FieldValue.serverTimestamp(),
                    "readAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
    }

    private fun updateReadMarker() {
        val uid = auth.currentUser?.uid ?: return
        db.collection("conversations").document(conversationId)
            .collection("reads").document(uid)
            .set(mapOf("lastReadAt" to FieldValue.serverTimestamp()), SetOptions.merge())
    }

    private fun sendMessage() {
        if (!ready) {
            Toast.makeText(this, "La conversation est en cours de préparation.", Toast.LENGTH_SHORT).show()
            return
        }
        val text = messageInput.text.toString().trim()
        if (text.isBlank()) return
        if (text.length > 4000) {
            messageInput.error = "Maximum 4 000 caractères"
            return
        }
        val myUid = auth.currentUser?.uid ?: return
        sendButton.isEnabled = false
        val message = hashMapOf<String, Any>(
            "senderId" to myUid,
            "text" to text,
            "createdAt" to FieldValue.serverTimestamp()
        )
        val conversation = db.collection("conversations").document(conversationId)
        conversation.collection("messages").add(message)
            .addOnSuccessListener {
                conversation.update(
                    mapOf(
                        "lastMessage" to text,
                        "lastSenderId" to myUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                messageInput.text.clear()
                scheduleTypingUpdate(false)
                sendButton.isEnabled = true
                (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(messageInput.windowToken, 0)
            }
            .addOnFailureListener { error ->
                sendButton.isEnabled = true
                Toast.makeText(this, "Message non envoyé : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
            }
    }

    private fun makeConversationId(first: String, second: String): String {
        val source = listOf(first, second).sorted().joinToString("_")
        return MessageDigest.getInstance("SHA-256")
            .digest(source.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    private fun circle(color: Int) =
        android.graphics.drawable.GradientDrawable().apply {
            shape = android.graphics.drawable.GradientDrawable.OVAL
            setColor(color)
        }

    private fun rounded(color: Int, radius: Int) =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun onPause() {
        if (::conversationId.isInitialized) {
            auth.currentUser?.uid?.let { updateTypingState(it, false) }
        }
        super.onPause()
    }

    override fun onDestroy() {
        typingOnRunnable?.let { typingHandler.removeCallbacks(it) }
        typingOffRunnable?.let { typingHandler.removeCallbacks(it) }
        messageListener?.remove()
        receiptListener?.remove()
        typingListener?.remove()
        super.onDestroy()
    }
}
