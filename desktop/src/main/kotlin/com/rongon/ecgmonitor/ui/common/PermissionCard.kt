package com.rongon.ecgmonitor.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/** Windows desktop apps need no runtime permission, so this is always true. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun rememberHasPermissions(permissions: Array<String>): MutableState<Boolean> = remember { mutableStateOf(true) }

/** Never shown on Windows (see [rememberHasPermissions]); needed so the shared screens compile. */
@Suppress("UNUSED_PARAMETER")
@Composable
fun PermissionCard(
    title: String,
    rationale: String,
    permissions: Array<String>,
    onResult: (granted: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = Unit
