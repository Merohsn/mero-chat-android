package com.wa.beastclient.ui.components

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wa.beastclient.R
import com.wa.beastclient.domain.backup.MeroBackupManager
import com.wa.beastclient.ui.theme.LocalWaColors
import com.wa.beastclient.ui.theme.WuppRadius
import com.wa.beastclient.ui.theme.WuppTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Backup and restore: the linked session, the chats and the media, in one file the person keeps
 * and can restore on a fresh install.
 */
@Composable
fun MeroBackupDialog(onDismiss: () -> Unit) {
    val colors = LocalWaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { MeroBackupManager.prefs(context) }

    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var autoEnabled by remember { mutableStateOf(prefs.getBoolean(MeroBackupManager.KEY_AUTO, false)) }
    var includeMedia by remember {
        mutableStateOf(prefs.getBoolean(MeroBackupManager.KEY_INCLUDE_MEDIA, true))
    }
    var frequency by remember {
        mutableStateOf(prefs.getString(MeroBackupManager.KEY_FREQUENCY, MeroBackupManager.FREQ_DAILY) ?: MeroBackupManager.FREQ_DAILY)
    }
    var keep by remember { mutableStateOf(prefs.getInt(MeroBackupManager.KEY_KEEP, 5)) }
    var folder by remember { mutableStateOf(MeroBackupManager.folderLabel(context)) }
    var lastAt by remember { mutableStateOf(MeroBackupManager.lastBackupAt(context)) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }

    val dateFormat = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()) }

    val createBackup = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        status = null
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                runCatching { MeroBackupManager.exportTo(context, uri, includeMedia) }
                    .fold(
                        onSuccess = { s ->
                            lastAt = MeroBackupManager.lastBackupAt(context)
                            context.getString(
                                R.string.mero_backup_done,
                                Formatter.formatShortFileSize(context, s.bytes)
                            )
                        },
                        onFailure = { t ->
                            context.getString(
                                R.string.mero_backup_failed,
                                t.message ?: t.javaClass.simpleName
                            )
                        }
                    )
            }
            status = message
            busy = false
        }
    }

    val pickFolder = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        }
        val label = uri.lastPathSegment?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment.orEmpty()
        prefs.edit()
            .putString(MeroBackupManager.KEY_FOLDER_URI, uri.toString())
            .putString(MeroBackupManager.KEY_FOLDER_NAME, label)
            .apply()
        folder = label
        if (autoEnabled) MeroBackupManager.schedule(context, frequency)
    }

    val pickRestoreFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? -> if (uri != null) pendingRestore = uri }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = colors.elevatedBar,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(WuppRadius.XXLarge),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(colors.brightGreen.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudUpload,
                        contentDescription = null,
                        tint = colors.brightGreen,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.mero_backup_title),
                    fontSize = WuppTextSize.TitleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (lastAt > 0) {
                        stringResource(R.string.mero_backup_last, dateFormat.format(Date(lastAt)))
                    } else {
                        stringResource(R.string.mero_backup_none_yet)
                    },
                    fontSize = WuppTextSize.BodySmall,
                    color = colors.textSecondary
                )

                BackupActionRow(
                    title = stringResource(R.string.mero_backup_now),
                    subtitle = stringResource(R.string.mero_backup_now_sub),
                    enabled = !busy,
                    onClick = { createBackup.launch(MeroBackupManager.suggestedFileName()) }
                )

                BackupSwitchRow(
                    title = stringResource(R.string.mero_backup_include_media),
                    subtitle = stringResource(R.string.mero_backup_include_media_sub),
                    checked = includeMedia,
                    enabled = !busy,
                    onCheckedChange = {
                        includeMedia = it
                        prefs.edit().putBoolean(MeroBackupManager.KEY_INCLUDE_MEDIA, it).apply()
                    }
                )

                BackupActionRow(
                    title = stringResource(R.string.mero_backup_restore),
                    subtitle = stringResource(R.string.mero_backup_restore_sub),
                    enabled = !busy,
                    onClick = { pickRestoreFile.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) }
                )

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.mero_backup_auto),
                    fontSize = WuppTextSize.Body,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                BackupSwitchRow(
                    title = stringResource(R.string.mero_backup_auto_title),
                    subtitle = stringResource(R.string.mero_backup_auto_sub),
                    checked = autoEnabled,
                    enabled = !busy,
                    onCheckedChange = { on ->
                        autoEnabled = on
                        prefs.edit().putBoolean(MeroBackupManager.KEY_AUTO, on).apply()
                        if (on && folder.isNotBlank()) {
                            MeroBackupManager.schedule(context, frequency)
                        } else if (!on) {
                            MeroBackupManager.cancelSchedule(context)
                        }
                    }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FrequencyChip(
                        text = stringResource(R.string.mero_backup_daily),
                        selected = frequency == MeroBackupManager.FREQ_DAILY,
                        onClick = {
                            frequency = MeroBackupManager.FREQ_DAILY
                            prefs.edit().putString(MeroBackupManager.KEY_FREQUENCY, frequency).apply()
                            if (autoEnabled) MeroBackupManager.schedule(context, frequency)
                        }
                    )
                    FrequencyChip(
                        text = stringResource(R.string.mero_backup_weekly),
                        selected = frequency == MeroBackupManager.FREQ_WEEKLY,
                        onClick = {
                            frequency = MeroBackupManager.FREQ_WEEKLY
                            prefs.edit().putString(MeroBackupManager.KEY_FREQUENCY, frequency).apply()
                            if (autoEnabled) MeroBackupManager.schedule(context, frequency)
                        }
                    )
                }

                BackupActionRow(
                    title = stringResource(R.string.mero_backup_folder),
                    subtitle = folder.ifBlank { stringResource(R.string.mero_backup_folder_none) },
                    enabled = !busy,
                    actionLabel = stringResource(R.string.mero_backup_choose_folder),
                    onClick = { pickFolder.launch(null) }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(3, 5, 10).forEach { n ->
                        FrequencyChip(
                            text = stringResource(R.string.mero_backup_keep_n, n),
                            selected = keep == n,
                            onClick = {
                                keep = n
                                prefs.edit().putInt(MeroBackupManager.KEY_KEEP, n).apply()
                            }
                        )
                    }
                }

                if (busy) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = colors.brightGreen
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = stringResource(R.string.mero_backup_working),
                            fontSize = WuppTextSize.BodySmall,
                            color = colors.textSecondary
                        )
                    }
                }
                status?.let {
                    Text(
                        text = it,
                        fontSize = WuppTextSize.BodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text(
                    text = stringResource(R.string.mero_backup_close),
                    color = colors.brightGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            containerColor = colors.elevatedBar,
            shape = RoundedCornerShape(WuppRadius.XXLarge),
            title = {
                Text(
                    text = stringResource(R.string.mero_backup_restore_warn_title),
                    fontSize = WuppTextSize.TitleLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.mero_backup_restore_warn),
                    fontSize = WuppTextSize.Body,
                    lineHeight = 20.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRestore = null
                        busy = true
                        status = null
                        scope.launch {
                            val failure = withContext(Dispatchers.IO) {
                                runCatching { MeroBackupManager.restoreFrom(context, uri) }
                                    .exceptionOrNull()
                            }
                            busy = false
                            if (failure == null) {
                                MeroBackupManager.restartApp(context)
                            } else {
                                status = context.getString(
                                    R.string.mero_backup_restore_failed,
                                    failure.message ?: failure.javaClass.simpleName
                                )
                            }
                        }
                    }
                ) {
                    Text(
                        text = stringResource(R.string.mero_backup_restore),
                        color = colors.brightGreen,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text(
                        text = stringResource(R.string.mero_backup_cancel),
                        color = colors.textSecondary
                    )
                }
            }
        )
    }
}

@Composable
private fun BackupActionRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    actionLabel: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WuppRadius.Large))
            .background(colors.appSurface.copy(alpha = 0.6f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = WuppTextSize.Body,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                fontSize = WuppTextSize.BodySmall,
                color = colors.textSecondary
            )
        }
        TextButton(onClick = onClick, enabled = enabled) {
            Text(
                text = actionLabel ?: stringResource(R.string.mero_backup_open),
                color = if (enabled) colors.brightGreen else colors.textSecondary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun BackupSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalWaColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(WuppRadius.Large))
            .background(colors.appSurface.copy(alpha = 0.6f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = WuppTextSize.Body,
                fontWeight = FontWeight.SemiBold,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                fontSize = WuppTextSize.BodySmall,
                color = colors.textSecondary
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun FrequencyChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalWaColors.current
    TextButton(
        onClick = onClick,
        modifier = Modifier
            .clip(RoundedCornerShape(WuppRadius.Large))
            .background(
                if (selected) colors.brightGreen.copy(alpha = 0.18f)
                else colors.appSurface.copy(alpha = 0.6f)
            )
    ) {
        Text(
            text = text,
            fontSize = WuppTextSize.BodySmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) colors.brightGreen else colors.textSecondary
        )
    }
}
