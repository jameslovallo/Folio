package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

private sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Numbered(val marker: String, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    object Rule : MarkdownBlock
}

private val headingRegex = Regex("""^(#{1,6})\s+(.*?)\s*#*\s*$""")
private val bulletRegex = Regex("""^\s*[-*+]\s+(.*)$""")
private val numberedRegex = Regex("""^\s*(\d+)[.)]\s+(.*)$""")
private val quoteRegex = Regex("""^\s*>\s?(.*)$""")
private val ruleRegex = Regex("""^\s*([-*_])(\s*\1){2,}\s*$""")
private val inlineRegex = Regex(
    """\*\*(.+?)\*\*|__(.+?)__|\*(.+?)\*|_(.+?)_|`([^`]+)`|\[([^\]]+)]\(([^)\s]+)\)"""
)

private fun parseMarkdownBlocks(text: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val paragraph = StringBuilder()

    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paragraph.toString().trim()))
            paragraph.clear()
        }
    }

    text.replace("\r\n", "\n").replace('\r', '\n').lines().forEach { rawLine ->
        val line = rawLine.trimEnd()
        val trimmed = line.trim()
        when {
            trimmed.isEmpty() -> flushParagraph()
            ruleRegex.matches(trimmed) -> {
                flushParagraph()
                blocks.add(MarkdownBlock.Rule)
            }
            headingRegex.matches(trimmed) -> {
                flushParagraph()
                val match = headingRegex.find(trimmed)!!
                blocks.add(MarkdownBlock.Heading(match.groupValues[1].length, match.groupValues[2].trim()))
            }
            bulletRegex.matches(line) -> {
                flushParagraph()
                blocks.add(MarkdownBlock.Bullet(bulletRegex.find(line)!!.groupValues[1].trim()))
            }
            numberedRegex.matches(line) -> {
                flushParagraph()
                val match = numberedRegex.find(line)!!
                blocks.add(MarkdownBlock.Numbered(match.groupValues[1] + ".", match.groupValues[2].trim()))
            }
            quoteRegex.matches(line) -> {
                flushParagraph()
                blocks.add(MarkdownBlock.Quote(quoteRegex.find(line)!!.groupValues[1].trim()))
            }
            else -> {
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(trimmed)
            }
        }
    }
    flushParagraph()
    return blocks
}

private fun buildInline(
    text: String,
    linkColor: Color,
    codeBackground: Color
): AnnotatedString {
    return buildAnnotatedString {
        var last = 0
        inlineRegex.findAll(text).forEach { match ->
            if (match.range.first > last) append(text.substring(last, match.range.first))
            val bold = match.groups[1]?.value ?: match.groups[2]?.value
            val italic = match.groups[3]?.value ?: match.groups[4]?.value
            val code = match.groups[5]?.value
            val linkText = match.groups[6]?.value
            val linkUrl = match.groups[7]?.value
            when {
                bold != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
                italic != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(italic) }
                code != null -> withStyle(
                    SpanStyle(fontFamily = FontFamily.Monospace, background = codeBackground)
                ) { append(code) }
                linkText != null && linkUrl != null -> {
                    val url = if (linkUrl.startsWith("/")) "https://openlibrary.org$linkUrl" else linkUrl
                    withLink(
                        LinkAnnotation.Url(
                            url = url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = linkColor,
                                    textDecoration = TextDecoration.Underline
                                )
                            )
                        )
                    ) { append(linkText) }
                }
                else -> append(match.value)
            }
            last = match.range.last + 1
        }
        if (last < text.length) append(text.substring(last))
    }
}

/** Shows markdown text in full: headings, lists, quotes, bold, italic, code and links. */
@Composable
fun MarkdownText(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val blocks = remember(text) { parseMarkdownBlocks(text) }
    val linkColor = MaterialTheme.colorScheme.primary
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> Text(
                    text = buildInline(block.text, linkColor, codeBackground),
                    style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge
                        2 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    },
                    color = color
                )
                is MarkdownBlock.Paragraph -> Text(
                    text = buildInline(block.text, linkColor, codeBackground),
                    style = style,
                    color = color
                )
                is MarkdownBlock.Bullet -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "•", style = style, color = color)
                    Text(
                        text = buildInline(block.text, linkColor, codeBackground),
                        style = style,
                        color = color,
                        modifier = Modifier.weight(1f)
                    )
                }
                is MarkdownBlock.Numbered -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(text = block.marker, style = style, color = color)
                    Text(
                        text = buildInline(block.text, linkColor, codeBackground),
                        style = style,
                        color = color,
                        modifier = Modifier.weight(1f)
                    )
                }
                is MarkdownBlock.Quote -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "▎", style = style, color = linkColor)
                    Text(
                        text = buildInline(block.text, linkColor, codeBackground),
                        style = style.copy(fontStyle = FontStyle.Italic),
                        color = color,
                        modifier = Modifier.weight(1f)
                    )
                }
                MarkdownBlock.Rule -> HorizontalDivider(color = color.copy(alpha = 0.25f))
            }
        }
    }
}
