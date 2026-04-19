package com.laserpurrrsue.app.ui.drawing

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPatternsScreen(
    onBack: () -> Unit,
    onPlayQueue: (ids: List<String>, loop: Boolean, shuffle: Boolean) -> Unit
) {
    val context = LocalContext.current
    val storage = remember { PatternStorage(context) }
    var patterns by remember { mutableStateOf(storage.getPatterns()) }

    // Queue State
    var selectedIds by remember { mutableStateOf(listOf<String>()) }
    var loopQueue by remember { mutableStateOf(true) }
    var shuffleQueue by remember { mutableStateOf(false) }

    val bg = Color(0xFF111111)
    val panel = Color(0xFF1E1E1E)
    val text = Color(0xFFECECEC)
    val blue = Color(0xFF3FA6FF)

    Scaffold(
        containerColor = bg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = bg,
                    titleContentColor = text,
                    navigationIconContentColor = text
                ),
                title = { Text("Saved Patterns", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        bottomBar = {
            if (patterns.isNotEmpty()) {
                BottomAppBar(
                    containerColor = panel,
                    contentColor = text,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Toggles
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = loopQueue,
                                onCheckedChange = { loopQueue = it },
                                colors = CheckboxDefaults.colors(checkedColor = blue)
                            )
                            Text("Loop", color = text, style = MaterialTheme.typography.bodyMedium)

                            Spacer(Modifier.width(12.dp))

                            Checkbox(
                                checked = shuffleQueue,
                                onCheckedChange = { shuffleQueue = it },
                                colors = CheckboxDefaults.colors(checkedColor = blue)
                            )
                            Text("Shuffle", color = text, style = MaterialTheme.typography.bodyMedium)
                        }

                        // Play Button
                        Button(
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    onPlayQueue(selectedIds, loopQueue, shuffleQueue)
                                }
                            },
                            enabled = selectedIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = blue)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Play")
                            Spacer(Modifier.width(4.dp))
                            Text("Play (${selectedIds.size})")
                        }
                    }
                }
            }
        }
    ) { pad ->
        if (patterns.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "No saved patterns yet.\nDraw a path in Drag Mode to save one!",
                    color = Color.Gray,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(patterns) { pattern ->
                    val isSelected = selectedIds.contains(pattern.id)
                    val queueIndex = selectedIds.indexOf(pattern.id) + 1

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) Color(0xFF2A3A4A) else panel
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                // Add to end of list to preserve order, or remove if already there
                                selectedIds = if (isSelected) {
                                    selectedIds.filter { it != pattern.id }
                                } else {
                                    selectedIds + pattern.id
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Order Badge
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) blue else Color.DarkGray),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Text(queueIndex.toString(), color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Spacer(Modifier.width(16.dp))

                                Column {
                                    Text(pattern.name, color = text, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(4.dp))
                                    Text("${pattern.points.size} path points", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                                }
                            }

                            IconButton(onClick = {
                                storage.deletePattern(pattern.id)
                                patterns = storage.getPatterns() // Refresh list
                                selectedIds = selectedIds.filter { it != pattern.id } // Remove from queue if deleted
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color(0xFFFF5252))
                            }
                        }
                    }
                }
            }
        }
    }
}
