package com.shivam.tally.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import com.shivam.tally.core.TrackedApp
import java.time.LocalDate

/**
 * Read-only counts for other apps signed with the same key (Badger), guarded by the
 * signature permission com.shivam.tally.permission.READ_COUNTS. No writes, no raw rows.
 *
 *   content://com.shivam.tally.counts/today            day, reels, shorts, reels_dwell_ms, shorts_dwell_ms
 *   content://com.shivam.tally.counts/window?minutes=30  reels, shorts   (views in the last N minutes)
 *   content://com.shivam.tally.counts/daily?days=30      day, reels, shorts   (one row per day with views)
 */
class CountsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? {
        val store = CountStore.get(context!!)
        val ig = TrackedApp.INSTAGRAM.id
        val yt = TrackedApp.YOUTUBE.id
        return when (MATCHER.match(uri)) {
            TODAY -> MatrixCursor(arrayOf("day", "reels", "shorts", "reels_dwell_ms", "shorts_dwell_ms")).apply {
                val s = store.todaySummary()
                addRow(arrayOf<Any>(
                    LocalDate.now().toString(),
                    s[ig]?.get("count") ?: 0L, s[yt]?.get("count") ?: 0L,
                    s[ig]?.get("dwellMs") ?: 0L, s[yt]?.get("dwellMs") ?: 0L,
                ))
            }
            WINDOW -> MatrixCursor(arrayOf("reels", "shorts")).apply {
                val minutes = (uri.getQueryParameter("minutes")?.toLongOrNull() ?: 30L).coerceIn(1L, 24 * 60L)
                val c = store.countsSince(System.currentTimeMillis() - minutes * 60_000L)
                addRow(arrayOf<Any>(c[ig] ?: 0, c[yt] ?: 0))
            }
            DAILY -> MatrixCursor(arrayOf("day", "reels", "shorts")).apply {
                val days = (uri.getQueryParameter("days")?.toIntOrNull() ?: 30).coerceIn(1, 400)
                store.dailyTotals(days).forEach { (day, m) -> addRow(arrayOf<Any>(day, m[ig] ?: 0, m[yt] ?: 0)) }
            }
            else -> null
        }
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.dir/vnd.com.shivam.tally.counts"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("read-only")
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = throw UnsupportedOperationException("read-only")
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = throw UnsupportedOperationException("read-only")

    private companion object {
        const val AUTHORITY = "com.shivam.tally.counts"
        const val TODAY = 1
        const val WINDOW = 2
        const val DAILY = 3
        val MATCHER = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, "today", TODAY)
            addURI(AUTHORITY, "window", WINDOW)
            addURI(AUTHORITY, "daily", DAILY)
        }
    }
}
