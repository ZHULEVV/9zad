package com.example.a9zad

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.delay

class WeatherWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_CITY        = "city"
        const val KEY_TEMPERATURE = "temperature"
        const val KEY_CONDITION   = "condition"
    }

    override suspend fun doWork(): Result {
        val city  = inputData.getString(KEY_CITY)        ?: return Result.failure()
        val temp  = inputData.getInt(KEY_TEMPERATURE, 0)
        val cond  = inputData.getString(KEY_CONDITION)   ?: "облачно"

        setForeground(createForegroundInfo(city))

        // Симуляция задержки сети
        delay((2000L..4000L).random())

        return Result.success(
            workDataOf(
                KEY_CITY        to city,
                KEY_TEMPERATURE to temp,
                KEY_CONDITION   to cond
            )
        )
    }

    private fun createForegroundInfo(city: String): ForegroundInfo {
        NotificationHelper.createChannel(context)
        val notification = NotificationHelper.buildNotification(
            context,
            title = "Загрузка погоды",
            text  = "Загружаем данные для: $city…"
        )
        return ForegroundInfo(
            NotificationHelper.NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }
}