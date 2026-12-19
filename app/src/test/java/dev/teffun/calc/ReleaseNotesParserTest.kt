package dev.teffun.calc

import dev.teffun.calc.update.InlineMarkdownSegment
import dev.teffun.calc.update.ReleaseNotesParser
import dev.teffun.calc.update.ReleaseSectionKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class ReleaseNotesParserTest {

    @Test
    fun parsesAllStandardRussianSectionsInOrder() {
        val body = """
            ### Добавлено
            - Экран «О приложении»
            - Встроенное обновление

            ### Изменено
            - Настройки разбиты на 4 категории

            ### Исправлено
            - Переполнение текста на узких экранах

            ### Удалено
            - Старая ссылка на браузер
        """.trimIndent()

        val parsed = ReleaseNotesParser.parse(body)
        assertTrue(parsed.isStructured)
        assertEquals(4, parsed.sections.size)

        assertEquals(ReleaseSectionKind.ADDED, parsed.sections[0].kind)
        assertNull(parsed.sections[0].title)
        assertEquals(listOf("Экран «О приложении»", "Встроенное обновление"), parsed.sections[0].items)

        assertEquals(ReleaseSectionKind.CHANGED, parsed.sections[1].kind)
        assertEquals(listOf("Настройки разбиты на 4 категории"), parsed.sections[1].items)

        assertEquals(ReleaseSectionKind.FIXED, parsed.sections[2].kind)
        assertEquals(listOf("Переполнение текста на узких экранах"), parsed.sections[2].items)

        assertEquals(ReleaseSectionKind.REMOVED, parsed.sections[3].kind)
        assertEquals(listOf("Старая ссылка на браузер"), parsed.sections[3].items)
    }

    @Test
    fun handlesMixedOrderCaseInsensitivityAndEmptySections() {
        val body = "\r\n###   исправлено:\r\n*  Первый фикс  \r\n\r\n### Добавлено\r\n\r\n### ИЗМЕНЕНО\r\n• Обновлён интерфейс\r\n   продолжение строки\r\n"

        val parsed = ReleaseNotesParser.parse(body)
        assertTrue(parsed.isStructured)
        assertEquals(2, parsed.sections.size)

        assertEquals(ReleaseSectionKind.FIXED, parsed.sections[0].kind)
        assertEquals(listOf("Первый фикс"), parsed.sections[0].items)

        assertEquals(ReleaseSectionKind.CHANGED, parsed.sections[1].kind)
        assertEquals(listOf("Обновлён интерфейс продолжение строки"), parsed.sections[1].items)
    }

    @Test
    fun fallsBackGracefullyForLegacyReleases() {
        val v120 = "Обновлён дисплей калькулятора. Курсор синхронизирован с вводом и удалением."
        val v110 = "Kotlin 2.5.0 / Gradle 9.9.4, Russian UI, system font."
        val v100 = "Initial release."

        listOf(v120, v110, v100).forEach { body ->
            val parsed = ReleaseNotesParser.parse(body)
            assertFalse(parsed.isStructured)
            assertEquals(1, parsed.sections.size)
            assertEquals(ReleaseSectionKind.OTHER, parsed.sections[0].kind)
            assertNull(parsed.sections[0].title)
            assertEquals(listOf(body), parsed.sections[0].items)
        }
    }

    @Test
    fun handlesEmptyAndWhitespaceBody() {
        assertTrue(ReleaseNotesParser.parse(null).isEmpty)
        assertTrue(ReleaseNotesParser.parse("").isEmpty)
        assertTrue(ReleaseNotesParser.parse("   \n\t\r\n  ").isEmpty)
        assertTrue(ReleaseNotesParser.parse("### Добавлено\n   \n### Исправлено\n").isEmpty)
    }

    @Test
    fun cleansMarkdownLinksAndParsesInlineSegments() {
        val parsed = ReleaseNotesParser.parse("### Добавлено\n- Ссылка на [релиз](https://github.com/supeston/Calc)  и   **важное**  `v1.3.0`")
        assertEquals(listOf("Ссылка на релиз и **важное** `v1.3.0`"), parsed.sections[0].items)

        val segments = ReleaseNotesParser.parseInlineMarkdown(parsed.sections[0].items.first())
        assertEquals(
            listOf(
                InlineMarkdownSegment.Plain("Ссылка на релиз и "),
                InlineMarkdownSegment.Bold("важное"),
                InlineMarkdownSegment.Plain(" "),
                InlineMarkdownSegment.Code("v1.3.0")
            ),
            segments
        )
    }

    @Test
    fun keepsCustomUnknownHeadingAsOtherSection() {
        val parsed = ReleaseNotesParser.parse("### Примечания\n- Тестовый пункт")
        assertFalse(parsed.isStructured)
        assertEquals(1, parsed.sections.size)
        assertEquals(ReleaseSectionKind.OTHER, parsed.sections[0].kind)
        assertEquals("Примечания", parsed.sections[0].title)
        assertEquals(listOf("Тестовый пункт"), parsed.sections[0].items)
    }

    @Test
    fun formatsRussianDatesProperly() {
        assertEquals(
            "19 декабря 2026",
            ReleaseNotesParser.formatRussianDate("2026-12-19T14:13:25Z", ZoneOffset.UTC)
        )
        assertEquals(
            "1 января 2027",
            ReleaseNotesParser.formatRussianDate("2027-01-01", ZoneOffset.UTC)
        )
        assertEquals("", ReleaseNotesParser.formatRussianDate("not-a-date", ZoneOffset.UTC))
        assertEquals("", ReleaseNotesParser.formatRussianDate(null, ZoneOffset.UTC))
    }
}
