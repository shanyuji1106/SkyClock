package com.justin.skyclock.content

import java.time.LocalTime
import java.util.Locale

enum class Face(val title: String) {
    CLOUD("云朵"), GLASS("雾镜"), ICE("冰川"), SUNSET("暮金");

    companion object {
        fun restore(name: String?) = entries.firstOrNull { it.name == name } ?: CLOUD
    }
}

enum class Phase(val minutes: Int) { WORK(25), REST(5) }
enum class Status { READY, RUNNING, PAUSED, DONE }

data class Timer(
    val phase: Phase = Phase.WORK,
    val status: Status = Status.READY,
    // Elapsed-realtime deadline while running, frozen milliseconds when paused.
    val value: Long = 0L
) {
    val duration get() = phase.minutes * 60_000L
    fun left(now: Long) = when (status) {
        Status.READY -> duration
        Status.RUNNING -> (value - now).coerceIn(0L, duration)
        Status.PAUSED -> value.coerceIn(0L, duration)
        Status.DONE -> 0L
    }
    fun at(now: Long) = if (status == Status.RUNNING && left(now) == 0L)
        Timer(phase, Status.DONE) else this

    fun advance(now: Long): Timer = when (status) {
        Status.READY, Status.PAUSED -> Timer(phase, Status.RUNNING, now + left(now))
        Status.RUNNING -> if (left(now) == 0L) at(now) else Timer(phase, Status.PAUSED, left(now))
        Status.DONE -> Timer(if (phase == Phase.WORK) Phase.REST else Phase.WORK).advance(now)
    }

    fun display(now: Long): String {
        val seconds = (left(now) + 999) / 1000
        return digits((seconds / 60).toInt(), (seconds % 60).toInt())
    }

    val action get() = when (status) {
        Status.READY -> "开始专注"
        Status.RUNNING -> "暂停"
        Status.PAUSED -> "继续"
        Status.DONE -> if (phase == Phase.WORK) "开始休息" else "开始专注"
    }
    val label get() = when (status) {
        Status.DONE -> if (phase == Phase.WORK) "专注完成" else "休息结束"
        Status.PAUSED -> "已暂停"
        else -> if (phase == Phase.WORK) "专注" else "休息"
    }
}

/** Keep the old wall-clock field for upgrades and restarts of the headset.
 * Within one boot the elapsed deadline survives sleep, process death and clock edits. */
internal data class SavedTimer(
    val phase: String?,
    val status: String?,
    val value: Long,
    val deadline: Long = 0L,
    val boot: Int = -1
) {
    fun restore(wall: Long, elapsed: Long, currentBoot: Int): Timer {
        val p = Phase.entries.find { it.name == phase } ?: return Timer()
        val s = Status.entries.find { it.name == status } ?: return Timer(p)
        val timer = Timer(p, s)
        if (s == Status.PAUSED) return timer.copy(value = value.coerceIn(0L, timer.duration))
        if (s != Status.RUNNING) return timer
        val remaining = if (boot >= 0 && boot == currentBoot && deadline > 0L) {
            deadline - elapsed
        } else {
            value.coerceAtLeast(0L) - wall
        }
        return timer.copy(value = elapsed + remaining.coerceIn(0L, timer.duration)).at(elapsed)
    }
}

internal fun Timer.save(wall: Long, elapsed: Long, boot: Int): SavedTimer =
    if (status == Status.RUNNING) SavedTimer(phase.name, status.name, wall + left(elapsed), value, boot)
    else SavedTimer(phase.name, status.name, value)

private fun digits(a: Int, b: Int) = String.format(Locale.ROOT, "%02d:%02d", a, b)
fun localDisplay(time: LocalTime) = digits(time.hour, time.minute)
