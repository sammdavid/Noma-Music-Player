package com.example.noma.acquire

import com.example.noma.data.acquire.AcquireTarget
import com.example.noma.data.acquire.AcquisitionPhase
import com.example.noma.data.acquire.DownloadItemStatus
import com.example.noma.data.acquire.DownloadQueueItem
import com.example.noma.data.acquire.DownloadQueueOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadQueueOrderTest {

    private fun item(id: String, status: DownloadItemStatus) = DownloadQueueItem(
        id = id,
        target = AcquireTarget(deezerTrackId = id.toLongOrNull() ?: 1L, title = "Track $id", artist = "Artist"),
        status = status
    )

    @Test
    fun emptyQueueHasNoCompletedRows() {
        assertTrue(DownloadQueueOrder.isEmpty(emptyList()))
        assertFalse(DownloadQueueOrder.hasCompleted(emptyList()))
        assertTrue(DownloadQueueOrder.pending(emptyList()).isEmpty())
        assertTrue(DownloadQueueOrder.completed(emptyList()).isEmpty())
    }

    @Test
    fun pendingAndCompletedPartitionKeepsOrder() {
        val items = listOf(
            item("1", DownloadItemStatus.Active(0.4f, AcquisitionPhase.Downloading, "Downloading song")),
            item("2", DownloadItemStatus.Queued),
            item("3", DownloadItemStatus.Completed(30L, "Artist - Track 3")),
            item("4", DownloadItemStatus.Failed("Video unavailable")),
            item("5", DownloadItemStatus.Completed(50L, "Artist - Track 5", alreadyInLibrary = true))
        )
        assertEquals(listOf("1", "2", "4"), DownloadQueueOrder.pending(items).map { it.id })
        assertEquals(listOf("3", "5"), DownloadQueueOrder.completed(items).map { it.id })
        assertTrue(DownloadQueueOrder.hasCompleted(items))
    }

    @Test
    fun activeOnlyQueueHasNoTrashShortcut() {
        val items = listOf(
            item("1", DownloadItemStatus.Active(0f, AcquisitionPhase.Downloading, "Fetching song")),
            item("2", DownloadItemStatus.Queued)
        )
        assertFalse(DownloadQueueOrder.hasCompleted(items))
        assertFalse(DownloadQueueOrder.isEmpty(items))
    }
}
