package com.namnh.nichee.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.namnh.nichee.R
import com.namnh.nichee.core.ui.theme.LocalNicheeThemeTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun defaultBackupFileName(nowMs: Long = System.currentTimeMillis()): String {
    val stamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs))
    return "nichee-backup-$stamp.json"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreSheet(busy: Boolean, onExportClick: () -> Unit, onRestoreClick: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.backup_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.backup_privacy_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (busy) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            BackupActionTile(
                icon = Icons.Rounded.FileUpload,
                title = stringResource(R.string.backup_export_title),
                subtitle = stringResource(R.string.backup_export_subtitle),
                enabled = !busy,
                onClick = onExportClick,
            )
            BackupActionTile(
                icon = Icons.Rounded.FileDownload,
                title = stringResource(R.string.backup_restore_title),
                subtitle = stringResource(R.string.backup_restore_subtitle),
                enabled = !busy,
                onClick = onRestoreClick,
            )
        }
    }
}

@Composable
private fun BackupActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = LocalNicheeThemeTokens.current.sectionTitleColor
                ?: MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun RestoreBackupConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = stringResource(R.string.backup_restore_confirm_title)) },
        text = { Text(text = stringResource(R.string.backup_restore_confirm_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = stringResource(R.string.backup_restore_action),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun BackupFeedbackDialog(feedback: BackupUiFeedback, onDismiss: () -> Unit) {
    val (title, body) = when (feedback) {
        is BackupUiFeedback.ExportSuccess -> {
            val s = feedback.summary
            stringResource(R.string.backup_export_done_title) to stringResource(
                R.string.backup_summary_detail,
                s.playlistCount,
                s.favoriteCount,
                s.trackOverrideCount + s.folderAliasCount,
                s.playHistoryCount,
                s.customEqPresetCount,
            )
        }
        is BackupUiFeedback.RestoreSuccess -> {
            val s = feedback.summary
            stringResource(R.string.backup_restore_done_title) to stringResource(
                R.string.backup_summary_detail,
                s.playlistCount,
                s.favoriteCount,
                s.trackOverrideCount + s.folderAliasCount,
                s.playHistoryCount,
                s.customEqPresetCount,
            )
        }
        is BackupUiFeedback.Failure -> {
            val titleRes = if (feedback.isExport) {
                R.string.backup_export_failed_title
            } else {
                R.string.backup_restore_failed_title
            }
            val msg = feedback.reason.ifBlank { stringResource(R.string.backup_generic_error) }
            stringResource(titleRes) to msg
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title) },
        text = { Text(text = body) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.action_close))
            }
        },
    )
}
