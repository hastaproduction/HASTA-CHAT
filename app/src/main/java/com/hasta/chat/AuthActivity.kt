package com.hasta.chat

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

class AuthActivity : Activity() {
    private val auth by lazy { FirebaseAuth.getInstance() }
    private val db by lazy { FirebaseFirestore.getInstance() }

    private lateinit var nameInput: EditText
    private lateinit var emailInput: EditText
    private lateinit var passwordInput: EditText
    private lateinit var submitButton: Button
    private lateinit var switchButton: TextView
    private lateinit var forgotButton: TextView
    private var isRegisterMode = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (auth.currentUser != null) {
            syncExistingAccount()
            return
        }

        buildScreen()
        updateMode()
    }

    private fun buildScreen() {
        window.statusBarColor = Color.rgb(20, 35, 65)
        window.navigationBarColor = Color.WHITE
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR

        val navy = Color.rgb(20, 35, 65)
        val blue = Color.rgb(35, 105, 220)
        val muted = Color.rgb(110, 122, 140)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(28), dp(24), dp(24))
            setBackgroundColor(Color.rgb(246, 248, 252))
        }

        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val brand = TextView(this).apply {
            text = "HASTA CHAT"
            textSize = 29f
            setTextColor(navy)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        content.addView(brand, matchWrap())

        val subtitle = TextView(this).apply {
            text = "Restez proches, où que vous soyez."
            textSize = 14f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(28))
        }
        content.addView(subtitle, matchWrap())

        val title = TextView(this).apply {
            text = "Créer votre compte"
            textSize = 22f
            setTextColor(navy)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(20))
        }
        content.addView(title, matchWrap())

        nameInput = createInput("Nom et prénom")
        content.addView(nameInput, inputParams())

        emailInput = createInput("Adresse e-mail").apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        content.addView(emailInput, inputParams())

        passwordInput = createInput("Mot de passe").apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        content.addView(passwordInput, inputParams())

        submitButton = Button(this).apply {
            text = "Créer mon compte"
            isAllCaps = false
            textSize = 16f
            setTextColor(Color.WHITE)
            setBackgroundColor(blue)
            setOnClickListener { submit() }
        }
        content.addView(submitButton, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ).apply { topMargin = dp(8) })

        forgotButton = TextView(this).apply {
            text = "Mot de passe oublié ?"
            textSize = 14f
            setTextColor(blue)
            gravity = Gravity.CENTER
            setPadding(0, dp(18), 0, dp(8))
            setOnClickListener { resetPassword() }
        }
        content.addView(forgotButton, matchWrap())

        switchButton = TextView(this).apply {
            textSize = 14f
            setTextColor(navy)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(16), dp(8), dp(12))
            setOnClickListener {
                isRegisterMode = !isRegisterMode
                updateMode()
            }
        }
        content.addView(switchButton, matchWrap())

        val footer = TextView(this).apply {
            text = "HASTA PRODUCTION"
            textSize = 11f
            setTextColor(muted)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, 0)
        }
        content.addView(footer, matchWrap())

        scroll.addView(content)
        page.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(page)
    }

    private fun updateMode() {
        if (!::nameInput.isInitialized) return
        nameInput.visibility = if (isRegisterMode) View.VISIBLE else View.GONE
        forgotButton.visibility = if (isRegisterMode) View.GONE else View.VISIBLE
        submitButton.text = if (isRegisterMode) "Créer mon compte" else "Se connecter"
        switchButton.text = if (isRegisterMode) {
            "Déjà un compte ? Se connecter"
        } else {
            "Pas encore de compte ? Créer un compte"
        }
    }

    private fun submit() {
        val name = nameInput.text.toString().trim()
        val email = emailInput.text.toString().trim()
        val password = passwordInput.text.toString()

        if (isRegisterMode && name.isBlank()) {
            nameInput.error = "Saisissez votre nom"
            nameInput.requestFocus()
            return
        }
        if (email.isBlank()) {
            emailInput.error = "Saisissez votre adresse e-mail"
            emailInput.requestFocus()
            return
        }
        if (password.length < 6) {
            passwordInput.error = "Le mot de passe doit contenir au moins 6 caractères"
            passwordInput.requestFocus()
            return
        }

        submitButton.isEnabled = false
        val task = if (isRegisterMode) {
            auth.createUserWithEmailAndPassword(email, password)
        } else {
            auth.signInWithEmailAndPassword(email, password)
        }

        task.addOnCompleteListener { result ->
            if (!result.isSuccessful) {
                submitButton.isEnabled = true
                val message = result.exception?.localizedMessage ?: "Une erreur est survenue."
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                return@addOnCompleteListener
            }

            val user = auth.currentUser
            if (user == null) {
                submitButton.isEnabled = true
                Toast.makeText(this, "Compte introuvable après authentification.", Toast.LENGTH_LONG).show()
                return@addOnCompleteListener
            }

            if (isRegisterMode) {
                saveUserProfile(user, name, email, true)
            } else {
                db.collection("users").document(user.uid).get()
                    .addOnSuccessListener { document ->
                        val savedName = document.getString("name")
                            ?: user.displayName
                            ?: user.email?.substringBefore("@")
                            ?: "Utilisateur"
                        saveUserProfile(user, savedName, email, false)
                    }
                    .addOnFailureListener {
                        val fallbackName = user.displayName
                            ?: user.email?.substringBefore("@")
                            ?: "Utilisateur"
                        saveUserProfile(user, fallbackName, email, false)
                    }
            }
        }
    }

    private fun syncExistingAccount() {
        val user = auth.currentUser ?: return
        db.collection("users").document(user.uid).get()
            .addOnSuccessListener { document ->
                val name = document.getString("name")
                    ?: user.displayName
                    ?: user.email?.substringBefore("@")
                    ?: "Utilisateur"
                val publicProfile = hashMapOf<String, Any>(
                    "uid" to user.uid,
                    "name" to name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("publicProfiles").document(user.uid)
                    .set(publicProfile, com.google.firebase.firestore.SetOptions.merge())
                    .addOnCompleteListener { openChat() }
            }
            .addOnFailureListener { openChat() }
    }

    private fun saveUserProfile(
        user: com.google.firebase.auth.FirebaseUser,
        profileName: String,
        email: String,
        isNew: Boolean
    ) {
        val profile = hashMapOf<String, Any>(
            "uid" to user.uid,
            "name" to profileName,
            "email" to (user.email ?: email),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isNew) profile["createdAt"] = FieldValue.serverTimestamp()

        db.collection("users").document(user.uid)
            .set(profile, com.google.firebase.firestore.SetOptions.merge())
            .addOnSuccessListener {
                val publicProfile = hashMapOf<String, Any>(
                    "uid" to user.uid,
                    "name" to profileName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("publicProfiles").document(user.uid)
                    .set(publicProfile, com.google.firebase.firestore.SetOptions.merge())
                    .addOnSuccessListener { openChat() }
                    .addOnFailureListener { error ->
                        submitButton.isEnabled = true
                        Toast.makeText(
                            this,
                            "Profil privé enregistré, mais annuaire indisponible : ${error.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .addOnFailureListener { error ->
                submitButton.isEnabled = true
                Toast.makeText(
                    this,
                    "Connexion réussie, mais le profil n'a pas pu être enregistré : ${error.localizedMessage}",
                    Toast.LENGTH_LONG
                ).show()
            }
    }

    private fun resetPassword() {
        val email = emailInput.text.toString().trim()
        if (email.isBlank()) {
            emailInput.error = "Saisissez votre adresse e-mail"
            emailInput.requestFocus()
            return
        }
        auth.sendPasswordResetEmail(email)
            .addOnSuccessListener {
                Toast.makeText(this, "E-mail de réinitialisation envoyé.", Toast.LENGTH_LONG).show()
            }
            .addOnFailureListener { error ->
                Toast.makeText(this, error.localizedMessage ?: "Impossible d'envoyer l'e-mail.", Toast.LENGTH_LONG).show()
            }
    }

    private fun openChat() {
        startActivity(Intent(this, DiscussionsActivity::class.java))
        finish()
    }

    private fun createInput(hintText: String): EditText {
        return EditText(this).apply {
            hint = hintText
            textSize = 15f
            setSingleLine(true)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setTextColor(Color.rgb(20, 35, 65))
            setHintTextColor(Color.rgb(125, 137, 155))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), Color.rgb(225, 230, 238))
            }
        }
    }

    private fun inputParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
    ).apply { bottomMargin = dp(12) }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
