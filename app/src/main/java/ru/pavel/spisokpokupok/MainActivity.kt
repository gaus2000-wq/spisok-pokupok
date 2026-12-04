package ru.pavel.spisokpokupok

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

data class ShopItem(
    val id: Long,
    val category: Int, // 0 = Продукты, 1 = Другое
    val name: String,
    val isBought: Boolean
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ShoppingListScreen()
        }
    }
}

@Composable
fun ShoppingListScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("shopping_prefs", Context.MODE_PRIVATE) }

    var isDarkTheme by remember { mutableStateOf(prefs.getBoolean("dark_theme", false)) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Продукты, 1 = Другое
    var inputText by remember { mutableStateOf("") }

    var itemsList by remember {
        mutableStateOf(loadItems(prefs.getString("saved_list_v2", "") ?: ""))
    }
    var historyFood by remember {
        mutableStateOf(prefs.getStringSet("history_food", emptySet())?.toSet() ?: emptySet())
    }
    var historyOther by remember {
        mutableStateOf(prefs.getStringSet("history_other", emptySet())?.toSet() ?: emptySet())
    }

    fun updateAndSave(newList: List<ShopItem>) {
        itemsList = newList
        val serialized = newList.joinToString("\n") {
            "${it.id}|${it.category}|${if (it.isBought) 1 else 0}|${it.name}"
        }
        prefs.edit().putString("saved_list_v2", serialized).apply()
    }

fun addProductsBatch(rawNames: List<String>) {
        val cleanList = rawNames.mapNotNull { raw ->
            val clean = raw.trim().replace("|", "")
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
            clean.ifEmpty { null }
        }
        if (cleanList.isEmpty()) return

        val baseTime = System.nanoTime()
        val newItems = cleanList.mapIndexed { index, name ->
            ShopItem(baseTime + index, selectedTab, name, false)
        }
        updateAndSave(newItems + itemsList)

        if (selectedTab == 0) {
            val updated = historyFood + cleanList
            historyFood = updated
            prefs.edit().putStringSet("history_food", updated).apply()
        } else {
            val updated = historyOther + cleanList
            historyOther = updated
            prefs.edit().putStringSet("history_other", updated).apply()
        }
    }

    fun addProduct(rawName: String) {
        addProductsBatch(listOf(rawName))
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spokenText = matches?.firstOrNull() ?: ""
            if (spokenText.isNotBlank()) {
                val parts = spokenText.split(
                    Regex("[,;.]|\\s+запятая\\s+|\\s+точка\\s+|\\s+и\\s+", RegexOption.IGNORE_CASE)
                )
                addProductsBatch(parts)
            }
        }
    }
    val bgColor = if (isDarkTheme) Color(0xFF121212) else Color(0xFFF7F7F7)
    val cardColor = if (isDarkTheme) Color(0xFF1E1E1E) else Color(0xFFFFFFFF)
    val textColor = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF111111)

    val foodActiveCount = itemsList.count { it.category == 0 && !it.isBought }
    val otherActiveCount = itemsList.count { it.category == 1 && !it.isBought }

    val currentTabItems = itemsList.filter { it.category == selectedTab }.sortedBy { it.isBought }
    val currentTabBoughtCount = currentTabItems.count { it.isBought }
    val currentHistory = if (selectedTab == 0) historyFood else historyOther

    val suggestions = remember(inputText, currentHistory, currentTabItems) {
        val query = inputText.trim().lowercase()
        val alreadyInTab = currentTabItems.map { it.name.lowercase() }.toSet()
        if (query.isEmpty()) emptyList()
        else currentHistory
            .filter { it.lowercase().contains(query) && it.lowercase() !in alreadyInTab }
            .sorted()
            .take(8)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Список покупок",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = textColor,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            if (foodActiveCount + otherActiveCount > 0) {
                OutlinedButton(
                    onClick = {
                        val sb = StringBuilder()
                        val foodList = itemsList.filter { it.category == 0 && !it.isBought }
                        val otherList = itemsList.filter { it.category == 1 && !it.isBought }
                        if (foodList.isNotEmpty()) {
                            sb.append("ПРОДУКТЫ:\n")
                            foodList.forEach { sb.append("• ${it.name}\n") }
                        }
                        if (otherList.isNotEmpty()) {
                            if (sb.isNotEmpty()) sb.append("\n")
                            sb.append("ДРУГОЕ (аптека, хозтовары):\n")
                            otherList.forEach { sb.append("• ${it.name}\n") }
                        }
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, sb.toString().trim())
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Отправить список"))
                    },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("Отправить", fontSize = 14.sp, maxLines = 1, softWrap = false, color = textColor)
                }
            }
            OutlinedButton(
                onClick = {
                    isDarkTheme = !isDarkTheme
                    prefs.edit().putBoolean("dark_theme", isDarkTheme).apply()
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (isDarkTheme) "День" else "Ночь",
                    fontSize = 14.sp,
                    maxLines = 1,
                    softWrap = false,
                    color = textColor
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { selectedTab = 0; inputText = "" },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedTab == 0) Color(0xFF2E7D32) else Color.Gray.copy(alpha = 0.25f)
                ),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Text(
                    text = "Продукты ($foodActiveCount)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selectedTab == 0) Color.White else textColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
            Button(
                onClick = { selectedTab = 1; inputText = "" },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedTab == 1) Color(0xFF1976D2) else Color.Gray.copy(alpha = 0.25f)
                ),
                modifier = Modifier.weight(1f).height(50.dp)
            ) {
                Text(
                    text = "Другое ($otherActiveCount)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selectedTab == 1) Color.White else textColor,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
		Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        text = if (selectedTab == 0) "Продукты..." else "Лекарства или хозтовары...",
                        fontSize = 16.sp,
                        maxLines = 1
                    )
                },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 19.sp, color = textColor),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Назовите покупки...")
                    }
                    try {
                        voiceLauncher.launch(intent)
                    } catch (_: Exception) { }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1976D2)),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.height(58.dp)
            ) {
                Text("Голос", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
            }
            Button(
                onClick = {
                    addProduct(inputText)
                    inputText = ""
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(58.dp)
            ) {
                Text("+", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        if (suggestions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.forEach { hint ->
                    SuggestionChip(
                        onClick = {
                            addProduct(hint)
                            inputText = ""
                        },
                        label = { Text(hint, fontSize = 16.sp, color = textColor) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (currentTabItems.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (selectedTab == 0)
                        "Раздел «Продукты» пуст.\nНапишите товар сверху или нажмите «Голос»"
                    else
                        "Раздел «Другое» пуст.\nДобавьте лекарства или хозтовары",
                    fontSize = 19.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    lineHeight = 27.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(currentTabItems, key = { it.id }) { item ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = cardColor),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val updated = itemsList.map {
                                    if (it.id == item.id) it.copy(isBought = !it.isBought) else it
                                }
                                updateAndSave(updated)
                            }
                    ) {
Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (item.isBought) "✓" else "○",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (item.isBought) Color(0xFF2E7D32) else Color(0xFF1976D2),
                                modifier = Modifier.padding(end = 12.dp)
                            )
                            Text(
                                text = item.name,
                                fontSize = 22.sp,
                                fontWeight = if (item.isBought) FontWeight.Normal else FontWeight.Medium,
                                color = if (item.isBought) Color.Gray else textColor,
                                textDecoration = if (item.isBought) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "✕",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.Gray.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .clickable {
                                        updateAndSave(itemsList.filter { it.id != item.id })
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        if (currentTabBoughtCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    updateAndSave(itemsList.filter { !(it.category == selectedTab && it.isBought) })
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100)),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 54.dp)
            ) {
                Text(
                    text = "Очистить купленное ($currentTabBoughtCount)",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Разработчик: \"Просто Паша\"",
            fontSize = 13.sp,
            color = Color.Gray,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

fun loadItems(raw: String): List<ShopItem> {
    if (raw.isBlank()) return emptyList()
    return raw.lines().mapNotNull { line ->
        val parts = line.split("|", limit = 4)
        if (parts.size == 4) {
            ShopItem(
                id = parts[0].toLongOrNull() ?: System.nanoTime(),
                category = parts[1].toIntOrNull() ?: 0,
                isBought = parts[2] == "1",
                name = parts[3]
            )
        } else null
    }
}
