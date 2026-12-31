package com.healthstats.app.data.health

import com.healthstats.app.data.local.CacheData
import com.healthstats.app.data.local.CacheStore
import com.healthstats.app.data.model.DayStat
import com.healthstats.app.data.model.HcStatus
import com.healthstats.app.data.model.BodyMetrics
import com.healthstats.app.data.model.RoutePoint
import com.healthstats.app.data.model.RouteResult
import com.healthstats.app.data.model.TimedValue
import com.healthstats.app.data.model.Workout
import com.healthstats.app.data.remote.IntervalsClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.cancelAndJoin
import java.time.LocalDate
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/** One line of the sync journal. [code] says what happened, [a] and [b] are numbers for the text. */
data class SyncLogLine(val time: Long, val code: Int, val a: Int = 0, val b: Int = 0, val text: String = "") {
    companion object {
        const val START_FULL = 1
        const val START_INCREMENTAL = 2
        const val WORKOUTS = 3
        const val DAYS = 4
        const val METRICS = 5
        const val STATS = 6
        const val DONE = 7
        const val ERROR = 8
        const val CANCELLED = 9
    }
}

data class SyncError(val timeout: Boolean, val detail: String = "")

/** What the screens read. [loading] = first read in progress; [enriching] = stats of each workout are still coming. */
data class HealthState(
    val workouts: List<Workout> = emptyList(), // merged, newest first
    val days: List<DayStat> = emptyList(),     // oldest first
    val metrics: BodyMetrics = BodyMetrics(),
    val progress: Float = 0f,                  // 0..1 of the whole sync
    val granted: Set<String> = emptySet(),
    val syncLog: List<SyncLogLine> = emptyList(), // newest first
    val syncIncremental: Boolean = false,
    val syncSince: Long = 0L,
    val loading: Boolean = false,
    val loadingStage: Int = 0,                 // 1 workouts, 2 daily totals, 3 sleep/heart/body, 4 workout stats
    val enriching: Boolean = false,
    val statsDone: Int = 0,
    val statsTotal: Int = 0,
    val error: SyncError? = null,
    val status: HcStatus = HcStatus.Unavailable,
    val permitted: Boolean = false,
    val lastSync: Long = 0L,
    val ready: Boolean = false,                // saved data is loaded (never blocks the UI)
) {
    /** True while any part of a sync is running. */
    val syncing: Boolean get() = loading || enriching
}

/** Holds the app data and does the sync. Screens only read [state]. */
class HealthRepository(
    private val hc: HealthConnectManager,
    private val cache: CacheStore,
    private val scope: CoroutineScope,
) {
    private companion object {
        const val DAY_MS = 86_400_000L
    }

    private val _state = MutableStateFlow(HealthState())
    val state: StateFlow<HealthState> = _state.asStateFlow()

    // Original sessions from Health Connect, before merging duplicates
    private val rawLock = Any()
    private val initLock = Mutex()
    private var raw: List<Workout> = emptyList()
    private val routes = ConcurrentHashMap<String, List<RoutePoint>>()
    private val running = AtomicBoolean(false) // only one sync at a time
    @Volatile private var fullSyncAt = 0L
    @Volatile private var grantedAtFullSync: Set<String> = emptySet()
    @Volatile private var syncJob: Job? = null

    private fun setRaw(f: (List<Workout>) -> List<Workout>) = synchronized(rawLock) {
        raw = f(raw)
        val merged = ActivityMerger.merge(raw).sortedByDescending { it.start }
        _state.update { it.copy(workouts = merged) }
    }

    // ---- Start and permissions ----

    /** Loads saved data, then checks Health Connect. Call once at app start. It never throws. */
    suspend fun init() = initLock.withLock {
        // The app, the widget and the background worker all call this: load only once
        if (_state.value.ready) return@withLock
        try {
            cache.load()?.let { c ->
                setRaw { c.workouts }
                fullSyncAt = c.fullSyncAt
                grantedAtFullSync = c.granted.toSet()
                _state.update { it.copy(days = c.days, lastSync = c.lastSync, metrics = c.metrics) }
            }
            refreshStatus()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The app opens with empty data and the user can sync again
        } finally {
            _state.update { it.copy(ready = true) }
        }
    }

    /** Health Connect status + permissions right now. Call again when the app comes back to the screen. */
    suspend fun refreshStatus() {
        val st = try { hc.status() } catch (e: Exception) { HcStatus.Unavailable }
        val g: Set<String> = if (st == HcStatus.Available) {
            try { hc.granted() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptySet() }
        } else emptySet()
        _state.update { it.copy(status = st, granted = g, permitted = g.any { p -> p != HealthPermissions.HISTORY }) }
    }

    /** Every granted permission, including the ones that are not data types. */
    suspend fun grantedNow(): Set<String> = try { hc.allGranted() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptySet() }

    /** Call with the result of the permission dialog. */
    fun onPermissionsResult(granted: Set<String>) {
        val g = granted.filter { it in HealthPermissions.ALL }.toSet()
        _state.update { it.copy(permitted = g.any { p -> p != HealthPermissions.HISTORY }, granted = g) }
    }

    suspend fun heightCm(): Int = hc.heightCm()

    // ---- Sync ----

    fun sync() {
        val s = _state.value
        if (s.loading || !s.permitted || s.status != HcStatus.Available) return
        if (!running.compareAndSet(false, true)) return
        syncJob = scope.launch {
            try {
                runSync()
            } finally {
                running.set(false)
                _state.update { it.copy(loading = false, loadingStage = 0, enriching = false) }
            }
        }
    }

    private fun progress(p: Float, stage: Int = -1) {
        _state.update { it.copy(progress = p.coerceIn(0f, 1f), loadingStage = if (stage >= 0) stage else it.loadingStage) }
    }

    private fun log(code: Int, a: Int = 0, b: Int = 0, text: String = "") {
        _state.update { it.copy(syncLog = (listOf(SyncLogLine(System.currentTimeMillis(), code, a, b, text)) + it.syncLog).take(40)) }
    }

    /** Stops the sync that is running (what was already read is kept). */
    fun cancelSync() {
        syncJob?.cancel()
    }

    /** Forget the "last full import" date: the next sync reads everything again. */
    fun fullResync() {
        fullSyncAt = 0L
        sync()
    }

    /** Replace the window that was read again, keep the rest (and keep everything for a part that failed). */
    private fun mergeMetrics(old: BodyMetrics, n: BodyRead, since: Long): BodyMetrics {
        val zone = ZoneId.systemDefault()
        val sinceDay = if (since <= 0) Long.MIN_VALUE else Instant.ofEpochMilli(since).atZone(zone).toLocalDate().toEpochDay()
        val start = if (since <= 0) Long.MIN_VALUE else LocalDate.ofEpochDay(sinceDay).atStartOfDay(zone).toInstant().toEpochMilli()
        fun series(o: List<TimedValue>, nw: List<TimedValue>?) =
            if (nw == null) o else (o.filter { it.time < start } + nw).sortedBy { it.time }
        val extra = HashMap(old.extra)
        n.extra.forEach { (id, fresh) ->
            extra[id] = (old.extra[id].orEmpty().filter { it.epochDay < sinceDay } + fresh).sortedBy { it.epochDay }
        }
        return BodyMetrics(
            sleep = if (n.sleep == null) old.sleep else (old.sleep.filter { it.endMs < start } + n.sleep).sortedBy { it.endMs },
            restingHr = series(old.restingHr, n.restingHr),
            weight = series(old.weight, n.weight),
            hrv = series(old.hrv, n.hrv),
            spo2 = series(old.spo2, n.spo2),
            vo2 = series(old.vo2, n.vo2),
            hrDays = if (n.hrDays == null) old.hrDays else (old.hrDays.filter { it.epochDay < sinceDay } + n.hrDays).sortedBy { it.epochDay },
            extra = extra,
        )
    }

    /**
     * First sync (or every 14 days): read everything and save it.
     * Other syncs: read only what happened since the last sync (3 days of overlap) and merge it into the saved data.
     */
    private suspend fun runSync() {
        val now = System.currentTimeMillis()
        val prev = _state.value
        // A newly allowed type needs its whole history: only a full import reads it
        val newAccess = !grantedAtFullSync.containsAll(prev.granted)
        val incremental = prev.lastSync > 0 && fullSyncAt > 0 && now - fullSyncAt < 14 * DAY_MS && !newAccess
        // One week of overlap: watches often send their data days late
        val since = if (incremental) {
            val zone = ZoneId.systemDefault()
            Instant.ofEpochMilli(prev.lastSync - 7 * DAY_MS).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()
        } else 0L
        _state.update { it.copy(loading = true, loadingStage = 1, progress = 0.02f, error = null, statsDone = 0, statsTotal = 0, syncIncremental = incremental, syncSince = since) }
        log(if (incremental) SyncLogLine.START_INCREMENTAL else SyncLogLine.START_FULL)
        try {
            // 1) Workouts, no stats yet: the list shows up at once (0 - 20 %)
            val canExercise = HealthPermissions.EXERCISE in prev.granted
            val sessions = if (canExercise) withTimeout(90_000) { hc.sessions(since, now) } else emptyList()
            val old = synchronized(rawLock) { raw.associateBy { it.id } }
            setRaw { list ->
                val keep = when {
                    !canExercise -> list
                    incremental -> list.filter { it.start < since }
                    else -> emptyList()
                }
                keep + sessions.map { n ->
                    val o = old[n.id]
                    if (o != null && o.statsDone && o.start == n.start && o.end == n.end) {
                        n.copy(distanceM = o.distanceM, kcal = o.kcal, steps = o.steps, hrAvg = o.hrAvg, hrMax = o.hrMax, hrMin = o.hrMin, statsDone = true)
                    } else n
                }
            }
            log(SyncLogLine.WORKOUTS, sessions.size)
            progress(0.2f, 2)

            // 2) Daily totals: steps, distance, calories (20 - 50 %)
            // No limit: a full import starts at the very first data in Health Connect
            val from = if (incremental) since else minOf(hc.firstDataMs(), synchronized(rawLock) { raw.minOfOrNull { it.start } } ?: now)
            val read = withTimeoutOrNull(600_000) { hc.daily(from, now) { f -> progress(0.2f + 0.3f * f) } }
            val fresh = read?.days.orEmpty()
            val fromDay = Instant.ofEpochMilli(from).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay()
            // Never wipe saved data when a read fails: days of a failed period are kept
            val merged = if (read == null) prev.days else {
                val kept = prev.days.filter { d -> (incremental && d.epochDay < fromDay) || read.failed.any { d.epochDay in it } }
                (kept + fresh).associateBy { it.epochDay }.values.toList()
            }
            _state.update { it.copy(days = merged.sortedBy { d -> d.epochDay }, lastSync = now) }
            log(SyncLogLine.DAYS, fresh.size)
            progress(0.5f, 3)

            // 3) Sleep, resting heart rate, weight, HRV, oxygen, VO2 max (50 - 60 %)
            val read3 = withTimeoutOrNull(600_000) { hc.metrics(prev.granted, if (incremental) since else null) }
            if (read3 != null) {
                _state.update { it.copy(metrics = mergeMetrics(it.metrics, read3, if (incremental) since else 0L)) }
            }
            log(SyncLogLine.METRICS, read3?.sleep?.size ?: 0, read3?.hrDays?.size ?: 0)
            _state.update { it.copy(loading = false) }
            progress(0.6f)
            if (!incremental) {
                fullSyncAt = now
                grantedAtFullSync = prev.granted
            }
            persist()

            // 4) Stats of each new workout, newest first, in the background (60 - 100 %)
            enrich()
            persist()
            progress(1f)
            log(SyncLogLine.DONE)
        } catch (e: TimeoutCancellationException) {
            _state.update { it.copy(error = SyncError(timeout = true)) }
            log(SyncLogLine.ERROR, text = "timeout")
        } catch (e: CancellationException) {
            log(SyncLogLine.CANCELLED)
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = SyncError(timeout = false, detail = e.message ?: e.javaClass.simpleName)) }
            log(SyncLogLine.ERROR, text = e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun enrich() {
        val pending = synchronized(rawLock) { raw.filter { !it.statsDone }.sortedByDescending { it.start } }
        if (pending.isEmpty()) return
        _state.update { it.copy(enriching = true, loadingStage = 4, statsDone = 0, statsTotal = pending.size) }
        log(SyncLogLine.STATS, 0, pending.size)
        var done = 0
        for (chunk in pending.chunked(6)) {
            val results = coroutineScope {
                chunk.map { w -> async { withTimeoutOrNull(12_000) { hc.stats(w) } ?: w } }.awaitAll()
            }
            val byId = results.associateBy { it.id }
            setRaw { list -> list.map { byId[it.id] ?: it } }
            done += chunk.size
            _state.update { it.copy(statsDone = done) }
            progress(0.6f + 0.4f * done / pending.size)
        }
        _state.update { it.copy(enriching = false) }
    }

    private suspend fun persist() {
        val s = _state.value
        val list = synchronized(rawLock) { raw }
        cache.save(CacheData(list, s.days, s.lastSync, s.metrics, fullSyncAt, grantedAtFullSync.toList()))
    }

    // ---- Detail screen helpers ----

    /**
     * Route of a workout. Order: Health Connect (this copy, then the merged copies),
     * then Intervals.icu if set up, then ask the user's approval in Health Connect.
     */
    suspend fun route(w: Workout, intervals: IntervalsClient?): RouteResult {
        routes[w.id]?.let { return RouteResult.Data(it) }
        var consent: RouteResult.Consent? = null
        for (id in listOf(w.id) + w.alts) {
            when (val r = hc.route(id)) {
                is RouteResult.Data -> if (r.points.size >= 2) { routes[w.id] = r.points; return r }
                is RouteResult.Consent -> if (consent == null) consent = r
                RouteResult.None -> {}
            }
        }
        if (intervals != null) {
            val pts = intervals.route(w.start)
            if (pts != null) { routes[w.id] = pts; return RouteResult.Data(pts) }
        }
        return consent ?: RouteResult.None
    }

    /** Called after the user approved a route in the Health Connect dialog. */
    fun saveRoute(workoutId: String, points: List<RoutePoint>) {
        routes[workoutId] = points
    }

    fun pointsOf(route: androidx.health.connect.client.records.ExerciseRoute): List<RoutePoint> = hc.pointsOf(route)

    suspend fun cadence(w: Workout, bike: Boolean): List<TimedValue> = hc.cadence(w.start, w.end, w.source, bike)

    /** Sync and wait for the end (used by the background worker). */
    suspend fun syncAndWait() {
        sync()
        syncJob?.join()
    }

    suspend fun heartRate(w: Workout): List<TimedValue> = hc.heartRate(w.start, w.end, w.source)
    suspend fun speed(w: Workout): List<TimedValue> = hc.speed(w.start, w.end, w.source)
    suspend fun power(w: Workout): List<TimedValue> = hc.power(w.start, w.end, w.source)

    suspend fun clearCache() {
        syncJob?.cancelAndJoin()
        cache.clear()
        fullSyncAt = 0L
        synchronized(rawLock) { raw = emptyList() }
        routes.clear()
        _state.update { it.copy(workouts = emptyList(), days = emptyList(), metrics = BodyMetrics(), lastSync = 0L, error = null) }
    }
}
