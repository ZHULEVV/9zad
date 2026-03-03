package com.example.a9zad

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.work.*
import com.example.a9zad.ui.theme._9zadTheme

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        NotificationHelper.createChannel(this)

        setContent {
            _9zadTheme {
                WeatherScreen()
            }
        }
    }
}

enum class CityStatus { WAITING, LOADING, DONE }

data class CityState(
    val name: String,
    val status: CityStatus = CityStatus.WAITING,
    val temperature: Int? = null,
    val condition: String? = null
)

@Composable
fun WeatherScreen() {
    val context = LocalContext.current
    val workManager = WorkManager.getInstance(context)

    val cities = remember { listOf("Москва", "Лондон", "Нью-Йорк") }

    var cityStates by remember { mutableStateOf(cities.map { CityState(it) }) }
    var screenStatus by remember { mutableStateOf("Готов начать") }
    var isRunning by remember { mutableStateOf(false) }
    var reportText by remember { mutableStateOf<String?>(null) }

    // Наблюдаем за каждым городом по тегу
    cities.forEachIndexed { index, city ->
        val workInfos by workManager.getWorkInfosByTagFlow(city)
            .collectAsState(initial = emptyList())

        LaunchedEffect(workInfos) {
            val info = workInfos.firstOrNull() ?: return@LaunchedEffect
            val newStatus = when (info.state) {
                WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED -> CityStatus.LOADING
                WorkInfo.State.SUCCEEDED -> CityStatus.DONE
                else -> CityStatus.WAITING
            }
            val temp = if (info.state == WorkInfo.State.SUCCEEDED)
                info.outputData.getInt(WeatherWorker.KEY_TEMPERATURE, 0) else null
            val cond = if (info.state == WorkInfo.State.SUCCEEDED)
                info.outputData.getString(WeatherWorker.KEY_CONDITION) else null

            cityStates = cityStates.toMutableList().also {
                it[index] = it[index].copy(status = newStatus, temperature = temp, condition = cond)
            }
        }
    }

    // Наблюдаем за финальным Worker
    val finalInfos by workManager.getWorkInfosByTagFlow("final_report")
        .collectAsState(initial = emptyList())

    LaunchedEffect(finalInfos) {
        val info = finalInfos.firstOrNull() ?: return@LaunchedEffect
        when (info.state) {
            WorkInfo.State.ENQUEUED -> {
                screenStatus = "Загрузка... (${cities.size} в процессе)"
                isRunning = true
            }
            WorkInfo.State.RUNNING -> {
                screenStatus = "Формируем отчёт…"
            }
            WorkInfo.State.SUCCEEDED -> {
                screenStatus = "Все данные получены!"
                isRunning = false
                reportText = info.outputData.getString(FinalReportWorker.KEY_REPORT)
            }
            WorkInfo.State.FAILED, WorkInfo.State.CANCELLED -> {
                screenStatus = "Готов начать"
                isRunning = false
            }
            else -> {}
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Прогноз погоды",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = screenStatus,
                color = if (isRunning) MaterialTheme.colorScheme.primary else Color.Gray,
                fontSize = 14.sp
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Карточки городов
            cityStates.forEach { city ->
                CityCard(city)
                Spacer(modifier = Modifier.height(8.dp))
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Итоговый отчёт
            if (reportText != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFEEEEEE),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = reportText!!,
                        modifier = Modifier.padding(16.dp),
                        fontSize = 14.sp,
                        lineHeight = 22.sp
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            Spacer(modifier = Modifier.weight(1f))

            // Кнопки
            if (isRunning) {
                Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("В процессе...")
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        workManager.cancelUniqueWork("weather_chain")
                        isRunning = false
                        screenStatus = "Готов начать"
                        cityStates = cities.map { CityState(it) }
                        reportText = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Отменить")
                }
            } else {
                Button(
                    onClick = {
                        cityStates = cities.map { CityState(it) }
                        reportText = null
                        screenStatus = "Загрузка... (${cities.size} в процессе)"
                        isRunning = true
                        startWeatherWork(workManager, cities)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Собрать прогноз")
                }
            }
        }
    }
}

@Composable
fun CityCard(city: CityState) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFF2F2F2),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(city.name, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                Spacer(modifier = Modifier.height(2.dp))
                when (city.status) {
                    CityStatus.WAITING -> Text("Ожидание", color = Color.Gray, fontSize = 13.sp)
                    CityStatus.LOADING -> Text("Загружается...", color = Color.Gray, fontSize = 13.sp)
                    CityStatus.DONE    -> Text("Готово", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp)
                }
            }
            when (city.status) {
                CityStatus.LOADING -> CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp
                )
                CityStatus.DONE -> Text(
                    text = "${if ((city.temperature ?: 0) >= 0) "+" else ""}${city.temperature}°C",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                else -> {}
            }
        }
    }
}

private fun startWeatherWork(workManager: WorkManager, cities: List<String>) {
    val cityData = mapOf(
        "Москва"   to Pair(21, "ясно"),
        "Лондон"   to Pair(-2, "дождь"),
        "Нью-Йорк" to Pair(-7, "дождь")
    )

    val weatherRequests = cities.map { city ->
        val (temp, cond) = cityData[city] ?: Pair(10, "облачно")
        OneTimeWorkRequestBuilder<WeatherWorker>()
            .addTag(city)
            .setInputData(
                workDataOf(
                    WeatherWorker.KEY_CITY        to city,
                    WeatherWorker.KEY_TEMPERATURE to temp,
                    WeatherWorker.KEY_CONDITION   to cond
                )
            )
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
    }

    val temps = cities.map { cityData[it]?.first ?: 10 }.toIntArray()
    val conds = cities.map { cityData[it]?.second ?: "облачно" }.toTypedArray()

    val finalRequest = OneTimeWorkRequestBuilder<FinalReportWorker>()
        .addTag("final_report")
        .setInputData(
            workDataOf(
                FinalReportWorker.KEY_CITIES     to cities.toTypedArray(),
                FinalReportWorker.KEY_TEMPS      to temps,
                FinalReportWorker.KEY_CONDITIONS to conds
            )
        )
        .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        .build()

    workManager.beginUniqueWork(
        "weather_chain",
        ExistingWorkPolicy.REPLACE,
        weatherRequests
    )
        .then(finalRequest)
        .enqueue()
}