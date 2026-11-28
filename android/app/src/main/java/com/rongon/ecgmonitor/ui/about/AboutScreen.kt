package com.rongon.ecgmonitor.ui.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rongon.ecgmonitor.BuildConfig
import com.rongon.ecgmonitor.R

@Composable
fun AboutScreen() {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
        Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.bodySmall)
        DisclaimerCard()
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.about_project), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.about_project_text))
                Text(stringResource(R.string.about_student))
                Text(stringResource(R.string.about_student_id))
                Text(stringResource(R.string.about_dept))
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.about_models), style = MaterialTheme.typography.titleSmall)
                TableRow(stringResource(R.string.model_col_model), stringResource(R.string.model_col_result), header = true)
                HorizontalDivider()
                TableRow(stringResource(R.string.model_quality), stringResource(R.string.model_quality_result))
                TableRow(stringResource(R.string.model_beat), stringResource(R.string.model_beat_result))
                TableRow(stringResource(R.string.model_rhythm), stringResource(R.string.model_rhythm_result))
                Text(stringResource(R.string.about_models_note), style = MaterialTheme.typography.bodySmall)
            }
        }
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.about_privacy), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.about_privacy_text))
            }
        }
    }
}

/** Prominent "not a medical device" notice (also shown on first launch). */
@Composable
fun DisclaimerCard() {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = null)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.disclaimer_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.disclaimer_text))
            }
        }
    }
}

@Composable
private fun TableRow(left: String, right: String, header: Boolean = false) {
    val weight = if (header) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(left, Modifier.weight(1f), fontWeight = weight, style = MaterialTheme.typography.bodyMedium)
        Text(right, Modifier.weight(1.6f), fontWeight = weight, style = MaterialTheme.typography.bodyMedium)
    }
}
