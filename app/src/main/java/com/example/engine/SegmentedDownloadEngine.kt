package com.example.engine

import com.example.data.local.DownloadDao
import com.example.data.local.MediaDao
import com.example.data.local.SettingsDataStore
import com.example.data.model.AppSettings
import com.example.data.model.DownloadCategory
import com.example.data.model.DownloadKind
import com.example.data.model.DownloadSegmentEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.DownloadTaskEntity
import com.example.data.model.MediaItemEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

class SegmentedDownloadEngine(
    private val downloadDao: DownloadDao,
    private val mediaDao: MediaDao,
    private val storageManager: MediaStorageManager,
    private val rateLimiter: TokenBucketRateLimiter,
    private val settingsDataStore: SettingsDataStore,
    private val urlProber: UrlProber,
    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()
) {
    private val streamParser = StreamManifestParser(okHttpClient)

    suspend fun executeTask(taskId: Long, settings: AppSettings) = withContext(Dispatchers.IO) {
        var task = downloadDao.getTaskById(taskId) ?: return@withContext
        rateLimiter.setLimitKbps(settings.speedLimitKbps)

        try {
            // Re-probe if size or range capability hasn't been determined yet
            if (task.status == DownloadStatus.QUEUED || task.status == DownloadStatus.PROBING) {
                downloadDao.updateTaskStatus(taskId, DownloadStatus.PROBING)
                val probeResult = urlProber.probe(task.url).getOrNull()
                if (probeResult != null) {
                    val resolvedName = if (task.fileName.isBlank()) probeResult.fileName else task.fileName
                    val resolvedConnections = if (probeResult.supportsRanges) {
                        task.connectionCount.coerceIn(1, settings.maxConnectionsPerDownload)
                    } else {
                        1
                    }
                    task = task.copy(
                        url = probeResult.url,
                        fileName = resolvedName,
                        mimeType = probeResult.mimeType,
                        category = Formatters.resolveCategory(resolvedName, probeResult.mimeType),
                        kind = probeResult.kind,
                        totalBytes = probeResult.totalBytes,
                        supportsRanges = probeResult.supportsRanges,
                        connectionCount = resolvedConnections,
                        eTag = probeResult.eTag
                    )
                    downloadDao.updateTask(task)
                }
            }

            downloadDao.updateTaskStatus(taskId, DownloadStatus.DOWNLOADING)

            if (task.kind == DownloadKind.HLS_STREAM || task.kind == DownloadKind.DASH_STREAM) {
                executeStreamDownload(task, settings)
            } else {
                executeHttpDownload(task, settings)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val msg = t.message ?: "Download failed"
            downloadDao.updateTaskStatus(
                taskId = taskId,
                status = DownloadStatus.FAILED,
                errorMessage = msg,
                speed = 0L,
                eta = -1L
            )
        }
    }

    private suspend fun executeHttpDownload(initialTask: DownloadTaskEntity, settings: AppSettings) {
        val taskId = initialTask.id
        val tempDir = storageManager.getTempDirectory(taskId)

        var existingSegments = downloadDao.getSegmentsForTask(taskId)
        if (existingSegments.isEmpty()) {
            val connCount = if (initialTask.supportsRanges && initialTask.totalBytes > 512 * 1024) {
                initialTask.connectionCount.coerceIn(1, settings.maxConnectionsPerDownload)
            } else {
                1
            }

            existingSegments = if (connCount > 1 && initialTask.totalBytes > 0L) {
                val chunkSize = initialTask.totalBytes / connCount
                (0 until connCount).map { idx ->
                    val start = idx * chunkSize
                    val end = if (idx == connCount - 1) initialTask.totalBytes - 1 else (start + chunkSize - 1)
                    DownloadSegmentEntity(
                        taskId = taskId,
                        segmentIndex = idx,
                        startByte = start,
                        endByte = end,
                        currentByte = start,
                        partFilePath = File(tempDir, "seg_$idx.part").absolutePath,
                        completed = false
                    )
                }
            } else {
                listOf(
                    DownloadSegmentEntity(
                        taskId = taskId,
                        segmentIndex = 0,
                        startByte = 0L,
                        endByte = if (initialTask.totalBytes > 0L) initialTask.totalBytes - 1 else -1L,
                        currentByte = initialTask.downloadedBytes,
                        partFilePath = File(tempDir, "seg_0.part").absolutePath,
                        completed = false
                    )
                )
            }
            downloadDao.insertSegments(existingSegments)
            existingSegments = downloadDao.getSegmentsForTask(taskId)
            if (connCount != initialTask.connectionCount) {
                downloadDao.updateTask(initialTask.copy(connectionCount = connCount, status = DownloadStatus.DOWNLOADING))
            }
        }

        val segmentProgressMap = existingSegments.associate { seg ->
            val actualOnDisk = File(seg.partFilePath).let { f ->
                if (f.exists()) f.length() else 0L
            }
            val syncedCurrent = if (seg.endByte >= 0L) {
                (seg.startByte + actualOnDisk).coerceAtMost(seg.endByte + 1)
            } else {
                actualOnDisk
            }
            seg.id to AtomicLong(syncedCurrent)
        }

        val totalDownloadedCounter = AtomicLong(
            existingSegments.sumOf { seg ->
                val cur = segmentProgressMap[seg.id]?.get() ?: seg.startByte
                (cur - seg.startByte).coerceAtLeast(0L)
            }
        )

        coroutineScope {
            val reporterJob = launch {
                var lastBytes = totalDownloadedCounter.get()
                var lastTime = System.currentTimeMillis()
                var smoothedSpeed = 0.0

                while (isActive) {
                    delay(350L)
                    val now = System.currentTimeMillis()
                    val currentTotal = totalDownloadedCounter.get()
                    val dtMs = (now - lastTime).coerceAtLeast(1L)
                    val instantSpeed = ((currentTotal - lastBytes).coerceAtLeast(0L) * 1000.0) / dtMs
                    smoothedSpeed = if (smoothedSpeed <= 0.0) instantSpeed else (smoothedSpeed * 0.6 + instantSpeed * 0.4)
                    val speedLong = smoothedSpeed.toLong()

                    val eta = if (initialTask.totalBytes > 0L && speedLong > 0L) {
                        ((initialTask.totalBytes - currentTotal).coerceAtLeast(0L)) / speedLong
                    } else {
                        -1L
                    }

                    downloadDao.updateProgress(
                        taskId = taskId,
                        downloadedBytes = currentTotal,
                        speed = speedLong,
                        eta = eta
                    )

                    existingSegments.forEach { seg ->
                        val cur = segmentProgressMap[seg.id]?.get() ?: seg.currentByte
                        val isDone = seg.endByte >= 0L && cur > seg.endByte
                        downloadDao.updateSegmentProgress(seg.id, cur, isDone)
                    }

                    lastBytes = currentTotal
                    lastTime = now
                }
            }

            try {
                val jobs = existingSegments.filter { !it.completed }.map { seg ->
                    async(Dispatchers.IO) {
                        val counter = segmentProgressMap.getValue(seg.id)
                        downloadSingleSegment(
                            url = initialTask.url,
                            supportsRanges = initialTask.supportsRanges,
                            segment = seg,
                            segmentByteCursor = counter,
                            totalDownloadedCounter = totalDownloadedCounter
                        )
                        downloadDao.updateSegmentProgress(seg.id, counter.get(), true)
                    }
                }
                jobs.awaitAll()
            } finally {
                reporterJob.cancel()
            }
        }

        // Verify integrity & merge segments
        downloadDao.updateTaskStatus(taskId, DownloadStatus.MERGING, speed = 0L, eta = 0L)
        val finalTarget = storageManager.createUniqueTargetFile(
            storageManager.getLibraryDirectory(),
            initialTask.fileName
        )

        mergeSegmentFiles(existingSegments, finalTarget)

        val actualSize = finalTarget.length()
        if (initialTask.totalBytes > 0L && actualSize != initialTask.totalBytes) {
            finalTarget.delete()
            throw IllegalStateException(
                "Integrity check failed: expected ${initialTask.totalBytes} bytes, got $actualSize"
            )
        }

        val publishedUri = storageManager.publishToSystemMediaOrSaf(
            sourceFile = finalTarget,
            fileName = finalTarget.name,
            mimeType = initialTask.mimeType,
            category = initialTask.category,
            safTreeUriString = settings.defaultDirectoryUri
        )

        storageManager.cleanupTempDirectory(taskId)
        settingsDataStore.addLifetimeDownloadedBytes(actualSize)

        val completedAt = System.currentTimeMillis()
        downloadDao.updateTask(
            initialTask.copy(
                fileName = finalTarget.name,
                totalBytes = actualSize,
                downloadedBytes = actualSize,
                status = DownloadStatus.COMPLETED,
                speedBytesPerSec = 0L,
                etaSeconds = 0L,
                localPath = finalTarget.absolutePath,
                contentUri = publishedUri,
                errorMessage = null,
                updatedAtMillis = completedAt,
                completedAtMillis = completedAt
            )
        )

        val durationMs = if (initialTask.category == DownloadCategory.VIDEO || initialTask.category == DownloadCategory.MUSIC) {
            storageManager.probeMediaDurationMillis(finalTarget)
        } else 0L

        mediaDao.insert(
            MediaItemEntity(
                title = finalTarget.name,
                category = initialTask.category,
                mimeType = initialTask.mimeType,
                sizeBytes = actualSize,
                durationMillis = durationMs,
                localPath = finalTarget.absolutePath,
                contentUri = publishedUri,
                sourceUrl = initialTask.url,
                isRecording = false,
                addedAtMillis = completedAt
            )
        )
    }

    private suspend fun downloadSingleSegment(
        url: String,
        supportsRanges: Boolean,
        segment: DownloadSegmentEntity,
        segmentByteCursor: AtomicLong,
        totalDownloadedCounter: AtomicLong
    ) = withContext(Dispatchers.IO) {
        val partFile = File(segment.partFilePath)
        partFile.parentFile?.mkdirs()

        val resumeFrom = segmentByteCursor.get()
        if (segment.endByte >= 0L && resumeFrom > segment.endByte) {
            return@withContext
        }

        val reqBuilder = Request.Builder()
            .url(url)
            .header("User-Agent", UrlProber.USER_AGENT)

        if (supportsRanges && segment.endByte >= 0L) {
            reqBuilder.header("Range", "bytes=$resumeFrom-${segment.endByte}")
        } else if (partFile.exists()) {
            // Single non-range fallback: restart cleanly from byte 0
            val previousBytes = partFile.length()
            if (previousBytes > 0L) {
                totalDownloadedCounter.addAndGet(-previousBytes)
            }
            partFile.delete()
            segmentByteCursor.set(0L)
        }

        okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
            if (!response.isSuccessful && response.code != 206) {
                throw IllegalStateException("HTTP ${response.code} on segment ${segment.segmentIndex}")
            }
            if (supportsRanges && segment.segmentIndex > 0 && response.code != 206) {
                throw IllegalStateException("Server ignored byte-range request (HTTP ${response.code})")
            }
            val body = response.body ?: throw IllegalStateException("Empty response body")
            val input = body.byteStream()
            val buffer = ByteArray(64 * 1024)

            val appendMode = supportsRanges && response.code == 206 && partFile.exists()
            if (!appendMode && partFile.exists()) {
                val previousBytes = partFile.length()
                if (previousBytes > 0L) {
                    totalDownloadedCounter.addAndGet(-previousBytes)
                }
                segmentByteCursor.set(segment.startByte)
            }

            RandomAccessFile(partFile, "rw").use { raf ->
                if (appendMode) {
                    raf.seek((segmentByteCursor.get() - segment.startByte).coerceAtLeast(0L))
                } else {
                    raf.setLength(0L)
                }

                while (isActive) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    rateLimiter.acquire(read)
                    raf.write(buffer, 0, read)
                    segmentByteCursor.addAndGet(read.toLong())
                    totalDownloadedCounter.addAndGet(read.toLong())
                }
            }
        }
    }

    private fun mergeSegmentFiles(segments: List<DownloadSegmentEntity>, target: File) {
        BufferedOutputStream(FileOutputStream(target), 64 * 1024).use { output ->
            val buf = ByteArray(64 * 1024)
            segments.sortedBy { it.segmentIndex }.forEach { seg ->
                val part = File(seg.partFilePath)
                if (!part.exists()) {
                    throw IllegalStateException("Missing segment ${seg.segmentIndex}")
                }
                FileInputStream(part).use { input ->
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        output.write(buf, 0, read)
                    }
                }
            }
            output.flush()
        }
    }

    private suspend fun executeStreamDownload(initialTask: DownloadTaskEntity, settings: AppSettings) {
        val taskId = initialTask.id
        val manifest = streamParser.parseManifest(initialTask.url, initialTask.kind)
        if (manifest.isEncryptedOrDrm) {
            throw IllegalStateException(
                manifest.errorMessage ?: "Encrypted or DRM-protected stream cannot be downloaded."
            )
        }
        val segUrls = buildList {
            manifest.initializationUrl?.let { add(it) }
            addAll(manifest.segmentUrls)
        }
        if (segUrls.isEmpty()) {
            throw IllegalStateException(manifest.errorMessage ?: "No media segments found in stream.")
        }

        val tempDir = storageManager.getTempDirectory(taskId)
        val existingSegments = downloadDao.getSegmentsForTask(taskId)
        val savedSegments = if (existingSegments.size == segUrls.size) {
            existingSegments
        } else {
            downloadDao.deleteSegmentsForTask(taskId)
            val created = segUrls.mapIndexed { index, _ ->
                DownloadSegmentEntity(
                    taskId = taskId,
                    segmentIndex = index,
                    startByte = index.toLong(),
                    endByte = index.toLong(),
                    currentByte = index.toLong(),
                    partFilePath = File(tempDir, "stream_$index.ts").absolutePath,
                    completed = false
                )
            }
            downloadDao.insertSegments(created)
            downloadDao.getSegmentsForTask(taskId)
        }

        val preCompletedSegments = savedSegments.filter { it.completed && File(it.partFilePath).exists() }
        val preBytes = preCompletedSegments.sumOf { File(it.partFilePath).length() }
        val totalBytesCounter = AtomicLong(preBytes)
        val completedSegCounter = AtomicLong(preCompletedSegments.size.toLong())
        val updatedTask = initialTask.copy(
            connectionCount = settings.maxConnectionsPerDownload.coerceIn(1, 4),
            totalBytes = -1L,
            downloadedBytes = preBytes
        )
        downloadDao.updateTask(updatedTask)

        coroutineScope {
            val reporterJob = launch {
                var lastBytes = preBytes
                var lastTime = System.currentTimeMillis()
                while (isActive) {
                    delay(400L)
                    val now = System.currentTimeMillis()
                    val current = totalBytesCounter.get()
                    val dt = (now - lastTime).coerceAtLeast(1L)
                    val speed = ((current - lastBytes).coerceAtLeast(0L) * 1000L) / dt
                    val doneSegs = completedSegCounter.get()
                    val remainingSegs = (segUrls.size - doneSegs).coerceAtLeast(0L)
                    val avgBytesPerSeg = if (doneSegs > 0) current / doneSegs else 0L
                    val eta = if (speed > 0 && avgBytesPerSeg > 0) {
                        (remainingSegs * avgBytesPerSeg) / speed
                    } else -1L
                    downloadDao.updateProgress(taskId, current, speed, eta)
                    lastBytes = current
                    lastTime = now
                }
            }

            try {
                val pendingSegments = savedSegments.filterNot { it.completed && File(it.partFilePath).exists() }
                val parallelism = settings.maxConnectionsPerDownload.coerceIn(1, 4)
                pendingSegments.chunked(parallelism).forEach { batch ->
                    batch.map { seg ->
                        async(Dispatchers.IO) {
                            val segUrl = segUrls[seg.segmentIndex]
                            val outFile = File(seg.partFilePath)
                            val req = Request.Builder()
                                .url(segUrl)
                                .header("User-Agent", UrlProber.USER_AGENT)
                                .build()
                            okHttpClient.newCall(req).execute().use { resp ->
                                if (!resp.isSuccessful) {
                                    throw IllegalStateException("Stream segment ${seg.segmentIndex} HTTP ${resp.code}")
                                }
                                val body = resp.body ?: throw IllegalStateException("Empty stream segment")
                                val buf = ByteArray(64 * 1024)
                                BufferedOutputStream(FileOutputStream(outFile), 64 * 1024).use { fos ->
                                    body.byteStream().use { input ->
                                        while (isActive) {
                                            val r = input.read(buf)
                                            if (r == -1) break
                                            rateLimiter.acquire(r)
                                            fos.write(buf, 0, r)
                                            totalBytesCounter.addAndGet(r.toLong())
                                        }
                                    }
                                    fos.flush()
                                }
                            }
                            completedSegCounter.incrementAndGet()
                            downloadDao.updateSegmentProgress(seg.id, seg.endByte + 1, true)
                        }
                    }.awaitAll()
                }
            } finally {
                reporterJob.cancel()
            }
        }

        downloadDao.updateTaskStatus(taskId, DownloadStatus.MERGING, speed = 0L, eta = 0L)
        val targetExt = if (initialTask.kind == DownloadKind.HLS_STREAM && manifest.initializationUrl == null) "ts" else "mp4"
        val baseStem = initialTask.fileName.substringBeforeLast('.').ifBlank { "stream_${System.currentTimeMillis()}" }
        val finalTarget = storageManager.createUniqueTargetFile(
            storageManager.getLibraryDirectory(),
            "$baseStem.$targetExt"
        )
        mergeSegmentFiles(savedSegments, finalTarget)

        val finalSize = finalTarget.length()
        val finalMime = if (targetExt == "ts") "video/mp2t" else "video/mp4"
        val publishedUri = storageManager.publishToSystemMediaOrSaf(
            sourceFile = finalTarget,
            fileName = finalTarget.name,
            mimeType = finalMime,
            category = DownloadCategory.VIDEO,
            safTreeUriString = settings.defaultDirectoryUri
        )

        storageManager.cleanupTempDirectory(taskId)
        settingsDataStore.addLifetimeDownloadedBytes(finalSize)

        val completedAt = System.currentTimeMillis()
        downloadDao.updateTask(
            updatedTask.copy(
                fileName = finalTarget.name,
                mimeType = finalMime,
                category = DownloadCategory.VIDEO,
                totalBytes = finalSize,
                downloadedBytes = finalSize,
                status = DownloadStatus.COMPLETED,
                speedBytesPerSec = 0L,
                etaSeconds = 0L,
                localPath = finalTarget.absolutePath,
                contentUri = publishedUri,
                updatedAtMillis = completedAt,
                completedAtMillis = completedAt
            )
        )

        mediaDao.insert(
            MediaItemEntity(
                title = finalTarget.name,
                category = DownloadCategory.VIDEO,
                mimeType = finalMime,
                sizeBytes = finalSize,
                durationMillis = storageManager.probeMediaDurationMillis(finalTarget),
                localPath = finalTarget.absolutePath,
                contentUri = publishedUri,
                sourceUrl = initialTask.url,
                isRecording = false,
                addedAtMillis = completedAt
            )
        )
    }
}
