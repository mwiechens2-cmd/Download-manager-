package com.example.service

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.DownloadXApplication
import com.example.data.model.DownloadStatus

class ScheduledDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(KEY_TASK_ID, -1L)
        if (taskId <= 0L) return Result.failure()

        val container = (applicationContext as DownloadXApplication).container
        val task = container.database.downloadDao().getTaskById(taskId) ?: return Result.success()
        if (task.status == DownloadStatus.SCHEDULED) {
            container.database.downloadDao().updateTaskStatus(
                taskId = taskId,
                status = DownloadStatus.QUEUED,
                errorMessage = null
            )
            container.downloadCoordinator.triggerQueue()
        }
        return Result.success()
    }

    companion object {
        const val KEY_TASK_ID = "task_id"
    }
}
