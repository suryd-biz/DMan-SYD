package id.biz.suryadi.dmansyd.model

enum class DownloadStatus {
    QUEUED,
    PROBING,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    ERROR
}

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
    val createdAt: Long = System.currentTimeMillis()
) {
    val progress: Float
        get() = if (totalBytes > 0L) {
            (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}
