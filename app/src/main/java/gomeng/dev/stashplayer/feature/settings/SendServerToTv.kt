package gomeng.dev.stashplayer.feature.settings

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.StashSettingsRepository
import gomeng.dev.stashplayer.core.network.StashTvPairingCode
import gomeng.dev.stashplayer.core.network.StashTvPairingResult
import gomeng.dev.stashplayer.core.network.StashTvPairingTransfer
import gomeng.dev.stashplayer.core.network.pairSavedStashProfileWithTv
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private data class PairingConfirmationDecision(
    val persist: Boolean,
)

private class PairingConfirmation(val serverName: String) {
    val decision = CompletableDeferred<PairingConfirmationDecision?>()
}

internal data class TvPairingAction(
    val enabled: Boolean,
    val progressMessage: Int?,
    val resultMessage: Int?,
    val onClick: () -> Unit,
)

@Composable
internal fun SendServerToTv(savedProfile: StashServerProfile?, repository: StashSettingsRepository) {
    val action = rememberTvPairingAction(savedProfile != null, repository)
    OutlinedButton(enabled = action.enabled, onClick = action.onClick) {
        Text(stringResource(action.progressMessage ?: R.string.tv_pairing_scan))
    }
    action.resultMessage?.let { Text(stringResource(it)) }
}

@Composable
internal fun rememberTvPairingAction(
    hasSavedProfile: Boolean,
    repository: StashSettingsRepository,
): TvPairingAction {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasCamera = remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var resultMessage by remember { mutableStateOf<Int?>(null) }
    var confirmation by remember { mutableStateOf<PairingConfirmation?>(null) }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        scanning = false
        val contents = result.contents ?: return@rememberLauncherForActivityResult
        val code = StashTvPairingCode.parse(contents)
        if (code == null) {
            resultMessage = R.string.tv_pairing_invalid
        } else {
            progress = R.string.tv_pairing_connecting
            resultMessage = null
            scope.launch {
                var sentSessionOnly = false
                try {
                    val profile = repository.savedServerProfile.first() ?: error("No saved server profile")
                    val result = context.pairSavedStashProfileWithTv(code) { remainingMs ->
                        withContext(Dispatchers.Main) {
                            val request = PairingConfirmation(profile.name)
                            confirmation = request
                            val decision = try {
                                withTimeoutOrNull(remainingMs) { request.decision.await() }
                            } finally {
                                confirmation = null
                            }
                            if (decision == null) {
                                if (!request.decision.isCompleted) {
                                    resultMessage = R.string.tv_pairing_confirmation_expired
                                }
                                null
                            } else {
                                sentSessionOnly = !decision.persist
                                progress = R.string.tv_pairing_sending
                                StashTvPairingTransfer(profile = profile, persist = decision.persist)
                            }
                        }
                    }
                    when (result) {
                        StashTvPairingResult.Saved -> resultMessage = R.string.tv_pairing_saved
                        StashTvPairingResult.SessionOnly -> resultMessage = R.string.tv_pairing_connected_session_only
                        StashTvPairingResult.Rejected -> resultMessage = R.string.tv_pairing_rejected
                        null -> Unit
                    }
                } catch (failure: CancellationException) {
                    throw failure
                } catch (_: Exception) {
                    resultMessage = if (sentSessionOnly) {
                        R.string.tv_pairing_session_only_failed
                    } else {
                        R.string.tv_pairing_send_failed
                    }
                } finally {
                    progress = null
                }
            }
        }
    }
    confirmation?.let { request ->
        var sessionOnly by remember(request) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { request.decision.complete(null) },
            title = { Text(stringResource(R.string.tv_pairing_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.tv_pairing_confirm_message, request.serverName))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = sessionOnly,
                                role = Role.Checkbox,
                                onValueChange = { sessionOnly = it },
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(
                            checked = sessionOnly,
                            onCheckedChange = null,
                        )
                        Text(stringResource(R.string.tv_pairing_session_only))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { request.decision.complete(PairingConfirmationDecision(persist = !sessionOnly)) }) {
                    Text(stringResource(R.string.tv_pairing_confirm_send))
                }
            },
            dismissButton = {
                TextButton(onClick = { request.decision.complete(null) }) {
                    Text(stringResource(R.string.tv_pairing_cancel))
                }
            },
        )
    }
    return TvPairingAction(
        enabled = hasSavedProfile && hasCamera && progress == null && !scanning,
        progressMessage = progress,
        resultMessage = resultMessage,
        onClick = {
            scanning = true
            resultMessage = null
            scanner.launch(
                ScanOptions()
                    .setCaptureActivity(TvPairingScannerActivity::class.java)
                    .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                    .setOrientationLocked(false)
                    .setPrompt(context.getString(R.string.tv_pairing_scan_prompt))
                    .setBeepEnabled(false),
            )
        },
    )
}
