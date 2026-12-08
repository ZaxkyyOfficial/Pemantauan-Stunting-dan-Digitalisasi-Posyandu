package com.tumbuhsehat.posyandu.ui.login

import android.content.Intent
import android.os.Bundle
import android.view.View
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.snackbar.Snackbar
import com.tumbuhsehat.posyandu.R
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.databinding.ActivityLoginBinding
import com.tumbuhsehat.posyandu.ui.dashboard.DashboardActivity

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private val viewModel: LoginViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = SessionManager(this)
        if (session.isLoggedIn && !session.token.isNullOrBlank()) {
            navigateToDashboard()
            return
        }

        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupClickListeners()
        observeViewModel()
    }

    private fun setupClickListeners() {
        binding.btnLogin.setOnClickListener {
            val identifier = binding.etIdentifier.text.toString().trim()
            val password = binding.etPassword.text.toString().trim()
            viewModel.login(identifier, password)
        }

        binding.btnConfigHost.setOnClickListener {
            showHostConfigDialog()
        }
    }

    private fun showHostConfigDialog() {
        val session = SessionManager(this)
        val layout = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, pad / 2)
        }

        val etHost = com.google.android.material.textfield.TextInputEditText(this).apply {
            hint = "IP Host (misal: 192.168.100.199 / 10.0.2.2)"
            setText(session.serverHost)
        }
        val etPort = com.google.android.material.textfield.TextInputEditText(this).apply {
            hint = "Port Server (misal: 3000)"
            setText(session.serverPort)
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }

        layout.addView(etHost)
        layout.addView(etPort)

        com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("Pengaturan IP Host Server")
            .setMessage("Sesuaikan alamat IP komputer server Express:")
            .setView(layout)
            .setPositiveButton("Simpan") { _, _ ->
                val newHost = etHost.text.toString().trim()
                val newPort = etPort.text.toString().trim()
                if (newHost.isNotBlank()) {
                    session.serverHost = newHost
                    session.serverPort = if (newPort.isNotBlank()) newPort else "3000"
                    com.tumbuhsehat.posyandu.data.remote.RetrofitClient.updateBaseUrl(session.customBaseUrl)
                    Snackbar.make(binding.root, "Base URL aktif: ${session.customBaseUrl}", Snackbar.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun observeViewModel() {
        viewModel.isLoading.observe(this) { loading ->
            binding.btnLogin.isEnabled = !loading
            binding.progressLogin.visibility = if (loading) View.VISIBLE else View.GONE
            binding.btnLogin.text = if (loading) getString(R.string.btn_memverifikasi) else getString(R.string.btn_masuk)
        }

        viewModel.errorMessage.observe(this) { msg ->
            if (!msg.isNullOrEmpty()) {
                Snackbar.make(binding.root, msg, Snackbar.LENGTH_LONG).show()
            }
        }

        viewModel.loginSuccess.observe(this) { success ->
            if (success) {
                navigateToDashboard()
            }
        }
    }

    private fun navigateToDashboard() {
        val intent = Intent(this, DashboardActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}
