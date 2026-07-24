package com.example.passwords

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import com.example.passwords.PasswordEntry

// Допоміжний метод перетворення HEX-строки на ByteArray
fun String.hexToByteArray(): ByteArray {
    return chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}

// 1. ШИФРУВАННЯ ТА ЗБЕРЕЖЕННЯ ПАРОЛІВ
fun saveEncryptedPasswords(context: Context, passwords: List<PasswordEntry>, masterKeyHex: String) {
    try {
        val jsonArray = JSONArray()
        passwords.forEach { entry ->
            val jsonObj = JSONObject().apply {
                put("service", entry.service)
                put("login", entry.login)
                put("passwordHidden", entry.passwordHidden)
            }
            jsonArray.put(jsonObj)
        }
        val plainTextBytes = jsonArray.toString().toByteArray(Charsets.UTF_8)

        val rawKey = masterKeyHex.hexToByteArray()
        val secretKey = SecretKeySpec(rawKey, "AES")

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = ByteArray(12)
        SecureRandom().nextBytes(iv) // Унікальний IV для кожного збереження
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(128, iv))

        val encryptedBytes = cipher.doFinal(plainTextBytes)

        val filePayload = ByteBuffer.allocate(iv.size + encryptedBytes.size)
            .put(iv)
            .put(encryptedBytes)
            .array()

        val file = File(context.filesDir, "passwords.enc")
        file.writeBytes(filePayload)
    } catch (e: Exception) {
        e.printStackTrace()
        throw Exception("Помилка при збереженні паролів: ${e.message}")
    }
}

// 2. ДЕШИФРУВАННЯ ТА ЧИТАННЯ ПАРОЛІВ
fun loadDecryptedPasswords(context: Context, masterKeyHex: String): List<PasswordEntry> {
    val file = File(context.filesDir, "passwords.enc")
    if (!file.exists()) return emptyList()

    try {
        val fileBytes = file.readBytes()
        if (fileBytes.size < 12) return emptyList()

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

        val jsonString = String(decryptedBytes, Charsets.UTF_8)
        val jsonArray = JSONArray(jsonString)
        val list = mutableListOf<PasswordEntry>()

        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            list.add(
                PasswordEntry(
                    service = obj.getString("service"),
                    login = obj.getString("login"),
                    passwordHidden = obj.getString("passwordHidden")
                )
            )
        }
        return list
    } catch (e: Exception) {
        e.printStackTrace()
        throw Exception("Помилка при розшифруванні бази!")
    }
}

fun generateRandomPassword(length: Int = 16): String {
    val charPool = ('a'..'z') + ('A'..'Z') + ('0'..'9') + ('!'..'/')
    return (1..length)
        .map { charPool.random() }
        .joinToString("")
}