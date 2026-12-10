package com.osstudio.tahir.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.osstudio.tahir.model.AndroidPermissionsCatalog
import com.osstudio.tahir.ui.theme.LocalOsPalette

@Composable
fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        pkg: String,
        minSdk: Int,
        targetSdk: Int,
        permissions: List<String>,
        isFlutter: Boolean,
        logoUri: Uri?
    ) -> Unit
) {
    val p = LocalOsPalette.current
    var name by remember { mutableStateOf("MyOsApp") }
    var pkg by remember { mutableStateOf("com.osstudio.myapp") }
    var isFlutter by remember { mutableStateOf(false) }
    var minSdk by remember { mutableStateOf(21) }
    var targetSdk by remember { mutableStateOf(35) }
    var minMenuOpen by remember { mutableStateOf(false) }
    var targetMenuOpen by remember { mutableStateOf(false) }
    var logoUri by remember { mutableStateOf<Uri?>(null) }

    var showPermPicker by remember { mutableStateOf(false) }
    val selectedPerms = remember { mutableStateListOf("android.permission.INTERNET") }

    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) logoUri = uri
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Create New Project", color = p.primary, fontSize = 16.sp, fontWeight = FontWeight.Bold)

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !isFlutter, onClick = { isFlutter = false }, label = { Text("Kotlin Gradle") })
                FilterChip(selected = isFlutter, onClick = { isFlutter = true }, label = { Text("Flutter Android") })
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.elevated)
                    .border(1.dp, p.border, RoundedCornerShape(10.dp))
                    .clickable { logoPicker.launch("image/*") }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Image, null, tint = p.secondary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Project Logo", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = if (logoUri != null) "Custom logo selected" else "Tap to pick app icon from gallery",
                        color = p.textMuted,
                        fontSize = 11.sp
                    )
                }
                Icon(Icons.Rounded.Upload, null, tint = p.primary)
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Project Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = pkg,
                onValueChange = { pkg = it },
                label = { Text("Package Name (Application ID)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { minMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Min SDK: $minSdk", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = minMenuOpen, onDismissRequest = { minMenuOpen = false }) {
                        AndroidPermissionsCatalog.sdkVersions.forEach { (api, label) ->
                            DropdownMenuItem(
                                text = { Text(label, fontSize = 12.sp) },
                                onClick = {
                                    minSdk = api
                                    if (targetSdk < minSdk) targetSdk = minSdk
                                    minMenuOpen = false
                                }
                            )
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    OutlinedButton(onClick = { targetMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Target SDK: $targetSdk", fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = targetMenuOpen, onDismissRequest = { targetMenuOpen = false }) {
                        AndroidPermissionsCatalog.sdkVersions.filter { it.first >= minSdk }.forEach { (api, label) ->
                            DropdownMenuItem(
                                text = { Text(label, fontSize = 12.sp) },
                                onClick = {
                                    targetSdk = api
                                    targetMenuOpen = false
                                }
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.elevated)
                    .border(1.dp, p.primary.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { showPermPicker = true }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.VerifiedUser, null, tint = p.primary, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Permissions (A-Z)", color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("${selectedPerms.size} selected — auto-added to AndroidManifest.xml", color = p.textMuted, fontSize = 11.sp)
                }
                Icon(Icons.Rounded.ChevronRight, null, tint = p.textSecondary)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        onConfirm(name, pkg, minSdk, targetSdk, selectedPerms.toList(), isFlutter, logoUri)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = p.primary)
                ) {
                    Text("Confirm & Create", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showPermPicker) {
        PermissionsA2ZDialog(selected = selectedPerms, onDismiss = { showPermPicker = false })
    }
}

@Composable
private fun PermissionsA2ZDialog(
    selected: MutableList<String>,
    onDismiss: () -> Unit
) {
    val p = LocalOsPalette.current
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) AndroidPermissionsCatalog.allA2Z
        else AndroidPermissionsCatalog.allA2Z.filter {
            it.shortName.contains(query, ignoreCase = true) || it.category.contains(query, ignoreCase = true)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(p.surface)
                .border(1.dp, p.border, RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Android Permissions (A-Z)", color = p.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("${selected.size} ticked", color = p.success, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search permissions...") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(filtered, key = { it.fullName }) { item ->
                    val checked = selected.contains(item.fullName)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (checked) p.primary.copy(alpha = 0.12f) else p.bg)
                            .clickable {
                                if (checked) selected.remove(item.fullName) else selected.add(item.fullName)
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                if (isChecked && !selected.contains(item.fullName)) selected.add(item.fullName)
                                else if (!isChecked) selected.remove(item.fullName)
                            }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(item.shortName, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text(item.category, color = p.textMuted, fontSize = 10.sp)
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = p.primary)) {
                Text("Confirm (${selected.size} Selected)", fontWeight = FontWeight.Bold)
            }
        }
    }
}
