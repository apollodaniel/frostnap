package io.github.apollodaniel.frostnap.ui.common

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.apollodaniel.frostnap.R

/** A screen with a title and content that scrolls. On wide screens the content stays in a readable column. */
@Composable
fun Page(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    snackbar: SnackbarHostState? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Frame(title, modifier, onBack, snackbar, actions) { insets ->
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets), Alignment.TopCenter) {
            Column(
                modifier = Modifier.widthIn(max = READABLE_WIDTH).fillMaxWidth().padding(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content
            )
        }
    }
}

/** The same screen for a list that can be long: only what is visible is drawn. */
@Composable
fun ListPage(
    title: String,
    snackbar: SnackbarHostState?,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: @Composable () -> Unit = {},
    mainAction: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit
) {
    Frame(title, modifier, onBack, snackbar, actions, bottomBar, mainAction) { insets ->
        // Between the bars and above the keyboard, so that whatever gets the focus is scrolled to where it can be seen.
        Box(Modifier.fillMaxSize().padding(insets).consumeWindowInsets(insets).imePadding(), Alignment.TopCenter) {
            LazyColumn(Modifier.widthIn(max = READABLE_WIDTH).fillMaxSize(), content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Frame(
    title: String,
    modifier: Modifier,
    onBack: (() -> Unit)?,
    snackbar: SnackbarHostState?,
    actions: @Composable RowScope.() -> Unit,
    bottomBar: @Composable () -> Unit = {},
    mainAction: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("back")) {
                            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                        }
                    }
                },
                actions = actions
            )
        },
        bottomBar = bottomBar,
        floatingActionButton = mainAction,
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
        content = content
    )
}

private val READABLE_WIDTH = 600.dp

/** Opens a page in the browser. Without one, nothing happens. */
fun Context.openLink(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (e: ActivityNotFoundException) {
        Log.w("Frostnap", "No app opens $url", e)
    }
}
