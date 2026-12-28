package com.velox.player.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.velox.player.data.FolderGroup
import com.velox.player.ui.theme.VeloxBorder
import com.velox.player.ui.theme.VeloxOrange
import com.velox.player.ui.theme.VeloxRed
import com.velox.player.ui.theme.VeloxSurface
import com.velox.player.ui.theme.VeloxSurfaceHigh
import com.velox.player.ui.theme.VeloxTextPrimary
import com.velox.player.ui.theme.VeloxTextSecondary
import com.velox.player.util.VaultSecurity

@Composable
fun VaultPinDialog(
    isSettingPin: Boolean,
    storedPinHash: String,
    canUseBiometric: Boolean,
    onRequestBiometric: () -> Unit,
    onPinSet: (String) -> Unit,
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VeloxSurfaceHigh,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = VeloxOrange) },
        title = {
            Text(
                if (isSettingPin) "Set Vault PIN" else "Unlock Private Vault",
                color = VeloxTextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    if (isSettingPin) {
                        "Create a 4-digit PIN to protect hidden folders."
                    } else {
                        "Enter your 4-digit PIN or use biometrics."
                    },
                    color = VeloxTextSecondary,
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { value ->
                        if (value.length <= 4 && value.all { it.isDigit() }) {
                            pin = value
                            errorMsg = null
                        }
                    },
                    singleLine = true,
                    placeholder = { Text("4-digit PIN", color = VeloxTextSecondary) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VeloxOrange,
                        unfocusedBorderColor = VeloxBorder,
                        focusedTextColor = VeloxTextPrimary,
                        unfocusedTextColor = VeloxTextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg ?: "", color = VeloxRed, fontSize = 12.sp)
                }
                if (!isSettingPin && canUseBiometric) {
                    TextButton(onClick = onRequestBiometric) {
                        Icon(Icons.Rounded.Fingerprint, contentDescription = null, tint = VeloxOrange, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Use Fingerprint / Face", color = VeloxOrange, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pin.length != 4) {
                        errorMsg = "Please enter exactly 4 digits."
                        return@Button
                    }
                    if (isSettingPin) {
                        onPinSet(VaultSecurity.hashPin(pin))
                    } else if (VaultSecurity.verifyPin(pin, storedPinHash)) {
                        onUnlocked()
                    } else {
                        errorMsg = "Incorrect PIN. Try again."
                        pin = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = VeloxOrange)
            ) {
                Text(if (isSettingPin) "Save PIN" else "Unlock", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = VeloxTextSecondary)
            }
        }
    )
}

@Composable
fun PrivateVaultDialog(
    hiddenFolders: List<FolderGroup>,
    hiddenFolderNames: List<String>,
    hasPin: Boolean,
    onOpenFolder: (String) -> Unit,
    onUnhideFolder: (String) -> Unit,
    onSetOrChangePin: () -> Unit,
    onRemovePin: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = VeloxSurfaceHigh,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = VeloxOrange, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Private Vault", color = VeloxTextPrimary, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hiddenFolderNames.isEmpty()) {
                    Text(
                        "No hidden folders yet. Tap the eye-off icon next to any folder in the Folders tab to move it into your vault.",
                        color = VeloxTextSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    val lookup = hiddenFolders.associateBy { it.name }
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.height((hiddenFolderNames.size * 64).coerceAtMost(260).dp)
                    ) {
                        items(hiddenFolderNames, key = { it }) { folderName ->
                            val info = lookup[folderName]
                            Surface(
                                color = VeloxSurface,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onOpenFolder(folderName)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .background(Color(0xFF2B1C14), RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Folder, null, tint = VeloxOrange, modifier = Modifier.size(18.dp))
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(folderName, color = VeloxTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(
                                            info?.let { "${it.videoCount} video${if (it.videoCount == 1) "" else "s"}" } ?: "Hidden",
                                            color = VeloxTextSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                    IconButton(onClick = { onUnhideFolder(folderName) }) {
                                        Icon(Icons.Rounded.Visibility, contentDescription = "Unhide", tint = VeloxOrange, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = onSetOrChangePin) {
                        Text(if (hasPin) "Change PIN" else "Set PIN", color = VeloxOrange, fontSize = 12.sp)
                    }
                    if (hasPin) {
                        TextButton(onClick = onRemovePin) {
                            Text("Remove PIN", color = VeloxRed, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = VeloxOrange, fontWeight = FontWeight.Bold)
            }
        }
    )
}
