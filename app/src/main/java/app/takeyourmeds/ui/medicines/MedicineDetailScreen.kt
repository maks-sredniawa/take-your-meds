package app.takeyourmeds.ui.medicines

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.takeyourmeds.R
import app.takeyourmeds.theme.Spacing
import app.takeyourmeds.ui.appViewModelExtras
import app.takeyourmeds.ui.common.ConfirmDialog
import app.takeyourmeds.ui.common.DetailScaffold
import app.takeyourmeds.ui.common.rememberTimeFormatter

@Composable
fun MedicineDetailScreen(
    medicineId: String,
    onEdit: () -> Unit,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MedicineDetailViewModel =
        viewModel(factory = MedicineDetailViewModel.factoryFor(medicineId), extras = appViewModelExtras()),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }

    // Navigating is a side effect, and Compose may run the body more than once.
    LaunchedEffect(state.gone) {
        if (state.gone) onDeleted()
    }

    val medicine = state.medicine
    DetailScaffold(
        title = medicine?.name ?: stringResource(R.string.medicine_detail_title),
        onBack = onBack,
        modifier = modifier,
        actions = {
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.action_edit))
            }
            IconButton(onClick = { confirmingDelete = true }) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
            }
        },
    ) { contentModifier ->
        if (medicine != null) {
            Column(
                modifier = contentModifier.verticalScroll(rememberScrollState()).padding(Spacing.base),
            ) {
                LabelledValue(stringResource(R.string.medicine_amount_label), medicine.amount)
                val format = rememberTimeFormatter()
                LabelledValue(
                    stringResource(R.string.schedule_times_label),
                    if (state.times.isEmpty()) {
                        stringResource(R.string.schedule_no_times)
                    } else {
                        stringResource(R.string.medicine_times, state.times.joinToString { format(it) })
                    },
                    Modifier.padding(top = Spacing.base),
                )
                medicine.note?.let { note ->
                    LabelledValue(
                        stringResource(R.string.medicine_note_label),
                        note,
                        Modifier.padding(top = Spacing.base),
                    )
                }
            }
        }
    }

    if (confirmingDelete) {
        DeleteMedicineDialog(
            hasTimes = state.times.isNotEmpty(),
            onConfirm = viewModel::delete,
            onDismiss = { confirmingDelete = false },
        )
    }
}

@Composable
private fun DeleteMedicineDialog(
    hasTimes: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        title = stringResource(R.string.medicine_delete_confirm_title),
        confirmLabel = stringResource(R.string.action_delete),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
    ) {
        Text(stringResource(R.string.medicine_delete_confirm_body))
        if (hasTimes) {
            Text(
                text = stringResource(R.string.medicine_delete_confirm_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.snug),
            )
        }
    }
}

@Composable
private fun LabelledValue(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(top = Spacing.hair),
        )
    }
}
