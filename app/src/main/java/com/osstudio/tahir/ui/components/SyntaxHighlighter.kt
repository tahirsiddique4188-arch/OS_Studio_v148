package com.osstudio.tahir.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.osstudio.tahir.ui.theme.OsPalette

object SyntaxHighlighter {

    private val keywordRegex = Regex(
        "\\b(package|import|class|interface|object|data|sealed|enum|fun|val|var|override|private|public|protected|internal|companion|return|if|else|when|for|while|do|try|catch|finally|throw|suspend|inline|const|true|false|null|void|final|static|extends|implements|new|this|super|async|await|Widget|BuildContext|StatelessWidget|StatefulWidget|plugins|android|dependencies|implementation|defaultConfig|buildTypes)\\b"
    )
    private val annotationRegex = Regex("@[A-Za-z_][A-Za-z0-9_]*")
    private val stringRegex = Regex("\"([^\"\\\\]|\\\\.)*\"|'([^'\\\\]|\\\\.)*'")
    private val numberRegex = Regex("\\b\\d+(\\.\\d+)?[fFL]?\\b")
    private val commentRegex = Regex("//.*|/\\*[\\s\\S]*?\\*/|#.*")
    private val xmlTagRegex = Regex("</?[A-Za-z0-9_.:-]+|/?\\s*>")

    fun highlight(code: String, fileName: String, palette: OsPalette): AnnotatedString {
        if (code.isEmpty() || code.length > 60000) return AnnotatedString(code)
        return runCatching {
            buildAnnotatedString {
                append(code)
                val len = code.length
                val isXml = fileName.endsWith(".xml", ignoreCase = true)
                if (isXml) {
                    xmlTagRegex.findAll(code).forEach {
                        val end = (it.range.last + 1).coerceAtMost(len)
                        if (it.range.first in 0 until end) {
                            addStyle(SpanStyle(color = palette.syntaxType, fontWeight = FontWeight.Medium), it.range.first, end)
                        }
                    }
                } else {
                    keywordRegex.findAll(code).forEach {
                        val end = (it.range.last + 1).coerceAtMost(len)
                        if (it.range.first in 0 until end) {
                            addStyle(SpanStyle(color = palette.syntaxKeyword, fontWeight = FontWeight.SemiBold), it.range.first, end)
                        }
                    }
                    annotationRegex.findAll(code).forEach {
                        val end = (it.range.last + 1).coerceAtMost(len)
                        if (it.range.first in 0 until end) {
                            addStyle(SpanStyle(color = palette.syntaxAnnotation), it.range.first, end)
                        }
                    }
                    numberRegex.findAll(code).forEach {
                        val end = (it.range.last + 1).coerceAtMost(len)
                        if (it.range.first in 0 until end) {
                            addStyle(SpanStyle(color = palette.syntaxNumber), it.range.first, end)
                        }
                    }
                }
                stringRegex.findAll(code).forEach {
                    val end = (it.range.last + 1).coerceAtMost(len)
                    if (it.range.first in 0 until end) {
                        addStyle(SpanStyle(color = palette.syntaxString), it.range.first, end)
                    }
                }
                commentRegex.findAll(code).forEach {
                    val end = (it.range.last + 1).coerceAtMost(len)
                    if (it.range.first in 0 until end) {
                        addStyle(SpanStyle(color = palette.syntaxComment), it.range.first, end)
                    }
                }
            }
        }.getOrElse { AnnotatedString(code) }
    }
}
