package com.aliazizdbab.cycleopstimer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.aliazizdbab.cycleopstimer.R
import com.aliazizdbab.cycleopstimer.ui.theme.IndustrialColors
import com.aliazizdbab.cycleopstimer.viewmodel.UpdateUiState

@Composable
fun UpdateDialog(
    updateState: UpdateUiState,
    onDismiss: () -> Unit,
    onDownloadAndInstall: () -> Unit,
    onOpenInstallPermission: () -> Unit
) {
    val release = updateState.availableRelease ?: return

    AlertDialog(
        onDismissRequest = { if (!updateState.isDownloading) onDismiss() },
        containerColor = IndustrialColors.Surface,
        title = {
            Text(
                text = stringResource(R.string.update_available_title, release.tagName),
                style = MaterialTheme.typography.titleLarge,
                color = IndustrialColors.TextPrimary
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.update_release_notes),
                    style = MaterialTheme.typography.labelLarge,
                    color = IndustrialColors.TextSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp, max = 220.dp)
                        .background(IndustrialColors.Background, RoundedCornerShape(10.dp))
                        .border(1.dp, IndustrialColors.Border, RoundedCornerShape(10.dp))
                        .padding(12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = release.releaseNotes.ifBlank { stringResource(R.string.update_no_notes) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = IndustrialColors.TextPrimary
                    )
                }

                if (updateState.isDownloading) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.update_downloading, updateState.downloadProgress),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LinearProgressIndicator(
                        progress = { updateState.downloadProgress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (updateState.needsInstallPermission) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.update_install_permission_needed),
                        style = MaterialTheme.typography.bodyMedium,
                        color = IndustrialColors.Warning
                    )
                }

                updateState.downloadError?.let { err ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodyMedium,
                        color = IndustrialColors.Danger
                    )
                }
            }
        },
        confirmButton = {
            if (updateState.needsInstallPermission) {
                Button(onClick = onOpenInstallPermission) {
                    Text(stringResource(R.string.update_open_settings))
                }
            } else {
                Button(
                    onClick = onDownloadAndInstall,
                    enabled = !updateState.isDownloading
                ) {
                    Text(stringResource(R.string.update_download_install))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !updateState.isDownloading
            ) {
                Text(stringResource(R.string.close))
            }
        }
    )
}
