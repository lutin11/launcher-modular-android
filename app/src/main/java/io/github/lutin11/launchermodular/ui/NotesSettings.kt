package io.github.lutin11.launchermodular.ui

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.lutin11.launchermodular.data.NextcloudNotesClient
import io.github.lutin11.launchermodular.data.NotesSyncSettings
import io.github.lutin11.launchermodular.ui.CallIncomingColor
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import io.github.lutin11.launchermodular.R

@Composable
internal fun NotesSyncSettingsDialog(
    settings: NotesSyncSettings,
    onSave: (NotesSyncSettings) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var url by remember(settings.url) { mutableStateOf(settings.url) }
    var user by remember(settings.user) { mutableStateOf(settings.user) }
    var password by remember(settings.password) { mutableStateOf(settings.password) }
    var folder by remember(settings.folder) { mutableStateOf(settings.folder) }
    var passwordVisible by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<Boolean?>(null) }
    var testError by remember { mutableStateOf<String?>(null) }
    var testedFingerprint by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun currentSettings() = NotesSyncSettings(
        url = url.trim().trimEnd('/'),
        user = user.trim(),
        password = password,
        folder = folder.trim().ifBlank { "Notes" }
    )

    fun invalidateTest() {
        testStatus = null
        testError = null
        testedFingerprint = null
    }

    fun validateConnection(saveAfter: Boolean) {
        if (testing)
            return
        val candidate = currentSettings()
        val fingerprint = candidate.toString()
        if (saveAfter && testStatus == true && testedFingerprint == fingerprint) {
            onSave(candidate)
            return
        }
        testing = true
        testStatus = null
        testError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                NextcloudNotesClient(candidate).testConnection()
            }
            testing = false
            testStatus = result.success
            if (result.success) {
                testedFingerprint = fingerprint
                testError = null
                if (saveAfter)
                    onSave(candidate)
            } else {
                testedFingerprint = null
                testError = syncErrorMessage(context, result.failure, result.httpCode)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.nextcloud_sync)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.nextcloud_sync_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        invalidateTest()
                    },
                    label = { Text(stringResource(R.string.nextcloud_url)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = user,
                    onValueChange = {
                        user = it
                        invalidateTest()
                    },
                    label = { Text(stringResource(R.string.nextcloud_user)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                // TODO: la bascule afficher/masquer s'appuie encore sur
                // VisualTransformation, déprécié au profit des champs
                // "secure" state-based ; à migrer sans perdre le masque.
                @Suppress("DEPRECATION")
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        invalidateTest()
                    },
                    label = { Text(stringResource(R.string.nextcloud_password)) },
                    singleLine = true,
                    visualTransformation = if (passwordVisible)
                        VisualTransformation.None
                    else
                        PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        TextButton(onClick = { passwordVisible = !passwordVisible }) {
                            Text(
                                text = stringResource(
                                    if (passwordVisible)
                                        R.string.hide_password
                                    else
                                        R.string.show_password
                                ),
                                fontSize = 11.sp
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = folder,
                    onValueChange = {
                        folder = it
                        invalidateTest()
                    },
                    label = { Text(stringResource(R.string.nextcloud_folder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { validateConnection(saveAfter = false) },
                        enabled = !testing &&
                            url.isNotBlank() &&
                            user.isNotBlank() &&
                            password.isNotBlank()
                    ) {
                        Text(
                            text = stringResource(
                                if (testing)
                                    R.string.testing_connection
                                else
                                    R.string.test_connection
                            )
                        )
                    }
                    if (!testing && testStatus != null) {
                        Icon(
                            imageVector = if (testStatus == true)
                                Icons.Default.Check
                            else
                                Icons.Default.Close,
                            contentDescription = stringResource(
                                if (testStatus == true)
                                    R.string.connection_ok
                                else
                                    R.string.connection_failed
                            ),
                            tint = if (testStatus == true)
                                CallIncomingColor
                            else
                                MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (testStatus == false && testError != null) {
                    Text(
                        text = testError!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { validateConnection(saveAfter = true) },
                enabled = !testing &&
                    url.isNotBlank() &&
                    user.isNotBlank() &&
                    password.isNotBlank()
            ) {
                Text(
                    text = stringResource(
                        if (testing) R.string.testing_connection else R.string.save
                    )
                )
            }
        },
        dismissButton = {
            Row {
                if (settings.configured) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(R.string.forget))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}
