package tenbis.app.ui.text

import org.w3c.dom.Element
import tenbis.app.R
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * [Strings] for JVM tests: reads the app's real `strings.xml`, so tests check the words a user sees.
 * Resource ids are matched to names through the generated `R` class.
 */
object XmlStrings : Strings {
    private val strings = HashMap<String, String>()
    private val plurals = HashMap<String, Map<String, String>>()

    init {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/values/strings.xml"))
        val root = doc.documentElement
        val nodes = root.childNodes
        for (i in 0 until nodes.length) {
            val node = nodes.item(i) as? Element ?: continue
            val name = node.getAttribute("name")
            when (node.tagName) {
                "string" -> strings[name] = unescape(node.textContent)
                "plurals" -> {
                    val items = node.getElementsByTagName("item")
                    plurals[name] =
                        (0 until items.length)
                            .map { items.item(it) as Element }
                            .associate { it.getAttribute("quantity") to unescape(it.textContent) }
                }
            }
        }
    }

    private val names: Map<Int, String> by lazy {
        (R.string::class.java.fields + R.plurals::class.java.fields).associate { it.getInt(null) to it.name }
    }

    override fun get(id: Int, vararg args: Any): String = format(strings.getValue(names.getValue(id)), args)

    override fun plural(id: Int, count: Int, vararg args: Any): String {
        val forms = plurals.getValue(names.getValue(id))
        val quantity =
            when (count) {
                1 -> "one"
                2 -> "two"
                else -> "other"
            }
        return format(forms[quantity] ?: forms.getValue("other"), args)
    }

    private fun format(text: String, args: Array<out Any>) = if (args.isEmpty()) text else String.format(Locale.ROOT, text, *args)

    /** The escapes aapt understands in a string resource. */
    private fun unescape(raw: String): String =
        buildString {
            var i = 0
            while (i < raw.length) {
                if (raw[i] == '\\' && i + 1 < raw.length) i += appendEscape(raw, i) else append(raw[i++])
            }
        }

    /** Writes the escape that starts at [at]; returns how many characters it took. */
    private fun StringBuilder.appendEscape(raw: String, at: Int): Int {
        when (val next = raw[at + 1]) {
            'n' -> append('\n')
            't' -> append('\t')
            'u' -> {
                append(raw.substring(at + 2, at + 6).toInt(16).toChar())
                return 6
            }
            else -> append(next)
        }
        return 2
    }
}
