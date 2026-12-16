package com.nm.tugasku

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.animation.OvershootInterpolator
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessaging

class LoginActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth
    private var shouldGoToMain = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)

        // Animasi keluar: logo berputar 360° sambil membesar (efek overshoot)
        splashScreen.setOnExitAnimationListener { splashView ->
            val icon = splashView.iconView
            icon.rotation = 0f
            icon.scaleX = 0.1f
            icon.scaleY = 0.1f

            icon.animate()
                .rotation(360f)          // ubah ke 720f untuk 2x putaran
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(1500L)
                .setInterpolator(OvershootInterpolator(2.0f))
                .withEndAction {
                    splashView.remove()
                    // User yang sudah login baru pindah setelah animasi selesai
                    if (shouldGoToMain) navigateToMain()
                }
                .start()
        }

        enableEdgeToEdge()
        setContentView(R.layout.activity_login)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        requestNotificationPermission()
        fetchFCMToken()

        auth = FirebaseAuth.getInstance()

        if (auth.currentUser != null) {
            // Tunggu animasi splash selesai dulu; cadangan jika animasi tidak terpanggil
            shouldGoToMain = true
            window.decorView.postDelayed({ if (!isFinishing) navigateToMain() }, 2500L)
            return
        }

        val etEmail = findViewById<TextInputEditText>(R.id.etEmail)
        val etPassword = findViewById<TextInputEditText>(R.id.etPassword)
        val btnLogin = findViewById<Button>(R.id.btnLogin)
        val progressBar = findViewById<ProgressBar>(R.id.progressBar)
        val tvRegisterLink = findViewById<TextView>(R.id.tvRegisterLink)
        val tvForgotPassword = findViewById<TextView>(R.id.tvForgotPassword)

        tvForgotPassword.setOnClickListener {
            val email = etEmail.text.toString().trim()
            if (email.isEmpty()) {
                etEmail.error = "Masukkan email akun Anda untuk me-reset password"
                Toast.makeText(this, "Silakan isi email Anda terlebih dahulu!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            progressBar.visibility = View.VISIBLE
            auth.sendPasswordResetEmail(email)
                .addOnCompleteListener { task ->
                    progressBar.visibility = View.GONE
                    if (task.isSuccessful) {
                        AlertDialog.Builder(this)
                            .setTitle("Reset Password")
                            .setMessage("Tautan reset password telah dikirim ke email: $email\n\nSilakan periksa kotak masuk atau folder spam Anda.")
                            .setPositiveButton("OK", null)
                            .show()
                    } else {
                        Log.e("LoginActivity", "Gagal kirim email reset", task.exception)
                        Toast.makeText(
                            this,
                            "Gagal mengirim email reset: ${task.exception?.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
        }

        btnLogin.setOnClickListener {
            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString().trim()

            if (email.isEmpty()) {
                etEmail.error = "Email tidak boleh kosong"
                return@setOnClickListener
            }
            if (password.isEmpty()) {
                etPassword.error = "Password tidak boleh kosong"
                return@setOnClickListener
            }

            progressBar.visibility = View.VISIBLE
            btnLogin.isEnabled = false

            auth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener(this) { task ->
                    progressBar.visibility = View.GONE
                    btnLogin.isEnabled = true
                    if (task.isSuccessful) {
                        Toast.makeText(this, "Login berhasil!", Toast.LENGTH_SHORT).show()
                        navigateToMain()
                    } else {
                        Log.e("LoginActivity", "Login gagal", task.exception)
                        Toast.makeText(
                            this,
                            "Login gagal: ${task.exception?.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
        }

        tvRegisterLink.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    101
                )
            }
        }
    }

    private fun fetchFCMToken() {
        Log.i("FCMToken", "Mulai mengambil token FCM...")
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                Log.i("FCMToken", "=== FCM TOKEN SUCCESS ===")
                Log.i("FCMToken", token ?: "Token null")
                Log.i("FCMToken", "=========================")
            } else {
                Log.e("FCMToken", "=== FCM TOKEN FAILED ===", task.exception)
            }
        }
    }

    private fun navigateToMain() {
        if (isFinishing) return
        val intent = Intent(this, MainActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}