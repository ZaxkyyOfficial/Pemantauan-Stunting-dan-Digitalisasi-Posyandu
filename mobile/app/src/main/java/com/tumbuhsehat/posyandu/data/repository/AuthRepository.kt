package com.tumbuhsehat.posyandu.data.repository

import com.tumbuhsehat.posyandu.data.remote.RetrofitClient

class AuthRepository {

    private val apiService get() = RetrofitClient.apiService

    suspend fun login(identifier: String, password: String): Result<Map<String, Any>> {
        return try {
            val body = mapOf("email" to identifier, "password" to password)
            val response = apiService.login(body)

            if (response.isSuccessful && response.body() != null) {
                Result.success(response.body()!!)
            } else {
                val errorMsg = response.errorBody()?.string()
                    ?: "Login gagal dengan kode ${response.code()}"
                Result.failure(Exception(errorMsg))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Tidak dapat terhubung ke server: ${e.message}"))
        }
    }
}
