@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.pokedex_kmp.platform

import platform.Foundation.NSURL

actual fun platformPhotoModel(path: String): Any = NSURL.fileURLWithPath(path)
