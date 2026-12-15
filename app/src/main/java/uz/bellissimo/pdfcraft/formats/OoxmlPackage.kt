package uz.bellissimo.pdfcraft.formats

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.SAXParserFactory

/**
 * The parts of an Office Open XML file (a zip), read into memory with hard limits so that a
 * crafted archive cannot exhaust the phone (zip bombs) or pull in outside content (XML entities).
 */
class OoxmlPackage private constructor(private val parts: Map<String, ByteArray>) {

    fun has(path: String): Boolean = parts.containsKey(normalize(path))

    fun bytes(path: String): ByteArray? = parts[normalize(path)]

    fun require(path: String): ByteArray = bytes(path) ?: throw DamagedFileException("missing part $path")

    fun xml(path: String): Document = parseXml(require(path))

    fun xmlOrNull(path: String): Document? = bytes(path)?.let(::parseXml)

    /** Relationship id → target path (resolved against the part's folder) for [partPath]. */
    fun relationships(partPath: String): Map<String, String> {
        val folder = partPath.substringBeforeLast('/', "")
        val relsPath = (if (folder.isEmpty()) "" else "$folder/") + "_rels/" + partPath.substringAfterLast('/') + ".rels"
        val doc = xmlOrNull(relsPath) ?: return emptyMap()
        return doc.documentElement.children("Relationship")
            .filter { it.getAttribute("TargetMode") != "External" }
            .associate { it.getAttribute("Id") to resolve(folder, it.getAttribute("Target")) }
    }

    companion object {
        const val MAX_ENTRIES = 5_000
        const val MAX_TOTAL_BYTES = 256L * 1024 * 1024

        fun open(bytes: ByteArray): OoxmlPackage {
            val parts = LinkedHashMap<String, ByteArray>()
            var total = 0L
            try {
                ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        if (entry.isDirectory) continue
                        if (parts.size >= MAX_ENTRIES) throw TooLargeException("too many parts")
                        val out = ByteArrayOutputStream()
                        while (true) {
                            val n = zip.read(buffer)
                            if (n < 0) break
                            total += n
                            if (total > MAX_TOTAL_BYTES) throw TooLargeException("unpacked size over the limit")
                            out.write(buffer, 0, n)
                        }
                        parts[normalize(entry.name)] = out.toByteArray()
                    }
                }
            } catch (e: ZipException) {
                throw DamagedFileException("not a readable archive", e)
            } catch (e: java.io.EOFException) {
                throw DamagedFileException("the archive ends early", e)
            }
            if (parts.isEmpty()) throw DamagedFileException("not an Office document")
            return OoxmlPackage(parts)
        }

        /** Resolves a relationship target (`../media/a.png`, `/xl/x.xml`, `slides/s.xml`) against [folder]. */
        fun resolve(folder: String, target: String): String {
            if (target.startsWith("/")) return normalize(target)
            val stack = ArrayDeque(folder.split('/').filter { it.isNotEmpty() })
            for (segment in target.split('/')) {
                when (segment) {
                    "", "." -> Unit
                    ".." -> stack.removeLastOrNull()
                    else -> stack.addLast(segment)
                }
            }
            return stack.joinToString("/")
        }

        private fun normalize(path: String): String = path.trimStart('/').replace('\\', '/')

        fun parseXml(bytes: ByteArray): Document {
            val factory = DocumentBuilderFactory.newInstance()
            factory.isNamespaceAware = true
            factory.isExpandEntityReferences = false
            hardened { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            hardened { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
            hardened { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            return try {
                factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
            } catch (e: Exception) {
                throw DamagedFileException("unreadable XML", e)
            }
        }

        fun saxFactory(): SAXParserFactory {
            val factory = SAXParserFactory.newInstance()
            factory.isNamespaceAware = true
            hardened { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            hardened { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
            hardened { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            return factory
        }

        /** Parsers differ in which hardening switches they know; an unknown one is not an error. */
        private inline fun hardened(block: () -> Unit) {
            try {
                block()
            } catch (_: Exception) {
            }
        }
    }
}

internal val Node.local: String get() = localName ?: nodeName.substringAfter(':')

internal fun Element.childElements(): List<Element> {
    val out = ArrayList<Element>()
    var node = firstChild
    while (node != null) {
        if (node is Element) out.add(node)
        node = node.nextSibling
    }
    return out
}

internal fun Element.children(local: String): List<Element> = childElements().filter { it.local == local }

internal fun Element.child(local: String): Element? = childElements().firstOrNull { it.local == local }

internal fun Element.descendants(local: String): List<Element> {
    val out = ArrayList<Element>()
    fun walk(e: Element) {
        for (c in e.childElements()) {
            if (c.local == local) out.add(c)
            walk(c)
        }
    }
    walk(this)
    return out
}

/** An attribute by local name, whatever its prefix (`w:val`, `r:embed`, `val`). */
internal fun Element.attr(local: String): String? {
    val map = attributes
    for (i in 0 until map.length) {
        val a = map.item(i)
        if (a.local == local) return a.nodeValue
    }
    return null
}

/** OOXML on/off properties: present means on unless the value says otherwise. */
internal fun Element.isOn(): Boolean = attr("val").let { it == null || (it != "0" && it != "false" && it != "none") }
