package com.example.passwords

import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.nio.charset.Charset
import kotlin.experimental.and
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.tech.NdefFormatable
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

private fun parseAndDecryptMasterKey(tag: Tag, pin: String): String? {
    val ndef = Ndef.get(tag) ?: return null
    try {
        ndef.connect()
        val ndefMessage = ndef.ndefMessage ?: return null
        if (ndefMessage.records.isEmpty()) return null

        val record = ndefMessage.records[0]

        // Перевіряємо, чи це наш кастомний маркер безпеки
        if (record.tnf != NdefRecord.TNF_MIME_MEDIA ||
            !record.type.contentEquals("application/vnd.nfcpass.manager".toByteArray(Charsets.US_ASCII))) {
            return null
        }

        val payload = record.payload
        if (payload.isEmpty()) return null

        val buffer = ByteBuffer.wrap(payload)

        // 1. Читаємо довжину солі та саму сіль
        val saltSize = buffer.get().toInt() and 0xFF
        val salt = ByteArray(saltSize)
        buffer.get(salt)

        // 2. Читаємо IV (ініціалізаційний вектор для GCM - завжди 12 байт)
        val iv = ByteArray(12)
        buffer.get(iv)

        // 3. Читаємо решту — зашифрований Master Key
        val encryptedLength = buffer.remaining()
        val encryptedMasterKey = ByteArray(encryptedLength)
        buffer.get(encryptedMasterKey)

        // 4. Генеруємо ключ із введеного користувачем PIN-коду
        val cardKey = deriveKeyFromPin(pin, salt)

        // 5. Пробуємо розшифрувати
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, cardKey, GCMParameterSpec(128, iv))

        val decryptedBytes = cipher.doFinal(encryptedMasterKey)

        // Повертаємо Master Key в HEX форматі
        return decryptedBytes.joinToString("") { "%02x".format(it) }
    } catch (e: javax.crypto.AEADBadTagException) {
        // Ця помилка вилітає автоматично, якщо PIN-код не підходить (неправильна контрольна сума GCM)
        throw Exception("Неправильний PIN-код!")
    } catch (e: Exception) {
        e.printStackTrace()
    } finally {
        try { ndef.close() } catch (e: Exception) {}
    }
    return null
}

@Composable
fun ShadcnTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Zinc950,
            surface = Zinc900,
            onBackground = Zinc50,
            onSurface = Zinc50
        ),
        content = content
    )
}

class MainActivity : ComponentActivity() {

    private var nfcAdapter: NfcAdapter? = null
    private var activeMasterKey: String? = null // Зберігаємо Master Key після успішного зчитування
    // Стани для екрану авторизації NFC
    private var statusTextState = mutableStateOf("Прикладіть карту для авторизації...")
    private var isAuthorizedState = mutableStateOf(false)
    private var pendingPin: String? = null
    private var pendingMasterKey: String? = null
    private var pendingSalt: String? = null
    private var inputPinState = mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)

        setContent {
            var isKeyManagerActive by remember { mutableStateOf(false) }
            ShadcnTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Zinc950
                ) {
                    var isRegistering by remember { mutableStateOf(false) }

                    if (isAuthorizedState.value) {
                        if (isKeyManagerActive) {
                            // Показуємо нашу нову сторінку
                            KeyManagerScreen(
                                onBackClick = { isKeyManagerActive = false },
                                onAddNewCardClick = { newPin ->
                                    startRegisteringNewCard(newPin)
                                    isKeyManagerActive = false
                                    isAuthorizedState.value = false // Викидаємо на екран прикладання карти
                                }
                            )
                        } else {
                            // Твій поточний екран з паролями (приймає лише 2 параметри)
                            PasswordTableScreen(
                                activeMasterKey = activeMasterKey ?: "", // <-- Передаємо наш дешифрований ключ!
                                onLockClick = {
                                    isAuthorizedState.value = false
                                    activeMasterKey = null
                                    statusTextState.value = "Прикладіть карту для авторизації..."
                                },
                                onKeyManagerClick = {
                                    isKeyManagerActive = true
                                }
                            )
                        }} else if (isRegistering) {
                        RegistrationScreen(
                            statusText = statusTextState.value,
                            onStartWriting = { pin, mkHex, saltHex ->
                                // Записуємо тимчасові змінні для NFC-лісенера
                                pendingPin = pin
                                pendingMasterKey = mkHex
                                pendingSalt = saltHex
                                statusTextState.value = "Тепер прикладіть карту для форматування..."
                            },
                            onCancel = {
                                isRegistering = false
                                statusTextState.value = "Прикладіть карту для авторизації..."
                            }
                        )
                    } else {
                        NfcAuthScreen(
                            statusText = statusTextState.value,
                            pinText = inputPinState.value,
                            onPinChange = { inputPinState.value = it },
                            onRegisterClick = {
                                isRegistering = true
                                statusTextState.value = "Очікування налаштування PIN-коду..."
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()

        if (nfcAdapter == null) {
            statusTextState.value = "NFC не підтримується!"
            return
        }

        if (!nfcAdapter!!.isEnabled) {
            statusTextState.value = "Увімкніть NFC в налаштуваннях!"
            return
        }

        // Захоплюємо фокус NFC
        // Захоплюємо фокус NFC
        nfcAdapter?.enableReaderMode(
            this,
            { tag ->
                val pin = pendingPin
                val mk = pendingMasterKey
                val salt = pendingSalt

                if (pin != null && mk != null && salt != null) {
                    // РЕЖИМ ЗАПИСУ (Реєстрація)
                    runOnUiThread { statusTextState.value = "Запис на карту... Не прибирайте пристрій!" }
                    try {
                        writeMasterKeyToTag(tag, pin, mk, salt)
                        runOnUiThread {
                            statusTextState.value = "Картку успішно записано!"
                            isAuthorizedState.value = true
                            pendingPin = null
                            pendingMasterKey = null
                            pendingSalt = null
                        }
                    } catch (e: Exception) {
                        runOnUiThread {
                            statusTextState.value = "Помилка запису: ${e.message ?: "невідома помилка"}"
                        }
                    }
                } else {
                    // РЕЖИМ ЧИТАННЯ (Авторизація)
                    val enteredPin = inputPinState.value

                    if (enteredPin.isEmpty()) {
                        runOnUiThread {
                            statusTextState.value = "Помилка: Спочатку введіть PIN-код на екрані!"
                        }
                    } else {
                        runOnUiThread { statusTextState.value = "Зчитування картки..." }

                        try {
                            val decryptedKey = parseAndDecryptMasterKey(tag, enteredPin)

                            runOnUiThread {
                                if (decryptedKey != null) {
                                    activeMasterKey = decryptedKey // <-- ЗАПИСУЄМО КЛЮЧ
                                    statusTextState.value = "Авторизовано успішно!"
                                    isAuthorizedState.value = true
                                } else {
                                    statusTextState.value = "Помилка: Карта пуста або несумісна!"
                                }
                            }
                        } catch (e: Exception) {
                            runOnUiThread {
                                statusTextState.value = "Помилка: ${e.message ?: "Неправильний PIN-код!"}"
                            }
                        }
                    }
                }
            },
            NfcAdapter.FLAG_READER_NFC_A,
            null
        )
    }

    override fun onPause() {
        super.onPause()
        nfcAdapter?.disableReaderMode(this)
    }

    private fun parseNdefText(tag: Tag): String? {
        val ndef = Ndef.get(tag) ?: return null
        try {
            ndef.connect()
            val ndefMessage = ndef.ndefMessage ?: return null
            if (ndefMessage.records.isEmpty()) return null
            val record = ndefMessage.records[0]
            val payload = record.payload
            if (payload.isEmpty()) return null

            if (record.tnf == android.nfc.NdefRecord.TNF_WELL_KNOWN &&
                record.type.contentEquals(android.nfc.NdefRecord.RTD_TEXT)) {
                val statusByte = payload[0]
                val isUtf16 = (statusByte.toInt() and 0x80) != 0
                val languageCodeLength = (statusByte.toInt() and 0x3F)
                val charSet = if (isUtf16) Charsets.UTF_16 else Charsets.UTF_8
                return String(payload, 1 + languageCodeLength, payload.size - 1 - languageCodeLength, charSet)
            }
            val rawText = String(payload, Charsets.UTF_8)
            return rawText.filter { it.code >= 32 || it == '\n' || it == '\r' }.trim()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            try { ndef.close() } catch (e: Exception) {}
        }
        return null
    }

    fun startRegisteringNewCard(newPin: String) {
        val masterKey = activeMasterKey
        if (masterKey == null) {
            statusTextState.value = "Помилка: Відсутній активний Master Key!"
            return
        }

        // Генеруємо нову унікальну сіль для цієї конкретної карти
        val saltBytes = ByteArray(16)
        java.security.SecureRandom().nextBytes(saltBytes)
        val saltHex = saltBytes.joinToString("") { String.format("%02X", it) }

        // Готуємо дані до запису через NFC
        pendingPin = newPin
        pendingMasterKey = masterKey
        pendingSalt = saltHex

        statusTextState.value = "Прикладіть НОВУ карту для запису..."
    }
}

@Composable
fun NfcAuthScreen(
    statusText: String,
    pinText: String,
    onPinChange: (String) -> Unit,
    onRegisterClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "🔐 NFC Password Manager",
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = Zinc50,
            modifier = Modifier.padding(bottom = 24.dp),
            textAlign = TextAlign.Center
        )

        // ПОЛЕ ДЛЯ ВВЕДЕННЯ PIN
        OutlinedTextField(
            value = pinText,
            onValueChange = onPinChange,
            label = { Text("Введіть PIN-код") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Emerald500,
                unfocusedBorderColor = Zinc800,
                focusedLabelColor = Emerald500,
                unfocusedLabelColor = Zinc400,
                focusedTextColor = Zinc50,
                unfocusedTextColor = Zinc50
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp)
        )

        CircularProgressIndicator(
            modifier = Modifier
                .size(64.dp)
                .padding(bottom = 24.dp),
            color = Emerald500
        )

        Text(
            text = statusText,
            fontSize = 16.sp,
            textAlign = TextAlign.Center,
            color = Zinc400,
            modifier = Modifier.padding(bottom = 32.dp)
        )

        Button(
            onClick = onRegisterClick,
            colors = ButtonDefaults.buttonColors(
                containerColor = Zinc900,
                contentColor = Zinc50
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .border(1.dp, Zinc800, RoundedCornerShape(8.dp)),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = "Створити новий гаманець ➕",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

