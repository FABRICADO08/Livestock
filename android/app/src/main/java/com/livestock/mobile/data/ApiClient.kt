package com.livestock.mobile.data

import android.content.Context
import com.livestock.mobile.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object ApiClient {
    @Volatile
    private var applicationContext: Context? = null

    private val cookieJar: PersistentSessionCookieJar by lazy {
        PersistentSessionCookieJar(requireNotNull(applicationContext) {
            "ApiClient.initialize(context) must be called before using the API"
        })
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .build()
    }

    val api: LivestockApi by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(LivestockApi::class.java)
    }

    fun initialize(context: Context) {
        applicationContext = context.applicationContext
        // Force secure cookie storage to initialize before the first network request.
        cookieJar
    }

    fun clearSession() {
        if (applicationContext != null) cookieJar.clear()
    }
}
