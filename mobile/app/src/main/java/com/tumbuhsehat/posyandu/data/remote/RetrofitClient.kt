package com.tumbuhsehat.posyandu.data.remote

import com.tumbuhsehat.posyandu.BuildConfig
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    @Volatile
    private var baseUrl: String = com.tumbuhsehat.posyandu.util.Constants.BASE_URL

    @Volatile
    private var apiServiceInstance: ApiService? = null

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC else HttpLoggingInterceptor.Level.NONE
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun updateBaseUrl(newUrl: String) {
        var formatted = if (newUrl.endsWith("/")) newUrl else "$newUrl/"
        if (!formatted.contains("/api/v1/")) {
            formatted = "${formatted}api/v1/"
        }
        if (baseUrl != formatted) {
            baseUrl = formatted
            synchronized(this) {
                apiServiceInstance = null
            }
        }
    }

    fun getBaseUrl(): String = baseUrl

    val apiService: ApiService
        get() {
            return apiServiceInstance ?: synchronized(this) {
                apiServiceInstance ?: Retrofit.Builder()
                    .baseUrl(baseUrl)
                    .client(okHttpClient)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(ApiService::class.java)
                    .also { apiServiceInstance = it }
            }
        }
}
