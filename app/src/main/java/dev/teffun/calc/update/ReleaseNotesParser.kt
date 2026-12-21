package dev.teffun.calc.update

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

enum class ReleaseSectionKind {
    ADDED,
    CHANGED,
    FIXED,
    REMOVED,
    OTHER
}

data class ReleaseSection(
    val kind: ReleaseSectionKind,
    val title: String?,
    val items: List<String>
)

data class ParsedReleaseNotes(
    val sections: List<ReleaseSection>
) {
    // Count visible words only. Markdown bullets, formatting and link URLs are not content.
    val preview: String? by lazy {
        val words = sections.asSequence().flatMap { it.items.asSequence() }
            .flatMap { item -> word.findAll(item).map { it.value } }
            .filter { token -> token.any(Char::isLetterOrDigit) }
            .take(101).toList()
        if (words.size <= 100) null
        else words.take(28).joinToString(" ").replace("**", "").replace("`", "").trimEnd('.', ',') + "…"
    }

    private companion object {
        val word = Regex("""[^\s\p{Z}]+""")
    }

    val isEmpty: Boolean
        get() = sections.isEmpty()

    val isStructured: Boolean
        get() = sections.any { it.kind != ReleaseSectionKind.OTHER }
}

sealed interface InlineMarkdownSegment {
    data class Plain(val text: String) : InlineMarkdownSegment
    data class Bold(val text: String) : InlineMarkdownSegment
    data class Code(val text: String) : InlineMarkdownSegment
}

object ReleaseNotesParser {
    private val HeadingRegex = Regex("""^#{1,6}\s+(.+?)\s*:?\s*$""")
    private val BulletRegex = Regex("""^\s*[-*•]\s+(.+)$""")
    private val MarkdownLinkRegex = Regex("""\[([^\]]+)]\((https?://[^)\s]+)\)""")
    private val MultiSpaceRegex = Regex("""[ \t]{2,}""")
    private val InlineTokenRegex = Regex("""\*\*(.+?)\*\*|`([^`]+)`""")

    private val RussianMonthsGenitive = listOf(
        "января",
        "февраля",
        "марта",
        "апреля",
        "мая",
        "июня",
        "июля",
        "августа",
        "сентября",
        "октября",
        "ноября",
        "декабря"
    )

    fun parse(rawBody: String?): ParsedReleaseNotes {
        if (rawBody.isNullOrBlank()) return ParsedReleaseNotes(emptyList())

        val normalized = rawBody.replace("\r\n", "\n").replace('\r', '\n')
        val sections = mutableListOf<ReleaseSection>()

        var currentKind = ReleaseSectionKind.OTHER
        var currentTitle: String? = null
        var currentItems = mutableListOf<String>()

        fun flush() {
            if (currentItems.isNotEmpty()) {
                sections.add(
                    ReleaseSection(
                        kind = currentKind,
                        title = currentTitle,
                        items = currentItems.toList()
                    )
                )
            }
            currentItems = mutableListOf()
        }

        for (rawLine in normalized.split('\n')) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue

            val headingMatch = HeadingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                flush()
                val rawHeading = cleanText(headingMatch.groupValues[1].trimEnd(':'))
                val mappedKind = mapHeadingKind(rawHeading)
                currentKind = mappedKind
                currentTitle = if (mappedKind == ReleaseSectionKind.OTHER) rawHeading else null
                continue
            }

            val bulletMatch = BulletRegex.matchEntire(rawLine)
            if (bulletMatch != null) {
                val cleaned = cleanText(bulletMatch.groupValues[1])
                if (cleaned.isNotEmpty()) {
                    currentItems.add(cleaned)
                }
                continue
            }

            val isContinuation = rawLine.startsWith("  ") && currentItems.isNotEmpty()
            val cleaned = cleanText(trimmed)
            if (cleaned.isEmpty()) continue

            if (isContinuation) {
                val lastIdx = currentItems.lastIndex
                currentItems[lastIdx] = "${currentItems[lastIdx]} $cleaned"
            } else {
                currentItems.add(cleaned)
            }
        }
        flush()

        return ParsedReleaseNotes(sections)
    }

    fun parseInlineMarkdown(text: String): List<InlineMarkdownSegment> {
        if (text.isEmpty()) return emptyList()
        val segments = mutableListOf<InlineMarkdownSegment>()
        var cursor = 0
        for (match in InlineTokenRegex.findAll(text)) {
            if (match.range.first > cursor) {
                segments.add(InlineMarkdownSegment.Plain(text.substring(cursor, match.range.first)))
            }
            val bold = match.groups[1]?.value
            val code = match.groups[2]?.value
            when {
                bold != null -> segments.add(InlineMarkdownSegment.Bold(bold))
                code != null -> segments.add(InlineMarkdownSegment.Code(code))
            }
            cursor = match.range.last + 1
        }
        if (cursor < text.length) {
            segments.add(InlineMarkdownSegment.Plain(text.substring(cursor)))
        }
        return segments
    }

    fun formatRussianDate(isoTimestamp: String?, zoneId: ZoneId = ZoneId.systemDefault()): String {
        val raw = isoTimestamp?.trim().orEmpty()
        if (raw.isEmpty()) return ""
        val date: LocalDate = try {
            Instant.parse(raw).atZone(zoneId).toLocalDate()
        } catch (_: DateTimeParseException) {
            try {
                LocalDate.parse(raw.take(10))
            } catch (_: DateTimeParseException) {
                return ""
            }
        }
        val month = RussianMonthsGenitive.getOrNull(date.monthValue - 1) ?: return ""
        return "${date.dayOfMonth} $month ${date.year}"
    }

    private fun mapHeadingKind(heading: String): ReleaseSectionKind {
        return when (heading.trim().lowercase()) {
            "добавлено" -> ReleaseSectionKind.ADDED
            "изменено" -> ReleaseSectionKind.CHANGED
            "исправлено" -> ReleaseSectionKind.FIXED
            "удалено" -> ReleaseSectionKind.REMOVED
            else -> ReleaseSectionKind.OTHER
        }
    }

    private fun cleanText(input: String): String {
        val unlinked = MarkdownLinkRegex.replace(input) { it.groupValues[1] }
        return MultiSpaceRegex.replace(unlinked.trim(), " ")
    }
}
