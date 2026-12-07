package tenbis.app.ui.text

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources

/**
 * The app's words, read from `res/values/strings.xml`. Models and ViewModels take this instead of a
 * Context, so they stay plain Kotlin: the JVM tests read the same strings.xml.
 */
interface Strings {
    fun get(
        @StringRes id: Int,
        vararg args: Any,
    ): String

    /** Hebrew has one / two / many forms; a count of zero gets its own string where it is said. */
    fun plural(
        @PluralsRes id: Int,
        count: Int,
        vararg args: Any,
    ): String
}

class AndroidStrings(private val resources: Resources) : Strings {
    override fun get(id: Int, vararg args: Any): String = resources.getString(id, *args)

    override fun plural(id: Int, count: Int, vararg args: Any): String = resources.getQuantityString(id, count, *args)
}

/** [Strings] for code drawn by Compose that also needs words built outside a composable. */
@Composable
fun rememberStrings(): Strings {
    val resources = LocalResources.current
    return remember(resources) { AndroidStrings(resources) }
}
