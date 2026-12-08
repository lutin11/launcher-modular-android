package io.github.lutin11.launchermodular.ui

import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.lutin11.launchermodular.data.LauncherPage
import io.github.lutin11.launchermodular.data.PageType
import io.github.lutin11.launchermodular.R

@Composable
internal fun ManagePagesDialog(
    pages: List<LauncherPage>,
    onMove: (Int, Int) -> Unit,
    onAdd: (PageType) -> Unit,
    onRemove: (LauncherPage) -> Unit,
    onDismiss: () -> Unit
) {
    val availablePages = PageType.values().filter { type ->
        pages.none { it.type == type }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manage_pages)) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                pages.forEachIndexed { index, page ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(pageIconRes(page.type)),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = pageTypeLabel(page.type),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp)
                        )
                        IconButton(
                            onClick = { onMove(index, index - 1) },
                            enabled = index > 0,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = stringResource(R.string.move_up),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { onMove(index, index + 1) },
                            enabled = index < pages.lastIndex,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.move_down),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { onRemove(page) },
                            enabled = pages.size > 1,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.remove),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(R.string.available_pages),
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                )
                if (availablePages.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_available_pages),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                } else {
                    availablePages.forEach { type ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .pointerInput(type) {
                                    var total = 0f
                                    detectVerticalDragGestures(
                                        onDragStart = { total = 0f },
                                        onVerticalDrag = { change, dragAmount ->
                                            total += dragAmount
                                            change.consume()
                                        },
                                        onDragEnd = {
                                            if (total < -36.dp.toPx())
                                                onAdd(type)
                                        }
                                    )
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                painter = painterResource(pageIconRes(type)),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = pageTypeLabel(type),
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp)
                            )
                            IconButton(
                                onClick = { onAdd(type) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.add_page),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close))
            }
        }
    )
}

@Composable
internal fun pageTypeLabel(type: PageType): String = stringResource(
    when (type) {
        PageType.HOME -> R.string.page_home
        PageType.CLOCK -> R.string.page_clock
        PageType.NOTES -> R.string.page_notes
        PageType.NEXTCLOUD_FOLDERS -> R.string.page_nextcloud_folders
        PageType.TODO -> R.string.page_todo
        PageType.CALENDAR -> R.string.page_calendar
        PageType.VIDEOS -> R.string.page_videos
        PageType.PICTURE -> R.string.page_picture
        PageType.MUSIC -> R.string.page_music
        PageType.RSS -> R.string.page_rss
        PageType.FOLDERS -> R.string.page_folders
        PageType.NEXTCLOUD_CALENDAR -> R.string.page_nextcloud_calendar
        PageType.TV_GUIDE -> R.string.page_tv_guide
        PageType.KODI -> R.string.page_kodi
        PageType.TVHEADEND -> R.string.page_tvheadend
    }
)

internal fun pageIconRes(type: PageType): Int = when (type) {
    PageType.HOME -> R.drawable.ic_page_home
    PageType.CLOCK -> R.drawable.ic_page_clock
    PageType.NOTES -> R.drawable.ic_page_notes
    PageType.NEXTCLOUD_FOLDERS -> R.drawable.ic_page_nextcloud_folders
    PageType.TODO -> R.drawable.ic_page_todo
    PageType.CALENDAR -> R.drawable.ic_page_calendar
    PageType.VIDEOS -> R.drawable.ic_page_videos
    PageType.PICTURE -> R.drawable.ic_page_picture
    PageType.MUSIC -> R.drawable.ic_page_music
    PageType.RSS -> R.drawable.ic_page_rss
    PageType.FOLDERS -> R.drawable.ic_page_folders
    PageType.NEXTCLOUD_CALENDAR -> R.drawable.ic_page_nextcloudcalendar
    PageType.TV_GUIDE -> R.drawable.ic_page_tv
    PageType.KODI -> R.drawable.ic_page_kodi
    PageType.TVHEADEND -> R.drawable.ic_page_tvheadend
}
