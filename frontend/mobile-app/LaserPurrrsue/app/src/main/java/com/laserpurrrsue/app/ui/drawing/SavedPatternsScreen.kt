package com.laserpurrrsue.app.ui.drawing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.laserpurrrsue.app.device.http.PathPoint

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedPatternsScreen(
    onBack: () -> Unit,
    onPatternSelected: (String) -> Unit
) {
    val context = LocalContext.current
    val storage = remember { PatternStorage(context) }
    var patterns by remember { mutableStateOf(storage.getPatterns()) }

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
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(patterns) { pattern ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = panel),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pattern.name, color = text, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text("${pattern.points.size} path points", color = Color.Gray, style = MaterialTheme.typography.bodySmall)
                            }

                            Row {
                                IconButton(onClick = {
                                    storage.deletePattern(pattern.id)
                                    patterns = storage.getPatterns() // Refresh list
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color(0xFFFF5252))
                                }

                                IconButton(
                                    onClick = { onPatternSelected(pattern.id) }, // <-- Send the ID here
                                    colors = IconButtonDefaults.iconButtonColors(contentColor = blue)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play Pattern", modifier = Modifier.size(32.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
