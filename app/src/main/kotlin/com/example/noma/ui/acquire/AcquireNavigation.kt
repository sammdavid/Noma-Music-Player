package com.example.noma.ui.acquire

import android.content.Context
import com.example.noma.NomaScreen
import com.example.noma.data.RecommendedTrack
import com.example.noma.data.acquire.AcquisitionManager
import com.example.noma.data.acquire.toAcquireTarget

/** Enqueues this Deezer track for download and returns the Download Queue overlay route. */
fun RecommendedTrack.toDownloadQueue(context: Context): NomaScreen {
    AcquisitionManager.enqueue(context, toAcquireTarget())
    return NomaScreen.DownloadQueue
}
