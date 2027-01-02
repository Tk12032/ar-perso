import androidx.compose.runtime.Composable
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import com.leo.arperso.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/** Dessine quelques écrans partagés dans des PNG, sans iPhone ni Mac : ./gradlew preview */
fun main(args: Array<String>) {
    val out = File(args[0]).apply { mkdirs() }
    fun shot(name: String, content: @Composable () -> Unit) {
        val scene = ImageComposeScene(393 * 2, 852 * 2, Density(2f), content = content)
        scene.render(0)
        val img = scene.render(1_000_000_000)
        File(out, "$name.png").writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
        scene.close()
    }
    shot("emf") { EmfScreen(4, false); ToolBar(Tool.EMF, 0.7, {}) }
    shot("thermo") { ThermoScreen(-3.2, false) }
    shot("camescope") { FootageOverlay({ 0.4f }, 83.0, 0.6, false) }
    shot("carnet") { NotebookScreen(setOf(Ev.VOICE), null, false, null, false, {}, {}, {}, {}) }
}
