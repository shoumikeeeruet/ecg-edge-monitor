package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import com.rongon.ecgmonitor.util.Strings

// Same functions as on Android, so the shared screens compile unchanged on Windows.

@Composable
fun stringResource(id: Int): String = Strings.get(id)

@Composable
fun stringResource(id: Int, vararg formatArgs: Any): String = Strings.get(id, *formatArgs)
