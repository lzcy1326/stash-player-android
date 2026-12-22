package gomeng.dev.stashplayer.feature.tv

import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.app.LocalStashSession
import gomeng.dev.stashplayer.app.LocalStashSessionOrNull
import gomeng.dev.stashplayer.app.StashSession
import gomeng.dev.stashplayer.core.local.LibraryStorage
import gomeng.dev.stashplayer.core.local.StashLocalLibraryRepository
import gomeng.dev.stashplayer.core.local.libraryStorage
import gomeng.dev.stashplayer.core.network.StashGraphQlClient
import gomeng.dev.stashplayer.core.network.StashHttpClient
import gomeng.dev.stashplayer.core.network.StashLoginClient
import gomeng.dev.stashplayer.core.network.StashServerAuthMode
import gomeng.dev.stashplayer.core.network.StashServerProfile
import gomeng.dev.stashplayer.core.network.StashSettingsRepository
import gomeng.dev.stashplayer.core.network.localStorageScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.net.URI
import java.util.concurrent.TimeUnit

internal const val TvDemoServerUrl = "http://10.0.2.2:18772"

class StashTvActivity : ComponentActivity() {
    private var backgroundEpoch by mutableStateOf(0)

    override fun onStop() {
        super.onStop()
        backgroundEpoch++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val demoProfile = if (
            applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 &&
            Build.HARDWARE in setOf("ranchu", "goldfish") &&
            intent.getBooleanExtra("demo", false)
        ) {
            StashServerProfile(baseUrl = TvDemoServerUrl, authMode = StashServerAuthMode.None)
        } else {
            null
        }
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFABE1FF),
                    onPrimary = Color(0xFF122838),
                    background = Color(0xFF111820),
                    surface = Color(0xFF202C37),
                    onSurface = Color(0xFFF4F8FC),
                    onSurfaceVariant = Color(0xFFB3C1CD),
                ),
            ) {
                StashTvApp(demoProfile, backgroundEpoch)
            }
        }
    }
}

@Composable
private fun StashTvApp(demoProfile: StashServerProfile?, backgroundEpoch: Int) {
    val context = LocalContext.current
    val repository = remember(context) { StashSettingsRepository(context.applicationContext) }
    var initialized by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<StashServerProfile?>(null) }
    var activeProfile by remember { mutableStateOf<StashServerProfile?>(null) }
    var storage by remember { mutableStateOf<LibraryStorage?>(null) }
    var temporarySession by remember { mutableStateOf(false) }
    val appScope = rememberCoroutineScope()
    val privacy = remember(context) { TvPinStore(context.applicationContext) }
    var enabled by remember { mutableStateOf(privacy.enabled) }
    var unlockedEpoch by remember { mutableStateOf(-1) }
    var page by remember { mutableStateOf(TvPrivacyPage.Home) }
    var pendingPin by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<Int?>(null) }
    var lockedUntil by remember { androidx.compose.runtime.mutableLongStateOf(privacy.lockedUntil) }
    val locked = enabled && unlockedEpoch != backgroundEpoch
    val activity = context as ComponentActivity

    LaunchedEffect(backgroundEpoch) {
        pendingPin = ""
        pinError = null
        if (locked) page = TvPrivacyPage.Home
    }

    androidx.compose.runtime.SideEffect {
        val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
        if (enabled) activity.window.addFlags(flag) else activity.window.clearFlags(flag)
    }

    fun show(next: TvPrivacyPage) {
        pinError = null
        page = next
    }

    BackHandler(page != TvPrivacyPage.Home || locked) {
        when {
            locked -> activity.finish()
            page == TvPrivacyPage.Settings -> show(TvPrivacyPage.Home)
            page == TvPrivacyPage.Privacy || page == TvPrivacyPage.Server ||
                page == TvPrivacyPage.Update -> show(TvPrivacyPage.Settings)
            else -> {
                pendingPin = ""
                show(TvPrivacyPage.Privacy)
            }
        }
    }
    BackHandler(enabled = temporarySession && page == TvPrivacyPage.Home && !locked) {
        activity.finish()
    }

    LaunchedEffect(repository) {
        val saved = demoProfile ?: repository.savedServerProfile.first()
        storage = context.libraryStorage(saved)
        profile = saved
        activeProfile = saved
        initialized = true
        if (saved != null && (saved.fallbackBaseUrl.isNotBlank() || saved.hasPasswordSessionCredentials())) {
            try {
                val connected = connectTvServer(saved)
                if (profile == saved) activeProfile = connected.active
            } catch (failure: CancellationException) {
                throw failure
            } catch (_: Exception) {
                // The library can still show its connection error and let the user retry or edit.
            }
        }
    }

    LaunchedEffect(initialized, profile, temporarySession) {
        if (!initialized) return@LaunchedEffect
        val current = profile
        storage = if (temporarySession && current != null) {
            LibraryStorage(id = "temp_${current.localStorageScope()}", legacy = false)
        } else {
            context.libraryStorage(current)
        }
    }

    TvScreen {
        val server = profile
        val visiblePage = if (locked) TvPrivacyPage.Unlock else page
        val pinTitle = when (visiblePage) {
            TvPrivacyPage.Unlock -> R.string.tv_pin_unlock
            TvPrivacyPage.Change, TvPrivacyPage.Disable -> R.string.tv_pin_current
            TvPrivacyPage.Create -> R.string.tv_pin_create
            TvPrivacyPage.Confirm -> R.string.tv_pin_confirm
            else -> null
        }
        when {
            pinTitle != null -> key(visiblePage, backgroundEpoch) {
                TvPinScreen(
                    title = stringResource(pinTitle),
                    exitHint = stringResource(if (locked) R.string.tv_pin_exit else R.string.tv_pin_cancel),
                    error = pinError?.let { stringResource(it) },
                    lockedUntil = if (visiblePage in listOf(TvPrivacyPage.Unlock, TvPrivacyPage.Change, TvPrivacyPage.Disable)) lockedUntil else 0L,
                ) { pin ->
                    try {
                        when (visiblePage) {
                            TvPrivacyPage.Create -> {
                                pendingPin = pin
                                show(TvPrivacyPage.Confirm)
                            }
                            TvPrivacyPage.Confirm -> {
                                if (pin == pendingPin) {
                                    privacy.save(pin)
                                    enabled = true
                                    lockedUntil = 0L
                                    unlockedEpoch = -1
                                    show(TvPrivacyPage.Home)
                                } else {
                                    show(TvPrivacyPage.Create)
                                    pinError = R.string.tv_pin_mismatch
                                }
                                pendingPin = ""
                            }
                            else -> {
                                val valid = privacy.verify(pin)
                                lockedUntil = privacy.lockedUntil
                                if (!valid) {
                                    pinError = R.string.tv_pin_wrong
                                } else when (visiblePage) {
                                    TvPrivacyPage.Unlock -> {
                                        pendingPin = ""
                                        unlockedEpoch = backgroundEpoch
                                        show(TvPrivacyPage.Home)
                                    }
                                    TvPrivacyPage.Change -> show(TvPrivacyPage.Create)
                                    TvPrivacyPage.Disable -> {
                                        privacy.disable()
                                        enabled = false
                                        show(TvPrivacyPage.Privacy)
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    } catch (_: Exception) {
                        pinError = R.string.tv_pin_error
                    }
                }
            }
            page == TvPrivacyPage.Settings -> TvSettingsChoices(
                R.string.tv_settings,
                buildList {
                    add(R.string.tv_server to { show(TvPrivacyPage.Server) })
                    add(R.string.tv_privacy to { show(TvPrivacyPage.Privacy) })
                    add(R.string.tv_check_update to { show(TvPrivacyPage.Update) })
                    if (temporarySession) {
                        add(R.string.tv_exit_temporary_session to {
                            appScope.launch {
                                val saved = demoProfile ?: repository.savedServerProfile.first()
                                profile = saved
                                activeProfile = saved
                                temporarySession = false
                                show(TvPrivacyPage.Home)
                            }
                        })
                    }
                },
            )
            page == TvPrivacyPage.Update -> {
                val currentVersionName = remember(context) {
                    runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                    }.getOrDefault("")
                }
                TvUpdateScreen(
                    currentVersion = currentVersionName,
                    onBack = { show(TvPrivacyPage.Settings) },
                )
            }
            page == TvPrivacyPage.Privacy -> TvPrivacySettings(
                enabled = enabled,
                onToggle = { show(if (enabled) TvPrivacyPage.Disable else TvPrivacyPage.Create) },
                onChange = { show(TvPrivacyPage.Change) },
            )
            !initialized -> Text(stringResource(R.string.tv_loading))
            server == null || page == TvPrivacyPage.Server -> TvServerSetup(
                profile = if (temporarySession) null else server,
                onBack = if (server == null) null else ({ show(TvPrivacyPage.Settings) }),
                saveProfile = { if (demoProfile == null) repository.saveServerProfile(it) },
                clearProfile = { if (demoProfile == null) repository.clearServerProfile() },
                onConnected = {
                    profile = it.saved
                    activeProfile = it.active
                    temporarySession = !it.persisted
                    show(TvPrivacyPage.Home)
                },
            )
            else -> {
                val connected = activeProfile ?: server
                val currentStorage = storage
                if (currentStorage == null) {
                    Text(stringResource(R.string.tv_loading))
                } else {
                    key(currentStorage.id, connected) {
                        val library = remember(currentStorage.id) { StashLocalLibraryRepository(context, currentStorage) }
                        val session = StashSession(server, connected, library)
                        CompositionLocalProvider(
                            LocalStashSession provides session,
                            LocalStashSessionOrNull provides session,
                        ) {
                            TvHome(connected, onSettings = { show(TvPrivacyPage.Settings) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSettingsChoices(title: Int, choices: List<Pair<Int, () -> Unit>>) {
    val focus = remember(title) { FocusRequester() }
    LaunchedEffect(title) { focus.requestFocus() }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
        choices.forEachIndexed { index, (label, action) ->
            TvButton(stringResource(label), onClick = action,
                modifier = if (index == 0) Modifier.focusRequester(focus) else Modifier)
        }
    }
}

@Composable
private fun TvServerSetup(
    profile: StashServerProfile?,
    onBack: (() -> Unit)?,
    saveProfile: suspend (StashServerProfile) -> Unit,
    clearProfile: suspend () -> Unit,
    onConnected: (TvConnectedServer) -> Unit,
) {
    var address by remember(profile) { mutableStateOf(profile?.baseUrl.orEmpty()) }
    var apiKey by remember(profile) { mutableStateOf(profile?.apiKey.orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Int?>(null) }
    var showPairing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val addressFocus = remember { FocusRequester() }
    val keyFocus = remember { FocusRequester() }
    val connectFocus = remember { FocusRequester() }
    val pairFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    fun connect() {
        if (busy) return
        val draft = profile?.takeIf { address.trim() == it.baseUrl && apiKey.trim() == it.apiKey } ?: StashServerProfile(
            baseUrl = address.trim(),
            apiKey = apiKey.trim(),
            authMode = if (apiKey.isBlank()) StashServerAuthMode.None else StashServerAuthMode.ApiKey,
        )
        keyboard?.hide()
        error = null
        busy = true
        scope.launch {
            try {
                val connected = connectTvServer(draft)
                saveProfile(connected.saved)
                onConnected(connected)
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Exception) {
                error = tvConnectionError(failure)
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { pairFocus.requestFocus() }
    BackHandler(enabled = onBack != null) { onBack?.invoke() }
    if (showPairing) {
        TvServerPairingDialog(
            onDismiss = { showPairing = false },
            saveProfile = saveProfile,
            clearProfile = clearProfile,
            onConnected = onConnected,
        )
    }

    Column(
        Modifier.padding(horizontal = 48.dp, vertical = 24.dp).widthIn(max = 640.dp)
            .fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.tv_app_name), style = MaterialTheme.typography.headlineMedium)
        TvButton(
            stringResource(R.string.tv_show_pairing),
            onClick = {
                keyboard?.hide()
                showPairing = true
            },
            modifier = Modifier.focusRequester(pairFocus).focusProperties { down = addressFocus },
            enabled = !busy,
        )
        Text(stringResource(R.string.tv_setup_hint))
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text(stringResource(R.string.tv_address)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().focusRequester(addressFocus)
                .onTvTextFieldKeys(
                    onEdit = { keyboard?.show() },
                    onUp = { pairFocus.requestFocus() },
                    onDown = { keyFocus.requestFocus() },
                ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { keyFocus.requestFocus() }),
        )
        OutlinedTextField(
            value = apiKey,
            onValueChange = { apiKey = it },
            label = { Text(stringResource(R.string.tv_api_key)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().focusRequester(keyFocus)
                .onTvTextFieldKeys(
                    onEdit = { keyboard?.show() },
                    onUp = { addressFocus.requestFocus() },
                    onDown = { connectFocus.requestFocus() },
                ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                keyboard?.hide()
                connectFocus.requestFocus()
            }),
        )
        error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TvButton(
                stringResource(if (busy) R.string.tv_connecting else R.string.tv_connect),
                onClick = ::connect,
                modifier = Modifier.focusRequester(connectFocus).focusProperties { up = keyFocus },
            )
            if (onBack != null) TvButton(stringResource(R.string.tv_back), onClick = onBack)
        }
    }
}

@Composable
internal fun TvScreen(content: @Composable BoxScope.() -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center, content = content)
    }
}

internal data class TvConnectedServer(
    val saved: StashServerProfile,
    val active: StashServerProfile,
    val persisted: Boolean = true,
)

private val tvSetupHttpClient by lazy {
    StashHttpClient.shared.newBuilder().callTimeout(8, TimeUnit.SECONDS).build()
}

internal suspend fun connectTvServer(profile: StashServerProfile): TvConnectedServer {
    val primary = profile.normalizedBaseUrl()
    val fallback = profile.normalizedFallbackBaseUrl()
    val addresses = listOf(primary, fallback).filter(String::isNotBlank).distinct()
    require(primary.isNotBlank() && addresses.all(::validTvServerAddress))
    val saved = profile.copy(baseUrl = primary, fallbackBaseUrl = fallback)
    var lastFailure: Exception? = null
    for (address in addresses) {
        try {
            var active = saved.copy(baseUrl = address)
            if (active.hasPasswordSessionCredentials()) {
                val login = StashLoginClient(tvSetupHttpClient).loginWithPassword(address, active.username, active.password)
                active = active.copy(sessionCookie = login.sessionCookie)
            }
            check(StashGraphQlClient(active, tvSetupHttpClient).testConnection() != "unknown")
            return TvConnectedServer(saved.copy(sessionCookie = active.sessionCookie), active)
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Exception) {
            lastFailure = failure
        }
    }
    throw checkNotNull(lastFailure)
}

private fun validTvServerAddress(address: String): Boolean {
    val uri = runCatching { URI(address) }.getOrNull() ?: return false
    return (uri.scheme == "http" || uri.scheme == "https") && uri.host != null &&
        uri.userInfo == null && uri.query == null && uri.fragment == null && uri.port in -1..65535
}

internal fun tvConnectionError(failure: Exception): Int = when {
    failure is IllegalArgumentException -> R.string.tv_invalid_url
    failure.message.orEmpty().let {
        it.contains("HTTP 401") || it.contains("HTTP 403") || it.contains("unauthorized", ignoreCase = true)
    } -> R.string.tv_auth_error
    else -> R.string.tv_connection_error
}

internal fun Modifier.onTvTextFieldKeys(
    onEdit: () -> Unit,
    onUp: (() -> Unit)? = null,
    onDown: (() -> Unit)? = null,
): Modifier = onPreviewKeyEvent { event ->
    val nativeEvent = event.nativeKeyEvent
    val move = when (nativeEvent.keyCode) {
        KeyEvent.KEYCODE_DPAD_CENTER -> onEdit
        KeyEvent.KEYCODE_DPAD_UP -> onUp
        KeyEvent.KEYCODE_DPAD_DOWN -> onDown
        else -> null
    }
    if (move != null && nativeEvent.action == KeyEvent.ACTION_UP) move()
    move != null
}

@Composable
internal fun TvButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    translucent: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val colors = MaterialTheme.colorScheme
    val borderColor = when {
        focused -> Color.White
        selected -> colors.primary
        translucent -> Color.White.copy(alpha = 0.16f)
        else -> Color.Transparent
    }
    val borderWidth = when {
        focused -> 2.dp
        selected -> 1.5.dp
        translucent -> 1.dp
        else -> 2.dp
    }
    val containerColor = when {
        focused -> colors.primary
        selected -> colors.primary.copy(alpha = 0.24f)
        translucent -> Color.Black.copy(alpha = 0.48f)
        else -> colors.surface
    }
    val contentColor = when {
        focused -> colors.onPrimary
        selected -> colors.primary
        translucent -> Color.White
        else -> colors.onSurface
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.onFocusChanged { focused = it.isFocused }
            .border(borderWidth, borderColor, shape),
        shape = shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Text(label)
    }
}
