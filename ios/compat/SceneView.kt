@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package io.github.sceneview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import com.google.android.filament.Engine
import com.google.android.filament.View
import com.leo.arperso.FrameListener
import com.leo.arperso.NativeView
import com.leo.arperso.Platform
import com.leo.arperso.Stages
import io.github.sceneview.model.ModelInstance
import io.github.sceneview.node.CameraNode
import io.github.sceneview.node.Node

/** Même forme que SceneView sur Android ; le dessin est fait par SceneKit (app/Sources/Stage.swift). */
class SceneView internal constructor(engine: Engine) : android.view.View() {
    val view = View(engine.stage)
    /** L'empilement caméra / scène 3D est géré par la vue iPhone. */
    fun setZOrderOnTop(onTop: Boolean) = Unit
    fun setZOrderMediaOverlay(overlay: Boolean) = Unit
}

class ModelLoader internal constructor(private val engine: Engine) {
    fun createModelInstance(path: String) = ModelInstance(engine.stage.loadModel(path))
}

@Composable
fun rememberEngine(): Engine {
    val engine = remember { Engine(Platform.current.createStage().also { Stages.current = it }) }
    DisposableEffect(engine) { onDispose {
            if (Stages.current === engine.stage) Stages.current = null
            engine.stage.close()
        }
    }
    return engine
}

@Composable
fun rememberModelLoader(engine: Engine) = remember(engine) { ModelLoader(engine) }

@Composable
fun rememberCameraNode(engine: Engine) = remember(engine) { CameraNode(engine.stage) }

@Composable
fun rememberNodes(): MutableList<Node> = remember { mutableListOf() }

@Composable
fun Scene(
    modifier: Modifier = Modifier,
    engine: Engine = rememberEngine(),
    modelLoader: ModelLoader = rememberModelLoader(engine),
    cameraNode: CameraNode = rememberCameraNode(engine),
    cameraManipulator: Any? = null,
    childNodes: List<Node> = rememberNodes(),
    isOpaque: Boolean = true,
    onViewCreated: SceneView.() -> Unit = {},
    onFrame: (Long) -> Unit = {},
) {
    val frame by rememberUpdatedState(onFrame)
    val scene = remember(engine) { SceneView(engine).also(onViewCreated) }
    DisposableEffect(engine) {
        engine.stage.setFrameListener(object : FrameListener { override fun onFrame(nanos: Long) = frame(nanos) })
        onDispose { engine.stage.setFrameListener(null) }
    }
    NativeView(engine.stage.view, modifier.onSizeChanged { scene.layout(it.width, it.height) })
}
