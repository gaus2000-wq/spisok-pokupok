package ru.pavel.spisokpokupok

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

data class ShopItem(
    val id: Long,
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
    var inputText by remember { mutableStateOf("") }

    var itemsList by remember {
        mutableStateOf(loadItems(prefs.getString("saved_list", "") ?: ""))
    }

    fun updateAndSave(newList: List<ShopItem>) {
        itemsList = newList
        val serialized = newList.joinToString("\n") { "${it.id}|${if (it.isBought) 1 else 0}|${it.name}" }
        prefs.edit().putString("saved_list", serialized).apply()
    }

    val bgColor = if (isDarkTheme) Color(0xFF121212) else Color(0xFFF7F7F7)
    val cardColor = if (isDarkTheme) Color(0xFF1E1E1E) else Color(0xFFFFFFFF)
    val textColor = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFF111111)

    val sortedItems = itemsList.sortedBy { it.isBought }
    val boughtCount = itemsList.count { it.isBought }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Список покупок",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = textColor
            )
            OutlinedButton(
                onClick = {
                    isDarkTheme = !isDarkTheme
                    prefs.edit().putBoolean("dark_theme", isDarkTheme).apply()
                }
            ) {
                Text(
                    text = if (isDarkTheme) "День" else "Ночь",
                    fontSize = 16.sp,
                    color = textColor
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Что купить?", fontSize = 18.sp) },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 20.sp, color = textColor),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    val clean = inputText.trim().replace("|", "")
                    if (clean.isNotEmpty()) {
                        val newItem = ShopItem(System.currentTimeMillis(), clean, false)
                        updateAndSave(listOf(newItem) + itemsList)
                        inputText = ""
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                modifier = Modifier.height(60.dp)
            ) {
                Text("+", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (sortedItems.isEmpty()) {
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Список пока пуст.\nНапишите товар сверху и нажмите «+»",
                    fontSize = 20.sp,
                    color = Color.Gray,
                    textAlign = TextAlign.Center,
                    lineHeight = 28.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(sortedItems, key = { it.id }) { item ->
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
                                .padding(horizontal = 16.dp, vertical = 14.dp),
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
                                textDecoration = if (item.isBought) TextDecoration.LineThrough else TextDecoration.None
                            )
                        }
                    }
                }
            }
        }

        if (boughtCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    updateAndSave(itemsList.filter { !it.isBought })
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE65100)),
                modifier = Modifier.fillMaxWidth().height(54.dp)
            ) {
                Text(
                    text = "Очистить купленное ($boughtCount)",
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
        val parts = line.split("|", limit = 3)
        if (parts.size == 3) {
            ShopItem(
                id = parts[0].toLongOrNull() ?: System.nanoTime(),
                isBought = parts[1] == "1",
                name = parts[2]
            )
        } else null
    }
}
