package com.example.pokedex_kmp.platform

import android.net.Uri
import java.io.File

actual fun platformPhotoModel(path: String): Any = when {
    path.startsWith("content://") || path.startsWith("file://") -> Uri.parse(path)
    else -> File(path)
}
