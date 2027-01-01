package io.github.apollodaniel.frostnap.backup

import android.content.ContentResolver
import android.net.Uri
import android.util.Log
import io.github.apollodaniel.frostnap.core.backup.Backup
import io.github.apollodaniel.frostnap.core.backup.BackupException
import io.github.apollodaniel.frostnap.core.backup.BackupProblem
import io.github.apollodaniel.frostnap.core.backup.BackupReader
import io.github.apollodaniel.frostnap.core.backup.BackupSource
import io.github.apollodaniel.frostnap.core.backup.ImportPlan
import io.github.apollodaniel.frostnap.core.backup.backupOf
import io.github.apollodaniel.frostnap.core.backup.plan
import io.github.apollodaniel.frostnap.freeze.Freezer
import io.github.apollodaniel.frostnap.settings.SettingsStore
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the person is, from choosing a file to having its content. */
sealed interface BackupState {
    data object Idle : BackupState

    data object Working : BackupState

    data object Saved : BackupState

    data object NotSaved : BackupState

    data class Refused(val problem: BackupProblem) : BackupState

    /** Nothing has changed yet. */
    class Ready(val plan: ImportPlan, internal val backup: Backup) : BackupState

    data class Done(val source: BackupSource) : BackupState
}

/** Saves the settings in a file, and brings in the ones of a file. It lives as long as the app, so a rotation loses nothing. */
class Backups(
    private val files: ContentResolver,
    private val settings: SettingsStore,
    private val freezer: Freezer,
    private val installed: () -> Set<String>,
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO
) {
    private val mutableState = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = mutableState

    /** Goes up with each action, so that the end of one that the person gave up on is not shown. */
    private var turn = 0

    /** A file in the cloud can take forever, so leaving does not wait for it. */
    fun reset() {
        turn++
        mutableState.value = BackupState.Idle
    }

    fun save(to: Uri) = run {
        try {
            // Without "t", a file that was longer would keep its old end.
            val output = files.openOutputStream(to, "wt") ?: throw IOException("No access to the file")
            output.use { it.write(backupOf(settings.settings.first()).encodeToByteArray()) }
            BackupState.Saved
        } catch (e: IOException) {
            notSaved(e)
        } catch (e: RuntimeException) {
            // The app that keeps the files can answer with any exception of its own.
            notSaved(e)
        }
    }

    fun read(from: List<Uri>) = run { planOf(readAll(from)) }

    fun read(text: String) = run { planOf(listOf(text)) }

    /** Works it out again with what is active at that moment, so no profile changes under the apps that it froze. */
    fun apply(ready: BackupState.Ready) = run {
        val names = installed()
        freezer.changeSettings { now, active -> ready.backup.plan(now, active, names).settings }
        BackupState.Done(ready.plan.source)
    }

    private suspend fun planOf(texts: List<String>): BackupState {
        val backup = BackupReader.read(texts) { UUID.randomUUID().toString() }
        return BackupState.Ready(backup.plan(settings.settings.first(), freezer.active(), installed()), backup)
    }

    private fun readAll(from: List<Uri>): List<String> {
        var left = BackupReader.MAX_BYTES
        return try {
            from.map { uri ->
                val bytes = files.openInputStream(uri)?.use { it.readAtMost(left + 1) } ?: throw IOException("No access to the file")
                left -= bytes.size
                if (left < 0) throw BackupException(BackupProblem.TOO_BIG)
                bytes.decodeToString()
            }
        } catch (e: IOException) {
            throw BackupException(BackupProblem.UNREADABLE, e)
        } catch (e: RuntimeException) {
            throw BackupException(BackupProblem.UNREADABLE, e)
        }
    }

    private fun InputStream.readAtMost(limit: Int): ByteArray {
        val bytes = ByteArrayOutputStream()
        val part = ByteArray(8 * 1024)
        while (bytes.size() < limit) {
            val count = read(part, 0, minOf(part.size, limit - bytes.size()))
            if (count < 0) break
            bytes.write(part, 0, count)
        }
        return bytes.toByteArray()
    }

    private fun notSaved(cause: Exception): BackupState {
        Log.w(TAG, "The backup was not saved", cause)
        return BackupState.NotSaved
    }

    private fun run(action: suspend () -> BackupState) {
        if (mutableState.value == BackupState.Working) return
        val before = mutableState.value
        mutableState.value = BackupState.Working
        val mine = ++turn
        scope.launch {
            var next = before
            try {
                next = withContext(io) { action() }
            } catch (e: BackupException) {
                // Without the content of the file, which is not for the log.
                Log.w(TAG, "The backup was refused: ${e.problem}")
                next = BackupState.Refused(e.problem)
            } catch (e: IOException) {
                Log.w(TAG, "The settings could not be read or written", e)
                next = BackupState.Refused(BackupProblem.UNREADABLE)
            } finally {
                if (turn == mine) mutableState.value = next
            }
        }
    }

    private companion object {
        const val TAG = "FrostnapBackup"
    }
}
