package com.example.pokedex_kmp

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

private var rootController: UIViewController? = null

fun MainViewController(): UIViewController {
    val controller = ComposeUIViewController { App() }
    rootController = controller
    return controller
}

internal fun currentRootViewController(): UIViewController? = rootController
