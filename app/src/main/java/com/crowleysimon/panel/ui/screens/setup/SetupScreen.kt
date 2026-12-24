package com.crowleysimon.panel.ui.screens.setup

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.crowleysimon.family.ui.components.DpadList
import com.crowleysimon.family.ui.components.FocusableRow
import com.crowleysimon.family.ui.components.Hint
import com.crowleysimon.family.ui.components.HintBar
import com.crowleysimon.family.ui.components.ScreenHeader
import com.crowleysimon.family.ui.input.numberedSemantics
import com.crowleysimon.family.ui.input.shortcutNumberFor
import com.crowleysimon.panel.R
import com.crowleysimon.panel.settings.GrantStatus
import com.crowleysimon.panel.setup.SETUP_ROW_COUNT
import com.crowleysimon.panel.setup.SetupOutcome
import com.crowleysimon.panel.setup.SetupUiState
import com.crowleysimon.panel.setup.keyLabelRes
import com.crowleysimon.panel.setup.setupActivate
import com.crowleysimon.panel.ui.collectAsCompatState
import com.crowleysimon.panel.ui.components.ListOverflowMarker
import com.crowleysimon.panel.ui.nav.AppController
import com.crowleysimon.panel.ui.nav.HardwareKey

@Composable
fun SetupScreen(
    controller: AppController,
    onSetupOutcome: (SetupOutcome) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: SetupViewModel = hiltViewModel()
    val grants by viewModel.grants.collectAsCompatState()
    val configuredKey by viewModel.configuredKeyCode.collectAsCompatState()
    val learningActive by viewModel.learning.collectAsCompatState()
    val learnedKey by viewModel.learnedKey.collectAsCompatState()
    val saveError by viewModel.saveError.collectAsCompatState()
    var selectedIndex by rememberSaveable { mutableIntStateOf(0) }

    val state = SetupUiState(
        grants = grants,
        learningActive = learningActive,
        learnedKey = learnedKey,
        savedKey = configuredKey,
        saveError = saveError,
    )

    // Call/# are gated off while learning, so advertising them would leave two
    // inert hints. The live control is OK on the button row: stop while waiting,
    // save once a key is captured.
    val hints = if (learningActive) {
        listOf(
            Hint(
                stringResource(R.string.key_ok),
                stringResource(if (learnedKey == null) R.string.hint_stop else R.string.hint_save),
            ) {
                onSetupOutcome(setupActivate(state, 4))
            },
        )
    } else {
        listOf(
            Hint(stringResource(R.string.key_call), stringResource(R.string.common_other_page)) {
                controller.handleKey(HardwareKey.Call)
            },
            Hint("#", stringResource(R.string.common_settings)) {
                controller.handleKey(HardwareKey.Pound)
            },
        )
    }

    // The capture session only makes sense while this screen is up: leaving it
    // (Back, an interruption dropping the stack) ends learning, or the gate in
    // AppController keeps swallowing Call/# with no route back here to stop it.
    // A configuration change (night mode, font size, locale) also disposes this
    // composition, but it rebuilds the same screen rather than leaving it, so
    // the in-progress capture must survive it.
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        onDispose {
            if (activity?.isChangingConfigurations != true) {
                onSetupOutcome(SetupOutcome.StopLearning)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.title_setup))
        SetupContent(
            grants = grants,
            learningActive = learningActive,
            learnedKey = learnedKey,
            saveError = saveError,
            savedKey = configuredKey,
            selectedIndex = selectedIndex,
            onSelectedIndexChange = { selectedIndex = it },
            onActivate = { index -> onSetupOutcome(setupActivate(state, index)) },
            modifier = Modifier.weight(1f),
        )
        HintBar(hints = hints)
    }
}

/** Internal (not private) so the JVM gate's SetupContentTest can drive it directly. */
@Composable
internal fun SetupContent(
    grants: GrantStatus,
    learningActive: Boolean,
    learnedKey: Int?,
    savedKey: Int,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    onActivate: (Int) -> Unit,
    modifier: Modifier = Modifier,
    saveError: Int? = null,
) {
    val grantRows = listOf(
        Triple(0, R.string.setup_grant_notification, grants.notificationAccess),
        Triple(1, R.string.setup_grant_dnd, grants.dndAccess),
        Triple(2, R.string.setup_grant_write, grants.canWriteSettings),
        Triple(3, R.string.setup_grant_accessibility, grants.accessibilityEnabled),
    )

    val listState = rememberLazyListState()
    Column(modifier = modifier) {
        DpadList(
            items = (0 until SETUP_ROW_COUNT).toList(),
            keyOf = { it },
            selectedIndex = selectedIndex,
            onSelectedIndexChange = onSelectedIndexChange,
            onConfirm = { onActivate(it) },
            modifier = Modifier.weight(1f),
            listState = listState,
            numberedItems = SETUP_ROW_COUNT,
            row = { index, focused ->
                FocusableRow(
                    focused = focused,
                    shortcutNumber = shortcutNumberFor(index),
                    hideShortcutSemantics = true,
                    modifier = Modifier.testTag("setup_row_$index"),
                    onClick = { onActivate(index) },
                ) {
                    if (index <= 3) {
                        val (rowIndex, labelRes, granted) = grantRows[index]
                        val labelText = stringResource(labelRes)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier
                                    .weight(1f)
                                    .numberedSemantics(rowIndex, labelText),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (granted) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                    )
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = stringResource(
                                        if (granted) R.string.setup_granted else R.string.setup_pending,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (granted) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    } else {
                        ButtonRow(
                            learningActive = learningActive,
                            learnedKey = learnedKey,
                            saveError = saveError,
                            savedKey = savedKey,
                            accessibilityGranted = grants.accessibilityEnabled,
                        )
                    }
                }
            },
        )
        ListOverflowMarker(listState = listState, itemCount = SETUP_ROW_COUNT)
    }
}

@Composable
private fun ButtonRow(
    learningActive: Boolean,
    learnedKey: Int?,
    savedKey: Int,
    saveError: Int?,
    accessibilityGranted: Boolean,
) {
    Column {
        val keyLabel = stringResource(R.string.setup_key_label)
        Text(
            text = keyLabel,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.numberedSemantics(4, keyLabel),
        )
        Text(
            text = keyRowStatus(learningActive, learnedKey, savedKey, accessibilityGranted),
            style = MaterialTheme.typography.bodySmall,
            color = if (accessibilityGranted) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
        )
        if (learningActive && learnedKey == null) {
            Text(
                text = stringResource(R.string.setup_key_fallback),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (saveError != null) {
            Text(
                text = stringResource(saveError),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        if (!accessibilityGranted) {
            Text(
                text = stringResource(R.string.setup_key_needs_accessibility),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun keyRowStatus(
    learningActive: Boolean,
    learnedKey: Int?,
    savedKey: Int,
    accessibilityGranted: Boolean,
): String = when {
    learningActive && learnedKey != null ->
        stringResource(R.string.setup_key_found, keyDisplayName(learnedKey))

    learningActive -> stringResource(R.string.setup_key_listening)

    savedKey != -1 -> stringResource(R.string.setup_key_saved, keyDisplayName(savedKey))

    !accessibilityGranted -> stringResource(R.string.setup_key_unset_needs_accessibility)

    else -> stringResource(R.string.setup_key_unset)
}

/**
 * Resolves a key's resource label; only the unknown fallback carries the numeric
 * keycode placeholder. The English lives in strings.xml, not here.
 */
@Composable
private fun keyDisplayName(keyCode: Int): String {
    val label = keyLabelRes(keyCode)
    return if (label == R.string.key_unknown) {
        stringResource(label, keyCode)
    } else {
        stringResource(label)
    }
}
