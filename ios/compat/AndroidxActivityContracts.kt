@file:Suppress("PackageDirectoryMismatch", "UNUSED_PARAMETER")

package androidx.activity.result.contract

import com.leo.arperso.PermissionAnswer
import com.leo.arperso.Platform

abstract class ActivityResultContract<I, O> { abstract fun run(input: I, done: (O) -> Unit) }

object ActivityResultContracts {
    private fun ask(name: String, done: (Boolean) -> Unit) =
        Platform.current.requestPermission(name, object : PermissionAnswer { override fun done(granted: Boolean) = done(granted) })

    class RequestPermission : ActivityResultContract<String, Boolean>() {
        override fun run(input: String, done: (Boolean) -> Unit) = ask(input, done)
    }

    class RequestMultiplePermissions : ActivityResultContract<Array<String>, Map<String, Boolean>>() {
        override fun run(input: Array<String>, done: (Map<String, Boolean>) -> Unit) {
            val answers = mutableMapOf<String, Boolean>()
            fun next(i: Int) {
                if (i == input.size) done(answers) else ask(input[i]) { answers[input[i]] = it; next(i + 1) }
            }
            next(0)
        }
    }
}
