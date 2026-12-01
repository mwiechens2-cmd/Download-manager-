package com.example.data.model

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class DownloadStatus {
    QUEUED,
    PROBING,
    DOWNLOADING,
    PAUSED,
    MERGING,
    COMPLETED,
    FAILED,
    SCHEDULED,
    CANCELLED
}

enum class DownloadCategory(val label: String) {
    VIDEO("Videos"),
    MUSIC("Music"),
    IMAGE("Images"),
    DOCUMENT("Documents"),
    APK("APK files"),
    ARCHIVE("Archives"),
    OTHER("Other")
}

enum class DownloadKind {
    HTTP_FILE,
    HLS_STREAM,
    DASH_STREAM
}

@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val url: String,
    val fileName: String,
    val mimeType: String,
    val category: DownloadCategory,
    val kind: DownloadKind = DownloadKind.HTTP_FILE,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val connectionCount: Int = 4,
    val supportsRanges: Boolean = false,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val eTag: String? = null,
    val localPath: String? = null,
    val contentUri: String? = null,
    val errorMessage: String? = null,
    val retryCount: Int = 0,
    val scheduledAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null
)

@Entity(
    tableName = "download_segments",
    foreignKeys = [
        ForeignKey(
            entity = DownloadTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("taskId")]
)
data class DownloadSegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskId: Long,
    val segmentIndex: Int,
    val startByte: Long,
    val endByte: Long,
    val currentByte: Long,
    val partFilePath: String,
    val completed: Boolean = false
)

data class DownloadWithSegments(
    @Embedded val task: DownloadTaskEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "taskId"
    )
    val segments: List<DownloadSegmentEntity>
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val url: String,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "media_items")
data class MediaItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val category: DownloadCategory,
    val mimeType: String,
    val sizeBytes: Long,
    val durationMillis: Long = 0L,
    val localPath: String,
    val contentUri: String? = null,
    val sourceUrl: String? = null,
    val isRecording: Boolean = false,
    val addedAtMillis: Long = System.currentTimeMillis()
)

data class UrlProbeResult(
    val url: String,
    val fileName: String,
    val mimeType: String,
    val totalBytes: Long,
    val supportsRanges: Boolean,
    val eTag: String?,
    val kind: DownloadKind,
    val isDrmOrEncrypted: Boolean = false,
    val warningMessage: String? = null
)

data class StreamVariant(
    val label: String,
    val url: String,
    val bandwidth: Long = 0L,
    val resolution: String? = null
)

data class StreamManifestResult(
    val kind: DownloadKind,
    val isEncryptedOrDrm: Boolean,
    val errorMessage: String? = null,
    val variants: List<StreamVariant> = emptyList(),
    val segmentUrls: List<String> = emptyList(),
    val initializationUrl: String? = null
)

enum class RecorderAudioSource(val label: String) {
    MUTE("Muted"),
    MICROPHONE("Microphone"),
    SYSTEM_AUDIO("System Audio"),
    MIC_AND_SYSTEM("Mic + System")
}

enum class RecorderResolution(val label: String, val width: Int, val height: Int, val bitrate: Int) {
    HD_720("720p HD", 720, 1280, 6_000_000),
    FHD_1080("1080p FHD", 1080, 1920, 12_000_000),
    NATIVE("Native", 0, 0, 14_000_000)
}

enum class RecorderFps(val fps: Int, val label: String) {
    FPS_24(24, "24 fps"),
    FPS_30(30, "30 fps"),
    FPS_60(60, "60 fps")
}

enum class MobileDataPreference(val label: String) {
    ALLOW("Allow Always"),
    WARN("Ask Before Download"),
    PAUSE("Pause on Cellular")
}

data class AppSettings(
    val maxSimultaneousDownloads: Int = 3,
    val maxConnectionsPerDownload: Int = 4,
    val speedLimitKbps: Int = 0, // 0 = Unlimited
    val wifiOnlyMode: Boolean = false,
    val mobileDataPreference: MobileDataPreference = MobileDataPreference.ALLOW,
    val defaultDirectoryUri: String? = null,
    val defaultDirectoryLabel: String = "App Downloads + MediaStore",
    val notificationsEnabled: Boolean = true,
    val autoRetryEnabled: Boolean = true,
    val maxRetryAttempts: Int = 3,
    val oledBlackTheme: Boolean = false,
    val totalLifetimeDownloadedBytes: Long = 0L
)
