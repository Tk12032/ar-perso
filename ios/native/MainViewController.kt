package com.leo.arperso

import androidx.compose.ui.window.ComposeUIViewController
import platform.UIKit.UIViewController

/** Point d'entrée appelé par app/Sources/FoundFootageApp.swift. */
fun gameViewController(platform: Platform): UIViewController {
    Platform.current = platform
    return ComposeUIViewController { App() }
}
