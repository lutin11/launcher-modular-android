package io.github.lutin11.launchermodular.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.lutin11.launchermodular.AppLog
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.appContainer
import io.github.lutin11.launchermodular.data.DavEntry
import io.github.lutin11.launchermodular.data.FoldersFailure
import io.github.lutin11.launchermodular.data.NextcloudAccount
import io.github.lutin11.launchermodular.data.NextcloudFoldersClient
import io.github.lutin11.launchermodular.data.normalizeDavPath

@Composable
fun NextcloudFoldersPage(pageId: String) {
    val context = LocalContext.current
    val viewModel: NextcloudFoldersViewModel =
        viewModel(
            factory = NextcloudFoldersViewModel.factory(appContainer(context), pageId)
        )
    val state by viewModel.state.collectAsState()
    val account = state.account
    val basePath = state.basePath
    val currentPath = state.currentPath
    val history = state.history
    val entries = state.entries
    val selected = state.selected
    val loading = state.loading
    val error = state.error
    val downloadMessage = state.downloadMessage
    val downloading = state.downloading
    var showSettings by remember { mutableStateOf(false) }

    LaunchedEffect(account, basePath, currentPath) {
        if (account.configured)
            viewModel.load(currentPath)
    }

    BackHandler(enabled = history.isNotEmpty()) { viewModel.goBack() }

    if (showSettings) {
        FoldersSettingsDialog(
            initialAccount = account,
            initialBasePath = basePath,
            onSave = { updatedAccount, updatedBasePath ->
                viewModel.saveSettings(updatedAccount, updatedBasePath)
                showSettings = false
            },
            onDismiss = { showSettings = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.page_nextcloud_folders),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            if (downloading) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                }
            } else if (selected.isNotEmpty()) {
                IconButton(onClick = {
                    viewModel.downloadSelected()
                }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_download),
                        contentDescription = stringResource(R.string.folders_download),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            IconButton(onClick = { viewModel.refresh() }) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = stringResource(R.string.sync_now),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(onClick = { showSettings = true }) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = stringResource(R.string.folders_settings),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (history.isNotEmpty()) {
                IconButton(
                    onClick = { viewModel.goBack() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Text(
                text = currentPath,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        downloadMessage?.let { message ->
            Text(
                text = message,
                color = MaterialTheme.colorScheme.primary,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        if (error != null && entries.isNotEmpty()) {
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }

        RefreshableBox(
            refreshing = loading && entries.isNotEmpty(),
            onRefresh = { viewModel.load(currentPath, force = true) },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when {
                !account.configured -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.sync_error_config),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = { showSettings = true }) {
                            Text(stringResource(R.string.folders_configure))
                        }
                    }
                }
                loading && entries.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
                error != null && entries.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = error,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 13.sp
                        )
                        TextButton(onClick = { viewModel.load(currentPath, force = true) }) {
                            Text(stringResource(R.string.folders_retry))
                        }
                    }
                }
                entries.isEmpty() -> Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.folders_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(entries, key = { it.path }) { entry ->
                        FolderRow(
                            entry = entry,
                            selected = selected.contains(entry.path),
                            onClick = {
                                if (entry.isFolder) viewModel.openFolder(entry)
                                else viewModel.toggleSelected(entry.path)
                            },
                            onDownloadFolder = if (entry.isFolder) {
                                { viewModel.downloadFolder(entry) }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(
    entry: DavEntry,
    selected: Boolean,
    onClick: () -> Unit,
    onDownloadFolder: (() -> Unit)? = null
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                else Color.Transparent
            )
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            painter = painterResource(
                if (entry.isFolder) R.drawable.ic_folder else R.drawable.ic_file
            ),
            contentDescription = stringResource(
                if (entry.isFolder) R.string.folders_open_folder
                else R.string.folders_select_file
            ),
            tint = if (entry.isFolder)
                MaterialTheme.colorScheme.primary
            else
                MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!entry.isFolder && entry.size > 0) {
                Text(
                    text = Formatter.formatFileSize(context, entry.size),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
        }
        if (entry.isFolder && onDownloadFolder != null) {
            IconButton(onClick = onDownloadFolder) {
                Icon(
                    painter = painterResource(R.drawable.ic_download),
                    contentDescription = stringResource(R.string.folders_download_folder),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        } else if (!entry.isFolder) {
            Checkbox(checked = selected, onCheckedChange = null)
        }
    }
}

@Composable
private fun FoldersSettingsDialog(
    initialAccount: NextcloudAccount,
    initialBasePath: String,
    onSave: (NextcloudAccount, String) -> Unit,
    onDismiss: () -> Unit
) {
    var url by remember(initialAccount.url) { mutableStateOf(initialAccount.url) }
    var user by remember(initialAccount.user) { mutableStateOf(initialAccount.user) }
    var password by remember(initialAccount.password) { mutableStateOf(initialAccount.password) }
    var basePath by remember(initialBasePath) { mutableStateOf(initialBasePath) }
    var passwordVisible by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<Boolean?>(null) }
    var testError by remember { mutableStateOf<String?>(null) }
    var testedFingerprint by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    fun candidate() = NextcloudAccount(
        url = url.trim().trimEnd('/'),
        user = user.trim(),
        password = password
    )

    fun invalidateTest() {
        testStatus = null
        testError = null
        testedFingerprint = null
    }

    fun test(saveAfter: Boolean) {
        if (testing)
            return
        val account = candidate()
        val path = normalizeDavPath(basePath)
        val fingerprint = account.toString() + "\n" + path
        if (saveAfter && testStatus == true && testedFingerprint == fingerprint) {
            onSave(account, path)
            return
        }
        testing = true
        testStatus = null
        testError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                NextcloudFoldersClient(account, path).testConnection(path)
            }
            testing = false
            testStatus = result.success
            if (result.success) {
                testedFingerprint = fingerprint
                testError = null
                if (saveAfter)
                    onSave(account, path)
            } else {
                testedFingerprint = null
                testError = foldersErrorMessage(context, result.failure, result.httpCode)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.folders_settings)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.folders_shared_account),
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
                    value = basePath,
                    onValueChange = {
                        basePath = it
                        invalidateTest()
                    },
                    label = { Text(stringResource(R.string.folders_base_path)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { test(saveAfter = false) },
                        enabled = !testing &&
                            url.isNotBlank() &&
                            user.isNotBlank() &&
                            password.isNotBlank()
                    ) {
                        Text(
                            stringResource(
                                if (testing) R.string.testing_connection
                                else R.string.test_connection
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
                onClick = { test(saveAfter = true) },
                enabled = !testing &&
                    url.isNotBlank() &&
                    user.isNotBlank() &&
                    password.isNotBlank()
            ) {
                Text(
                    stringResource(
                        if (testing) R.string.testing_connection else R.string.save
                    )
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

internal fun shareFiles(context: Context, files: List<File>): Boolean {
    return try {
        val uris = files.map {
            FileProvider.getUriForFile(context, "${context.packageName}.files", it)
        }
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_STREAM, uris.first())
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            }
        }
        intent.clipData = ClipData.newRawUri(null, uris.first()).apply {
            uris.drop(1).forEach { addItem(ClipData.Item(it)) }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(
            Intent.createChooser(intent, context.getString(R.string.share_files))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        true
    } catch (error: ActivityNotFoundException) {
        false
    } catch (error: Exception) {
        AppLog.warn("NextcloudFolders", error)
        false
    }
}

internal fun foldersErrorMessage(
    context: Context,
    failure: FoldersFailure?,
    httpCode: Int
): String = when (failure) {
    FoldersFailure.AUTHENTICATION -> context.getString(R.string.sync_error_auth)
    FoldersFailure.NETWORK -> context.getString(R.string.sync_error_network)
    FoldersFailure.CONFIGURATION -> context.getString(R.string.sync_error_config)
    FoldersFailure.HTTP -> context.getString(R.string.sync_error_http, httpCode)
    FoldersFailure.PARSE -> context.getString(R.string.folders_parse_error)
    FoldersFailure.NOT_FOUND -> context.getString(R.string.folders_not_found)
    null -> ""
}
