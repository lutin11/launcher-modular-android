package io.github.lutin11.launchermodular.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import java.net.URLEncoder
import io.github.lutin11.launchermodular.AppEntry
import io.github.lutin11.launchermodular.AppLog
import io.github.lutin11.launchermodular.launchApp
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.Calculator

@Composable
internal fun HomeSearchResults(
    query: String,
    apps: List<AppEntry>,
    contacts: List<ContactEntry>,
    contactsPermission: Boolean,
    calculation: Double?,
    onRequestContacts: () -> Unit
) {
    val context = LocalContext.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (calculation != null) {
            item {
                CalculatorResultRow(
                    expression = query,
                    result = Calculator.format(calculation)
                )
            }
        }
        if (apps.isNotEmpty()) {
            item { SearchSectionTitle(stringResource(R.string.applications)) }
            items(count = apps.size, key = { "app-${apps[it].packageName}" }) { index ->
                val app = apps[index]
                SearchAppRow(app) { launchApp(context, app.packageName) }
            }
        }
        if (contactsPermission) {
            if (contacts.isNotEmpty()) {
                item { SearchSectionTitle(stringResource(R.string.contacts)) }
                items(count = contacts.size, key = { "contact-${contacts[it].number}" }) { index ->
                    val contact = contacts[index]
                    SearchContactRow(contact) { dial(context, contact.number) }
                }
            }
        } else {
            item {
                TextButton(onClick = onRequestContacts) {
                    Text(stringResource(R.string.allow_contacts))
                }
            }
        }
    }
}

@Composable
private fun SearchSectionTitle(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun CalculatorResultRow(expression: String, result: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "=",
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = expression + " = " + result,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 16.sp
            )
        }
    }
}

@Composable
private fun SearchAppRow(app: AppEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = null,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
        )
        Text(
            text = app.label,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 12.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SearchContactRow(contact: ContactEntry, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ContactAvatar(contact, size = 40)
        Column(modifier = Modifier.padding(start = 12.dp)) {
            Text(
                text = contact.name,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = contact.number,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp
            )
        }
    }
}

internal fun openWebSearch(context: Context, query: String, searchEngine: String) {
    val target = if (query.startsWith("http://") || query.startsWith("https://")) {
        query
    } else {
        searchEngine + URLEncoder.encode(query, "UTF-8")
    }
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, target.toUri()))
    } catch (error: ActivityNotFoundException) {
        // No browser installed.
        AppLog.warn("WebSearch", error)
    }
}
