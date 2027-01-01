package io.github.apollodaniel.frostnap.ui.apps

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.apollodaniel.frostnap.R

/** Finds an app in a list of them. */
@Composable
fun AppFilters(query: String, onQuery: (String) -> Unit, withSystem: Boolean, onWithSystem: (Boolean) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        TextField(
            value = query,
            onValueChange = onQuery,
            label = { Text(stringResource(R.string.search_apps)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = if (query.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { onQuery("") }, modifier = Modifier.testTag("clearSearch")) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.clear_search))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("search")
        )
        FilterChip(
            selected = withSystem,
            onClick = { onWithSystem(!withSystem) },
            label = { Text(stringResource(R.string.system_apps)) },
            modifier = Modifier.testTag("systemApps")
        )
    }
}

@Composable
fun Loading() = Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }

@Composable
fun NoAppFound() = Text(stringResource(R.string.no_app_found), Modifier.padding(horizontal = 16.dp, vertical = 24.dp).testTag("noAppFound"))
