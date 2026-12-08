package com.tumbuhsehat.posyandu.di

import com.tumbuhsehat.posyandu.data.remote.ApiService
import com.tumbuhsehat.posyandu.data.remote.RetrofitClient
import com.tumbuhsehat.posyandu.util.Constants

object NetworkModule {
    const val BASE_URL: String = Constants.BASE_URL
    const val SERVER_URL: String = Constants.BASE_SERVER_URL

    val apiService: ApiService
        get() = RetrofitClient.apiService
}
