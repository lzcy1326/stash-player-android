package gomeng.dev.stashplayer.feature.tv

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.StashTvPairingReceiver
import gomeng.dev.stashplayer.core.network.StashTvPairingResult
import gomeng.dev.stashplayer.core.network.stashTvPairingAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

private enum class TvPairingFailureStage { None, NotReceived, StashConnectFailed }

private fun formatPairingTargetHost(url: String): String? = runCatching {
    val uri = URI(url)
    val scheme = uri.scheme?.takeIf { it.isNotBlank() } ?: return@runCatching null
    val host = uri.host?.takeIf { it.isNotBlank() } ?: return@runCatching null
    if (uri.port > 0) "$scheme://$host:${uri.port}" else "$scheme://$host"
}.getOrNull()

@Composable
internal fun TvServerPairingDialog(
    onDismiss: () -> Unit,
    saveProfile: suspend (StashServerProfile) -> Unit,
    clearProfile: suspend () -> Unit,
    onConnected: (TvConnectedServer) -> Unit,
) {
    val context = LocalContext.current
    var attempt by remember { mutableIntStateOf(0) }
    var qr by remember { mutableStateOf<Bitmap?>(null) }
    var claimed by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var status by remember { mutableIntStateOf(R.string.tv_loading) }
    var error by remember { mutableStateOf<Int?>(null) }
    var tvIp by remember { mutableStateOf<String?>(null) }
    var receivedTarget by remember { mutableStateOf<String?>(null) }
    var failureStage by remember { mutableStateOf(TvPairingFailureStage.None) }
    var showTroubleshoot by remember { mutableStateOf(false) }
    val closeFocus = remember { FocusRequester() }
    val refreshFocus = remember { FocusRequester() }

    LaunchedEffect(attempt) {
        qr = null
        claimed = false
        status = R.string.tv_loading
        error = null
        tvIp = null
        receivedTarget = null
        failureStage = TvPairingFailureStage.None
        showTroubleshoot = false
        val address = context.stashTvPairingAddress()
        if (address == null) {
            status = R.string.tv_pairing_no_network
            return@LaunchedEffect
        }
        tvIp = address.hostAddress
        try {
            val connected = withContext(Dispatchers.IO) {
                StashTvPairingReceiver(address).use { receiver ->
                    val bitmap = BarcodeEncoder().encodeBitmap(receiver.code.encode(), BarcodeFormat.QR_CODE, 420, 420)
                    withContext(Dispatchers.Main) {
                        qr = bitmap
                        status = R.string.tv_pairing_waiting
                    }
                    var saved: TvConnectedServer? = null
                    receiver.receive(onClaimChanged = { value ->
                        withContext(Dispatchers.Main) { claimed = value }
                    }) { transfer ->
                        withContext(Dispatchers.Main) {
                            checking = true
                            error = null
                            receivedTarget = formatPairingTargetHost(transfer.profile.normalizedBaseUrl())
                            failureStage = TvPairingFailureStage.None
                            showTroubleshoot = false
                        }
                        try {
                            val result = connectTvServer(transfer.profile)
                            if (transfer.persist) {
                                saveProfile(result.saved)
                            } else {
                                clearProfile()
                            }
                            saved = result.copy(persisted = transfer.persist)
                            if (transfer.persist) {
                                StashTvPairingResult.Saved
                            } else {
                                StashTvPairingResult.SessionOnly
                            }
                        } catch (failure: CancellationException) {
                            throw failure
                        } catch (failure: Exception) {
                            withContext(Dispatchers.Main) {
                                failureStage = TvPairingFailureStage.StashConnectFailed
                                error = tvConnectionError(failure)
                                checking = false
                            }
                            StashTvPairingResult.Rejected
                        }
                    }
                    saved
                }
            }
            if (connected != null) {
                onConnected(connected)
            } else {
                qr = null
                status = R.string.tv_pairing_expired
                if (failureStage == TvPairingFailureStage.None) {
                    failureStage = TvPairingFailureStage.NotReceived
                }
            }
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            qr = null
            checking = false
            status = R.string.tv_pairing_start_failed
        }
    }

    LaunchedEffect(checking) {
        if (!checking) closeFocus.requestFocus()
    }
    Dialog(
        onDismissRequest = { if (!checking) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !checking,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Row(
                Modifier.widthIn(max = 760.dp).padding(28.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                qr?.let {
                    val masked = claimed || checking
                    val preview = remember(it, masked) {
                        // Downsample below a QR module grid, including on Android 11 where Compose blur is unavailable.
                        (if (masked) Bitmap.createScaledBitmap(it, 10, 10, true) else it).asImageBitmap()
                    }
                    Image(
                        bitmap = preview,
                        contentDescription = if (masked) null else stringResource(R.string.tv_pairing_title),
                        modifier = Modifier.size(230.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.tv_pairing_title), style = MaterialTheme.typography.titleLarge)
                    tvIp?.let { ip ->
                        Text(
                            stringResource(R.string.tv_pairing_local_ip, ip),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val headlineRes = when {
                        checking -> R.string.tv_connecting
                        claimed -> R.string.tv_pairing_scanned
                        failureStage == TvPairingFailureStage.StashConnectFailed -> R.string.tv_pairing_stage_stash_failed
                        failureStage == TvPairingFailureStage.NotReceived -> R.string.tv_pairing_stage_not_received
                        else -> status
                    }
                    val isErrorHeadline = !checking && !claimed && failureStage != TvPairingFailureStage.None
                    Text(
                        stringResource(headlineRes),
                        color = if (isErrorHeadline) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    if (failureStage == TvPairingFailureStage.StashConnectFailed) {
                        receivedTarget?.let { target ->
                            Text(
                                stringResource(R.string.tv_pairing_target_server, target),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                        Text(
                            stringResource(R.string.tv_pairing_hint_stash_failed),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (failureStage == TvPairingFailureStage.NotReceived || showTroubleshoot) {
                        Text(
                            stringResource(R.string.tv_pairing_hint_not_received),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        TvButton(
                            stringResource(R.string.tv_back),
                            onClick = onDismiss,
                            modifier = Modifier.focusRequester(closeFocus),
                            enabled = !checking,
                        )
                        TvButton(
                            stringResource(R.string.tv_pairing_refresh),
                            onClick = { attempt++ },
                            modifier = Modifier.focusRequester(refreshFocus),
                            enabled = !checking,
                        )
                        if (!checking && failureStage == TvPairingFailureStage.None && qr != null) {
                            TvButton(
                                stringResource(if (showTroubleshoot) R.string.tv_pairing_hide_help else R.string.tv_pairing_troubleshoot),
                                onClick = { showTroubleshoot = !showTroubleshoot },
                            )
                        }
                    }
                }
            }
        }
    }
}
