package uz.bellissimo.pdfcraft.formats

import org.w3c.dom.Element

/**
 * Reads a PowerPoint presentation (.pptx) as text to read on a phone: for every slide a
 * "n / total" label, its title, its text, its tables and its pictures, with a rule in between.
 */
class PptxParser : ReflowParser {

    override fun parse(bytes: ByteArray): ReflowDocument {
        val pkg = OoxmlPackage.open(bytes)
        val main = "ppt/presentation.xml"
        val rels = pkg.relationships(main)
        val slides = pkg.xml(main).documentElement.child("sldIdLst")?.children("sldId").orEmpty()
            .mapNotNull(::relationshipId)
            .mapNotNull(rels::get)
            .filter(pkg::has)
        val blocks = ArrayList<Block>()
        slides.forEachIndexed { index, path ->
            if (index > 0) blocks += Block.Divider
            blocks += Block.Heading(3, listOf(Span("${index + 1} / ${slides.size}")))
            readSlide(pkg, path, blocks)
        }
        return ReflowDocument(blocks)
    }

    /** `sldId` carries a numeric `id` and the relationship id `r:id`; only the latter is wanted. */
    private fun relationshipId(sldId: Element): String? {
        val map = sldId.attributes
        for (i in 0 until map.length) {
            val a = map.item(i)
            if (a.local == "id" && a.nodeName.contains(':')) return a.nodeValue
        }
        return null
    }

    private fun readSlide(pkg: OoxmlPackage, path: String, blocks: MutableList<Block>) {
        val rels = pkg.relationships(path)
        val tree = pkg.xml(path).documentElement.child("cSld")?.child("spTree") ?: return
        readShapes(tree, pkg, rels, blocks)
    }

    private fun readShapes(container: Element, pkg: OoxmlPackage, rels: Map<String, String>, blocks: MutableList<Block>) {
        for (shape in container.childElements()) {
            when (shape.local) {
                "sp" -> readTextShape(shape, blocks)
                "pic" -> {
                    val part = shape.descendants("blip").firstOrNull()?.attr("embed")?.let(rels::get)?.let(pkg::bytes)
                    blocks += if (part != null) Block.Image(part) else Block.MissingImage
                }
                "graphicFrame" -> shape.descendants("tbl").forEach { table ->
                    val rows = table.children("tr").map { row -> row.children("tc").map { paragraphsText(it).joinToString("\n") } }
                    if (rows.isNotEmpty()) blocks += Block.Table(rows)
                }
                "grpSp" -> readShapes(shape, pkg, rels, blocks)
            }
        }
    }

    private fun readTextShape(shape: Element, blocks: MutableList<Block>) {
        val placeholder = shape.child("nvSpPr")?.child("nvPr")?.child("ph")?.attr("type")
        val isTitle = placeholder == "title" || placeholder == "ctrTitle"
        val body = shape.child("txBody") ?: return
        for (text in paragraphsText(body)) {
            if (text.isBlank()) continue
            blocks += if (isTitle) Block.Heading(2, listOf(Span(text))) else Block.Paragraph(listOf(Span(text)))
        }
    }

    private fun paragraphsText(container: Element): List<String> = container.descendants("p").map { p ->
        val out = StringBuilder()
        fun walk(e: Element) {
            for (child in e.childElements()) {
                when (child.local) {
                    "t" -> out.append(child.textContent.orEmpty())
                    "br" -> out.append('\n')
                    "pPr", "rPr", "endParaRPr" -> Unit
                    else -> walk(child)
                }
            }
        }
        walk(p)
        out.toString().trim()
    }
}
