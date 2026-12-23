package id.biz.suryadi.dmansyd.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import id.biz.suryadi.dmansyd.model.DownloadPart
import id.biz.suryadi.dmansyd.model.DownloadStatus
import id.biz.suryadi.dmansyd.model.DownloadTask
import id.biz.suryadi.dmansyd.model.FileCategory

class DownloadDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "dman_syd.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE downloads (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                url TEXT NOT NULL,
                file_name TEXT NOT NULL,
                temp_file_path TEXT NOT NULL,
                final_uri TEXT NOT NULL DEFAULT '',
                total_bytes INTEGER NOT NULL DEFAULT -1,
                downloaded_bytes INTEGER NOT NULL DEFAULT 0,
                status TEXT NOT NULL,
                is_resumable INTEGER NOT NULL DEFAULT 0,
                part_count INTEGER NOT NULL DEFAULT 4,
                error_message TEXT NOT NULL DEFAULT '',
                category TEXT NOT NULL DEFAULT 'OTHERS',
                cookie TEXT NOT NULL DEFAULT '',
                referer TEXT NOT NULL DEFAULT '',
                user_agent TEXT NOT NULL DEFAULT '',
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE download_parts (
                download_id INTEGER NOT NULL,
                part_index INTEGER NOT NULL,
                start_byte INTEGER NOT NULL,
                end_byte INTEGER NOT NULL,
                downloaded_bytes INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY (download_id, part_index)
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE downloads ADD COLUMN category TEXT NOT NULL DEFAULT 'OTHERS'")
            }
        }
        if (oldVersion < 3) {
            runCatching { db.execSQL("ALTER TABLE downloads ADD COLUMN cookie TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE downloads ADD COLUMN referer TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE downloads ADD COLUMN user_agent TEXT NOT NULL DEFAULT ''") }
        }
    }

    @Synchronized
    fun insertTask(task: DownloadTask): Long {
        val values = ContentValues().apply {
            put("url", task.url)
            put("file_name", task.fileName)
            put("temp_file_path", task.tempFilePath)
            put("final_uri", task.finalUri)
            put("total_bytes", task.totalBytes)
            put("downloaded_bytes", task.downloadedBytes)
            put("status", task.status.name)
            put("is_resumable", if (task.isResumable) 1 else 0)
            put("part_count", task.partCount)
            put("error_message", task.errorMessage)
            put("category", task.category.name)
            put("cookie", task.cookie)
            put("referer", task.referer)
            put("user_agent", task.userAgent)
            put("created_at", task.createdAt)
        }
        return writableDatabase.insert("downloads", null, values)
    }

    @Synchronized
    fun updateTask(task: DownloadTask) {
        val values = ContentValues().apply {
            put("url", task.url)
            put("file_name", task.fileName)
            put("temp_file_path", task.tempFilePath)
            put("final_uri", task.finalUri)
            put("total_bytes", task.totalBytes)
            put("downloaded_bytes", task.downloadedBytes)
            put("status", task.status.name)
            put("is_resumable", if (task.isResumable) 1 else 0)
            put("part_count", task.partCount)
            put("error_message", task.errorMessage)
            put("category", task.category.name)
            put("cookie", task.cookie)
            put("referer", task.referer)
            put("user_agent", task.userAgent)
        }
        writableDatabase.update("downloads", values, "id = ?", arrayOf(task.id.toString()))
    }

    private fun readStringSafe(cursor: android.database.Cursor, col: String): String {
        val idx = cursor.getColumnIndex(col)
        return if (idx >= 0) cursor.getString(idx).orEmpty() else ""
    }

    @Synchronized
    fun getAllTasks(): List<DownloadTask> {
        val list = mutableListOf<DownloadTask>()
        readableDatabase.query(
            "downloads",
            null,
            null,
            null,
            null,
            null,
            "created_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val statusName = cursor.getString(cursor.getColumnIndexOrThrow("status"))
                val status = runCatching { DownloadStatus.valueOf(statusName) }
                    .getOrDefault(DownloadStatus.PAUSED)
                val fileName = cursor.getString(cursor.getColumnIndexOrThrow("file_name"))
                val rawCat = readStringSafe(cursor, "category")
                val category = runCatching { FileCategory.valueOf(rawCat) }
                    .getOrElse { FileCategory.detect(fileName) }
                val resolvedCategory = if (category == FileCategory.OTHERS || category == FileCategory.ALL) {
                    FileCategory.detect(fileName)
                } else {
                    category
                }

                list.add(
                    DownloadTask(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                        url = cursor.getString(cursor.getColumnIndexOrThrow("url")),
                        fileName = fileName,
                        tempFilePath = cursor.getString(cursor.getColumnIndexOrThrow("temp_file_path")),
                        finalUri = cursor.getString(cursor.getColumnIndexOrThrow("final_uri")),
                        totalBytes = cursor.getLong(cursor.getColumnIndexOrThrow("total_bytes")),
                        downloadedBytes = cursor.getLong(cursor.getColumnIndexOrThrow("downloaded_bytes")),
                        status = status,
                        isResumable = cursor.getInt(cursor.getColumnIndexOrThrow("is_resumable")) == 1,
                        partCount = cursor.getInt(cursor.getColumnIndexOrThrow("part_count")),
                        errorMessage = cursor.getString(cursor.getColumnIndexOrThrow("error_message")),
                        category = resolvedCategory,
                        cookie = readStringSafe(cursor, "cookie"),
                        referer = readStringSafe(cursor, "referer"),
                        userAgent = readStringSafe(cursor, "user_agent"),
                        createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun getTaskById(id: Long): DownloadTask? {
        readableDatabase.query(
            "downloads",
            null,
            "id = ?",
            arrayOf(id.toString()),
            null,
            null,
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val statusName = cursor.getString(cursor.getColumnIndexOrThrow("status"))
                val status = runCatching { DownloadStatus.valueOf(statusName) }
                    .getOrDefault(DownloadStatus.PAUSED)
                val fileName = cursor.getString(cursor.getColumnIndexOrThrow("file_name"))
                val rawCat = readStringSafe(cursor, "category")
                val category = runCatching { FileCategory.valueOf(rawCat) }
                    .getOrElse { FileCategory.detect(fileName) }

                return DownloadTask(
                    id = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                    url = cursor.getString(cursor.getColumnIndexOrThrow("url")),
                    fileName = fileName,
                    tempFilePath = cursor.getString(cursor.getColumnIndexOrThrow("temp_file_path")),
                    finalUri = cursor.getString(cursor.getColumnIndexOrThrow("final_uri")),
                    totalBytes = cursor.getLong(cursor.getColumnIndexOrThrow("total_bytes")),
                    downloadedBytes = cursor.getLong(cursor.getColumnIndexOrThrow("downloaded_bytes")),
                    status = status,
                    isResumable = cursor.getInt(cursor.getColumnIndexOrThrow("is_resumable")) == 1,
                    partCount = cursor.getInt(cursor.getColumnIndexOrThrow("part_count")),
                    errorMessage = cursor.getString(cursor.getColumnIndexOrThrow("error_message")),
                    category = category,
                    cookie = readStringSafe(cursor, "cookie"),
                    referer = readStringSafe(cursor, "referer"),
                    userAgent = readStringSafe(cursor, "user_agent"),
                    createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"))
                )
            }
        }
        return null
    }

    @Synchronized
    fun deleteTask(id: Long) {
        writableDatabase.delete("download_parts", "download_id = ?", arrayOf(id.toString()))
        writableDatabase.delete("downloads", "id = ?", arrayOf(id.toString()))
    }

    @Synchronized
    fun saveParts(downloadId: Long, parts: List<DownloadPart>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("download_parts", "download_id = ?", arrayOf(downloadId.toString()))
            for (part in parts) {
                val values = ContentValues().apply {
                    put("download_id", downloadId)
                    put("part_index", part.partIndex)
                    put("start_byte", part.startByte)
                    put("end_byte", part.endByte)
                    put("downloaded_bytes", part.downloadedBytes)
                }
                db.insert("download_parts", null, values)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    @Synchronized
    fun updatePartProgress(downloadId: Long, partIndex: Int, downloadedBytes: Long) {
        val values = ContentValues().apply {
            put("downloaded_bytes", downloadedBytes)
        }
        writableDatabase.update(
            "download_parts",
            values,
            "download_id = ? AND part_index = ?",
            arrayOf(downloadId.toString(), partIndex.toString())
        )
    }

    @Synchronized
    fun getParts(downloadId: Long): List<DownloadPart> {
        val list = mutableListOf<DownloadPart>()
        readableDatabase.query(
            "download_parts",
            null,
            "download_id = ?",
            arrayOf(downloadId.toString()),
            null,
            null,
            "part_index ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    DownloadPart(
                        downloadId = cursor.getLong(cursor.getColumnIndexOrThrow("download_id")),
                        partIndex = cursor.getInt(cursor.getColumnIndexOrThrow("part_index")),
                        startByte = cursor.getLong(cursor.getColumnIndexOrThrow("start_byte")),
                        endByte = cursor.getLong(cursor.getColumnIndexOrThrow("end_byte")),
                        downloadedBytes = cursor.getLong(cursor.getColumnIndexOrThrow("downloaded_bytes"))
                    )
                )
            }
        }
        return list
    }

    @Synchronized
    fun deleteParts(downloadId: Long) {
        writableDatabase.delete("download_parts", "download_id = ?", arrayOf(downloadId.toString()))
    }
}
