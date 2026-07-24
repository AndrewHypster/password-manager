package com.example.passwords

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class GitHubConfig(
    val token: String,
    val owner: String,
    val repo: String
)

// ШИФРУВАННЯ ТА ЗБЕРЕЖЕННЯ НАЛАШТУВАНЬ GITHUB
fun saveGitHubConfig(context: Context, config: GitHubConfig, masterKeyHex: String) {
    try {
        val jsonObj = JSONObject().apply {
            put("token", config.token)
            put("owner", config.owner)
            put("repo", config.repo)
        }
        val plainTextBytes = jsonObj.toString().toByteArray(Charsets.UTF_8)

        val rawKey = masterKeyHex.hexToByteArray()
        val secretKey = SecretKeySpec(rawKey, "AES")

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = ByteArray(12)
        SecureRandom().nextBytes(iv)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))

        val encryptedBytes = cipher.doFinal(plainTextBytes)

        val filePayload = ByteBuffer.allocate(iv.size + encryptedBytes.size)
            .put(iv)
            .put(encryptedBytes)
            .array()

        val file = File(context.filesDir, "github_config.enc")
        file.writeBytes(filePayload)
    } catch (e: Exception) {
        e.printStackTrace()
        throw Exception("Помилка збереження налаштувань GitHub: ${e.message}")
    }
}

// ДЕШИФРУВАННЯ ТА ЧИТАННЯ НАЛАШТУВАНЬ GITHUB
fun loadGitHubConfig(context: Context, masterKeyHex: String): GitHubConfig? {
    val file = File(context.filesDir, "github_config.enc")
    if (!file.exists()) return null

    try {
        val fileBytes = file.readBytes()
        if (fileBytes.size < 12) return null

        val buffer = ByteBuffer.wrap(fileBytes)
        val iv = ByteArray(12)
        buffer.get(iv)

        val encryptedBytes = ByteArray(buffer.remaining())
        buffer.get(encryptedBytes)

        val rawKey = masterKeyHex.hexToByteArray()
        val secretKey = SecretKeySpec(rawKey, "AES")

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
        val decryptedBytes = cipher.doFinal(encryptedBytes)

        val json = JSONObject(String(decryptedBytes, Charsets.UTF_8))
        return GitHubConfig(
            token = json.getString("token"),
            owner = json.getString("owner"),
            repo = json.getString("repo")
        )
    } catch (e: Exception) {
        e.printStackTrace()
        return null
    }
}