package com.example.a9zad

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.delay

class FinalReportWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_CITIES     = "cities"
        const val KEY_TEMPS      = "temperatures"
        const val KEY_CONDITIONS = "conditions"
        const val KEY_REPORT     = "report"
    }

    override suspend fun doWork(): Result {
        setForeground(createForegroundInfo("Все данные получены, формируем отчёт…"))

        val cities = inputData.getStringArray(KEY_CITIES)     ?: return Result.failure()
        val temps  = inputData.getIntArray(KEY_TEMPS)         ?: return Result.failure()
        val conds  = inputData.getStringArray(KEY_CONDITIONS) ?: Array(cities.size) { "облачно" }

        delay(1500L)

        val avgTemp = if (temps.isNotEmpty()) temps.average().toInt() else 0
        val sign    = if (avgTemp >= 0) "+" else ""

        // Строим текст отчёта
        val lines = cities.mapIndexed { i, city ->
            val t = temps.getOrNull(i) ?: 0
            val c = conds.getOrNull(i) ?: "облачно"
            val s = if (t >= 0) "+$t" else "$t"
            "$city: $s°C, $c"
        }.joinToString("\n")

        val reportText = "Итоговый прогноз:\n$lines\n\nСредняя температура: $sign${avgTemp}°C"

        NotificationHelper.updateNotification(
            context,
            title   = "Прогноз погоды готов",
            text    = "Средняя температура $sign${avgTemp}°C",
            ongoing = false
        )

        return Result.success(workDataOf(KEY_REPORT to reportText))
    }

    private fun createForegroundInfo(text: String): ForegroundInfo {
        NotificationHelper.createChannel(context)
        val notification = NotificationHelper.buildNotification(
            context,
            title = "Прогноз погоды",
            text  = text
        )
        return ForegroundInfo(
            NotificationHelper.NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }
}