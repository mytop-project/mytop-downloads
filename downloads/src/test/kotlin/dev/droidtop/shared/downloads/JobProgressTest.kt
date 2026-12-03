package dev.droidtop.shared.downloads

import kotlin.test.Test
import kotlin.test.assertEquals

class JobProgressTest {
    @Test fun reportedPercentWinsAndIsCapped() {
        assertEquals(40, jobPercent(40, JobNumbers(bytesDone = 1, bytesTotal = 2)))
        assertEquals(100, jobPercent(250, null))
    }

    @Test fun bytesThenItemsThenUnknown() {
        assertEquals(50, jobPercent(-1, JobNumbers(bytesDone = 5, bytesTotal = 10)))
        assertEquals(25, jobPercent(-1, JobNumbers(itemsDone = 1, itemsTotal = 4)))
        assertEquals(-1, jobPercent(-1, JobNumbers()))
        assertEquals(-1, jobPercent(-1, null))
        assertEquals(100, jobPercent(-1, JobNumbers(bytesDone = 20, bytesTotal = 10)))
    }

    @Test fun theStatesKeepTheirOrder() {
        assertEquals(
            listOf("RUNNING", "WAITING_FOR_NETWORK", "WAITING_TO_RETRY", "HELD", "PAUSED", "DONE", "FAILED"),
            JobState.entries.map { it.name },
        )
    }
}
