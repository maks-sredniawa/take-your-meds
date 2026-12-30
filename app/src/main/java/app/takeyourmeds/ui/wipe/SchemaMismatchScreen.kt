package app.takeyourmeds.ui.wipe

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.takeyourmeds.R
import app.takeyourmeds.SchemaMismatch
import app.takeyourmeds.data.preservedCopyArchiveName
import app.takeyourmeds.theme.Spacing
import app.takeyourmeds.ui.common.ConfirmDialog
import app.takeyourmeds.ui.support.SupportConfig
import app.takeyourmeds.ui.support.SupportRequest
import app.takeyourmeds.ui.support.sendSupportMail

/** The screen in front of a database this build cannot open, and the ways out of it (ADR-0001). */
@Composable
fun SchemaMismatchScreen(
    mismatch: SchemaMismatch,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SchemaMismatchViewModel =
        viewModel(factory = SchemaMismatchViewModel.factoryFor(mismatch.preservedCopy)),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker =
        rememberLauncherForActivityResult(CreateDocument("application/zip")) { destination ->
            if (destination != null) viewModel.save(destination.toString())
        }

    SchemaMismatchContent(
        mismatch = mismatch,
        state = state,
        onSave = {
            try {
                picker.launch(preservedCopyArchiveName(mismatch.preservedCopy))
            } catch (e: ActivityNotFoundException) {
                viewModel.pickerMissing()
            }
        },
        onWrite = { viewModel.mailHandedOff(context.sendSupportMail(SupportRequest.Bug)) },
        onContinue = onContinue,
        modifier = modifier,
    )
}

@Composable
internal fun SchemaMismatchContent(
    mismatch: SchemaMismatch,
    state: SchemaMismatchUiState,
    onSave: () -> Unit,
    onWrite: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.base, vertical = Spacing.block),
        verticalArrangement = Arrangement.spacedBy(Spacing.section),
    ) {
        Group {
            Text(
                text = stringResource(R.string.schema_mismatch_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Paragraph(R.string.schema_mismatch_loss)
            Paragraph(
                when {
                    mismatch.isDamaged -> R.string.schema_mismatch_unreadable
                    mismatch.isUnopenable -> R.string.schema_mismatch_unopenable
                    else -> R.string.schema_mismatch_body
                },
            )
            Paragraph(R.string.schema_mismatch_copy)
        }
        Group {
            Paragraph(R.string.schema_mismatch_save_hint)
            Button(
                onClick = onSave,
                enabled = state.save != CopySave.Saving,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.schema_mismatch_save_action))
            }
            when (state.save) {
                CopySave.Saved -> Status(stringResource(R.string.schema_mismatch_saved))
                CopySave.Failed -> Failure(stringResource(R.string.schema_mismatch_save_failed))
                CopySave.NoPicker -> Failure(stringResource(R.string.schema_mismatch_save_no_picker))
                CopySave.NotYet, CopySave.Saving -> Unit
            }
        }
        Group {
            Paragraph(R.string.schema_mismatch_mail_hint)
            OutlinedButton(onClick = onWrite, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.schema_mismatch_mail_action))
            }
            if (state.noMailApp) {
                SelectionContainer {
                    Failure(stringResource(R.string.support_no_mail_app_write_to, SupportConfig.SUPPORT_ADDRESS))
                }
            }
        }
        if (!mismatch.isUnopenable) {
            Group {
                Text(
                    text = stringResource(R.string.schema_mismatch_start_over_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                if (mismatch.isDamaged) {
                    StartFresh(enabled = state.save == CopySave.Saved, onStartFresh = onContinue)
                } else {
                    Paragraph(R.string.schema_mismatch_start_over)
                }
            }
            if (mismatch.wipeOnConsent) SchemaMismatchContinue(onContinue)
        }
    }
}

@Composable
private fun StartFresh(
    enabled: Boolean,
    onStartFresh: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    Paragraph(R.string.schema_mismatch_start_fresh_hint)
    OutlinedButton(onClick = { confirming = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.schema_mismatch_start_fresh_action))
    }
    if (confirming) {
        ConfirmDialog(
            title = stringResource(R.string.schema_mismatch_start_fresh_confirm_title),
            confirmLabel = stringResource(R.string.schema_mismatch_start_fresh_confirm),
            onConfirm = onStartFresh,
            onDismiss = { confirming = false },
        ) {
            Text(stringResource(R.string.schema_mismatch_start_fresh_confirm_body))
        }
    }
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight), content = content)
}

@Composable
private fun Paragraph(
    @StringRes text: Int,
) {
    Text(text = stringResource(text), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Status(
    text: String,
    color: Color = Color.Unspecified,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun Failure(text: String) = Status(text, MaterialTheme.colorScheme.error)
