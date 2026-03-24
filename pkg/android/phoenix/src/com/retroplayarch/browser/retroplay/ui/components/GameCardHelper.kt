package com.retroplayarch.browser.retroplay.ui.components

import android.content.Context
import coil.request.ImageRequest

internal fun buildImageRequest(context: Context, model: Any?): ImageRequest {
    return ImageRequest.Builder(context)
        .data(model)
        .crossfade(500) // Slower, more premium fade
        .build()
}
