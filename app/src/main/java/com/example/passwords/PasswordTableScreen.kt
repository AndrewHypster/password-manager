package com.example.passwords

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import com.example.passwords.GitHubSyncService
import androidx.compose.foundation.lazy.items
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast

data class PasswordEntry(
    val service: String,
    val login: String,
    val passwordHidden: String,
    var isVisible: Boolean = false // Додай це поле
)

fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("password", text)
    clipboard.setPrimaryClip(clip)
    Toast.makeText(context, "Пароль скопійовано!", Toast.LENGTH_SHORT).show()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PasswordTableScreen(
    activeMasterKey: String,
    onLockClick: () -> Unit,
    onKeyManagerClick: () -> Unit
) {
    val context = LocalContext.current
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    // Стан конфігурації GitHub
    var githubConfig by remember { mutableStateOf<GitHubConfig?>(null) }
    var syncStatus by remember { mutableStateOf("Checking...") } // "Synced", "Error", "No Link"
    var isSyncing by remember { mutableStateOf(false) }

    // Діалог для налаштування GitHub
    var showGithubDialog by remember { mutableStateOf(false) }

    // Стан списку паролів, який завантажується з локального файлу
    val passwordList = remember { mutableStateListOf<PasswordEntry>() }

    // 1. Завантажуємо локальні паролі та конфіг GitHub при запуску
    LaunchedEffect(activeMasterKey) {
        if (activeMasterKey.isNotEmpty()) {
            passwordList.clear()
            try {
                val loaded = loadDecryptedPasswords(context, activeMasterKey)
                passwordList.clear()
                loaded.forEach { passwordList.add(it) }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            // Завантажуємо налаштування GitHub
            val config = loadGitHubConfig(context, activeMasterKey)
            githubConfig = config
            if (config == null) {
                syncStatus = "No Link"
            } else {
                // Якщо налаштування є — робимо первинну синхронізацію (завантажуємо з хмари)
                isSyncing = true
                val syncService = GitHubSyncService(config)
                val success = syncService.downloadFromGitHub(context)
                if (success) {
                    // Перезавантажуємо паролі після успішного стягування з GitHub
                    passwordList.clear()
                    passwordList.addAll(loadDecryptedPasswords(context, activeMasterKey))
                    syncStatus = "Synced"
                } else {
                    syncStatus = "Error"
                }
                isSyncing = false
            }
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    val filteredList = passwordList.filter {
        it.service.contains(searchQuery, ignoreCase = true) ||
                it.login.contains(searchQuery, ignoreCase = true)
    }

    var showAddDialog by remember { mutableStateOf(false) }

    // Допоміжна функція авто-пушу на GitHub при будь-яких локальних змінах
    val triggerAutoSync: () -> Unit = {
        githubConfig?.let { config ->
            scope.launch {
                syncStatus = "Syncing..."
                val success = GitHubSyncService(config).uploadToGitHub(context)
                syncStatus = if (success) "Synced" else "Error"
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = Zinc900,
                modifier = Modifier.width(300.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
                    Text("🔐 MENU", color = Zinc50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(24.dp))

                    Text(
                        text = "📋 Мої паролі",
                        color = Zinc50,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable {
                            scope.launch { drawerState.close() }
                        }
                    )
                    Text(
                        text = "🔑 Менеджер ключів",
                        color = Zinc400,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable {
                            scope.launch {
                                drawerState.close()
                                onKeyManagerClick()
                            }
                        }
                    )
                    Text(
                        text = "⚙️ Налаштування",
                        color = Zinc400,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).clickable { }
                    )

                    Spacer(modifier = Modifier.weight(1f))
                    Button(
                        onClick = onLockClick,
                        colors = ButtonDefaults.buttonColors(containerColor = Rose500),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Заблокувати 🔒", color = Zinc50)
                    }
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(end = 16.dp)
                        ) {
                            Text("Vault", color = Zinc50, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                            Spacer(modifier = Modifier.weight(1f))

                            // ІНДИКАТОР СИНХРОНІЗАЦІЇ GITHUB
                            Row(
                                modifier = Modifier.clickable(enabled = !isSyncing) {
                                    if (githubConfig == null) {
                                        showGithubDialog = true
                                    } else {
                                        // Примусовий запуск синхронізації
                                        scope.launch {
                                            isSyncing = true
                                            syncStatus = "Syncing..."
                                            val syncService = GitHubSyncService(githubConfig!!)
                                            // Спочатку вивантажуємо локальне на випадок змін
                                            val success = syncService.uploadToGitHub(context)
                                            syncStatus = if (success) "Synced" else "Error"
                                            isSyncing = false
                                        }
                                    }
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(
                                            color = when (syncStatus) {
                                                "Synced" -> Emerald500
                                                "Error" -> Rose500
                                                "No Link" -> Zinc700
                                                else -> Color.Yellow // "Syncing..."
                                            },
                                            shape = RoundedCornerShape(50)
                                        )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when (syncStatus) {
                                        "Synced" -> "Synced"
                                        "Error" -> "Sync Error"
                                        "No Link" -> "Link GitHub"
                                        else -> "Syncing..."
                                    },
                                    color = when (syncStatus) {
                                        "Synced" -> Emerald500
                                        "Error" -> Rose500
                                        "No Link" -> Zinc400
                                        else -> Color.Yellow
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Text("☰", color = Zinc50, fontSize = 22.sp)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Zinc950)
                )
            },
            containerColor = Zinc950
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
            ) {
                // Рядок пошуку + кнопка "+"
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, Zinc800, RoundedCornerShape(6.dp))
                            .background(Zinc900)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🔍", color = Zinc400, modifier = Modifier.padding(end = 8.dp))
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            textStyle = TextStyle(color = Zinc50, fontSize = 14.sp),
                            cursorBrush = SolidColor(Zinc50),
                            modifier = Modifier.fillMaxWidth(),
                            decorationBox = { innerTextField ->
                                if (searchQuery.isEmpty()) {
                                    Text("Пошук сервісів...", color = Zinc400, fontSize = 14.sp)
                                }
                                innerTextField()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .border(1.dp, Zinc800, RoundedCornerShape(6.dp))
                            .background(Zinc900)
                            .clickable { showAddDialog = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", color = Zinc50, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Шапка таблиці

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Zinc800, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(Zinc900)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("СЕРВІС", modifier = Modifier.weight(1.5f), color = Zinc400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("ЛОГІН", modifier = Modifier.weight(1.5f), color = Zinc400, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("ДІЇ", modifier = Modifier.weight(1f), color = Zinc400, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                }

                // Елементи
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Zinc800, RoundedCornerShape(bottomStart = 6.dp, bottomEnd = 6.dp))
                        .background(Zinc900)
                ) {
                    if (filteredList.isEmpty()) {
                        item {
                            Text(
                                "Паролів не знайдено.",
                                color = Zinc400,
                                fontSize = 14.sp,
                                modifier = Modifier.fillMaxWidth().padding(24.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    } else {
                        items(filteredList) { entry ->
                            var isPasswordVisible by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier.fillMaxWidth().border(0.5.dp, Zinc800).padding(12.dp).clickable {
                                    // При натисканні на рядок — копіюємо пароль
                                    copyToClipboard(context, entry.passwordHidden)
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1.5f)) {
                                    Text(entry.service, color = Zinc50, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                }
                                Column(modifier = Modifier.weight(1.5f)) {
                                    Text(entry.login, color = Zinc400, fontSize = 13.sp)
                                    Text(
                                        text = if (isPasswordVisible) entry.passwordHidden else "••••••••",
                                        color = Zinc400,
                                        fontSize = 11.sp
                                    )
                                }
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isPasswordVisible) "👁️" else "👁️‍🗨️",
                                        modifier = Modifier.padding(horizontal = 6.dp).clickable { isPasswordVisible = !isPasswordVisible },
                                        fontSize = 16.sp
                                    )
                                    Text(
                                        text = "🗑️",
                                        modifier = Modifier.padding(horizontal = 6.dp).clickable {
                                            passwordList.remove(entry)
                                            saveEncryptedPasswords(context, passwordList, activeMasterKey)
                                            triggerAutoSync() // Авто-синхронізація
                                        },
                                        fontSize = 16.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ДІАЛОГ НАЛАШТУВАННЯ GITHUB (Користувач заповнює сам)
    if (showGithubDialog) {
        var tokenInput by remember { mutableStateOf("") }
        var ownerInput by remember { mutableStateOf("") }
        var repoInput by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showGithubDialog = false },
            containerColor = Zinc900,
            title = { Text("Зв'язати з GitHub", color = Zinc50, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Згенеруйте Personal Access Token (classic) з доступом до 'repo' у вашому профілі GitHub.", color = Zinc400, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))

                    Text("GitHub Username", color = Zinc400, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
                    BasicTextField(
                        value = ownerInput,
                        onValueChange = { ownerInput = it },
                        textStyle = TextStyle(color = Zinc50),
                        cursorBrush = SolidColor(Zinc50),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Zinc800, RoundedCornerShape(4.dp)).padding(8.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Repository Name (наприклад, vault-sync)", color = Zinc400, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
                    BasicTextField(
                        value = repoInput,
                        onValueChange = { repoInput = it },
                        textStyle = TextStyle(color = Zinc50),
                        cursorBrush = SolidColor(Zinc50),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Zinc800, RoundedCornerShape(4.dp)).padding(8.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Personal Access Token (classic)", color = Zinc400, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
                    BasicTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        textStyle = TextStyle(color = Zinc50),
                        cursorBrush = SolidColor(Zinc50),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Zinc800, RoundedCornerShape(4.dp)).padding(8.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (tokenInput.isNotBlank() && ownerInput.isNotBlank() && repoInput.isNotBlank()) {
                            val newConfig = GitHubConfig(tokenInput, ownerInput, repoInput)
                            saveGitHubConfig(context, newConfig, activeMasterKey)
                            githubConfig = newConfig
                            showGithubDialog = false

                            // Відразу запускаємо першу синхронізацію — вивантажуємо нашу базу
                            scope.launch {
                                syncStatus = "Syncing..."
                                val success = GitHubSyncService(newConfig).uploadToGitHub(context)
                                syncStatus = if (success) "Synced" else "Error"
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Zinc50, contentColor = Zinc950)
                ) {
                    Text("Зберегти")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGithubDialog = false }) {
                    Text("Скасувати", color = Zinc400)
                }
            }
        )
    }

    // ДІАЛОГ ДОДАВАННЯ ПАРОЛЯ
    if (showAddDialog) {
        var serviceInput by remember { mutableStateOf("") }
        var loginInput by remember { mutableStateOf("") }
        var passwordInput by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = Zinc900,
            title = { Text("Додати новий пароль", color = Zinc50, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Назва сервісу", color = Zinc400, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
                    BasicTextField(
                        value = serviceInput,
                        onValueChange = { serviceInput = it },
                        textStyle = TextStyle(color = Zinc50),
                        cursorBrush = SolidColor(Zinc50),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Zinc800, RoundedCornerShape(4.dp)).padding(8.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Логін / Email", color = Zinc400, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
                    BasicTextField(
                        value = loginInput,
                        onValueChange = { loginInput = it },
                        textStyle = TextStyle(color = Zinc50),
                        cursorBrush = SolidColor(Zinc50),
                        modifier = Modifier.fillMaxWidth().border(1.dp, Zinc800, RoundedCornerShape(4.dp)).padding(8.dp)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Пароль", color = Zinc400, fontSize = 12.sp, modifier = Modifier.padding(bottom = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            textStyle = TextStyle(color = Zinc50),
                            cursorBrush = SolidColor(Zinc50),
                            modifier = Modifier.weight(1f).border(1.dp, Zinc800, RoundedCornerShape(4.dp)).padding(8.dp)
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        Box(
                            modifier = Modifier
                                .height(38.dp)
                                .border(1.dp, Zinc800, RoundedCornerShape(4.dp))
                                .background(Zinc800)
                                .clickable { passwordInput = generateRandomPassword() }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("⚡ Генерувати", color = Zinc50, fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (serviceInput.isNotBlank() && loginInput.isNotBlank()) {
                            val newEntry = PasswordEntry(serviceInput, loginInput, passwordInput)
                            passwordList.add(newEntry)
                            saveEncryptedPasswords(context, passwordList, activeMasterKey)
                            showAddDialog = false
                            triggerAutoSync() // Авто-синхронізація
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Zinc50, contentColor = Zinc950)
                ) {
                    Text("Зберегти")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Скасувати", color = Zinc400)
                }
            }
        )
    }
}