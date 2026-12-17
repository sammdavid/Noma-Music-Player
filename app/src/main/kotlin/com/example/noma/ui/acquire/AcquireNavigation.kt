package com.example.noma.ui.acquire

import com.example.noma.NomaScreen
import com.example.noma.data.RecommendedTrack

/** Route key for opening the Acquire overlay from any Deezer track row. */
fun RecommendedTrack.toAcquireScreen(): NomaScreen.Acquire = NomaScreen.Acquire(
    deezerTrackId = id,
    title = title,
    artist = artist,
    album = album,
    durationSec = durationSec,
    coverUrl = coverUrl
)
