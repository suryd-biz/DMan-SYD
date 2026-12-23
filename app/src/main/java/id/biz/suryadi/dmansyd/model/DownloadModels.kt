package id.biz.suryadi.dmansyd.model

enum class DownloadStatus {
    QUEUED,
    PROBING,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    ERROR
}

enum class FileCategory(val label: String) {
    ALL("Semua"),
    PROGRAMS("Program"),
    VIDEOS("Video"),
    MUSIC("Musik"),
    DOCUMENTS("Dokumen"),
    COMPRESSED("Arsip"),
    PHOTOS("Foto"),
    OTHERS("Lainnya");

    companion object {
        fun detect(fileName: String): FileCategory {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "apk", "apks", "xapk", "exe", "msi", "dmg", "deb", "appimage" -> PROGRAMS
                "mp4", "mkv", "avi", "mov", "webm", "flv", "3gp", "m4v", "ts" -> VIDEOS
                "mp3", "wav", "flac", "aac", "ogg", "m4a", "opus", "wma" -> MUSIC
                "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "md", "epub" -> DOCUMENTS
                "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso" -> COMPRESSED
                "jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "heic", "raw" -> PHOTOS
                else -> OTHERS
            }
        }
    }
}

enum class SortOption(val label: String) {
    NEWEST("Terbaru"),
    NAME_ASC("Nama (A-Z)"),
    SIZE_DESC("Ukuran Terbesar")
}

data class BrowserDownloadRequest(
    val url: String,
    val suggestedFileName: String,
    val cookie: String = "",
    val referer: String = "",
    val userAgent: String = "",
    val contentLength: Long = -1L
)

data class DownloadPart(
    val downloadId: Long,
    val partIndex: Int,
    val startByte: Long,
    val endByte: Long,
    val downloadedBytes: Long
) {
    val totalPartBytes: Long
        get() = if (endByte >= startByte) (endByte - startByte + 1L) else 0L

    val isDone: Boolean
        get() = totalPartBytes > 0L && downloadedBytes >= totalPartBytes
}

data class DownloadTask(
    val id: Long = 0L,
    val url: String,
    val fileName: String,
    val tempFilePath: String,
    val finalUri: String = "",
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val isResumable: Boolean = false,
    val partCount: Int = 4,
    val speedBytesPerSec: Long = 0L,
    val errorMessage: String = "",
    val category: FileCategory = FileCategory.OTHERS,
    val cookie: String = "",
    val referer: String = "",
    val userAgent: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val progress: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
