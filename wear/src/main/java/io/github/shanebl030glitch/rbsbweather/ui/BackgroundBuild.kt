// Screen content built off the main thread (Watch 0.1.6-dev, Stage 2c). Stage 0 found the forecast
// rows, the sky's conditions and the Moon being worked out on the main thread inside composition,
// each minute, in the same frames that draw the sky and scroll the list. Here the first picture is
// still built at once (so a screen never opens empty or different), and every later update is
// built on a background thread and handed over complete. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext

/**
 * Builds a screen's content from [key] and keeps it up to date in the background.
 *  - [key] is read in a snapshot, so any Compose state it reads (the screen clock, new phone data)
 *    starts a rebuild when it changes and [same] says the content may differ.
 *  - The first value is built at once, on the calling thread, so the first frame is complete.
 *  - Later values are built on [dispatcher] and replace the shown one only if no newer request came
 *    in meanwhile (an older build never overwrites a newer one: [BuildSequence]).
 *  - [build] gets the previous value, so it can keep parts that haven't changed (same objects, so
 *    the list rows that show them aren't redrawn).
 *  - A result equal to what is shown changes nothing (the screen isn't recomposed).
 */
@Composable
fun <K : Any, T : Any> rememberBackgroundBuild(
    key: () -> K,
    same: (K, K) -> Boolean = { a, b -> a == b },
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
    build: (K, T?) -> T,
): State<T> {
    val currentKey = rememberUpdatedState(key)
    val currentBuild = rememberUpdatedState(build)
    val first = remember { currentKey.value() }
    val state = remember { mutableStateOf(build(first, null)) }
    LaunchedEffect(dispatcher) {
        rebuilds(snapshotFlow { currentKey.value() }, same, dispatcher, state) { k, prev -> currentBuild.value(k, prev) }
            .collect { }
    }
    return state
}

/** The rebuilding loop of [rememberBackgroundBuild], on its own so it can be tested without a screen. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <K : Any, T : Any> rebuilds(
    keys: Flow<K>,
    same: (K, K) -> Boolean,
    dispatcher: CoroutineDispatcher,
    target: MutableState<T>,
    build: (K, T?) -> T,
): Flow<T> {
    val seq = BuildSequence()
    return keys.distinctUntilChanged(same).drop(1)          // the first key was built at once
        .mapLatest { k ->
            val ticket = seq.next()
            val value = withContext(dispatcher) { build(k, target.value) }
            if (seq.isLatest(ticket)) target.value = value
            value
        }
}

/** Numbers each requested build; only the newest may be shown. */
internal class BuildSequence {
    private var latest = 0L
    fun next(): Long = ++latest
    fun isLatest(ticket: Long): Boolean = ticket == latest
}

/** Returns [old] when [new] equals it, so unchanged parts stay the same objects. */
fun <T> keep(old: T?, new: T): T = if (old != null && old == new) old else new
