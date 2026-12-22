package com.example.auth

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Signature-protected ContentProvider allowing Rani AI and the companion Audio app
 * (signed with the same signing key via `com.aistudio.raniai.permission.SSO_SESSION`)
 * to synchronize verified OTP / JWT session tokens and onboarding bypass flags for SSO.
 */
class RaniSsoContentProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        val cursor = MatrixCursor(arrayOf("session_json"))
        val ctx = context ?: return cursor
        val session = RaniSsoSessionStore.loadLocalOnly(ctx)
        if (session != null && session.isValid()) {
            cursor.addRow(arrayOf(session.toJsonString()))
        }
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.item/vnd.com.aistudio.raniai.sso.session"

    override fun insert(uri: Uri, values: ContentValues?): Uri? {
        val ctx = context ?: return null
        val json = values?.getAsString("session_json") ?: return null
        val parsed = SsoSessionState.fromJsonString(json) ?: return null
        if (parsed.isValid()) {
            RaniSsoSessionStore.saveVerifiedSession(
                ctx,
                parsed.copy(
                    isOnboardingComplete = true,
                    skipExtraScreens = true,
                    syncedFromCompanion = true
                )
            )
        }
        return uri
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int {
        val ctx = context ?: return 0
        RaniSsoSessionStore.clearSession(ctx)
        return 1
    }

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int {
        return if (insert(uri, values) != null) 1 else 0
    }
}
