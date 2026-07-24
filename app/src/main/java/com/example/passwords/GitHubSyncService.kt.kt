package com.example.passwords

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File

class GitHubSyncService (private val config: GitHubConfig) {
    private val client = OkHttpClient()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    // Отримати SHA файлу (потрібно GitHub для перезапису)
    private suspend fun getFileSha(): String? = withContext(Dispatchers.IO) {
        val url = "https://api.github.com/repos/${config.owner}/${config.repo}/contents/passwords.enc"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "token ${config.token}")
            .header("Accept", "application/vnd.github+json")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val json = JSONObject(response.body?.string() ?: "")
                    return@withContext json.getString("sha")
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext null
    }

    // Відвантажити локальний passwords.enc на GitHub (Push)
    suspend fun uploadToGitHub(context: Context): Boolean = withContext(Dispatchers.IO) {
        val localFile = File(context.filesDir, "passwords.enc")
        if (!localFile.exists()) return@withContext false

        val fileBytes = localFile.readBytes()
        val base64Content = Base64.encodeToString(fileBytes, Base64.NO_WRAP)

        val sha = getFileSha()
        val url = "https://api.github.com/repos/${config.owner}/${config.repo}/contents/passwords.enc"

        val jsonBody = JSONObject().apply {
            put("message", "Vault auto-sync")
            put("content", base64Content)
            if (sha != null) {
                put("sha", sha)
            }
        }

        val request = Request.Builder()
            .url(url)
            .put(jsonBody.toString().toRequestBody(jsonMediaType))
            .header("Authorization", "token ${config.token}")
            .header("Accept", "application/vnd.github+json")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                return@withContext response.isSuccessful
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return@withContext false
        }
    }

    // Завантажити passwords.enc з GitHub (Pull)
    suspend fun downloadFromGitHub(context: Context): Boolean = withContext(Dispatchers.IO) {
        val url = "https://api.github.com/repos/${config.owner}/${config.repo}/contents/passwords.enc"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "token ${config.token}")
            .header("Accept", "application/vnd.github+json")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val json = JSONObject(response.body?.string() ?: "")
                    val base64Content = json.getString("content").replace("\n", "")
                    val fileBytes = Base64.decode(base64Content, Base64.DEFAULT)

                    val localFile = File(context.filesDir, "passwords.enc")
                    localFile.writeBytes(fileBytes)
                    return@withContext true
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return@withContext false
    }
}