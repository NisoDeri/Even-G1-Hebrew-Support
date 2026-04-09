package com.mentra.core.dashboard.providers

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.mentra.core.Bridge
import kotlinx.coroutines.runBlocking
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicReference

/**
 * Reads daily steps and calories from Health Connect (Samsung Health syncs to it).
 * Caches results for 5 minutes.
 */
class HealthProvider(private val context: Context) {

    data class HealthData(
        val steps: Long,
        val caloriesBurned: Double
    )

    companion object {
        private const val TAG = "HealthProvider"
        private const val CACHE_DURATION_MS = 5 * 60 * 1000L

        val PERMISSIONS = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class)
        )
    }

    private val cached = AtomicReference<Pair<Long, HealthData>?>(null)
    private var available: Boolean? = null

    fun isHealthConnectAvailable(): Boolean {
        if (available != null) return available!!
        val status = HealthConnectClient.getSdkStatus(context)
        available = status == HealthConnectClient.SDK_AVAILABLE
        if (available != true) {
            Bridge.log("$TAG: Health Connect not available (status=$status)")
        }
        return available!!
    }

    fun getHealthData(): HealthData? {
        if (!isHealthConnectAvailable()) return null

        val now = System.currentTimeMillis()
        val cache = cached.get()
        if (cache != null && (now - cache.first) < CACHE_DURATION_MS) {
            return cache.second
        }

        return try {
            val data = fetchTodayData()
            if (data != null) {
                cached.set(Pair(now, data))
            }
            data
        } catch (e: Exception) {
            Bridge.log("$TAG: Error: ${e.message}")
            cache?.second
        }
    }

    fun formatForDisplay(data: HealthData): List<String> {
        val stepsStr = "%,d".format(data.steps)
        val calStr = "%,.0f".format(data.caloriesBurned)
        val stepGoal = getStepGoal()
        val pct = ((data.steps.toDouble() / stepGoal) * 100).toInt().coerceAtMost(100)
        val barLen = 10
        val filled = (pct * barLen / 100).coerceIn(0, barLen)
        val bar = "|" + "=".repeat(filled) + "-".repeat(barLen - filled) + "| $pct%"
        return listOf(
            "$stepsStr steps",
            bar,
            "$calStr kcal"
        )
    }

    private fun getStepGoal(): Long {
        return (com.mentra.core.GlassesStore.get("core", "health_step_goal") as? Number)?.toLong() ?: 10000L
    }

    private fun fetchTodayData(): HealthData? {
        val client = HealthConnectClient.getOrCreate(context)

        val today = LocalDate.now()
        val startOfDay = today.atStartOfDay(ZoneId.systemDefault()).toInstant()
        val now = java.time.Instant.now()

        return runBlocking {
            try {
                val granted = client.permissionController.getGrantedPermissions()
                if (!granted.containsAll(PERMISSIONS)) {
                    Bridge.log("$TAG: Missing permissions — granted: $granted")
                    return@runBlocking null
                }

                val response = client.aggregate(
                    AggregateRequest(
                        metrics = setOf(
                            StepsRecord.COUNT_TOTAL,
                            ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL
                        ),
                        timeRangeFilter = TimeRangeFilter.between(startOfDay, now)
                    )
                )

                val steps = response[StepsRecord.COUNT_TOTAL] ?: 0L
                val calories = response[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]
                    ?.inKilocalories ?: 0.0

                Bridge.log("$TAG: Today steps=$steps cal=${"%.0f".format(calories)}")
                HealthData(steps = steps, caloriesBurned = calories)
            } catch (e: Exception) {
                Bridge.log("$TAG: Fetch error: ${e.message}")
                null
            }
        }
    }
}
