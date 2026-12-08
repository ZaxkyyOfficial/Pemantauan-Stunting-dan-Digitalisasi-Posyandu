package com.tumbuhsehat.posyandu.data.remote

import retrofit2.Response
import retrofit2.http.*

interface ApiService {

    @POST("auth/login")
    suspend fun login(@Body body: Map<String, String>): Response<Map<String, Any>>

    @GET("anak")
    suspend fun getAllAnak(
        @Header("Authorization") token: String,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 100
    ): Response<Map<String, Any>>

    @GET("anak/{id}")
    suspend fun getAnakById(
        @Header("Authorization") token: String,
        @Path("id") id: Int
    ): Response<Map<String, Any>>

    @POST("anak")
    suspend fun createAnak(
        @Header("Authorization") token: String,
        @Body body: Map<String, Any?>
    ): Response<Map<String, Any>>

    @POST("keluarga")
    suspend fun createKeluarga(
        @Header("Authorization") token: String,
        @Body body: Map<String, Any?>
    ): Response<Map<String, Any>>

    @POST("ai/konsultasi-stunting")
    suspend fun konsultasiStuntingAI(
        @Header("Authorization") token: String,
        @Body body: Map<String, Any?>
    ): Response<Map<String, Any>>

    @POST("pengukuran")
    suspend fun createPengukuran(
        @Header("Authorization") token: String,
        @Body body: Map<String, Any?>
    ): Response<Map<String, Any>>

    @GET("pengukuran/anak/{anakId}")
    suspend fun getRiwayatPengukuran(
        @Header("Authorization") token: String,
        @Path("anakId") anakId: Int
    ): Response<Map<String, Any>>

    @POST("sync/push")
    suspend fun pushSync(
        @Header("Authorization") token: String? = null,
        @Body body: Map<String, Any?>
    ): Response<Map<String, Any>>

    @GET("sync/pull")
    suspend fun pullSync(
        @Header("Authorization") token: String? = null,
        @Query("since") since: String? = null,
        @Query("posyandu_id") posyanduId: Int? = null
    ): Response<Map<String, Any>>

    @GET("balita/{id}/detail-lengkap")
    suspend fun getBalitaDetailLengkap(
        @Header("Authorization") token: String? = null,
        @Path("id") id: Int
    ): Response<Map<String, Any>>

    @POST("balita/{id}/tindakan")
    suspend fun tambahTindakanBalita(
        @Header("Authorization") token: String? = null,
        @Path("id") id: Int,
        @Body body: Map<String, Any?>
    ): Response<Map<String, Any>>

    @POST("balita/{id}/perkembangan")
    suspend fun updatePerkembanganBalita(
        @Header("Authorization") token: String? = null,
        @Path("id") id: Int,
        @Body body: Map<String, Any?>
    ): Response<Map<String, Any>>

    @GET("balita/{id}/history-motorik-speech")
    suspend fun getHistoryMotorikSpeech(
        @Header("Authorization") token: String? = null,
        @Path("id") id: Int
    ): Response<Map<String, Any>>

    @GET("health")
    suspend fun healthCheck(): Response<Map<String, Any>>
}
