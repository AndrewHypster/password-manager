package com.example.passwords // Переконайся, що пакет збігається з твоїм

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight

val Zinc950 = Color(0xFF09090B)
val Zinc900 = Color(0xFF18181B)
val Zinc800 = Color(0xFF27272A)
val Zinc700 = Color(0xFF3F3F46)
val Zinc400 = Color(0xFFA1A1AA)
val Zinc50  = Color(0xFFFAFAFA)
val Emerald500 = Color(0xFF10B981)
val Rose500 = Color(0xFFF43F5E)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyManagerScreen(
    onBackClick: () -> Unit,
    onAddNewCardClick: (String) -> Unit
) {
    var newPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Менеджер ключів", color = Zinc50, fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Text("←", color = Zinc50, fontSize = 24.sp) // Або стандартна іконка назад
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Zinc950)
            )
        },
        containerColor = Zinc950
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(24.dp),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = "Прив'язка резервної картки",
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = Zinc50,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Text(
                text = "Ви можете записати поточний сейф на додаткову NFC-карту. Вона буде відкривати ті самі паролі, але ви можете встановити для неї інший PIN-код.",
                fontSize = 14.sp,
                color = Zinc400,
                modifier = Modifier.padding(bottom = 32.dp)
            )

            OutlinedTextField(
                value = newPin,
                onValueChange = {
                    newPin = it
                    pinError = false
                },
                label = { Text("Введіть PIN-код для нової карти") },
                singleLine = true,
                isError = pinError,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Emerald500,
                    unfocusedBorderColor = Zinc800,
                    focusedLabelColor = Emerald500,
                    unfocusedLabelColor = Zinc400,
                    focusedTextColor = Zinc50,
                    unfocusedTextColor = Zinc50
                ),
                modifier = Modifier.fillMaxWidth()
            )

            if (pinError) {
                Text(
                    text = "PIN-код не може бути порожнім!",
                    color = androidx.compose.ui.graphics.Color.Red,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = {
                    if (newPin.trim().isNotEmpty()) {
                        onAddNewCardClick(newPin)
                        newPin = ""
                    } else {
                        pinError = true
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Emerald500,
                    contentColor = Zinc950
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "Записати на нову карту 💳",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}