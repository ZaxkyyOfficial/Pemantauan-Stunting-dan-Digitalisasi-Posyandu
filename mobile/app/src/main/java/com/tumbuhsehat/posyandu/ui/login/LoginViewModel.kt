package com.tumbuhsehat.posyandu.ui.login

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.tumbuhsehat.posyandu.data.local.SessionManager
import com.tumbuhsehat.posyandu.data.repository.AuthRepository
import kotlinx.coroutines.launch

class LoginViewModel(application: Application) : AndroidViewModel(application) {

    private val authRepository = AuthRepository()
    private val sessionManager = SessionManager(application)

    private val _isLoading = MutableLiveData(false)
    val isLoading: LiveData<Boolean> = _isLoading

    private val _loginSuccess = MutableLiveData(false)
    val loginSuccess: LiveData<Boolean> = _loginSuccess

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    fun login(identifier: String, password: String) {
        if (identifier.isBlank()) {
            _errorMessage.value = "Email atau username wajib diisi."
            return
        }
        if (password.isBlank()) {
            _errorMessage.value = "Kata sandi wajib diisi."
            return
        }

        _isLoading.value = true
        _errorMessage.value = null

        viewModelScope.launch {
            val result = authRepository.login(identifier, password)

            if (result.isSuccess) {
                val body = result.getOrThrow()
                val dataMap = body["data"] as? Map<*, *>

                val token = (dataMap?.get("token") as? String)
                    ?: (body["token"] as? String)
                    ?: ""

                val penggunaMap = (dataMap?.get("pengguna") as? Map<*, *>)
                    ?: (dataMap?.get("kader") as? Map<*, *>)

                val posyanduMap = dataMap?.get("posyandu") as? Map<*, *>

                val kaderId = (penggunaMap?.get("id") as? Number)?.toInt() ?: 1
                val kaderEmail = (penggunaMap?.get("email") as? String) ?: identifier

                val defaultKaderNama = when {
                    kaderEmail.contains("mawar", ignoreCase = true) -> "Kader Mawar"
                    kaderEmail.contains("melati", ignoreCase = true) -> "Kader Melati"
                    else -> kaderEmail.substringBefore("@")
                }

                val kaderNama = (penggunaMap?.get("nama") as? String) ?: defaultKaderNama

                val detectedPosyanduId = (penggunaMap?.get("posyandu_id") as? Number)?.toInt()
                    ?: (posyanduMap?.get("id") as? Number)?.toInt()
                    ?: if (kaderEmail.contains("melati", ignoreCase = true)) 2 else 1

                val detectedPosyanduNama = (penggunaMap?.get("nama_posyandu") as? String)
                    ?: (posyanduMap?.get("nama") as? String)
                    ?: if (detectedPosyanduId == 2) "Posyandu Melati" else "Posyandu Mawar"

                val detectedDesa = (penggunaMap?.get("nama_desa") as? String) ?: "Desa Dringu"

                sessionManager.saveSession(
                    token = token,
                    kaderId = kaderId,
                    kaderNama = kaderNama,
                    posyanduId = detectedPosyanduId,
                    posyanduNama = detectedPosyanduNama,
                    kaderEmail = kaderEmail,
                    wilayahDesa = detectedDesa
                )

                _loginSuccess.value = true
            } else {
                val msg = result.exceptionOrNull()?.message ?: "Login gagal. Periksa kembali akun Anda."
                _errorMessage.value = msg
            }

            _isLoading.value = false
        }
    }
}
