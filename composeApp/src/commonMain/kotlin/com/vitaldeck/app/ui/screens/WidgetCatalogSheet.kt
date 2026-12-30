package com.vitaldeck.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vitaldeck.app.domain.model.WidgetCategory
import com.vitaldeck.app.domain.model.WidgetSize
import com.vitaldeck.app.domain.model.WidgetType
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WidgetCatalogContent(
    activeTabTitle: String,
    existingTypesInTab: Set<WidgetType>,
    onClose: () -> Unit,
    onAddWidget: (WidgetType, WidgetSize) -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    var selectedCategory by remember { mutableStateOf<WidgetCategory?>(null) }
    var preferredSize by remember { mutableStateOf<WidgetSize?>(null) }

    val filtered = WidgetType.entries.filter {
        selectedCategory == null || it.category == selectedCategory
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Add Widgets", style = MaterialTheme.typography.headlineSmall, color = tokens.textPrimary)
                Text("Adding to \"$activeTabTitle\" tab", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tokens.textSecondary)
            }
        }

        // Category filter chips
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                label = { Text("All", style = MaterialTheme.typography.labelSmall) }
            )
            WidgetCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.displayName, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        // Default size override selector
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Size:", style = MaterialTheme.typography.labelSmall, color = tokens.textMuted)
            FilterChip(
                selected = preferredSize == null,
                onClick = { preferredSize = null },
                label = { Text("Auto", style = MaterialTheme.typography.labelSmall) }
            )
            WidgetSize.entries.forEach { sz ->
                FilterChip(
                    selected = preferredSize == sz,
                    onClick = { preferredSize = sz },
                    label = { Text(sz.displayName, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        filtered.forEach { type ->
            val alreadyInTab = type in existingTypesInTab
            val targetSize = preferredSize ?: type.defaultSize

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.cardElevated,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = if (alreadyInTab) "${type.displayName} (Added)" else type.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.textPrimary
                        )
                        Text(
                            text = type.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = tokens.textSecondary
                        )
                        Text(
                            text = "${type.category.displayName} • ${targetSize.displayName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = tokens.textMuted
                        )
                    }
                    Button(
                        onClick = { onAddWidget(type, targetSize) },
                        colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}
