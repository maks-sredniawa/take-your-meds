package app.takeyourmeds.ui.firstrun

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import app.takeyourmeds.R
import app.takeyourmeds.theme.Spacing

/** What the app does, where the data is, and ADR-0011's line. It asks for no permission. */
@Composable
fun FirstRunScreen(
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier) { insets ->
        Column(
            modifier =
                Modifier
                    .padding(insets)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Spacing.base, vertical = Spacing.block),
            verticalArrangement = Arrangement.spacedBy(Spacing.section),
        ) {
            Text(
                text = stringResource(R.string.first_run_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Group(R.string.first_run_what_title, R.string.first_run_what_body)
            Group(R.string.first_run_data_title, R.string.first_run_data_body)
            Group(R.string.first_run_medical_title, R.string.first_run_medical_body)
            Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.first_run_action))
            }
        }
    }
}

@Composable
private fun Group(
    @StringRes title: Int,
    @StringRes body: Int,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(text = stringResource(body), style = MaterialTheme.typography.bodyLarge)
    }
}
