package io.github.apollodaniel.frostnap.automation

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import io.github.apollodaniel.frostnap.FrostnapApp
import io.github.apollodaniel.frostnap.core.automation.AutomationAnswer
import io.github.apollodaniel.frostnap.core.automation.AutomationRequest
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking

/**
 * For the apps that can call a provider or read a table from one. Android says who calls on every version, and the answer
 * goes straight back to it.
 */
class AutomationProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle = Bundle().apply {
        answer(AutomationRequest.of(method, arg)).toFields().forEach(::putString)
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?
    ): Cursor {
        val fields = answer(AutomationRequest.of(uri.pathSegments)).toFields()
        // Some apps ask for columns by name, and read them in that order.
        val columns = projection?.takeIf { it.isNotEmpty() } ?: fields.keys.toTypedArray()
        return MatrixCursor(columns, 1).apply { addRow(columns.map(fields::get)) }
    }

    /** In the scope of the app, so that a change goes to the end also when the caller is gone. */
    private fun answer(request: AutomationRequest?): AutomationAnswer {
        val uid = Binder.getCallingUid()
        val app = context!!.applicationContext as FrostnapApp
        return runBlocking { app.scope.async { app.automation.answer(request) { app.callers.of(uid) } }.await() }
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?) = 0

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?) = 0
}
