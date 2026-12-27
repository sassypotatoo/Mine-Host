package com.example.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FileTextSearchTest {
    @Test
    fun findsCaseInsensitiveNonOverlappingMatches() {
        val matches = FileTextSearch.findMatches("Foo foo FOO food", "foo")
        assertEquals(listOf(TextMatch(0, 3), TextMatch(4, 7), TextMatch(8, 11), TextMatch(12, 15)), matches)
        assertEquals(emptyList<TextMatch>(), FileTextSearch.findMatches("abc", ""))
        assertEquals(emptyList<TextMatch>(), FileTextSearch.findMatches("", "abc"))
        assertEquals(emptyList<TextMatch>(), FileTextSearch.findMatches("aaaa", "aa").filter { false })
        assertEquals(2, FileTextSearch.findMatches("aaaa", "aa").size)
    }

    @Test
    fun stepsMatchesWithWraparound() {
        assertEquals(-1, FileTextSearch.stepMatch(0, 1, 0))
        assertEquals(0, FileTextSearch.stepMatch(-1, 1, 3))
        assertEquals(2, FileTextSearch.stepMatch(-1, -1, 3))
        assertEquals(1, FileTextSearch.stepMatch(0, 1, 3))
        assertEquals(2, FileTextSearch.stepMatch(1, 1, 3))
        assertEquals(0, FileTextSearch.stepMatch(2, 1, 3))
        assertEquals(2, FileTextSearch.stepMatch(0, -1, 3))
    }

    @Test
    fun computesLineAtOffset() {
        val text = "one\ntwo\nthree"
        assertEquals(0, FileTextSearch.lineAt(text, 0))
        assertEquals(0, FileTextSearch.lineAt(text, 2))
        assertEquals(1, FileTextSearch.lineAt(text, 4))
        assertEquals(1, FileTextSearch.lineAt(text, 7))
        assertEquals(2, FileTextSearch.lineAt(text, 8))
        assertEquals(2, FileTextSearch.lineAt(text, text.length))
        assertEquals(2, FileTextSearch.lineAt(text, 999))
    }

    @Test
    fun highlightsJsonKeysStringsNumbersAndKeywords() {
        val text = """{"name": "Anvil", "port": 25565, "enabled": true}"""
        val spans = FileTextSearch.syntaxSpans("ops.json", text)

        fun tokenFor(fragment: String): SyntaxToken? =
            spans.firstOrNull { text.substring(it.start, it.end) == fragment }?.token

        assertEquals(SyntaxToken.KEY, tokenFor("\"name\""))
        assertEquals(SyntaxToken.STRING, tokenFor("\"Anvil\""))
        assertEquals(SyntaxToken.KEY, tokenFor("\"port\""))
        assertEquals(SyntaxToken.NUMBER, tokenFor("25565"))
        assertEquals(SyntaxToken.KEYWORD, tokenFor("true"))
        assertTrue(spans.none { text.substring(it.start, it.end) == "{" })
    }

    @Test
    fun highlightsYamlKeysValuesCommentsAndKeywords() {
        val text = "# server config\nmotd: Welcome\nport: 25565\n- online-mode: false\n"
        val spans = FileTextSearch.syntaxSpans("paper.yml", text)

        fun tokenFor(fragment: String): SyntaxToken? =
            spans.firstOrNull { text.substring(it.start, it.end) == fragment }?.token

        assertEquals(SyntaxToken.COMMENT, tokenFor("# server config"))
        assertEquals(SyntaxToken.KEY, tokenFor("motd"))
        assertEquals(SyntaxToken.STRING, tokenFor("Welcome"))
        assertEquals(SyntaxToken.KEY, tokenFor("port"))
        assertEquals(SyntaxToken.NUMBER, tokenFor("25565"))
        assertEquals(SyntaxToken.KEY, tokenFor("online-mode"))
        assertEquals(SyntaxToken.KEYWORD, tokenFor("false"))
    }

    @Test
    fun highlightsTomlSectionsKeysStringsAndComments() {
        val text = "[server]\nport = 25565\nmotd = \"Hello\"\n# comment\n"
        val spans = FileTextSearch.syntaxSpans("config.toml", text)

        fun tokenFor(fragment: String): SyntaxToken? =
            spans.firstOrNull { text.substring(it.start, it.end) == fragment }?.token

        assertEquals(SyntaxToken.SECTION, tokenFor("[server]"))
        assertEquals(SyntaxToken.KEY, tokenFor("port"))
        assertEquals(SyntaxToken.NUMBER, tokenFor("25565"))
        assertEquals(SyntaxToken.KEY, tokenFor("motd"))
        assertEquals(SyntaxToken.STRING, tokenFor("\"Hello\""))
        assertEquals(SyntaxToken.COMMENT, tokenFor("# comment"))
    }

    @Test
    fun highlightsPropertiesCommentsKeysAndValues() {
        val text = "# Server settings\nmotd=Hello\n! legacy\nlevel-name: world\n"
        val spans = FileTextSearch.syntaxSpans("server.properties", text)

        fun tokenFor(fragment: String): SyntaxToken? =
            spans.firstOrNull { text.substring(it.start, it.end) == fragment }?.token

        assertEquals(SyntaxToken.COMMENT, tokenFor("# Server settings"))
        assertEquals(SyntaxToken.KEY, tokenFor("motd"))
        assertEquals(SyntaxToken.STRING, tokenFor("Hello"))
        assertEquals(SyntaxToken.COMMENT, tokenFor("! legacy"))
        assertEquals(SyntaxToken.KEY, tokenFor("level-name"))
        assertEquals(SyntaxToken.STRING, tokenFor("world"))
    }

    @Test
    fun plainTextExtensionsHaveNoSyntaxSpans() {
        assertTrue(FileTextSearch.syntaxSpans("latest.log", "INFO done").isEmpty())
        assertTrue(FileTextSearch.syntaxSpans("notes.txt", "hello=world").isEmpty())
        assertTrue(FileTextSearch.syntaxSpans("server.properties", "").isEmpty())
    }
}
