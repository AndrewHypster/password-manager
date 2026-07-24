package com.example.passwords

import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

// Використовуємо кольори shadcn з нашого проекту
// (Якщо вони підкреслюються, переконайся, що вони доступні в пакеті)

enum class RegStep {
    ENTER_PIN,     // Крок 1: Ввід та підтвердження ПІН-коду
    WAIT_FOR_CARD, // Крок 2: Очікування прикладання карти
    SUCCESS,       // Крок 3: Успішна ініціалізація
    ERROR          // Помилка під час ініціалізації
}

@Composable
fun RegistrationScreen(
    statusText: String,
    onStartWriting: (pin: String, masterKeyHex: String, saltHex: String) -> Unit,
    onCancel: () -> Unit
) {
    var currentStep by remember { mutableStateOf(RegStep.ENTER_PIN) }
    var pin by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf("") }

    // Тимчасово згенеровані ключі для запису на поточному кроці
    var generatedMasterKeyHex by remember { mutableStateOf("") }
    var generatedSaltHex by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Zinc950)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        when (currentStep) {
            RegStep.ENTER_PIN -> {
                Text(
                    "🔐 Створення гаманця",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Zinc50,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Text(
                    "Встановіть PIN-код для захисту вашої NFC-картки. Він потрібен для розшифрування мастер-ключа.",
                    fontSize = 14.sp,
                    color = Zinc400,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 24.dp)
                )

                // Поле ПІН-коду
                Text("Введіть новий PIN (4-8 цифр)", color = Zinc400, fontSize = 12.sp, modifier = Modifier.align(Alignment.Start).padding(bottom = 4.dp))
                BasicTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 8 && it.all { char -> char.isDigit() }) pin = it },
                    textStyle = TextStyle(color = Zinc50, fontSize = 18.sp, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Zinc50),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Zinc800, RoundedCornerShape(6.dp))
                        .background(Zinc900)
                        .padding(12.dp)
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Підтвердження ПІН-коду
                Text("Підтвердіть PIN", color = Zinc400, fontSize = 12.sp, modifier = Modifier.align(Alignment.Start).padding(bottom = 4.dp))
                BasicTextField(
                    value = pinConfirm,
                    onValueChange = { if (it.length <= 8 && it.all { char -> char.isDigit() }) pinConfirm = it },
                    textStyle = TextStyle(color = Zinc50, fontSize = 18.sp, textAlign = TextAlign.Center),
                    cursorBrush = SolidColor(Zinc50),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Zinc800, RoundedCornerShape(6.dp))
                        .background(Zinc900)
                        .padding(12.dp)
                )

                if (errorMsg.isNotEmpty()) {
                    Text(
                        errorMsg,
                        color = Rose500,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 8.dp),
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(modifier = Modifier.height(32.dp))

                Button(
                    onClick = {
                        if (pin.length < 4) {
                            errorMsg = "ПІН-код повинен бути не менше 4 цифр."
                        } else if (pin != pinConfirm) {
                            errorMsg = "ПІН-коди не збігаються!"
                        } else {
                            errorMsg = ""
                            // 1. Генеруємо випадковий 256-бітний Мастер-Ключ (MK)
                            val mkBytes = ByteArray(32)
                            SecureRandom().nextBytes(mkBytes)
                            generatedMasterKeyHex = mkBytes.joinToString("") { String.format("%02X", it) }

                            // 2. Генеруємо 16-байтну сіль
                            val saltBytes = ByteArray(16)
                            SecureRandom().nextBytes(saltBytes)
                            generatedSaltHex = saltBytes.joinToString("") { String.format("%02X", it) }

                            // Переходимо до очікування карти
                            currentStep = RegStep.WAIT_FOR_CARD
                            onStartWriting(pin, generatedMasterKeyHex, generatedSaltHex)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Zinc50, contentColor = Zinc950),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Продовжити", fontWeight = FontWeight.SemiBold)
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(onClick = onCancel) {
                    Text("Скасувати", color = Zinc400)
                }
            }

            RegStep.WAIT_FOR_CARD -> {
                Text(
                    "📇 Прикладіть NFC-карту",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = Zinc50,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                CircularProgressIndicator(
                    modifier = Modifier.size(64.dp).padding(bottom = 24.dp),
                    color = Emerald500
                )

                Text(
                    statusText,
                    fontSize = 16.sp,
                    color = Zinc400,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(32.dp))

                TextButton(onClick = { currentStep = RegStep.ENTER_PIN }) {
                    Text("Назад", color = Zinc400)
                }
            }
            else -> {}
        }
    }
}

// --- КРИПТОГРАФІЧНІ ТА NFC УТИЛІТИ ДЛЯ ЗАПИСУ ---

// Функція деривації ключа з PIN-коду та солі за допомогою PBKDF2
fun deriveKeyFromPin(pin: String, salt: ByteArray): SecretKeySpec {
    val pbkdf2Spec = PBEKeySpec(pin.toCharArray(), salt, 10000, 256)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val keyBytes = factory.generateSecret(pbkdf2Spec).encoded
    return SecretKeySpec(keyBytes, "AES")
}

// Запис зашифрованого мастер-ключа на карту
fun writeMasterKeyToTag(
    tag: Tag,
    pin: String,
    masterKeyHex: String,
    saltHex: String
): Result<Unit> {
    try {
        val masterKeyBytes = masterKeyHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val saltBytes = saltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

        // 1. Отримуємо ключ шифрування з ПІН-коду
        val cardKey = deriveKeyFromPin(pin, saltBytes)

        // 2. Шифруємо Мастер-Ключ за допомогою AES-GCM-NoPadding
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = ByteArray(12) // GCM потребує унікальний IV (поставимо випадковий)
        SecureRandom().nextBytes(iv)

        cipher.init(Cipher.ENCRYPT_MODE, cardKey, GCMParameterSpec(128, iv))
        val encryptedMasterKey = cipher.doFinal(masterKeyBytes)

        // 3. Формуємо payload для запису: [Довжина солі (1б)] + [Сіль] + [IV (12б)] + [Зашифрований MK]
        val payloadBuffer = ByteBuffer.allocate(1 + saltBytes.size + iv.size + encryptedMasterKey.size)
        payloadBuffer.put(saltBytes.size.toByte())
        payloadBuffer.put(saltBytes)
        payloadBuffer.put(iv)
        payloadBuffer.put(encryptedMasterKey)
        val payload = payloadBuffer.array()

        // Створюємо NDEF запис MIME-типу "application/vnd.nfcpass.manager"
        val ndefRecord = NdefRecord.createMime("application/vnd.nfcpass.manager", payload)
        val ndefMessage = NdefMessage(arrayOf(ndefRecord))

        // 4. Логіка запису на картку з форматуванням
        val ndef = Ndef.get(tag)
        if (ndef != null) {
            ndef.connect()
            if (!ndef.isWritable) {
                ndef.close()
                return Result.failure(Exception("Картка захищена від запису (Read-only)!"))
            }
            if (ndef.maxSize < ndefMessage.byteArrayLength) {
                ndef.close()
                return Result.failure(Exception("Недостатньо пам'яті на картці!"))
            }
            ndef.writeNdefMessage(ndefMessage)
            ndef.close()
            return Result.success(Unit)
        } else {
            // Спроба форматування карти, якщо вона не має NDEF-розмітки
            val formatable = NdefFormatable.get(tag)
            if (formatable != null) {
                formatable.connect()
                formatable.format(ndefMessage)
                formatable.close()
                return Result.success(Unit)
            } else {
                return Result.failure(Exception("Несумісний тип картки! Вона не підтримує формат NDEF."))
            }
        }
    } catch (e: Exception) {
        return Result.failure(e)
    }
}