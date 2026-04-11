package com.retroplayarch.browser.retroplay.ui.common

import androidx.annotation.StringRes

sealed class UiEvent {
    data class ShowSnackbar(
        val message: String? = null,
        @StringRes val messageRes: Int? = null,
        val isError: Boolean = false
    ) : UiEvent()
}
