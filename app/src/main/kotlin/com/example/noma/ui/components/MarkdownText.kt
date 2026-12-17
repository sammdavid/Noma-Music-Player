package com.example.noma.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.noma.ui.theme.NomaOnSurface
import com.example.noma.ui.theme.NomaOnSurfaceVariant
import com.example.noma.ui.theme.NomaOutlineVariant

private val HEADING_REGEX = Regex("""^(#{1,4})\s+(.+)$""")
private val BULLET_REGEX = Regex("""^(\s*)[-*+]\s+(.+)$""")
private val NUMBERED_REGEX = Regex("""^(\s*)(\d+)\.\s+(.+)$""")
private val HR_REGEX = Regex("""^\s*([-*_])\1{2,}\s*$""")

/**
 * Lightweight Compose Markdown renderer for release notes (headings, lists, dividers,
 * bold, italic, strikethrough, inline code, and links).
 */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    color: Color = NomaOnSurfaceVariant,
    headingColor: Color = NomaOnSurface,
    fontSize: TextUnit = 12.5.sp,
    lineHeight: TextUnit = 18.sp
) {
    val lines = remember(markdown) {
        markdown.replace("\r\n", "\n").split("\n")
    }
    val codeBackground = NomaOutlineVariant.copy(alpha = 0.25f)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        lines.forEach { rawLine ->
            val trimmed = rawLine.trimEnd()
            if (trimmed.isBlank()) return@forEach

            if (HR_REGEX.matches(trimmed)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .height(1.dp)
                        .background(NomaOutlineVariant.copy(alpha = 0.35f))
                )
                return@forEach
            }

            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val content = headingMatch.groupValues[2].trim()
                val headingSize = when (level) {
                    1 -> (fontSize.value + 3.5f).sp
                    2 -> (fontSize.value + 2f).sp
                    3 -> (fontSize.value + 1f).sp
                    else -> fontSize
                }
                Text(
                    text = parseInlineMarkdown(content, headingColor, codeBackground),
                    fontSize = headingSize,
                    lineHeight = (headingSize.value + 5f).sp,
                    fontWeight = FontWeight.Bold,
                    color = headingColor,
                    modifier = Modifier.padding(top = 4.dp, bottom = 1.dp)
                )
                return@forEach
            }

            val bulletMatch = BULLET_REGEX.matchEntire(trimmed)
            if (bulletMatch != null) {
                val indentSpaces = bulletMatch.groupValues[1].length
                val content = bulletMatch.groupValues[2].trim()
                val indentDp = ((indentSpaces / 2).coerceAtMost(3) * 12).dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = indentDp)
                ) {
                    Text(
                        text = "•",
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = FontWeight.Bold,
                        color = headingColor,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Text(
                        text = parseInlineMarkdown(content, headingColor, codeBackground),
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = color,
                        modifier = Modifier.weight(1f)
                    )
                }
                return@forEach
            }

            val numberedMatch = NUMBERED_REGEX.matchEntire(trimmed)
            if (numberedMatch != null) {
                val indentSpaces = numberedMatch.groupValues[1].length
                val number = numberedMatch.groupValues[2]
                val content = numberedMatch.groupValues[3].trim()
                val indentDp = ((indentSpaces / 2).coerceAtMost(3) * 12).dp
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = indentDp)
                ) {
                    Text(
                        text = "$number.",
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        fontWeight = FontWeight.SemiBold,
                        color = headingColor,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Text(
                        text = parseInlineMarkdown(content, headingColor, codeBackground),
                        fontSize = fontSize,
                        lineHeight = lineHeight,
                        color = color,
                        modifier = Modifier.weight(1f)
                    )
                }
                return@forEach
            }

            Text(
                text = parseInlineMarkdown(trimmed, headingColor, codeBackground),
                fontSize = fontSize,
                lineHeight = lineHeight,
                color = color
            )
        }
    }
}

private fun parseInlineMarkdown(
    text: String,
    strongColor: Color,
    codeBackground: Color
): AnnotatedString = buildAnnotatedString {
    var i = 0
    val len = text.length
    while (i < len) {
        // Inline code: `code`
        if (text[i] == '`') {
            val end = text.indexOf('`', i + 1)
            if (end > i + 1) {
                pushStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBackground,
                        color = strongColor
                    )
                )
                append(text.substring(i + 1, end))
                pop()
                i = end + 1
                continue
            }
        }

        // Bold: **text** or __text__
        if (i + 1 < len && ((text[i] == '*' && text[i + 1] == '*') || (text[i] == '_' && text[i + 1] == '_'))) {
            val marker = text.substring(i, i + 2)
            val end = text.indexOf(marker, i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = strongColor))
                append(parseInlineMarkdown(text.substring(i + 2, end), strongColor, codeBackground))
                pop()
                i = end + 2
                continue
            }
        }

        // Strikethrough: ~~text~~
        if (i + 1 < len && text[i] == '~' && text[i + 1] == '~') {
            val end = text.indexOf("~~", i + 2)
            if (end > i + 2) {
                pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                append(parseInlineMarkdown(text.substring(i + 2, end), strongColor, codeBackground))
                pop()
                i = end + 2
                continue
            }
        }

        // Italic: *text* or _text_
        if (text[i] == '*' || text[i] == '_') {
            val marker = text[i]
            val end = text.indexOf(marker, i + 1)
            if (end > i + 1) {
                pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                append(parseInlineMarkdown(text.substring(i + 1, end), strongColor, codeBackground))
                pop()
                i = end + 1
                continue
            }
        }

        // Link: [label](url)
        if (text[i] == '[') {
            val closeBracket = text.indexOf(']', i + 1)
            if (closeBracket > i + 1 && closeBracket + 1 < len && text[closeBracket + 1] == '(') {
                val closeParen = text.indexOf(')', closeBracket + 2)
                if (closeParen > closeBracket + 2) {
                    val label = text.substring(i + 1, closeBracket)
                    pushStyle(
                        SpanStyle(
                            color = strongColor,
                            textDecoration = TextDecoration.Underline
                        )
                    )
                    append(label)
                    pop()
                    i = closeParen + 1
                    continue
                }
            }
        }

        append(text[i])
        i++
    }
}
