package com.vitaldeck.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.vitaldeck.app.domain.model.DashboardTab
import com.vitaldeck.app.domain.model.TabIcon
import com.vitaldeck.app.ui.theme.LocalVitalDeckTokens

fun tabIconVector(icon: TabIcon): ImageVector = when (icon) {
    TabIcon.DASHBOARD -> Icons.Rounded.Dashboard
    TabIcon.HEART -> Icons.Rounded.Favorite
    TabIcon.SLEEP -> Icons.Rounded.Bedtime
    TabIcon.FITNESS -> Icons.AutoMirrored.Rounded.DirectionsRun
    TabIcon.WATCH -> Icons.Rounded.Watch
    TabIcon.TRENDS -> Icons.AutoMirrored.Rounded.ShowChart
    TabIcon.STAR -> Icons.Rounded.Star
    TabIcon.BOLT -> Icons.Rounded.Bolt
    TabIcon.AI_COACH -> Icons.Rounded.AutoAwesome
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TabManagerContent(
    tabs: List<DashboardTab>,
    activeTabId: String,
    onClose: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCreateTab: (String, TabIcon) -> Unit,
    onRenameTab: (String, String, TabIcon) -> Unit,
    onDuplicateTab: (String) -> Unit,
    onMoveTab: (String, Int) -> Unit,
    onDeleteTab: (String) -> Unit
) {
    val tokens = LocalVitalDeckTokens.current
    var newTabTitle by remember { mutableStateOf("") }
    var newTabIcon by remember { mutableStateOf(TabIcon.STAR) }
    var editingTabId by remember { mutableStateOf<String?>(null) }
    var editTitle by remember { mutableStateOf("") }
    var editIcon by remember { mutableStateOf(TabIcon.DASHBOARD) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Custom Dashboard Tabs", style = MaterialTheme.typography.headlineSmall, color = tokens.textPrimary)
                Text("Create, rename, reorder, or duplicate pages", style = MaterialTheme.typography.bodySmall, color = tokens.textSecondary)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tokens.textSecondary)
            }
        }

        // Create new tab card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = tokens.cardElevated,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("New Custom Tab", style = MaterialTheme.typography.titleSmall, color = tokens.textPrimary)
                OutlinedTextField(
                    value = newTabTitle,
                    onValueChange = { newTabTitle = it },
                    label = { Text("Tab name (e.g. Marathon, Sleep Lab, Morning)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    TabIcon.entries.forEach { icon ->
                        FilterChip(
                            selected = newTabIcon == icon,
                            onClick = { newTabIcon = icon },
                            leadingIcon = {
                                Icon(tabIconVector(icon), contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(icon.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Button(
                    onClick = {
                        if (newTabTitle.isNotBlank()) {
                            onCreateTab(newTabTitle.trim(), newTabIcon)
                            newTabTitle = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accentPrimary)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Create Tab")
                }
            }
        }

        // Existing tabs list
        Text("Your Tabs (${tabs.size})", style = MaterialTheme.typography.titleSmall, color = tokens.textSecondary)
        tabs.forEachIndexed { idx, tab ->
            val isActive = tab.id == activeTabId
            val isEditing = editingTabId == tab.id

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = tokens.cardElevated,
                border = if (isActive) BorderStroke(1.2.dp, tokens.accentPrimary) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                tabIconVector(tab.icon),
                                contentDescription = null,
                                tint = if (isActive) tokens.accentPrimary else tokens.textSecondary
                            )
                            Column {
                                Text(tab.title, style = MaterialTheme.typography.titleMedium, color = tokens.textPrimary)
                                Text(
                                    "${tab.widgets.count { it.visible }} widgets",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = tokens.textMuted
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onMoveTab(tab.id, -1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move up", modifier = Modifier.size(17.dp))
                            }
                            IconButton(
                                onClick = { onMoveTab(tab.id, 1) },
                                enabled = idx < tabs.lastIndex,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move down", modifier = Modifier.size(17.dp))
                            }
                            IconButton(
                                onClick = {
                                    if (isEditing) {
                                        editingTabId = null
                                    } else {
                                        editingTabId = tab.id
                                        editTitle = tab.title
                                        editIcon = tab.icon
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Rename", tint = tokens.accentPrimary, modifier = Modifier.size(17.dp))
                            }
                            IconButton(
                                onClick = { onDuplicateTab(tab.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Duplicate", tint = tokens.textSecondary, modifier = Modifier.size(16.dp))
                            }
                            if (tabs.size > 1) {
                                IconButton(
                                    onClick = { onDeleteTab(tab.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = tokens.heartColor, modifier = Modifier.size(17.dp))
                                }
                            }
                        }
                    }

                    if (isEditing) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(tokens.cardBackground)
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = editTitle,
                                onValueChange = { editTitle = it },
                                label = { Text("Rename tab") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TabIcon.entries.forEach { icon ->
                                    FilterChip(
                                        selected = editIcon == icon,
                                        onClick = { editIcon = icon },
                                        leadingIcon = { Icon(tabIconVector(icon), null, Modifier.size(15.dp)) },
                                        label = { Text(icon.label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            Button(
                                onClick = {
                                    onRenameTab(tab.id, editTitle, editIcon)
                                    onSelectTab(tab.id)
                                    editingTabId = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save Changes")
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}
