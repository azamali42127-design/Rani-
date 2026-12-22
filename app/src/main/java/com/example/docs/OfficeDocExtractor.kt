package com.example.docs

import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Node

/**
 * Extracts readable plain text from Office Open XML (.docx, .xlsx, .pptx)
 * and OpenDocument (.odt, .ods, .odp) containers using standard Zip + DOM XML parsing.
 */
object OfficeDocExtractor {

    val SUPPORTED_DOCUMENT_MIME_TYPES = arrayOf(
        "application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/vnd.ms-powerpoint",
        "application/vnd.oasis.opendocument.text",
        "application/vnd.oasis.opendocument.spreadsheet",
        "application/vnd.oasis.opendocument.presentation",
        "text/*",
        "image/*"
    )

    fun isOfficeOrOpenDocument(mimeType: String?, fileName: String?): Boolean {
        val ext = fileName.orEmpty().lowercase(Locale.ROOT)
        val mime = mimeType.orEmpty().lowercase(Locale.ROOT)
        return ext.endsWith(".docx") ||
            ext.endsWith(".xlsx") ||
            ext.endsWith(".pptx") ||
            ext.endsWith(".odt") ||
            ext.endsWith(".ods") ||
            ext.endsWith(".odp") ||
            mime.contains("officedocument") ||
            mime.contains("opendocument")
    }

    fun extractReadableText(bytes: ByteArray, fileName: String): String {
        val ext = fileName.lowercase(Locale.ROOT)
        val xmlEntries = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name.lowercase(Locale.ROOT)
                val relevant = when {
                    ext.endsWith(".docx") -> entryName == "word/document.xml" ||
                        entryName.startsWith("word/header") ||
                        entryName.startsWith("word/footer")
                    ext.endsWith(".pptx") -> entryName.startsWith("ppt/slides/slide") && entryName.endsWith(".xml")
                    ext.endsWith(".xlsx") -> entryName == "xl/sharedstrings.xml" ||
                        (entryName.startsWith("xl/worksheets/sheet") && entryName.endsWith(".xml"))
                    ext.endsWith(".odt") || ext.endsWith(".ods") || ext.endsWith(".odp") ->
                        entryName == "content.xml"
                    else -> entryName.endsWith(".xml") &&
                        (entryName.contains("document") || entryName.contains("content") || entryName.contains("slide"))
                }
                if (!entry.isDirectory && relevant) {
                    xmlEntries[entry.name] = zis.readBytes()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        if (xmlEntries.isEmpty()) {
            return ""
        }

        return buildString {
            appendLine("Document: $fileName")
            xmlEntries.entries
                .sortedBy { it.key }
                .forEach { (entryName, xmlBytes) ->
                    val parsed = extractTextNodesFromXml(xmlBytes)
                    if (parsed.isNotBlank()) {
                        appendLine("\n--- $entryName ---")
                        appendLine(parsed)
                    }
                }
        }.trim()
    }

    private fun extractTextNodesFromXml(xmlBytes: ByteArray): String {
        return try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
            val out = StringBuilder()
            collectNodeText(doc.documentElement, out)
            out.toString()
                .replace(Regex("\n{3,}"), "\n\n")
                .trim()
        } catch (_: Exception) {
            // Fallback safe tag stripping if malformed XML
            xmlBytes.toString(Charsets.UTF_8)
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }

    private fun collectNodeText(node: Node?, out: StringBuilder) {
        if (node == null) return
        val name = node.nodeName.lowercase(Locale.ROOT)
        val isBlockBreak = name == "w:p" || name == "text:p" || name == "text:h" ||
            name == "a:p" || name == "table:table-row" || name == "row"
        val isTabOrCell = name == "w:tab" || name == "text:tab" || name == "table:table-cell" || name == "c"

        if (node.nodeType == Node.TEXT_NODE) {
            val value = node.nodeValue
            if (!value.isNullOrBlank()) {
                out.append(value)
            }
        } else {
            val children = node.childNodes
            for (i in 0 until children.length) {
                collectNodeText(children.item(i), out)
            }
        }

        if (isTabOrCell) {
            out.append("  ")
        } else if (isBlockBreak) {
            out.append('\n')
        }
    }
}
