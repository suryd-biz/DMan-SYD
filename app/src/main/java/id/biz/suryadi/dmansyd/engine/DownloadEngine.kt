package id.biz.suryadi.dmansyd.engine

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import id.biz.suryadi.dmansyd.data.AppPreferences
import id.biz.suryadi.dmansyd.data.DownloadDatabaseHelper
import id.biz.suryadi.dmansyd.model.DownloadPart
import id.biz.suryadi.dmansyd.model.DownloadStatus
import id.biz.suryadi.dmansyd.model.DownloadTask
import id.biz.suryadi.dmansyd.model.FileCategory
import id.biz.suryadi.dmansyd.service.DownloadService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class DownloadEngine private constructor(private val appContext: Context) {

    companion object {
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Mobile Safari/537.36"

        @Volatile
        private var instance: DownloadEngine? = null

        fun getInstance(context: Context): DownloadEngine {
            return instance ?: synchronized(this) {
                instance ?: DownloadEngine(context.applicationContext).also { instance = it }
            }
        }
    }

    val preferences = AppPreferences(appContext)
    private val db = DownloadDatabaseHelper(appContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val activeJobs = ConcurrentHashMap<Long, Job>()
    private val speedMap = ConcurrentHashMap<Long, Long>()

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    init {
        val loaded = db.getAllTasks().map { task ->
            if (task.status == DownloadStatus.DOWNLOADING || task.status == DownloadStatus.PROBING) {
                val paused = task.copy(status = DownloadStatus.PAUSED)
                db.updateTask(paused)
                paused
            } else {
                task
            }
        }
        _tasks.value = loaded
    }

    fun hasActiveDownloads(): Boolean = activeJobs.isNotEmpty()

    fun addDownload(
        url: String,
        customFileName: String?,
        partCount: Int,
        startImmediately: Boolean = true,
        cookie: String = "",
        referer: String = "",
        userAgent: String = ""
    ) {
        val trimmedUrl = url.trim()
        if (trimmedUrl.isBlank()) return

        val tempDir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "active")
        if (!tempDir.exists()) tempDir.mkdirs()

        val initialName = customFileName?.trim()?.takeIf { it.isNotBlank() }
            ?: guessFileNameFromUrl(trimmedUrl)
        val safeName = sanitizeFileName(initialName)

        val tempFile = File(tempDir, "dl_${System.currentTimeMillis()}_${(100..999).random()}.part")
        val task = DownloadTask(
            url = trimmedUrl,
            fileName = safeName,
            tempFilePath = tempFile.absolutePath,
            status = if (startImmediately) DownloadStatus.QUEUED else DownloadStatus.PAUSED,
            partCount = partCount.coerceIn(1, 8),
            category = FileCategory.detect(safeName),
            cookie = cookie.trim(),
            referer = referer.trim(),
            userAgent = userAgent.trim()
        )
        val id = db.insertTask(task)
        refreshTaskList()
        if (startImmediately) {
            startOrQueue(id)
        }
    }

    fun addBatchDownloads(urls: List<String>, partCount: Int): Int {
        var added = 0
        val cleaned = urls.map { it.trim() }
            .filter { it.startsWith("http://") || it.startsWith("https://") }
            .distinct()
        for (url in cleaned) {
            addDownload(url, null, partCount, startImmediately = true)
            added++
        }
        return added
    }

    fun startOrQueue(id: Long) {
        if (activeJobs.containsKey(id)) return
        val guardMsg = checkEnvironmentGuard()
        if (guardMsg != null) {
            val task = db.getTaskById(id) ?: return
            db.updateTask(task.copy(status = DownloadStatus.PAUSED, errorMessage = guardMsg))
            refreshTaskList()
            return
        }

        val maxConcurrent = preferences.settings.value.maxConcurrent
        if (activeJobs.size >= maxConcurrent) {
            val task = db.getTaskById(id) ?: return
            db.updateTask(task.copy(status = DownloadStatus.QUEUED, errorMessage = ""))
            refreshTaskList()
            return
        }
        launchDownload(id)
    }

    fun pauseDownload(id: Long, customMessage: String = "") {
        activeJobs.remove(id)?.cancel()
        speedMap.remove(id)
        val task = db.getTaskById(id) ?: return
        if (task.status != DownloadStatus.COMPLETED) {
            db.updateTask(task.copy(status = DownloadStatus.PAUSED, errorMessage = customMessage))
        }
        refreshTaskList()
        scheduleNextQueued()
    }

    fun pauseAll(customMessage: String = "") {
        val runningIds = activeJobs.keys.toList()
        runningIds.forEach { pauseDownload(it, customMessage) }
        db.getAllTasks()
            .filter { it.status == DownloadStatus.QUEUED }
            .forEach { db.updateTask(it.copy(status = DownloadStatus.PAUSED, errorMessage = customMessage)) }
        refreshTaskList()
    }

    fun resumeAll() {
        db.getAllTasks()
            .filter { it.status == DownloadStatus.PAUSED || it.status == DownloadStatus.ERROR }
            .forEach { startOrQueue(it.id) }
    }

    fun clearFinished(): Int {
        val finished = db.getAllTasks().filter { it.status == DownloadStatus.COMPLETED }
        finished.forEach { db.deleteTask(it.id) }
        refreshTaskList()
        return finished.size
    }

    fun refreshLink(id: Long, newUrl: String) {
        val cleaned = newUrl.trim()
        if (cleaned.isBlank()) return
        if (activeJobs.containsKey(id)) {
            activeJobs.remove(id)?.cancel()
            speedMap.remove(id)
        }
        val task = db.getTaskById(id) ?: return
        db.updateTask(
            task.copy(
                url = cleaned,
                status = DownloadStatus.PAUSED,
                errorMessage = ""
            )
        )
        refreshTaskList()
        startOrQueue(id)
    }

    fun deleteDownload(id: Long, deleteFileFromDisk: Boolean) {
        activeJobs.remove(id)?.cancel()
        speedMap.remove(id)
        val task = db.getTaskById(id)
        if (task != null) {
            File(task.tempFilePath).delete()
            if (deleteFileFromDisk && task.finalUri.isNotBlank()) {
                runCatching {
                    val uri = Uri.parse(task.finalUri)
                    if (uri.scheme == "content") {
                        appContext.contentResolver.delete(uri, null, null)
                    } else if (uri.path != null) {
                        File(uri.path!!).delete()
                    }
                }
            }
        }
        db.deleteTask(id)
        refreshTaskList()
        scheduleNextQueued()
    }

    fun exportTasksToJson(): String {
        val root = JSONObject()
        root.put("app", "DMan SYD")
        root.put("version", 3)
        root.put("exportedAt", System.currentTimeMillis())

        val arr = JSONArray()
        for (task in db.getAllTasks()) {
            val obj = JSONObject().apply {
                put("url", task.url)
                put("fileName", task.fileName)
                put("partCount", task.partCount)
                put("category", task.category.name)
            }
            arr.put(obj)
        }
        root.put("downloads", arr)
        return root.toString(2)
    }

    fun importTasksFromJson(jsonText: String): Int {
        val existingUrls = db.getAllTasks().map { it.url }.toSet()
        val root = JSONObject(jsonText)
        val arr = root.optJSONArray("downloads") ?: return 0
        var imported = 0
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val url = obj.optString("url").trim()
            if (url.isBlank() || existingUrls.contains(url)) continue
            val name = obj.optString("fileName").trim().ifBlank { null }
            val parts = obj.optInt("partCount", preferences.settings.value.defaultParts).coerceIn(1, 8)
            addDownload(url, name, parts, startImmediately = false)
            imported++
        }
        return imported
    }

    private fun applyHeaders(builder: Request.Builder, task: DownloadTask): Request.Builder {
        val ua = task.userAgent.ifBlank { USER_AGENT }
        builder.header("User-Agent", ua)
        if (task.cookie.isNotBlank()) {
            builder.header("Cookie", task.cookie)
        }
        if (task.referer.isNotBlank()) {
            builder.header("Referer", task.referer)
        }
        return builder
    }

    private fun checkEnvironmentGuard(): String? {
        val settings = preferences.settings.value
        if (settings.wifiOnly && !isWifiConnected()) {
            return "Mode Wi-Fi Only aktif. Menunggu jaringan Wi-Fi."
        }
        if (settings.minBatteryPercent > 0) {
            val level = getBatteryPercent()
            if (level in 1..settings.minBatteryPercent) {
                return "Baterai rendah ($level%). Unduhan dijeda otomatis."
            }
        }
        return null
    }

    private fun isWifiConnected(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun getBatteryPercent(): Int {
        val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun scheduleNextQueued() {
        if (checkEnvironmentGuard() != null) {
            DownloadService.syncState(appContext)
            return
        }
        val maxConcurrent = preferences.settings.value.maxConcurrent
        if (activeJobs.size < maxConcurrent) {
            val next = db.getAllTasks().lastOrNull { it.status == DownloadStatus.QUEUED }
            if (next != null) {
                launchDownload(next.id)
            }
        }
        DownloadService.syncState(appContext)
    }

    private fun launchDownload(id: Long) {
        val job = scope.launch {
            try {
                DownloadService.syncState(appContext)
                executeDownload(id)
            } catch (_: CancellationException) {
                // Dibatalkan oleh user (Pause / Guard / Hapus)
            } catch (e: Exception) {
                val current = db.getTaskById(id)
                if (current != null && current.status != DownloadStatus.PAUSED && current.status != DownloadStatus.COMPLETED) {
                    db.updateTask(
                        current.copy(
                            status = DownloadStatus.ERROR,
                            errorMessage = e.localizedMessage ?: "Gagal mengunduh file"
                        )
                    )
                }
            } finally {
                activeJobs.remove(id)
                speedMap.remove(id)
                refreshTaskList()
                scheduleNextQueued()
            }
        }
        activeJobs[id] = job
        DownloadService.syncState(appContext)
    }

    private suspend fun executeDownload(id: Long) {
        var task = db.getTaskById(id) ?: return
        val maxRetries = if (preferences.settings.value.autoRetry) 5 else 1
        var attempt = 0

        while (attempt < maxRetries) {
            attempt++
            try {
                val guardMsg = checkEnvironmentGuard()
                if (guardMsg != null) {
                    pauseDownload(id, guardMsg)
                    return
                }

                task = db.getTaskById(id) ?: return
                val tempFile = File(task.tempFilePath)
                tempFile.parentFile?.mkdirs()

                val existingParts = db.getParts(id)
                val needsProbe = task.totalBytes <= 0L || (existingParts.isEmpty() && task.downloadedBytes == 0L)

                if (needsProbe) {
                    db.updateTask(task.copy(status = DownloadStatus.PROBING, errorMessage = ""))
                    refreshTaskList()

                    val probe = probeUrl(task)
                    val resolvedName = if (task.fileName.startsWith("download_") && probe.fileName != null) {
                        sanitizeFileName(probe.fileName)
                    } else {
                        task.fileName
                    }

                    task = task.copy(
                        fileName = resolvedName,
                        category = FileCategory.detect(resolvedName),
                        totalBytes = probe.totalBytes,
                        isResumable = probe.isResumable,
                        status = DownloadStatus.DOWNLOADING,
                        errorMessage = ""
                    )
                    db.updateTask(task)
                    refreshTaskList()
                } else {
                    if (!tempFile.exists()) {
                        db.deleteParts(id)
                        task = task.copy(downloadedBytes = 0L)
                    }
                    task = task.copy(status = DownloadStatus.DOWNLOADING, errorMessage = "")
                    db.updateTask(task)
                    refreshTaskList()
                }

                if (task.isResumable && task.totalBytes >= 1_048_576L && task.partCount > 1) {
                    downloadMultiPart(task, tempFile)
                } else {
                    downloadSinglePart(task, tempFile)
                }

                val exportedUri = exportToPublicDownloads(tempFile, task.fileName)
                tempFile.delete()
                db.deleteParts(id)

                val latest = db.getTaskById(id) ?: task
                val finalBytes = if (latest.totalBytes > 0L) latest.totalBytes else latest.downloadedBytes
                db.updateTask(
                    latest.copy(
                        downloadedBytes = finalBytes,
                        totalBytes = finalBytes,
                        finalUri = exportedUri.toString(),
                        status = DownloadStatus.COMPLETED,
                        errorMessage = ""
                    )
                )
                refreshTaskList()
                return
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: IOException) {
                val latest = db.getTaskById(id) ?: return
                if (!latest.isResumable || attempt >= maxRetries) {
                    throw e
                }
                val waitSec = (attempt * 3).coerceAtMost(15)
                db.updateTask(
                    latest.copy(
                        status = DownloadStatus.DOWNLOADING,
                        errorMessage = "Koneksi terputus. Mencoba lagi ($attempt/$maxRetries)..."
                    )
                )
                refreshTaskList()
                waitForNetworkAndDelay(waitSec * 1000L)
            }
        }
    }

    private suspend fun throttleBytes(bytesJustRead: Int, activeStreams: Int) {
        val settings = preferences.settings.value
        if (!settings.speedLimitEnabled || bytesJustRead <= 0) return
        val limitBytesPerSec = settings.speedLimitKBps.toLong() * 1024L
        val perStreamLimit = (limitBytesPerSec / activeStreams.coerceAtLeast(1)).coerceAtLeast(8192L)
        val expectedMs = (bytesJustRead * 1000L) / perStreamLimit
        if (expectedMs > 0L) {
            delay(expectedMs)
        }
    }

    private suspend fun waitForNetworkAndDelay(delayMs: Long) {
        delay(delayMs)
        var checks = 0
        while (!isNetworkAvailable() && checks < 20) {
            delay(2000L)
            checks++
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private data class ProbeResult(
        val totalBytes: Long,
        val isResumable: Boolean,
        val fileName: String?
    )

    private fun probeUrl(task: DownloadTask): ProbeResult {
        val rangeReq = applyHeaders(Request.Builder().url(task.url), task)
            .header("Range", "bytes=0-0")
            .get()
            .build()

        client.newCall(rangeReq).execute().use { resp ->
            if (resp.code == 206) {
                val fileName = parseContentDisposition(resp.header("Content-Disposition"))
                    ?: guessFileNameFromUrl(resp.request.url.toString())
                val contentRange = resp.header("Content-Range")
                val total = contentRange?.substringAfter("/", "")?.toLongOrNull() ?: -1L
                return ProbeResult(totalBytes = total, isResumable = total > 0L, fileName = fileName)
            }
            if (resp.isSuccessful) {
                val fileName = parseContentDisposition(resp.header("Content-Disposition"))
                    ?: guessFileNameFromUrl(resp.request.url.toString())
                val total = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val acceptRanges = resp.header("Accept-Ranges")
                val resumable = acceptRanges.equals("bytes", ignoreCase = true) && total > 0L
                return ProbeResult(totalBytes = total, isResumable = resumable, fileName = fileName)
            }
        }

        val headReq = applyHeaders(Request.Builder().url(task.url), task)
            .head()
            .build()

        client.newCall(headReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Server menolak permintaan (HTTP ${resp.code})")
            }
            val fileName = parseContentDisposition(resp.header("Content-Disposition"))
                ?: guessFileNameFromUrl(resp.request.url.toString())
            val total = resp.header("Content-Length")?.toLongOrNull() ?: -1L
            val acceptRanges = resp.header("Accept-Ranges")
            val resumable = acceptRanges.equals("bytes", ignoreCase = true) && total > 0L
            return ProbeResult(totalBytes = total, isResumable = resumable, fileName = fileName)
        }
    }

    private suspend fun downloadMultiPart(task: DownloadTask, tempFile: File) = coroutineScope {
        var parts = db.getParts(task.id)
        if (parts.isEmpty() || !tempFile.exists()) {
            val count = task.partCount.coerceIn(1, 8)
            val chunkSize = task.totalBytes / count
            val newParts = mutableListOf<DownloadPart>()
            for (i in 0 until count) {
                val start = i * chunkSize
                val end = if (i == count - 1) task.totalBytes - 1L else (start + chunkSize - 1L)
                newParts.add(DownloadPart(task.id, i, start, end, 0L))
            }
            RandomAccessFile(tempFile, "rw").use { raf ->
                raf.setLength(task.totalBytes)
            }
            db.saveParts(task.id, newParts)
            parts = newParts
        }

        val partProgress = Array(parts.size) { AtomicLong(parts[it].downloadedBytes) }
        val totalDownloaded = AtomicLong(parts.sumOf { it.downloadedBytes })

        val monitorJob = launch(Dispatchers.IO) {
            var lastBytes = totalDownloaded.get()
            var lastTime = System.currentTimeMillis()
            var ticks = 0
            while (isActive) {
                delay(500L)
                ticks++
                if (ticks % 4 == 0) {
                    val guardMsg = checkEnvironmentGuard()
                    if (guardMsg != null) {
                        pauseDownload(task.id, guardMsg)
                        return@launch
                    }
                }
                val now = System.currentTimeMillis()
                val currentBytes = totalDownloaded.get()
                val deltaBytes = (currentBytes - lastBytes).coerceAtLeast(0L)
                val deltaMs = (now - lastTime).coerceAtLeast(1L)
                val speed = (deltaBytes * 1000L) / deltaMs
                speedMap[task.id] = speed
                lastBytes = currentBytes
                lastTime = now

                parts.forEachIndexed { idx, part ->
                    db.updatePartProgress(task.id, part.partIndex, partProgress[idx].get())
                }
                val latest = db.getTaskById(task.id)
                if (latest != null) {
                    db.updateTask(latest.copy(downloadedBytes = currentBytes, errorMessage = ""))
                }
                refreshTaskList()
            }
        }

        val activeStreamCount = parts.size * activeJobs.size.coerceAtLeast(1)

        try {
            val jobs = parts.mapIndexed { idx, part ->
                async(Dispatchers.IO) {
                    if (part.isDone) return@async
                    val currentOffset = partProgress[idx].get()
                    val rangeStart = part.startByte + currentOffset
                    if (rangeStart > part.endByte) return@async

                    val req = applyHeaders(Request.Builder().url(task.url), task)
                        .header("Range", "bytes=$rangeStart-${part.endByte}")
                        .get()
                        .build()

                    client.newCall(req).execute().use { resp ->
                        if (resp.code != 206) {
                            throw IOException("Part ${part.partIndex + 1} ditolak server (HTTP ${resp.code})")
                        }
                        val body = resp.body ?: throw IOException("Respons kosong dari server")
                        body.byteStream().use { input ->
                            RandomAccessFile(tempFile, "rw").use { raf ->
                                raf.seek(rangeStart)
                                val buffer = ByteArray(32 * 1024)
                                var remaining = part.endByte - rangeStart + 1L
                                var read = 0
                                while (remaining > 0L && input.read(buffer).also { read = it } != -1) {
                                    if (!isActive) throw CancellationException()
                                    val toWrite = minOf(read.toLong(), remaining).toInt()
                                    raf.write(buffer, 0, toWrite)
                                    remaining -= toWrite
                                    partProgress[idx].addAndGet(toWrite.toLong())
                                    totalDownloaded.addAndGet(toWrite.toLong())
                                    throttleBytes(toWrite, activeStreamCount)
                                }
                            }
                        }
                    }
                }
            }
            jobs.awaitAll()
        } finally {
            monitorJob.cancel()
            parts.forEachIndexed { idx, part ->
                db.updatePartProgress(task.id, part.partIndex, partProgress[idx].get())
            }
            val latest = db.getTaskById(task.id)
            if (latest != null) {
                db.updateTask(latest.copy(downloadedBytes = totalDownloaded.get()))
            }
            refreshTaskList()
        }
    }

    private suspend fun downloadSinglePart(task: DownloadTask, tempFile: File) = coroutineScope {
        val existingBytes = if (task.isResumable && tempFile.exists()) tempFile.length() else 0L
        val reqBuilder = applyHeaders(Request.Builder().url(task.url), task)
        if (task.isResumable && existingBytes > 0L) {
            reqBuilder.header("Range", "bytes=$existingBytes-")
        }

        val totalDownloaded = AtomicLong(existingBytes)

        val monitorJob = launch(Dispatchers.IO) {
            var lastBytes = totalDownloaded.get()
            var lastTime = System.currentTimeMillis()
            var ticks = 0
            while (isActive) {
                delay(500L)
                ticks++
                if (ticks % 4 == 0) {
                    val guardMsg = checkEnvironmentGuard()
                    if (guardMsg != null) {
                        pauseDownload(task.id, guardMsg)
                        return@launch
                    }
                }
                val now = System.currentTimeMillis()
                val currentBytes = totalDownloaded.get()
                val deltaBytes = (currentBytes - lastBytes).coerceAtLeast(0L)
                val deltaMs = (now - lastTime).coerceAtLeast(1L)
                speedMap[task.id] = (deltaBytes * 1000L) / deltaMs
                lastBytes = currentBytes
                lastTime = now

                val latest = db.getTaskById(task.id)
                if (latest != null) {
                    db.updateTask(latest.copy(downloadedBytes = currentBytes, errorMessage = ""))
                }
                refreshTaskList()
            }
        }

        val activeStreamCount = activeJobs.size.coerceAtLeast(1)

        try {
            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    throw IOException("Server menolak unduhan (HTTP ${resp.code})")
                }
                val append = resp.code == 206 && existingBytes > 0L
                if (!append) totalDownloaded.set(0L)

                val body = resp.body ?: throw IOException("Respons kosong dari server")
                body.byteStream().use { input ->
                    FileOutputStream(tempFile, append).use { output ->
                        val buffer = ByteArray(32 * 1024)
                        var read = 0
                        while (input.read(buffer).also { read = it } != -1) {
                            if (!isActive) throw CancellationException()
                            output.write(buffer, 0, read)
                            totalDownloaded.addAndGet(read.toLong())
                            throttleBytes(read, activeStreamCount)
                        }
                    }
                }
            }
        } finally {
            monitorJob.cancel()
            val latest = db.getTaskById(task.id)
            if (latest != null) {
                db.updateTask(latest.copy(downloadedBytes = totalDownloaded.get()))
            }
            refreshTaskList()
        }
    }

    private fun exportToPublicDownloads(sourceFile: File, fileName: String): Uri {
        val subFolder = preferences.settings.value.subFolder.ifBlank { "DMan SYD" }
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$subFolder")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Gagal membuat file di folder Download")

            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, 64 * 1024)
                }
            } ?: throw IOException("Gagal menulis file hasil unduhan")

            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } else {
            val pubDir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                subFolder
            )
            val targetDir = if (pubDir.exists() || pubDir.mkdirs()) {
                pubDir
            } else {
                appContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: appContext.filesDir
            }
            var destFile = File(targetDir, fileName)
            var counter = 1
            val base = fileName.substringBeforeLast('.', fileName)
            val suffix = if (fileName.contains('.')) ".${fileName.substringAfterLast('.')}" else ""
            while (destFile.exists()) {
                destFile = File(targetDir, "$base ($counter)$suffix")
                counter++
            }
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destFile).use { out ->
                    input.copyTo(out, 64 * 1024)
                }
            }
            return FileProvider.getUriForFile(
                appContext,
                "${appContext.packageName}.provider",
                destFile
            )
        }
    }

    private fun refreshTaskList() {
        val list = db.getAllTasks().map { task ->
            task.copy(speedBytesPerSec = speedMap[task.id] ?: 0L)
        }
        _tasks.value = list
    }

    private fun parseContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val utf8Match = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(header)
        if (utf8Match != null) {
            return runCatching { URLDecoder.decode(utf8Match.groupValues[1], "UTF-8") }.getOrNull()
        }
        val plainMatch = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE).find(header)
        return plainMatch?.groupValues?.get(1)?.trim()
    }

    private fun guessFileNameFromUrl(url: String): String {
        val path = Uri.parse(url).lastPathSegment
        return if (!path.isNullOrBlank() && path.contains('.')) {
            runCatching { URLDecoder.decode(path, "UTF-8") }.getOrDefault(path)
        } else {
            "download_${System.currentTimeMillis()}.bin"
        }
    }

    private fun sanitizeFileName(name: String): String {
        val cleaned = name.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim()
        return cleaned.ifBlank { "download_${System.currentTimeMillis()}.bin" }
    }
}
