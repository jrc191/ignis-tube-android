package androidx.compose.ui.res

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
fun stringResource(id: Int): String = LocalContext.current.getString(id)
