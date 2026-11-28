package com.rongon.ecgmonitor.ui.common

import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import com.rongon.ecgmonitor.R
import com.rongon.ecgmonitor.util.Permissions

/** Permission state that is re-checked every time the screen resumes (e.g. back from Settings). */
@Composable
fun rememberHasPermissions(permissions: Array<String>): MutableState<Boolean> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(Permissions.hasAll(context, permissions)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        state.value = Permissions.hasAll(context, permissions)
    }
    return state
}

/**
 * Explains why a permission is needed and asks for it. After "Don't ask again" the system
 * no longer shows the dialog, so the card offers to open the app settings instead.
 */
@Composable
fun PermissionCard(
    title: String,
    rationale: String,
    permissions: Array<String>,
    onResult: (granted: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var permanentlyDenied by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result.values.all { it }
        if (!granted && activity != null) {
            // If the system will not show a rationale after a denial, the user chose "Don't ask again".
            permanentlyDenied = permissions.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
        }
        onResult(granted)
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Filled.Lock, contentDescription = null)
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Text(rationale, style = MaterialTheme.typography.bodyMedium)
            if (permanentlyDenied) {
                Text(stringResource(R.string.perm_denied_forever), style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = { Permissions.openAppSettings(context) }) {
                    Text(stringResource(R.string.action_open_settings))
                }
            } else {
                Button(onClick = { launcher.launch(permissions) }) {
                    Text(stringResource(R.string.action_grant))
                }
            }
        }
    }
}
