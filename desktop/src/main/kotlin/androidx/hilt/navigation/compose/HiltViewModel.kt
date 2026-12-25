package androidx.hilt.navigation.compose

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rongon.ecgmonitor.di.AppGraph

/** Windows has no Hilt: view models are created by [AppGraph.viewModels]. */
@Composable
inline fun <reified VM : ViewModel> hiltViewModel(): VM = viewModel(factory = AppGraph.current.viewModels)
