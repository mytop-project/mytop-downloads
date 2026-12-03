package dev.droidtop.shared.downloads

/*
 * The state and numbers of a job (a download, or work that is not a download: a scrape, a save sync, a rescan), as
 * every screen, widget and notification reads them. Platform-neutral: no Android types. Migrated from droidtop
 * `plugin-host` JobModel.kt (develop c469d67b8); names, order and arithmetic are unchanged.
 */

/**
 * Where a job stands. A job that lost its connection waits for it ([WAITING_FOR_NETWORK]) and carries on by itself
 * when it is back; a lost connection is never [FAILED]. The order of the entries is part of the contract.
 */
enum class JobState { RUNNING, WAITING_FOR_NETWORK, WAITING_TO_RETRY, HELD, PAUSED, DONE, FAILED }

/** Why a running job is not moving right now. */
enum class WaitReason { NETWORK, RETRY }

/** A running job's wait: why, and for a retry when it tries again (epoch ms, null when not known). */
data class JobWait(val reason: WaitReason, val untilMs: Long? = null)

/** A job's numbers, each -1 when the job does not know it. Bytes for a transfer, items for work counted in things. */
data class JobNumbers(
    val bytesDone: Long = -1,
    val bytesTotal: Long = -1,
    val downloadBps: Long = -1,
    val uploadBps: Long = -1,
    val itemsDone: Int = -1,
    val itemsTotal: Int = -1,
)

/**
 * How far a job is, 0 to 100: the percent it reported, else its bytes against a known total, else its items done of
 * its items; -1 when none of these is known. Pure.
 */
fun jobPercent(percent: Int, numbers: JobNumbers?): Int = when {
    percent >= 0 -> percent.coerceAtMost(100)
    numbers == null -> -1
    numbers.bytesTotal > 0 && numbers.bytesDone >= 0 -> (numbers.bytesDone * 100 / numbers.bytesTotal).toInt().coerceIn(0, 100)
    numbers.itemsTotal > 0 && numbers.itemsDone >= 0 -> (numbers.itemsDone * 100 / numbers.itemsTotal).coerceIn(0, 100)
    else -> -1
}
