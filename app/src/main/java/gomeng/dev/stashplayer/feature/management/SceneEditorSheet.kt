package gomeng.dev.stashplayer.feature.management

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import gomeng.dev.stashplayer.R
import gomeng.dev.stashplayer.core.network.StashGraphQlClient
import gomeng.dev.stashplayer.core.network.StashSceneEditConflictException
import gomeng.dev.stashplayer.core.network.StashSceneEditor
import gomeng.dev.stashplayer.core.network.redactStashCredentialText
import gomeng.dev.stashplayer.core.ui.i18n.stashString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SceneEditorSheet(
    sceneId: String,
    client: StashGraphQlClient,
    onDismiss: () -> Unit,
    onSaved: (StashSceneEditor) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var reloadNonce by remember(sceneId) { mutableIntStateOf(0) }
    var loading by remember(sceneId) { mutableStateOf(true) }
    var saving by remember(sceneId) { mutableStateOf(false) }
    var original by remember(sceneId) { mutableStateOf<StashSceneEditor?>(null) }
    var title by remember(sceneId) { mutableStateOf("") }
    var details by remember(sceneId) { mutableStateOf("") }
    var tags by remember(sceneId) { mutableStateOf<List<String>>(emptyList()) }
    var tagInput by remember(sceneId) { mutableStateOf("") }
    var errorMessage by remember(sceneId) { mutableStateOf<String?>(null) }
    var conflictDetected by remember(sceneId) { mutableStateOf(false) }

    LaunchedEffect(sceneId, reloadNonce) {
        loading = true
        errorMessage = null
        conflictDetected = false
        try {
            val loaded = client.readSceneEditor(sceneId)
            original = loaded
            title = loaded.title
            details = loaded.details
            tags = loaded.tags.map { it.label }
            tagInput = ""
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            errorMessage = redactStashCredentialText(error.message ?: stashString(R.string.scene_editor_load_failed))
        } finally {
            loading = false
        }
    }

    fun appendPendingTags() {
        if (tagInput.isBlank()) return
        tags = mergeEditorTags(tags, tagInput)
        tagInput = ""
    }

    fun submitSave() {
        val loaded = original ?: return
        if (!canSaveEditor(title, saving)) return
        val mergedTags = mergeEditorTags(tags, tagInput)
        tags = mergedTags
        tagInput = ""
        saving = true
        errorMessage = null
        conflictDetected = false
        scope.launch {
            try {
                val saved = client.saveSceneEditor(
                    original = loaded,
                    title = title,
                    details = details,
                    tagNames = mergedTags,
                )
                onSaved(saved)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: StashSceneEditConflictException) {
                conflictDetected = true
                errorMessage = stashString(R.string.scene_editor_conflict)
            } catch (error: Throwable) {
                errorMessage = redactStashCredentialText(error.message ?: stashString(R.string.scene_editor_save_failed))
            } finally {
                saving = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stashString(R.string.scene_editor_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Button(
                    onClick = ::submitSave,
                    enabled = original != null && !loading && canSaveEditor(title, saving),
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(stashString(R.string.scene_editor_save))
                    }
                }
            }

            if (loading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            } else if (original == null) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    errorMessage?.let { message ->
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    TextButton(onClick = { reloadNonce += 1 }) {
                        Text(stashString(R.string.scene_editor_reload))
                    }
                }
            } else {
                errorMessage?.let { message ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f),
                        )
                        if (conflictDetected) {
                            TextButton(onClick = { reloadNonce += 1 }) {
                                Text(stashString(R.string.scene_editor_reload))
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stashString(R.string.scene_editor_field_title)) },
                    maxLines = 2,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text(stashString(R.string.scene_editor_field_details)) },
                    minLines = 2,
                    maxLines = 5,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = tagInput,
                        onValueChange = { tagInput = it },
                        label = { Text(stashString(R.string.scene_editor_field_tags)) },
                        singleLine = true,
                        enabled = !saving,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { appendPendingTags() }),
                        trailingIcon = {
                            IconButton(
                                onClick = ::appendPendingTags,
                                enabled = !saving && tagInput.isNotBlank(),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = stashString(R.string.scene_editor_add_tag),
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (tags.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            tags.forEach { tag ->
                                InputChip(
                                    selected = false,
                                    onClick = { if (!saving) tags = tags.filterNot { it == tag } },
                                    label = { Text(tag) },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
