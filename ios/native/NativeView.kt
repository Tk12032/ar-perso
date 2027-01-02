package com.leo.arperso

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIView

/** Pose une vue de l'iPhone dans l'écran Compose. */
@OptIn(ExperimentalForeignApi::class)
@Composable
internal fun NativeView(view: Any, modifier: Modifier) {
    UIKitView(factory = { view as UIView }, modifier = modifier)
}
