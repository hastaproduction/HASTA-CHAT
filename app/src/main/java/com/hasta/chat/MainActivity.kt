
package com.hasta.chat

import android.app.Activity
import android.app.Notification
import android.app.PendingIntent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import android.content.Context
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.widget.ImageView
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
class MainActivity : Activity() {
    private val notificationChannelId = "hasta_chat_messages"

    private fun setupNotifications() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                notificationChannelId,
                "Nouveaux messages",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Alertes lors de la réception de messages"
            }
            manager.createNotificationChannel(channel)
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 301)
        }
    }

    private fun showMessageNotification(contact: String, message: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, notificationChannelId)
        } else {
            Notification.Builder(this)
        }

        val openConversation = Intent(this, MainActivity::class.java).apply {
            putExtra("open_chat_contact", contact)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            contact.hashCode(),
            openConversation,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val totalUnread = getTotalUnreadMessages()
        val unreadLabel = if (totalUnread == 1) {
            "1 message non lu"
        } else {
            "$totalUnread messages non lus"
        }

        val notification = builder
            .setContentIntent(pendingIntent)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle("Nouveau message de $contact")
            .setContentText("$message · $unreadLabel")
            .setSubText("HASTA CHAT · $unreadLabel")
            .setNumber(totalUnread)
            .setStyle(
                Notification.BigTextStyle()
                    .setBigContentTitle("Message de $contact")
                    .bigText("$message\n\n$unreadLabel")
                    .setSummaryText("HASTA CHAT")
            )
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setPriority(Notification.PRIORITY_DEFAULT)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(contact.hashCode(), notification)
    }
    private var selectedContactPosition = -1
    private var currentScreen = "home"
private val PICK_CONTACT_IMAGE = 1001
    private fun saveContact(name: String, phone: String) {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    val contacts = JSONArray(prefs.getString("contacts", "[]"))

    val contact = org.json.JSONObject()
    contact.put("name", name)
    contact.put("phone", phone)

    contacts.put(contact)

    prefs.edit().putString("contacts", contacts.toString()).apply()
    }
    private fun loadContacts(): JSONArray {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    return JSONArray(prefs.getString("contacts", "[]"))
    }
    private fun saveCall(name: String, phone: String) {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    val calls = loadCalls()

    val call = org.json.JSONObject()
    call.put("name", name)
    call.put("phone", phone)
    call.put("date", System.currentTimeMillis())

    calls.put(0, call)
    prefs.edit().putString("calls", calls.toString()).apply()
}

private fun loadCalls(): JSONArray {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    return JSONArray(prefs.getString("calls", "[]"))
}
    private fun deleteContact(position: Int) {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    val contacts = loadContacts()

    contacts.remove(position)

    prefs.edit().putString("contacts", contacts.toString()).apply()
    }
    private fun updateContact(position: Int, name: String, phone: String) {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    val contacts = loadContacts()

    val oldContact = contacts.getJSONObject(position)
    val contact = org.json.JSONObject()

    contact.put("name", name)
    contact.put("phone", phone)

    if (oldContact.has("photo")) {
        contact.put("photo", oldContact.getString("photo"))
    }

    contacts.put(position, contact)

    prefs.edit().putString("contacts", contacts.toString()).apply()
    }
    private fun chooseContactImage(position: Int) {
    selectedContactPosition = position

    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "image/*"
    }

    startActivityForResult(intent, PICK_CONTACT_IMAGE)
    }
    override fun onActivityResult(
    requestCode: Int,
    resultCode: Int,
    data: Intent?
) {
    super.onActivityResult(requestCode, resultCode, data)

    if (requestCode == PICK_CONTACT_IMAGE &&
        resultCode == Activity.RESULT_OK
    ) {
        val uri = data?.data ?: return

        try {
            val flags = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: Exception) {
        }

        val contacts = loadContacts()

        if (selectedContactPosition in 0 until contacts.length()) {
            val contact = contacts.getJSONObject(selectedContactPosition)
            contact.put("photo", uri.toString())

            val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
            prefs.edit().putString("contacts", contacts.toString()).apply()

            openContacts()
        }
        } else if (requestCode == 200 &&
        resultCode == Activity.RESULT_OK
    ) {
        val uri = data?.data ?: return

        try {
            val flags = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: Exception) {
        }

        val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
        prefs.edit().putString("profile_photo", uri.toString()).apply()
        publishProfilePhoto(uri)

        openProfile()
    }
    }

private fun encodeProfilePhoto(uri: Uri): String? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    val boundsStream = contentResolver.openInputStream(uri) ?: return null
    boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (bounds.outWidth / sample > 512 || bounds.outHeight / sample > 512) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    } ?: return null

    val scaled = if (bitmap.width > 256 || bitmap.height > 256) {
        val ratio = minOf(256f / bitmap.width, 256f / bitmap.height)
        Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        ).also { if (it !== bitmap) bitmap.recycle() }
    } else bitmap

    val output = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 65, output)
    if (!scaled.isRecycled) scaled.recycle()
    val bytes = output.toByteArray()
    if (bytes.size > 500_000) return null
    return Base64.encodeToString(bytes, Base64.NO_WRAP)
}

private fun publishProfilePhoto(uri: Uri) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val encoded = try { encodeProfilePhoto(uri) } catch (_: Exception) { null }
    if (encoded.isNullOrBlank()) {
        Toast.makeText(this, "Photo trop volumineuse ou illisible. Essaie une autre image.", Toast.LENGTH_LONG).show()
        return
    }
    FirebaseFirestore.getInstance().collection("publicProfiles").document(uid)
        .set(
            mapOf(
                "photoBase64" to encoded,
                "photoMimeType" to "image/jpeg",
                "updatedAt" to FieldValue.serverTimestamp()
            ),
            SetOptions.merge()
        )
        .addOnSuccessListener {
            Toast.makeText(this, "Photo publiée dans ton profil HASTA CHAT.", Toast.LENGTH_SHORT).show()
        }
        .addOnFailureListener { error ->
            Toast.makeText(this, "Photo conservée sur ce téléphone, mais partage impossible : ${error.localizedMessage}", Toast.LENGTH_LONG).show()
        }
}

private fun removePublishedProfilePhoto() {
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    FirebaseFirestore.getInstance().collection("publicProfiles").document(uid)
        .update(
            mapOf(
                "photoBase64" to FieldValue.delete(),
                "photoMimeType" to FieldValue.delete(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
}

private fun saveMessage(contact: String, message: String): Long {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    val messages = JSONArray(prefs.getString("messages_$contact", "[]"))
    val times = JSONArray(prefs.getString("message_times_$contact", "[]"))
    val statuses = JSONArray(prefs.getString("message_status_$contact", "[]"))
    val timestamp = System.currentTimeMillis()
    messages.put(message)
    times.put(timestamp)
    statuses.put("Envoyé")
    prefs.edit()
        .putString("messages_$contact", messages.toString())
        .putString("message_times_$contact", times.toString())
        .putString("message_status_$contact", statuses.toString())
        .apply()
    return timestamp
}

private fun loadMessages(contact: String): JSONArray {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    return JSONArray(prefs.getString("messages_$contact", "[]"))
}

private fun saveReceivedMessage(contact: String, message: String): Long {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    val messages = JSONArray(prefs.getString("received_$contact", "[]"))
    val times = JSONArray(prefs.getString("received_times_$contact", "[]"))
    val timestamp = System.currentTimeMillis()
    messages.put(message)
    times.put(timestamp)
    prefs.edit()
        .putString("received_$contact", messages.toString())
        .putString("received_times_$contact", times.toString())
        .apply()
    return timestamp
}

private fun loadReceivedMessages(contact: String): JSONArray {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    return JSONArray(prefs.getString("received_$contact", "[]"))
}

private fun incrementUnreadMessages(contact: String) {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    val key = "unread_$contact"
    val unread = prefs.getInt(key, 0)
    prefs.edit().putInt(key, unread + 1).apply()
}

private fun getTotalUnreadMessages(): Int {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    return prefs.all
        .filterKeys { it.startsWith("unread_") }
        .values
        .sumOf { (it as? Int) ?: 0 }
}

private fun markAllMessagesAsRead() {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    val editor = prefs.edit()
    prefs.all.keys
        .filter { it.startsWith("unread_") }
        .forEach { editor.putInt(it, 0) }
    listOf(
        "Aminata Maïga",
        "Ibrahim Koné",
        "Saffo",
        "PARABATAIS",
        "HASTA PRODUCTION",
        "Mamadou Diallo"
    ).forEach { editor.putInt("unread_$it", 0) }
    editor.apply()
}

private fun clearAllMessageNotifications() {
    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.cancelAll()
}

private fun markSentMessagesAsRead(contact: String) {
    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    val messages = JSONArray(prefs.getString("messages_$contact", "[]"))
    val statuses = JSONArray()
    for (i in 0 until messages.length()) {
        statuses.put("Lu")
    }
    prefs.edit().putString("message_status_$contact", statuses.toString()).apply()
}

private fun formatMessageTime(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
}

private fun showMessageOptions(message: String) {
    AlertDialog.Builder(this)
        .setTitle("Options du message")
        .setItems(arrayOf("📋 Copier le message", "↗️ Partager le message")) { _, choice ->
            when (choice) {
                0 -> copyMessageToClipboard(message)
                1 -> {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, message)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Partager le message"))
                }
            }
        }
        .show()
}

private fun copyMessageToClipboard(message: String) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Message HASTA CHAT", message))
    Toast.makeText(this, "Message copié", Toast.LENGTH_SHORT).show()
}

    private val navy = Color.rgb(20, 35, 65)
    private val blue = Color.rgb(35, 105, 220)
    private val muted = Color.rgb(125, 137, 155)
    private val page = Color.rgb(246, 248, 252)

    override fun onCreate(savedInstanceState: Bundle?) {
        currentScreen = "home"
        super.onCreate(savedInstanceState)
        setupNotifications()

        window.statusBarColor = navy
        window.navigationBarColor = Color.WHITE
        window.decorView.systemUiVisibility =
            android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(page)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(20))
            setBackgroundColor(navy)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val brand = TextView(this).apply {
            text = "HASTA CHAT"
            textSize = 23f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
        }
        top.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))

        val status = TextView(this).apply {
            text = "● EN LIGNE"
            textSize = 11f
            setTextColor(Color.rgb(116, 231, 177))
        }
        top.addView(status)
        header.addView(top)

        val greeting = TextView(this).apply {
            text = "Restez proches,\noù que vous soyez."
            textSize = 25f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(22), 0, dp(5))
        }
        header.addView(greeting)

        val subtitle = TextView(this).apply {
            text = "Vos conversations, au même endroit."
            textSize = 14f
            setTextColor(Color.LTGRAY)
        }
        header.addView(subtitle)
        root.addView(header)

        val search = EditText(this).apply {
    hint = "⌕    Rechercher une conversation"
    textSize = 15f
    setTextColor(navy)
    setHintTextColor(muted)
    setSingleLine(true)
    setPadding(dp(16), dp(12), dp(16), dp(12))
    background = rounded(Color.WHITE, 14)
    elevation = dp(2).toFloat()
        }

        val searchParams = LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(dp(18), dp(18), dp(18), dp(16))
        }
        root.addView(search, searchParams)

        val section = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(2), dp(20), dp(10))
        }

        val sectionTitle = TextView(this).apply {
            text = "Messages"
            textSize = 20f
            setTextColor(navy)
            typeface = Typeface.DEFAULT_BOLD
        }
        section.addView(sectionTitle, LinearLayout.LayoutParams(0, -2, 1f))

        val all = TextView(this).apply {
            text = "TOUT MARQUER COMME LU"
            textSize = 10f
            setTextColor(blue)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(8), dp(8), dp(8))
            setOnClickListener {
                markAllMessagesAsRead()
                Toast.makeText(this@MainActivity, "Tous les messages sont marqués comme lus", Toast.LENGTH_SHORT).show()
                onCreate(Bundle())
            }
        }
        section.addView(all)
        root.addView(section)

        val clearNotifications = TextView(this).apply {
            text = "🗑️ EFFACER LES NOTIFICATIONS"
            textSize = 11f
            setTextColor(Color.rgb(220, 70, 70))
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.END
            setPadding(dp(18), dp(4), dp(20), dp(12))
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Effacer les notifications ?")
                    .setMessage("Toutes les notifications HASTA CHAT seront supprimées.")
                    .setNegativeButton("Annuler", null)
                    .setPositiveButton("Effacer") { _, _ ->
                        clearAllMessageNotifications()
                        Toast.makeText(this@MainActivity, "Toutes les notifications ont été effacées", Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
        }
        root.addView(clearNotifications)

        val scroll = ScrollView(this)
        val chatItems = mutableListOf<LinearLayout>()
        val chats = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(14), dp(12))
        }

        chatItems.add(addChat(chats, "AM", "Aminata Maïga",
    "Salut ! Comment vas-tu ?", "10:42", 2,
    Color.rgb(224, 237, 255)))
        
        chatItems.add(addChat(chats, "IK", "Ibrahim Koné",
    "On se retrouve demain ?", "09:18", 0,
    Color.rgb(255, 232, 215)))

        chatItems.add(addChat(chats, "SF", "Saffo",
    "Merci pour ton message ❤️", "Hier", 1,
    Color.rgb(255, 225, 235)))

        chatItems.add(addChat(chats, "PC", "PARABATAIS",
    "Pablo : réunion ce soir.", "Hier", 0,
    Color.rgb(231, 226, 255)))

        chatItems.add(addChat(chats, "HD", "HASTA PRODUCTION",
    "Bienvenue dans notre espace !", "Lun.", 0,
    Color.rgb(222, 245, 235)))
        
        chatItems.add(addChat(chats, "MD", "Mamadou Diallo",
    "Le fichier est prêt.", "Dim.", 0,
    Color.rgb(255, 241, 211)))

        var showFavoritesOnly = false
        val emptyChatsMessage = TextView(this).apply {
            text = "Aucune conversation ne correspond à ta recherche."
            textSize = 14f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(28), dp(20), dp(28))
            visibility = View.GONE
        }
        chats.addView(emptyChatsMessage, LinearLayout.LayoutParams(-1, -2))

        fun applyChatFilters() {
            val query = search.text.toString().trim().lowercase()
            val favorites = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
                .getStringSet("favorite_contacts", emptySet()) ?: emptySet()
            var visibleCount = 0
            chatItems.forEach { item ->
                val searchableText = (item.tag as? String).orEmpty()
                val contactName = item.contentDescription?.toString().orEmpty()
                val matchesSearch = searchableText.contains(query)
                val matchesFavorite = !showFavoritesOnly || favorites.contains(contactName)
                item.visibility = if (matchesSearch && matchesFavorite) View.VISIBLE else View.GONE
                if (matchesSearch && matchesFavorite) visibleCount++
            }
            emptyChatsMessage.text = when {
                showFavoritesOnly && query.isNotEmpty() -> "Aucun favori ne correspond à ta recherche."
                showFavoritesOnly -> "Tu n'as pas encore ajouté de conversation aux favoris."
                query.isNotEmpty() -> "Aucune conversation ne correspond à ta recherche."
                else -> ""
            }
            emptyChatsMessage.visibility = if (visibleCount == 0) View.VISIBLE else View.GONE
        }

        val favoritesFilter = TextView(this).apply {
            text = "★ Afficher uniquement les favoris"
            textSize = 12f
            setTextColor(blue)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(20), dp(6), dp(20), dp(12))
            setOnClickListener {
                showFavoritesOnly = !showFavoritesOnly
                text = if (showFavoritesOnly) "★ Afficher tous les messages" else "★ Afficher uniquement les favoris"
                applyChatFilters()
            }
        }
        root.addView(favoritesFilter)

        search.addTextChangedListener(object : TextWatcher {

    override fun beforeTextChanged(
        s: CharSequence?, start: Int, count: Int, after: Int
    ) {}

    override fun onTextChanged(
        s: CharSequence?, start: Int, before: Int, count: Int
    ) {
        applyChatFilters()
    }

    override fun afterTextChanged(s: Editable?) {}
})

        scroll.addView(chats)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(10))
            setBackgroundColor(Color.WHITE)
            elevation = dp(8).toFloat()
        }

        addNav(bottom, "Messages", true, getTotalUnreadMessages())
        addNav(bottom, "Discussions", false)
        addNav(bottom, "Contacts", false)
        addNav(bottom, "Appels", false)
        addNav(bottom, "Profil", false)

        root.addView(bottom)
        setContentView(root)

        val contactToOpen = intent.getStringExtra("open_chat_contact")
        if (!contactToOpen.isNullOrBlank()) {
            intent.removeExtra("open_chat_contact")
            openChat(contactToOpen)
        }
    }

    private fun addChat(
        parent: LinearLayout,
        initials: String,
        name: String,
        message: String,
        time: String,
        unread: Int,
                  avatarColor: Int
    ): LinearLayout {      
        val item = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(13), dp(12), dp(13))
            background = rounded(Color.WHITE, 16)
   
            }
        item.setOnClickListener {
    openChat(name)
        }

      val params = LinearLayout.LayoutParams(-1, -2).apply {
            setMargins(0, dp(5), 0, dp(5))
        }

        val avatar = TextView(this).apply {
            text = initials
            textSize = 15f
            setTextColor(navy)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            background = circle(avatarColor)
        }
        item.tag = "$name $message".lowercase()
        item.contentDescription = name

        item.addView(avatar, LinearLayout.LayoutParams(dp(48), dp(48)))

        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, dp(6), 0)
        }

        val nameView = TextView(this).apply {
            text = name
            textSize = 15f
            setTextColor(navy)
            typeface = Typeface.DEFAULT_BOLD
            maxLines = 1
        }

        val messageView = TextView(this).apply {
            text = message
            textSize = 13f
            setTextColor(muted)
            maxLines = 1
            setPadding(0, dp(4), 0, 0)
        }

        details.addView(nameView)
        details.addView(messageView)
        item.addView(details, LinearLayout.LayoutParams(0, -2, 1f))

        val side = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }

        val timeView = TextView(this).apply {
            text = time
            textSize = 11f
            setTextColor(muted)
        }
        side.addView(timeView)

        val favoritePrefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
        val favoriteContacts = favoritePrefs.getStringSet("favorite_contacts", emptySet())?.toMutableSet() ?: mutableSetOf()
        val favoriteButton = TextView(this).apply {
            text = if (favoriteContacts.contains(name)) "★" else "☆"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(245, 174, 45))
            setPadding(dp(8), dp(3), dp(4), dp(3))
            contentDescription = if (favoriteContacts.contains(name)) "Retirer des favoris" else "Ajouter aux favoris"
            setOnClickListener {
                val updatedFavorites = favoritePrefs.getStringSet("favorite_contacts", emptySet())?.toMutableSet() ?: mutableSetOf()
                val isFavorite = if (updatedFavorites.contains(name)) {
                    updatedFavorites.remove(name)
                    false
                } else {
                    updatedFavorites.add(name)
                    true
                }
                favoritePrefs.edit().putStringSet("favorite_contacts", updatedFavorites).apply()
                text = if (isFavorite) "★" else "☆"
                contentDescription = if (isFavorite) "Retirer des favoris" else "Ajouter aux favoris"
                Toast.makeText(this@MainActivity, if (isFavorite) "Contact ajouté aux favoris" else "Contact retiré des favoris", Toast.LENGTH_SHORT).show()
            }
        }
        side.addView(favoriteButton)

        val displayedUnread = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
            .getInt("unread_$name", unread)

        if (displayedUnread > 0) {
            val badge = TextView(this).apply {
                text = displayedUnread.toString()
                textSize = 10f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = circle(blue)
                setPadding(dp(6), dp(3), dp(6), dp(3))
                setTypeface(null, Typeface.BOLD)
            }

            val badgeParams = LinearLayout.LayoutParams(-2, -2).apply {
                topMargin = dp(6)
            }
            side.addView(badge, badgeParams)
        }

        item.addView(side)
        parent.addView(item, params)
        return item
    }
      private fun openChat(name: String) {
          getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
              .edit().putInt("unread_$name", 0).apply()
          (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
              .cancel(name.hashCode())
          currentScreen = "chat"
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(page)
    }

    val header = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(18), dp(16), dp(18))
        setBackgroundColor(navy)
    }

    val back = TextView(this).apply {
        text = "‹"
        textSize = 32f
        setTextColor(Color.WHITE)
        setPadding(0, 0, dp(18), 0)
        setOnClickListener {
            onCreate(Bundle())
        }
    }

    val contactPhone = run {
        var phone = ""
        val savedContacts = loadContacts()
        for (i in 0 until savedContacts.length()) {
            val contact = savedContacts.getJSONObject(i)
            if (contact.optString("name") == name) {
                phone = contact.optString("phone", "")
                break
            }
        }
        phone
    }

    val contactHeader = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL

    val avatar = ImageView(this@MainActivity).apply {
        layoutParams = LinearLayout.LayoutParams(dp(42), dp(42))
        scaleType = ImageView.ScaleType.CENTER_CROP
        background = circle(Color.LTGRAY)

        val contacts = loadContacts()
        for (i in 0 until contacts.length()) {
            val c = contacts.getJSONObject(i)
            if (c.optString("name") == name) {
                val photo = c.optString("photo", "")
                if (photo.isNotEmpty()) {
                    setImageURI(Uri.parse(photo))
                }
                break
            }
        }
    }

    addView(avatar)

    val title = TextView(this@MainActivity).apply {
        text = name
        textSize = 19f
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(12), 0, 0, 0)
    }

    val contactInfo = LinearLayout(this@MainActivity).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        addView(title)
        if (contactPhone.isNotEmpty()) {
            val phoneText = TextView(this@MainActivity).apply {
                text = "☎ $contactPhone"
                textSize = 12f
                setTextColor(Color.LTGRAY)
                setPadding(dp(12), dp(2), 0, 0)
                contentDescription = "Copier le numéro de $name"
                setOnClickListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Numéro de $name", contactPhone))
                    Toast.makeText(this@MainActivity, "Numéro copié", Toast.LENGTH_SHORT).show()
                }
            }
            addView(phoneText)
        }
    }

    addView(contactInfo)
    }

    header.addView(contactHeader)

    if (contactPhone.isNotEmpty()) {
        val callContact = TextView(this).apply {
            text = "☎"
            textSize = 23f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(4), dp(8), dp(4))
            contentDescription = "Appeler $name"
            minWidth = dp(44)
            minHeight = dp(44)
            setOnClickListener {
                saveCall(name, contactPhone)
                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$contactPhone"))
                startActivity(dial)
            }
        }
        header.addView(callContact)
    }

    val shareConversation = TextView(this).apply {
        text = "↗"
        textSize = 25f
        contentDescription = "Partager la conversation avec $name"
        minWidth = dp(44)
        minHeight = dp(44)
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(dp(14), dp(4), dp(4), dp(4))
        setOnClickListener {
            val sent = loadMessages(name)
            val received = loadReceivedMessages(name)
            val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
            val sentTimes = JSONArray(prefs.getString("message_times_$name", "[]"))
            val receivedTimes = JSONArray(prefs.getString("received_times_$name", "[]"))
            if (sent.length() == 0 && received.length() == 0) {
                Toast.makeText(this@MainActivity, "Aucun message à partager", Toast.LENGTH_SHORT).show()
            } else {
                val conversationText = buildString {
                    append("Conversation HASTA CHAT avec $name\n\n")
                    if (sent.length() > 0) {
                        append("Mes messages :\n")
                        for (i in 0 until sent.length()) {
                            val time = formatMessageTime(sentTimes.optLong(i, 0L))
                            append("• ")
                            if (time.isNotEmpty()) append("[$time] ")
                            append(sent.optString(i)).append("\n")
                        }
                    }
                    if (received.length() > 0) {
                        append("\nMessages reçus :\n")
                        for (i in 0 until received.length()) {
                            val time = formatMessageTime(receivedTimes.optLong(i, 0L))
                            append("• ")
                            if (time.isNotEmpty()) append("[$time] ")
                            append(received.optString(i)).append("\n")
                        }
                    }
                }
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, conversationText)
                }
                startActivity(Intent.createChooser(shareIntent, "Partager la conversation"))
            }
        }
    }
    header.addView(shareConversation)

    val clearConversation = TextView(this).apply {
        text = "🗑"
        textSize = 21f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(4), dp(4), dp(4))
        contentDescription = "Effacer la conversation"
        minWidth = dp(44)
        minHeight = dp(44)
        setOnClickListener {
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Effacer la conversation ?")
                .setMessage("Tous les messages échangés avec $name seront supprimés définitivement de cet appareil.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Effacer") { _, _ ->
                    val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
                    prefs.edit()
                        .remove("messages_$name")
                        .remove("received_$name")
                        .remove("message_times_$name")
                        .remove("received_times_$name")
                        .remove("message_status_$name")
                        .apply()
                    Toast.makeText(this@MainActivity, "Conversation effacée", Toast.LENGTH_SHORT).show()
                    openChat(name)
                }
                .show()
        }
    }
    header.addView(clearConversation)
    root.addView(header)

    val messages = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
    }

    val scroll = ScrollView(this)
    scroll.addView(messages)
    root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
    val savedMessages = loadMessages(name)
    val receivedMessages = loadReceivedMessages(name)
    val emptyConversation = TextView(this).apply {
        text = "👋 Aucun message pour le moment.\nEnvoie le premier message pour commencer la conversation !"
        textSize = 14f
        setTextColor(muted)
        gravity = Gravity.CENTER
        setPadding(dp(24), dp(36), dp(24), dp(36))
        visibility = if (savedMessages.length() == 0 && receivedMessages.length() == 0) View.VISIBLE else View.GONE
    }
    messages.addView(emptyConversation, LinearLayout.LayoutParams(-1, -2))

val receivedTimes = JSONArray(getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    .getString("received_times_$name", "[]"))
val sentTimes = JSONArray(getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    .getString("message_times_$name", "[]"))
val sentStatuses = JSONArray(getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    .getString("message_status_$name", "[]"))

for (i in 0 until receivedMessages.length()) {
    addReceivedMessage(
        messages,
        name,
        receivedMessages.getString(i),
        receivedTimes.optLong(i, 0L)
    )
}

for (i in 0 until savedMessages.length()) {
    val bubble = TextView(this).apply {
        text = savedMessages.getString(i)
        textSize = 15f
        setTextColor(Color.WHITE)
        setPadding(dp(15), dp(12), dp(15), dp(12))
        setLineSpacing(dp(3).toFloat(), 1f)
        maxWidth = dp(280)
        background = rounded(blue, 18)
        setOnLongClickListener {
            showMessageOptions(text.toString())
            true
        }
    }
    val bubbleColumn = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.END
        addView(bubble)
        val timeText = formatMessageTime(sentTimes.optLong(i, 0L))
        val statusText = sentStatuses.optString(i, "Envoyé")
        if (timeText.isNotEmpty() || statusText.isNotEmpty()) {
            val time = TextView(this@MainActivity).apply {
                text = listOf(timeText, if (statusText == "Lu") "✓✓ Lu" else "✓ Envoyé")
                    .filter { it.isNotEmpty() }.joinToString(" · ")
                textSize = 10f
                setTextColor(muted)
                gravity = Gravity.END
                setPadding(0, dp(3), dp(5), 0)
            }
            addView(time, LinearLayout.LayoutParams(-1, -2))
        }
    }
    val params = LinearLayout.LayoutParams(-2, -2)
    params.gravity = Gravity.END
    params.setMargins(0, dp(5), 0, dp(5))
    messages.addView(bubbleColumn, params)
}

    scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }

    val inputBar = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(8))
        setBackgroundColor(Color.WHITE)
    }

    val draftKey = "draft_$name"
    val input = EditText(this).apply {
        hint = "Écrire à $name..."
        contentDescription = "Zone de rédaction d'un message pour $name"
        inputType = android.text.InputType.TYPE_CLASS_TEXT or
            android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            android.text.InputType.TYPE_TEXT_FLAG_AUTO_CORRECT or
            android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        setSingleLine(false)
        minLines = 1
        maxLines = 4
        gravity = Gravity.CENTER_VERTICAL
        filters = arrayOf(android.text.InputFilter.LengthFilter(1000))
        imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
        textSize = 15f
        setText(getSharedPreferences("hasta_chat", Context.MODE_PRIVATE).getString(draftKey, ""))
    }
    input.setSelection(input.text.length)

    val send = TextView(this).apply {
        text = "ENVOYER"
        textSize = 12f
        contentDescription = "Envoyer le message"
        minHeight = dp(44)
        setTextColor(blue)
        setPadding(dp(12), dp(12), dp(8), dp(12))
        setTypeface(null, Typeface.BOLD)
        isEnabled = false
        alpha = 0.5f
    }

    val clearDraft = TextView(this).apply {
        text = "✕"
        textSize = 18f
        setTextColor(muted)
        gravity = Gravity.CENTER
        contentDescription = "Effacer le brouillon"
        minWidth = dp(44)
        minHeight = dp(44)
        setPadding(dp(10), dp(8), dp(10), dp(8))
        visibility = View.GONE
        setOnClickListener { input.text?.clear() }
    }

    inputBar.addView(input, LinearLayout.LayoutParams(0, -2, 1f))
    inputBar.addView(clearDraft)
    inputBar.addView(send)
    root.addView(inputBar)

    val characterCount = TextView(this).apply {
        text = "0/1000 caractères"
        textSize = 11f
        setTextColor(muted)
        gravity = Gravity.END
        setPadding(dp(8), dp(2), dp(14), dp(4))
    }
    root.addView(characterCount)
    val draftStatus = TextView(this).apply {
        text = "Aucun brouillon"
        textSize = 10f
        setTextColor(muted)
        gravity = Gravity.END
        setPadding(dp(8), 0, dp(14), dp(5))
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    root.addView(draftStatus)
    input.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            val total = s?.length ?: 0
            getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
                .edit()
                .putString(draftKey, s?.toString().orEmpty())
                .apply()
            characterCount.text = when {
                total >= 950 -> "$total/1000 caractères · limite proche"
                total >= 800 -> "$total/1000 caractères"
                else -> "$total/1000 caractères"
            }
            characterCount.contentDescription = "$total caractères sur 1000"
            characterCount.setTextColor(
                when {
                    total >= 950 -> Color.rgb(210, 55, 55)
                    total >= 800 -> Color.rgb(220, 145, 35)
                    else -> muted
                }
            )
            val hasText = !s.isNullOrBlank()
            draftStatus.text = if (hasText) "Brouillon enregistré automatiquement" else "Aucun brouillon"
            clearDraft.visibility = if (hasText) View.VISIBLE else View.GONE
            send.isEnabled = hasText
            send.alpha = if (hasText) 1f else 0.5f
        }
        override fun afterTextChanged(s: android.text.Editable?) {}
    })

    // Synchroniser le compteur et le bouton avec le brouillon restauré.
    val restoredLength = input.text?.length ?: 0
    characterCount.text = when {
        restoredLength >= 950 -> "$restoredLength/1000 caractères · limite proche"
        restoredLength >= 800 -> "$restoredLength/1000 caractères"
        else -> "$restoredLength/1000 caractères"
    }
    characterCount.contentDescription = "$restoredLength caractères sur 1000"
    characterCount.setTextColor(
        when {
            restoredLength >= 950 -> Color.rgb(210, 55, 55)
            restoredLength >= 800 -> Color.rgb(220, 145, 35)
            else -> muted
        }
    )
    val hasRestoredDraft = !input.text.isNullOrBlank()
    draftStatus.text = if (hasRestoredDraft) "Brouillon enregistré automatiquement" else "Aucun brouillon"
    clearDraft.visibility = if (hasRestoredDraft) View.VISIBLE else View.GONE
    send.isEnabled = hasRestoredDraft
    send.alpha = if (hasRestoredDraft) 1f else 0.5f

    val simulateButton = TextView(this).apply {
        text = "SIMULER UN MESSAGE REÇU"
        textSize = 12f
        setTextColor(blue)
        gravity = Gravity.CENTER
        setPadding(dp(10), dp(12), dp(10), dp(12))
    }

    root.addView(simulateButton)

    simulateButton.setOnClickListener {
        val receivedInput = EditText(this)
        receivedInput.hint = "Écrire un message de test..."

        AlertDialog.Builder(this)
            .setTitle("Message reçu")
            .setView(receivedInput)
            .setPositiveButton("Envoyer") { _, _ ->
                val receivedText = receivedInput.text.toString().trim()
                if (receivedText.isNotEmpty()) {
                    saveReceivedMessage(name, receivedText)
                    incrementUnreadMessages(name)
                    showMessageNotification(name, receivedText)
                    markSentMessagesAsRead(name)
                    onCreate(Bundle())
                }
            }
            .setNegativeButton("Annuler", null)
            .show()
    }

    val sendMessage = {
        val message = input.text.toString().trim()
        if (message.isNotEmpty()) {
            val bubble = TextView(this).apply {
                text = message
                textSize = 15f
                setTextColor(Color.WHITE)
                setPadding(dp(15), dp(12), dp(15), dp(12))
                setLineSpacing(dp(3).toFloat(), 1f)
                maxWidth = dp(280)
                background = rounded(blue, 18)
                setOnLongClickListener {
                    showMessageOptions(text.toString())
                    true
                }
            }

            val sentRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or Gravity.END
                setPadding(0, dp(5), 0, dp(5))
            }

            val myAvatar = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(32), dp(32))
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = circle(Color.LTGRAY)
                val myPhoto = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
                    .getString("profile_photo", null)
                if (!myPhoto.isNullOrEmpty()) {
                    try {
                        setImageURI(Uri.parse(myPhoto))
                    } catch (_: Exception) {
                        setImageResource(android.R.drawable.ic_menu_myplaces)
                    }
                } else {
                    setImageResource(android.R.drawable.ic_menu_myplaces)
                }
            }

            val bubbleColumn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.END
                val bubbleParams = LinearLayout.LayoutParams(-2, -2).apply {
                    setMargins(dp(8), 0, dp(8), 0)
                }
                addView(bubble, bubbleParams)
            }
            val sentAt = saveMessage(name, message)
            val sentTime = TextView(this).apply {
                text = formatMessageTime(sentAt) + " · ✓ Envoyé"
                textSize = 10f
                setTextColor(muted)
                gravity = Gravity.END
                setPadding(0, dp(3), dp(12), 0)
            }
            bubbleColumn.addView(sentTime, LinearLayout.LayoutParams(-1, -2))
            sentRow.addView(bubbleColumn)
            sentRow.addView(myAvatar)
            messages.addView(sentRow)
            emptyConversation.visibility = View.GONE

            input.text.clear()
            getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
                .edit()
                .remove(draftKey)
                .apply()
            scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
        }
    }

    send.setOnClickListener { sendMessage() }
    input.setOnEditorActionListener { _, actionId, _ ->
        if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND ||
            actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
            sendMessage()
            true
        } else {
            false
        }
    }

    setContentView(root)
      }
    private fun addReceivedMessage(
        messages: LinearLayout,
        name: String,
        message: String,
        timestamp: Long = 0L
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(5), 0, dp(5))
        }

        val avatar = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = circle(Color.LTGRAY)

            val contacts = loadContacts()
            for (i in 0 until contacts.length()) {
                val contact = contacts.getJSONObject(i)
                if (contact.optString("name") == name) {
                    val photo = contact.optString("photo", "")
                    if (photo.isNotEmpty()) {
                        setImageURI(Uri.parse(photo))
                    }
                    break
                }
            }
        }

        val bubble = TextView(this).apply {
            text = message
            textSize = 15f
            setTextColor(navy)
            setPadding(dp(15), dp(12), dp(15), dp(12))
            setLineSpacing(dp(3).toFloat(), 1f)
            maxWidth = dp(280)
            background = rounded(Color.WHITE, 18)
            elevation = dp(1).toFloat()
            setOnLongClickListener {
                showMessageOptions(text.toString())
                true
            }
        }

        row.addView(avatar)

        val bubbleColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
            val params = LinearLayout.LayoutParams(-2, -2)
            params.setMargins(dp(8), 0, 0, 0)
            addView(bubble, params)
            val timeText = formatMessageTime(timestamp)
            if (timeText.isNotEmpty()) {
                val time = TextView(this@MainActivity).apply {
                    text = timeText
                    textSize = 10f
                    setTextColor(muted)
                    gravity = Gravity.START
                    setPadding(dp(5), dp(3), 0, 0)
                }
                addView(time, LinearLayout.LayoutParams(-1, -2))
            }
        }
        row.addView(bubbleColumn)
        messages.addView(row)
    }
      private fun openContacts() {
          currentScreen = "contacts"
    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundColor(page)
        setPadding(dp(18), dp(18), dp(18), dp(18))
    }
val header = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
}

val back = TextView(this).apply {
    text = "‹"
    contentDescription = "Revenir à l'écran précédent"
    textSize = 36f
    setTextColor(navy)
    setPadding(0, 0, dp(20), 0)
    minWidth = dp(44)
    minHeight = dp(44)
    isFocusable = true
    isClickable = true
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    gravity = Gravity.CENTER
    setOnClickListener {
        onCreate(Bundle())
    }
}

val title = TextView(this).apply {
    text = "Mes contacts"
    contentDescription = "Titre de la page : Mes contacts"
    textSize = 24f
    setTextColor(navy)
    typeface = Typeface.DEFAULT_BOLD
}

header.addView(back)
header.addView(title)
root.addView(header)

    val addButton = TextView(this).apply {
        text = "+ Ajouter un contact"
        contentDescription = "Ajouter un nouveau contact"
        textSize = 16f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        minHeight = dp(48)
        setPadding(dp(12), dp(14), dp(12), dp(14))
        background = rounded(blue, 12)
    }

    root.addView(addButton)

    val searchInput = EditText(this).apply {
        hint = "🔍 Rechercher un contact ou un numéro"
        contentDescription = "Rechercher un contact par son nom ou son numéro"
        textSize = 15f
        isSingleLine = true
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = rounded(Color.WHITE, 12)
    }
    val searchParams = LinearLayout.LayoutParams(-1, -2)
    searchParams.setMargins(0, dp(12), 0, 0)
    root.addView(searchInput, searchParams)

    val contactsCount = TextView(this).apply {
        contentDescription = "Nombre de contacts enregistrés"
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        textSize = 15f
        setTypeface(null, android.graphics.Typeface.BOLD)
        setTextColor(muted)
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(14), dp(8), dp(14))
    }
    root.addView(contactsCount)

    val list = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
    }

    val scroll = ScrollView(this).apply {
        contentDescription = "Liste des contacts. Faites défiler pour parcourir les contacts"
        isFocusable = true
    }
    scroll.addView(list)
    root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

    fun refreshContacts() {
        list.removeAllViews()

        val contacts = loadContacts()
        contactsCount.text = if (contacts.length() == 1) {
            "👥 1 contact enregistré"
        } else {
            "👥 ${contacts.length()} contacts enregistrés"
        }
        contactsCount.contentDescription = contactsCount.text

        if (contacts.length() == 0) {
            val empty = TextView(this).apply {
                text = "👥 Aucun contact pour le moment\n\nAppuyez sur « + Ajouter un contact » pour commencer."
                contentDescription = "Aucun contact enregistré. Utilisez le bouton Ajouter un contact pour commencer."
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(muted)
                setLineSpacing(dp(6).toFloat(), 1f)
                setPadding(dp(24), dp(40), dp(24), dp(40))
            }
            list.addView(empty, LinearLayout.LayoutParams(-1, -2))
            return
        }

        val query = searchInput.text.toString().trim()
        var matchingContacts = 0

        for (i in 0 until contacts.length()) {
            val contact = contacts.getJSONObject(i)
            val name = contact.getString("name")
            val phone = contact.getString("phone")
            if (query.isNotEmpty() && !name.contains(query, ignoreCase = true) && !phone.contains(query, ignoreCase = true)) {
                continue
            }
            matchingContacts++
            val photoUri = contact.optString("photo", "")

val item = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(16), dp(16), dp(16), dp(16))
    contentDescription = "Contact : $name, numéro $phone. Appuyer pour ouvrir la conversation, maintenir pour modifier les options."
    minimumHeight = dp(80)
    isFocusable = true
    isClickable = true
    isLongClickable = true
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    background = rounded(Color.WHITE, 16)
    elevation = dp(3).toFloat()

    val avatar = ImageView(this@MainActivity).apply {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        scaleType = ImageView.ScaleType.CENTER_CROP
        background = circle(Color.LTGRAY)

        if (photoUri.isNotEmpty()) {
            try {
                setImageURI(Uri.parse(photoUri))
            } catch (_: Exception) {
                setImageResource(android.R.drawable.ic_menu_myplaces)
            }
        } else {
            setImageResource(android.R.drawable.ic_menu_myplaces)
        }
    }

    addView(avatar, LinearLayout.LayoutParams(dp(55), dp(55)))

    val details = LinearLayout(this@MainActivity).apply {
        orientation = LinearLayout.VERTICAL
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setPadding(dp(14), 0, 0, 0)

        val contactName = TextView(this@MainActivity).apply {
            text = name
            textSize = 16f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(navy)
        }
        addView(contactName)

        val contactPhone = TextView(this@MainActivity).apply {
            text = phone
            textSize = 14f
            setTextColor(muted)
            setPadding(0, dp(4), 0, 0)
        }
        addView(contactPhone)
    }

    addView(details, LinearLayout.LayoutParams(0, -2, 1f))


                setOnClickListener {
                    openChat(name)
                }
                setOnKeyListener { _, keyCode, event ->
                    val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                        keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                        keyCode == android.view.KeyEvent.KEYCODE_SPACE
                    val contextMenuKey = keyCode == android.view.KeyEvent.KEYCODE_MENU ||
                        (keyCode == android.view.KeyEvent.KEYCODE_F10 && event.isShiftPressed)

                    if (event.action == android.view.KeyEvent.ACTION_UP && activationKey) {
                        performClick()
                        true
                    } else if (event.action == android.view.KeyEvent.ACTION_UP && contextMenuKey) {
                        performLongClick()
                        true
                    } else {
                        activationKey || contextMenuKey
                    }
                }

                                setOnLongClickListener {
                    val options = arrayOf(
    "Modifier le contact",
    "Changer la photo",
    "Supprimer le contact"
)

                    AlertDialog.Builder(this@MainActivity)
                        .setTitle(name)
                        .setItems(options) { _, choix ->

                            if (choix == 0) {
                                val form = LinearLayout(this@MainActivity).apply {
                                    orientation = LinearLayout.VERTICAL
                                    setPadding(dp(20), dp(10), dp(20), dp(10))
                                }

                                val nameInput = EditText(this@MainActivity).apply {
                                    hint = "Nom du contact"
                                    setText(name)
                                }

                                val phoneInput = EditText(this@MainActivity).apply {
                                    hint = "Numéro de téléphone"
                                    setText(phone)
                                }

                                form.addView(nameInput)
                                form.addView(phoneInput)

                                AlertDialog.Builder(this@MainActivity)
                                    .setTitle("Modifier le contact")
                                    .setView(form)
                                    .setNegativeButton("Annuler", null)
                                    .setPositiveButton("Enregistrer") { _, _ ->
                                        val newName = nameInput.text.toString().trim()
                                        val newPhone = phoneInput.text.toString().trim()

                                        if (newName.isNotEmpty() && newPhone.isNotEmpty()) {
                                            updateContact(i, newName, newPhone)
                                            refreshContacts()
                                        }
                                    }
                                    .show()

                            } else if (choix == 1) {
    chooseContactImage(i)
} else {
                                AlertDialog.Builder(this@MainActivity)
                                    .setTitle("Supprimer ce contact ?")
                                    .setMessage("Voulez-vous supprimer $name de vos contacts ?")
                                    .setNegativeButton("Annuler", null)
                                    .setPositiveButton("Supprimer") { _, _ ->
                                        deleteContact(i)
                                        refreshContacts()
                                    }
                                    .show()
                            }
                        }
                        .show()

                    true
                                }
            
            }

            val params = LinearLayout.LayoutParams(-1, -2)
            params.setMargins(0, dp(8), 0, dp(8))
            list.addView(item, params)
        }

        if (matchingContacts == 0 && query.isNotEmpty()) {
            val noResults = TextView(this).apply {
                text = "🔎 Aucun contact trouvé pour « $query »"
                contentDescription = "Aucun contact trouvé pour la recherche : $query"
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(muted)
                setPadding(dp(20), dp(32), dp(20), dp(32))
            }
            list.addView(noResults, LinearLayout.LayoutParams(-1, -2))
        }
    }

    searchInput.addTextChangedListener(object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            refreshContacts()
        }
        override fun afterTextChanged(s: android.text.Editable?) {}
    })

    addButton.setOnClickListener {
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(10))
        }

        val nameInput = EditText(this).apply {
            hint = "Nom du contact"
        }

        val phoneInput = EditText(this).apply {
            hint = "Numéro de téléphone"
            inputType = 3
        }

        form.addView(nameInput)
        form.addView(phoneInput)

        AlertDialog.Builder(this)
            .setTitle("Nouveau contact")
            .setView(form)
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Enregistrer") { _, _ ->
                val name = nameInput.text.toString().trim()
                val phone = phoneInput.text.toString().trim()

                if (name.isNotEmpty() && phone.isNotEmpty()) {
                    saveContact(name, phone)
                    refreshContacts()
                    Toast.makeText(this, "Contact ajouté avec succès", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Veuillez renseigner le nom et le numéro", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    refreshContacts()
    setContentView(root)
      }
      private fun openCalls() {
    currentScreen = "calls"

    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(18), dp(18), dp(18), dp(18))
        setBackgroundColor(page)
    }

    val header = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    val back = TextView(this).apply {
        text = "‹"
        contentDescription = "Retour à l'écran précédent"
        minWidth = dp(44)
        minHeight = dp(44)
        textSize = 36f
        gravity = Gravity.CENTER
        setTextColor(navy)
        setPadding(0, 0, dp(20), 0)
        setOnClickListener {
            onCreate(Bundle())
        }
    }

    val title = TextView(this).apply {
        text = "Historique des appels"
        contentDescription = "Écran Historique des appels"
        textSize = 22f
        setTextColor(navy)
        typeface = Typeface.DEFAULT_BOLD
    }

    header.addView(back)
    header.addView(title)
    root.addView(header)
    val callButton = TextView(this).apply {
    text = "📞 Passer un appel"
    textSize = 16f
    contentDescription = "Passer un appel"
    minWidth = dp(44)
    minHeight = dp(44)
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    setPadding(dp(12), dp(14), dp(12), dp(14))
    background = rounded(blue, 12)
}

root.addView(callButton)
callButton.setOnClickListener {
    val contacts = loadContacts()

    if (contacts.length() == 0) {
        Toast.makeText(this, "Aucun contact disponible", Toast.LENGTH_SHORT).show()
    } else {
        val names = Array(contacts.length()) { i ->
            val contact = contacts.getJSONObject(i)
            "${contact.getString("name")} - ${contact.getString("phone")}"
        }

        AlertDialog.Builder(this)
            .setTitle("Choisir un contact")
           .setItems(names) { _, which ->
    val contact = contacts.getJSONObject(which)
    val name = contact.getString("name")
    val phone = contact.getString("phone")

    saveCall(name, phone)

    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
    startActivity(dial)
           }
            .setNegativeButton("Annuler", null)
            .show()
    }
}
callButton.setOnKeyListener { _, keyCode, event ->
    val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
        keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == android.view.KeyEvent.KEYCODE_SPACE
    if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
        callButton.performClick()
        true
    } else {
        false
    }
}

    val calls = loadCalls()
val callsCount = TextView(this).apply {
    text = if (calls.length() == 1) {
    "📋 1 appel enregistré"
} else {
"📋 ${calls.length()} appels enregistrés"
    }
    contentDescription = "Nombre d'appels enregistrés : ${calls.length()}"
    accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    textSize = 15f
    setTypeface(null, android.graphics.Typeface.BOLD)
    setTextColor(muted)
    gravity = Gravity.CENTER
    setPadding(dp(8), dp(16), dp(8), dp(16))
}

root.addView(callsCount)
val separator = View(this).apply {
    setBackgroundColor(Color.parseColor("#DDE3EA"))
}

root.addView(
    separator,
    LinearLayout.LayoutParams(-1, dp(2))
)
val callsScroll = ScrollView(this).apply {
    contentDescription = "Historique des appels. Faites défiler pour parcourir les appels enregistrés"
    isFocusable = true
}
val callsContainer = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
}
callsScroll.addView(callsContainer)
root.addView(callsScroll, LinearLayout.LayoutParams(-1, 0, 1f))
if (calls.length() == 0) {
    val empty = TextView(this).apply {
        text = "📭 Aucun appel pour le moment\n\nVos appels apparaîtront ici."
        contentDescription = "Aucun appel enregistré. Vos appels apparaîtront ici."
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        textSize = 16f
        gravity = Gravity.CENTER
        setLineSpacing(dp(6).toFloat(), 1f)
        setPadding(dp(24), dp(24), dp(24), dp(24))
        setTextColor(muted)
    }

    callsContainer.addView(empty, LinearLayout.LayoutParams(-1, -1))
} else {
    for (i in 0 until calls.length()) {
        val call = calls.getJSONObject(i)
        val name = call.getString("name")
        val phone = call.getString("phone")
        val date = java.text.SimpleDateFormat(
            "dd/MM/yyyy à HH:mm",
            java.util.Locale.getDefault()
        ).format(java.util.Date(call.getLong("date")))

        val item = TextView(this).apply {
            text = "📞 $name\n\n$phone\n\n🕒 $date\n\n👆 Touchez pour rappeler"
            contentDescription = "Appel de $name, numéro $phone, $date. Toucher pour rappeler ou maintenir appuyé pour afficher les options"
            minHeight = dp(72)
            isFocusable = true
            isClickable = true
            isLongClickable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            textSize = 17f
            setLineSpacing(dp(3).toFloat(), 1f)
setTextColor(navy)
setPadding(dp(20), dp(22), dp(20), dp(22))
background = rounded(Color.WHITE, 20)
elevation = dp(4).toFloat()
        }
        item.setOnClickListener {
    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
    startActivity(dial)
        }
        item.setOnKeyListener { _, keyCode, event ->
            val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_SPACE
            val contextMenuKey = keyCode == android.view.KeyEvent.KEYCODE_MENU ||
                (keyCode == android.view.KeyEvent.KEYCODE_F10 && event.isShiftPressed)

            if (event.action == android.view.KeyEvent.ACTION_UP && activationKey) {
                item.performClick()
                true
            } else if (event.action == android.view.KeyEvent.ACTION_UP && contextMenuKey) {
                item.performLongClick()
                true
            } else {
                activationKey || contextMenuKey
            }
        }
        item.setOnLongClickListener {
    AlertDialog.Builder(this)
        .setTitle("Appel de $name")
        .setItems(arrayOf("📞 Rappeler", "🗑️ Supprimer")) { _, choice ->
            if (choice == 0) {
                val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                startActivity(dial)
            } else {
                AlertDialog.Builder(this)
                    .setTitle("Supprimer cet appel ?")
                    .setMessage("L'appel de $name sera supprimé de l'historique.")
                    .setNegativeButton("Annuler", null)
                    .setPositiveButton("Supprimer") { _, _ ->
                        calls.remove(i)
                        getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
                            .edit()
                            .putString("calls", calls.toString())
                            .apply()

                        openCalls()
                    }
                    .show()
            }
        }
        .setNegativeButton("Annuler", null)
        .show()
    true
        }

        callsContainer.addView(
    item,
            LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(14)
            }
        )
    }
}
val clearButton = TextView(this).apply {
    text = "🗑️ Effacer l'historique"
    contentDescription = "Effacer tout l'historique des appels"
    textSize = 15f
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    minWidth = dp(44)
    minHeight = dp(44)
    isEnabled = calls.length() > 0
    alpha = if (isEnabled) 1f else 0.45f
    setPadding(dp(12), dp(14), dp(12), dp(14))
    background = rounded(Color.RED, 12)
}

root.addView(clearButton)

clearButton.setOnClickListener {
    AlertDialog.Builder(this)
        .setTitle("Effacer l'historique")
        .setMessage("Voulez-vous vraiment supprimer tous les appels enregistrés ?")
        .setNegativeButton("Annuler", null)
        .setPositiveButton("Supprimer") { _, _ ->
            getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
                .edit()
                .putString("calls", "[]")
                .apply()

            openCalls()
        }
        .show()
}
    setContentView(root)
      }
      private fun openProfile() {
    currentScreen = "profile"

    val root = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(20), dp(20), dp(20))
        setBackgroundColor(page)
    }

    val title = TextView(this).apply {
        text = "Mon profil"
        contentDescription = "Titre de la page : Mon profil"
        textSize = 26f
        setTextColor(navy)
        typeface = Typeface.DEFAULT_BOLD
    }
val profilePhoto = ImageView(this).apply {
    setImageResource(android.R.drawable.ic_menu_camera)
    contentDescription = "Photo de profil. Appuyer pour choisir une nouvelle photo"
    isFocusable = true
    isClickable = true
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    scaleType = ImageView.ScaleType.CENTER_CROP
    background = circle(blue)
    setPadding(dp(20), dp(20), dp(20), dp(20))
}
val savedPhoto = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
    .getString("profile_photo", null)

if (!savedPhoto.isNullOrEmpty()) {
    try { profilePhoto.setImageURI(Uri.parse(savedPhoto)) } catch (_: Exception) { }
}
val signedInUid = FirebaseAuth.getInstance().currentUser?.uid
if (savedPhoto.isNullOrEmpty() && signedInUid != null) {
    FirebaseFirestore.getInstance().collection("publicProfiles").document(signedInUid).get()
        .addOnSuccessListener { document ->
            val encoded = document.getString("photoBase64")
            if (!encoded.isNullOrBlank()) {
                try {
                    val bytes = Base64.decode(encoded, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bitmap != null) profilePhoto.setImageBitmap(bitmap)
                } catch (_: Exception) { }
            }
        }
}
profilePhoto.setOnClickListener {
    val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
        addCategory(Intent.CATEGORY_OPENABLE)
        type = "image/*"
    }
    startActivityForResult(intent, 200)
}
profilePhoto.setOnKeyListener { _, keyCode, event ->
    val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
        keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
        keyCode == android.view.KeyEvent.KEYCODE_SPACE
    if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
        profilePhoto.performClick()
        true
    } else {
        activationKey
    }
}
          val name = EditText(this).apply {
    id = View.generateViewId()
    contentDescription = "Champ de saisie du nom complet"
    setText(
        getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
            .getString("profile_name", "Utilisateur HASTA")
    )
    textSize = 20f
    setTextColor(navy)
    gravity = Gravity.CENTER
    hint = "Ton nom"
    isSingleLine = true
}
          val phone = EditText(this).apply {
    id = View.generateViewId()
    contentDescription = "Champ de saisie du numéro de téléphone facultatif"
    setText(
        getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
            .getString("profile_phone", "")
    )
    textSize = 18f
    setTextColor(navy)
    gravity = Gravity.CENTER
    hint = "Ton numéro de téléphone"
    isSingleLine = true
    inputType = android.text.InputType.TYPE_CLASS_PHONE
          }
    val info = TextView(this).apply {
        text = "Bienvenue sur HASTA CHAT"
        textSize = 15f
        setTextColor(muted)
        gravity = Gravity.CENTER
    }

    root.addView(title)
    root.addView(
    profilePhoto,
    LinearLayout.LayoutParams(dp(120), dp(120)).apply {
        gravity = Gravity.CENTER
        topMargin = dp(25)
        bottomMargin = dp(20)
    }
)
    val photoCaption = TextView(this).apply {
    text = "Appuie sur la photo pour la modifier"
    textSize = 13f
    setTextColor(muted)
    gravity = Gravity.CENTER
}
root.addView(photoCaption, LinearLayout.LayoutParams(-1, -2).apply {
    bottomMargin = dp(18)
})
    val nameLabel = TextView(this).apply {
    text = "Nom complet"
    labelFor = name.id
    textSize = 14f
    setTextColor(muted)
}
root.addView(nameLabel)
name.background = rounded(Color.WHITE, 12)
name.setPadding(dp(12), 0, dp(12), 0)
    root.addView(name, LinearLayout.LayoutParams(
    LinearLayout.LayoutParams.MATCH_PARENT,
    dp(50)
).apply {
    bottomMargin = dp(15)
})
    val phoneLabel = TextView(this).apply {
    text = "Numéro de téléphone (facultatif)"
    labelFor = phone.id
    textSize = 14f
    setTextColor(muted)
}
root.addView(phoneLabel)
phone.background = rounded(Color.WHITE, 12)
phone.setPadding(dp(12), 0, dp(12), 0)
    root.addView(phone, LinearLayout.LayoutParams(
    LinearLayout.LayoutParams.MATCH_PARENT,
    dp(50)
).apply {
    bottomMargin = dp(20)
})

    val profileStatus = TextView(this).apply {
        textSize = 13f
        gravity = Gravity.CENTER
        contentDescription = "État de complétion du profil"
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        setPadding(dp(10), dp(8), dp(10), dp(8))
    }
    val updateProfileStatus = {
        val hasName = name.text.toString().trim().isNotEmpty()
        val hasPhone = phone.text.toString().trim().isNotEmpty()
        when {
            !hasName -> {
                profileStatus.text = "⚠️ Ajoute ton nom pour compléter ton profil"
                profileStatus.setTextColor(Color.rgb(190, 105, 25))
            }
            !hasPhone -> {
                profileStatus.text = "✓ Profil prêt — numéro facultatif"
                profileStatus.setTextColor(Color.rgb(35, 150, 85))
            }
            else -> {
                profileStatus.text = "✓ Ton profil est complet"
                profileStatus.setTextColor(Color.rgb(35, 150, 85))
            }
        }
    }
    val profileStatusWatcher = object : android.text.TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
            updateProfileStatus()
        }
        override fun afterTextChanged(s: android.text.Editable?) {}
    }
    name.addTextChangedListener(profileStatusWatcher)
    phone.addTextChangedListener(profileStatusWatcher)
    root.addView(profileStatus, LinearLayout.LayoutParams(-1, -2).apply {
        bottomMargin = dp(12)
    })
    updateProfileStatus()
val saveName = TextView(this).apply {
    elevation = dp(4).toFloat()
    text = "Enregistrer mes informations"
    contentDescription = "Enregistrer le nom et le numéro de téléphone du profil"
    isFocusable = true
    isClickable = true
    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    minHeight = dp(44)
    textSize = 16f
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    setPadding(dp(15), dp(12), dp(15), dp(12))
    background = rounded(blue, 18)
    setOnClickListener {
        val profileName = name.text.toString().trim()
        val profilePhone = phone.text.toString().trim()

        if (profileName.isEmpty()) {
            name.error = "Veuillez saisir votre nom"
            name.requestFocus()
            Toast.makeText(this@MainActivity, "Le nom est obligatoire", Toast.LENGTH_SHORT).show()
            return@setOnClickListener
        }

        val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("profile_name", profileName)
            .putString("profile_phone", profilePhone)
            .apply()

        Toast.makeText(this@MainActivity, "Profil enregistré avec succès !", Toast.LENGTH_SHORT).show()
    }
    setOnKeyListener { _, keyCode, event ->
        val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
            keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == android.view.KeyEvent.KEYCODE_SPACE
        if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
            performClick()
            true
        } else {
            activationKey
        }
    }
}

root.addView(saveName, LinearLayout.LayoutParams(
    LinearLayout.LayoutParams.MATCH_PARENT,
    dp(55)
).apply {
    gravity = Gravity.CENTER
    topMargin = dp(10)
})

    val profileStorageInfo = TextView(this).apply {
        text = "🔒 Tes informations de profil sont enregistrées sur cet appareil."
        textSize = 12f
        gravity = Gravity.CENTER
        setTextColor(muted)
        setPadding(dp(12), dp(10), dp(12), dp(10))
    }
    root.addView(profileStorageInfo, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply {
        bottomMargin = dp(8)
    })

    val resetProfileChanges = TextView(this).apply {
        text = "Annuler les modifications"
        contentDescription = "Annuler les modifications du profil et restaurer les informations enregistrées"
        isFocusable = true
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        textSize = 14f
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setTextColor(muted)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        setOnClickListener {
            val prefs = getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
            name.setText(prefs.getString("profile_name", "Utilisateur HASTA"))
            phone.setText(prefs.getString("profile_phone", ""))
            name.error = null
            updateProfileStatus()
            Toast.makeText(this@MainActivity, "Modifications annulées", Toast.LENGTH_SHORT).show()
        }
        setOnKeyListener { _, keyCode, event ->
            val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_SPACE
            if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
                performClick()
                true
            } else {
                activationKey
            }
        }
    }
    root.addView(resetProfileChanges, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        dp(44)
    ).apply {
        bottomMargin = dp(8)
    })

    val changePhoto = TextView(this).apply {
    text = "Changer ma photo"
    contentDescription = "Changer la photo de profil"
        isFocusable = true
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    textSize = 15f
    gravity = Gravity.CENTER
    minHeight = dp(44)
    setTextColor(blue)
    setPadding(dp(12), dp(12), dp(12), dp(12))

    setOnClickListener {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        startActivityForResult(intent, 200)
    }
    setOnKeyListener { _, keyCode, event ->
        val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
            keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
            keyCode == android.view.KeyEvent.KEYCODE_SPACE
        if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
            performClick()
            true
        } else {
            false
        }
    }
}

root.addView(changePhoto)

    val removePhoto = TextView(this).apply {
        text = "Supprimer ma photo"
        contentDescription = "Supprimer la photo de profil"
        isFocusable = true
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        textSize = 14f
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setTextColor(Color.rgb(210, 55, 65))
        setPadding(dp(12), dp(10), dp(12), dp(10))
        setOnClickListener {
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Supprimer la photo ?")
                .setMessage("Ta photo de profil sera remplacée par l'icône par défaut.")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Supprimer") { _, _ ->
                    getSharedPreferences("hasta_chat", Context.MODE_PRIVATE)
                        .edit()
                        .remove("profile_photo")
                        .apply()
                    removePublishedProfilePhoto()
                    Toast.makeText(this@MainActivity, "Photo de profil supprimée", Toast.LENGTH_SHORT).show()
                    openProfile()
                }
                .show()
        }
        setOnKeyListener { _, keyCode, event ->
            val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_SPACE
            if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
                performClick()
                true
            } else {
                false
            }
        }
    }
    root.addView(removePhoto)

    val shareProfile = TextView(this).apply {
        text = "Partager mon profil"
        contentDescription = "Partager mon nom et mon numéro de téléphone"
        isFocusable = true
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        textSize = 15f
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setTextColor(Color.WHITE)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = rounded(navy, 16)
        setOnClickListener {
            val profileName = name.text.toString().trim()
            val profilePhone = phone.text.toString().trim()
            if (profileName.isEmpty()) {
                name.error = "Veuillez saisir votre nom"
                name.requestFocus()
                Toast.makeText(this@MainActivity, "Ajoute ton nom avant de partager ton profil", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val profileDetails = buildString {
                append("Mon profil HASTA CHAT\\n")
                append("Nom : $profileName")
                if (profilePhone.isNotEmpty()) {
                    append("\\nTéléphone : $profilePhone")
                }
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, profileDetails)
            }
            startActivity(Intent.createChooser(shareIntent, "Partager mon profil"))
        }
        setOnKeyListener { _, keyCode, event ->
            val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_SPACE
            if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
                performClick()
                true
            } else {
                false
            }
        }
    }
    root.addView(shareProfile, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        dp(52)
    ).apply {
        topMargin = dp(12)
        bottomMargin = dp(12)
    })

    val copyPhone = TextView(this).apply {
        text = "Copier mon numéro"
        contentDescription = "Copier le numéro de téléphone du profil"
        isFocusable = true
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        textSize = 15f
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setTextColor(blue)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = rounded(Color.WHITE, 14)
        setOnClickListener {
            val profilePhone = phone.text.toString().trim()
            if (profilePhone.isEmpty()) {
                Toast.makeText(this@MainActivity, "Ajoute d'abord ton numéro de téléphone", Toast.LENGTH_SHORT).show()
            } else {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Mon numéro HASTA CHAT", profilePhone))
                Toast.makeText(this@MainActivity, "Numéro copié", Toast.LENGTH_SHORT).show()
            }
        }
        setOnKeyListener { _, keyCode, event ->
            val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_SPACE
            if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
                performClick()
                true
            } else {
                false
            }
        }
    }
    root.addView(copyPhone, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        dp(50)
    ).apply {
        bottomMargin = dp(12)
    })

    val copyProfileName = TextView(this).apply {
        text = "Copier mon nom"
        contentDescription = "Copier le nom du profil"
        isFocusable = true
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        textSize = 15f
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setTextColor(blue)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = rounded(Color.WHITE, 14)
        setOnClickListener {
            val profileName = name.text.toString().trim()
            if (profileName.isEmpty()) {
                Toast.makeText(this@MainActivity, "Ajoute d'abord ton nom", Toast.LENGTH_SHORT).show()
            } else {
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Mon nom HASTA CHAT", profileName))
                Toast.makeText(this@MainActivity, "Nom copié", Toast.LENGTH_SHORT).show()
            }
        }
        setOnKeyListener { _, keyCode, event ->
            val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_SPACE
            if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
                performClick()
                true
            } else {
                false
            }
        }
    }
    root.addView(copyProfileName, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        dp(50)
    ).apply {
        bottomMargin = dp(12)
    })

    val copyProfileDetails = TextView(this).apply {
        text = "Copier mes coordonnées"
        contentDescription = "Copier le nom et le numéro de téléphone du profil"
        isFocusable = true
        isClickable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        textSize = 15f
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setTextColor(blue)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        background = rounded(Color.WHITE, 14)
        setOnClickListener {
            val profileName = name.text.toString().trim()
            val profilePhone = phone.text.toString().trim()
            if (profileName.isEmpty()) {
                Toast.makeText(this@MainActivity, "Ajoute d'abord ton nom", Toast.LENGTH_SHORT).show()
            } else {
                val details = buildString {
                    append("Nom : $profileName")
                    if (profilePhone.isNotEmpty()) append("\\nTéléphone : $profilePhone")
                }
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Mes coordonnées HASTA CHAT", details))
                Toast.makeText(this@MainActivity, "Coordonnées copiées", Toast.LENGTH_SHORT).show()
            }
        }
        setOnKeyListener { _, keyCode, event ->
            val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_SPACE
            if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
                performClick()
                true
            } else {
                false
            }
        }
    }
    root.addView(copyProfileDetails, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        dp(50)
    ).apply {
        bottomMargin = dp(12)
    })

    root.addView(info)

    setContentView(root)
      }
    private fun addNav(
        parent: LinearLayout,
        label: String,
        selected: Boolean,
        unreadCount: Int = 0
    ) {
        parent.clipChildren = false
        parent.clipToPadding = false

        val item = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = if (selected) rounded(Color.rgb(235, 243, 255), 12) else null
            elevation = if (selected) dp(2).toFloat() else 0f
            minimumWidth = dp(48)
            minimumHeight = dp(48)
            contentDescription = buildString {
                append(if (selected) "Onglet $label, sélectionné" else "Ouvrir l’onglet $label")
                if (label == "Messages" && unreadCount > 0) {
                    val unreadLabel = if (unreadCount == 1) "message non lu" else "messages non lus"
                    append(", $unreadCount $unreadLabel")
                }
                append(if (selected) ". Déjà affiché." else ". Appuyez deux fois pour ouvrir.")
            }
            isSelected = selected
            stateDescription = if (selected) "Onglet actuellement affiché" else "Onglet non sélectionné"
            tooltipText = if (selected) "$label (déjà ouvert)" else "Afficher $label"
            isFocusable = true
            isFocusableInTouchMode = true
            isClickable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            setPadding(dp(4), dp(2), dp(4), dp(2))
        }

        val symbolRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        val symbol = TextView(this).apply {
            text = when (label) {
                "Messages" -> "●"
                "Discussions" -> "▤"
                "Contacts" -> "◉"
                "Appels" -> "☎"
                else -> "○"
            }
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(if (selected) blue else muted)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        symbolRow.addView(symbol)

        if (unreadCount > 0) {
            val unreadBadge = TextView(this).apply {
                text = if (unreadCount > 99) "99+" else unreadCount.toString()
                textSize = 9f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                setTypeface(null, Typeface.BOLD)
                setPadding(dp(5), dp(2), dp(5), dp(2))
                minWidth = dp(18)
                minHeight = dp(18)
                background = rounded(Color.rgb(230, 55, 75), 20)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val badgeParams = LinearLayout.LayoutParams(-2, -2).apply {
                leftMargin = dp(3)
            }
            symbolRow.addView(unreadBadge, badgeParams)
        }

        val title = TextView(this).apply {
            text = label
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(if (selected) blue else muted)
            if (selected) setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(3), 0, 0)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }

        item.addView(symbolRow)
        item.addView(title)
        if (selected) {
            val selectedIndicator = View(this).apply {
                background = rounded(blue, 20)
                alpha = 0.9f
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            selectedIndicator.alpha = 0f
            selectedIndicator.scaleX = 0.75f
            selectedIndicator.scaleY = 0.7f
            selectedIndicator.translationY = dp(4).toFloat()
            item.addView(selectedIndicator, LinearLayout.LayoutParams(dp(22), dp(4)).apply {
                topMargin = dp(4)
                gravity = Gravity.CENTER_HORIZONTAL
            })
            selectedIndicator.animate()
                .alpha(0.9f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(180)
                .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
                .start()
        }
        item.setOnClickListener {
            if (selected) {
                item.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                item.announceForAccessibility("Vous êtes déjà dans l’onglet $label")
            } else {
                when (label) {
                    "Messages" -> onCreate(Bundle())
                    "Discussions" -> startActivity(Intent(this@MainActivity, DiscussionsActivity::class.java))
                    "Contacts" -> startActivity(Intent(this@MainActivity, DirectoryActivity::class.java))
                    "Appels" -> openCalls()
                    "Profil" -> openProfile()
                }
            }
        }
        item.setOnKeyListener { _, keyCode, event ->
            val activationKey = keyCode == android.view.KeyEvent.KEYCODE_ENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_DPAD_CENTER ||
                keyCode == android.view.KeyEvent.KEYCODE_SPACE
            val directionKey = keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT ||
                keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
            val jumpKey = keyCode == android.view.KeyEvent.KEYCODE_MOVE_HOME ||
                keyCode == android.view.KeyEvent.KEYCODE_MOVE_END
            if (directionKey && event.action == android.view.KeyEvent.ACTION_DOWN) {
                val currentIndex = parent.indexOfChild(item)
                val direction = if (keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) 1 else -1
                val nextIndex = (currentIndex + direction + parent.childCount) % parent.childCount
                if (nextIndex != currentIndex) {
                    item.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    parent.getChildAt(nextIndex).requestFocus()
                }
                true
            } else if (jumpKey && event.action == android.view.KeyEvent.ACTION_DOWN) {
                val targetIndex = if (keyCode == android.view.KeyEvent.KEYCODE_MOVE_HOME) 0 else parent.childCount - 1
                if (targetIndex != parent.indexOfChild(item)) {
                    item.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    parent.getChildAt(targetIndex).requestFocus()
                }
                true
            } else if (activationKey && event.action == android.view.KeyEvent.ACTION_UP) {
                item.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                item.performClick()
                true
            } else {
                activationKey || directionKey || jumpKey
            }
        }
        item.setOnFocusChangeListener { view, hasFocus ->
            view.background = when {
                hasFocus -> rounded(Color.rgb(225, 239, 255), 12)
                selected -> rounded(Color.rgb(235, 243, 255), 12)
                else -> null
            }
            symbol.setTextColor(if (hasFocus || selected) blue else muted)
            title.setTextColor(if (hasFocus || selected) blue else muted)
            title.setTypeface(null, if (hasFocus || selected) Typeface.BOLD else Typeface.NORMAL)
            view.alpha = if (hasFocus) 1f else if (selected) 1f else 0.82f
        }
        item.setOnTouchListener { view, event ->
            when (event.action) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    view.background = rounded(Color.rgb(210, 230, 255), 12)
                    view.animate().cancel()
                    view.animate()
                        .scaleX(0.96f)
                        .scaleY(0.96f)
                        .setDuration(80)
                        .start()
                }
                android.view.MotionEvent.ACTION_UP,
                android.view.MotionEvent.ACTION_CANCEL -> {
                    view.animate().cancel()
                    view.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(100)
                        .start()
                    view.background = when {
                        view.hasFocus() -> rounded(Color.rgb(225, 239, 255), 12)
                        selected -> rounded(Color.rgb(235, 243, 255), 12)
                        else -> null
                    }
                }
            }
            false
        }
        parent.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
    }
    @Deprecated("Deprecated in Java")
override fun onBackPressed() {
    if (currentScreen != "home") {
        onCreate(Bundle())
    } else {
        AlertDialog.Builder(this)
            .setTitle("Quitter HASTA CHAT ?")
            .setMessage("Voulez-vous vraiment fermer l'application ?")
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Quitter") { _, _ ->
                finish()
            }
            .show()
    }
}

    private fun rounded(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
        }
    }

    private fun circle(color: Int): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }
}
