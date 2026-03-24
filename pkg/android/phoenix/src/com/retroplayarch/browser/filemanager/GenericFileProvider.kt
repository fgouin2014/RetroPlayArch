package com.retroplayarch.browser.filemanager

import androidx.core.content.FileProvider

/**
 * Custom FileProvider to avoid manifest merger conflicts with upstream RetroArch.
 */
class GenericFileProvider : FileProvider()
