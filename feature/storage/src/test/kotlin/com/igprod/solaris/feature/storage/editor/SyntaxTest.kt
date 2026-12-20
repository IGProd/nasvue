package com.igprod.solaris.feature.storage.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SyntaxTest {

    /** The words of [text] that got [token], in order. */
    private fun tokens(syntax: Syntax, text: String, token: Token): List<String> {
        val spans = Spans()
        syntax.colour(text, spans)
        return (0 until spans.size).filter { spans.token(it) == token }.map { text.substring(spans.start(it), spans.end(it)) }
    }

    @Test
    fun kotlinKeywordsTypesStringsAndCalls() {
        val text = "val name: String = \"NAS\" // the name\nfun show() = println(name)"
        assertEquals(listOf("val", "fun"), tokens(Languages.Kotlin, text, Token.Keyword))
        assertEquals(listOf("String"), tokens(Languages.Kotlin, text, Token.Type))
        assertEquals(listOf("\"NAS\""), tokens(Languages.Kotlin, text, Token.Str))
        assertEquals(listOf("// the name"), tokens(Languages.Kotlin, text, Token.Comment))
        assertEquals(listOf("show", "println"), tokens(Languages.Kotlin, text, Token.Function))
    }

    @Test
    fun blockCommentsAndTripleQuotesRunOverLines() {
        val text = "/* one\ntwo */ val a = \"\"\"x\ny\"\"\" + 1"
        assertEquals(listOf("/* one", "two */"), tokens(Languages.Kotlin, text, Token.Comment))
        assertEquals(listOf("\"\"\"x", "y\"\"\""), tokens(Languages.Kotlin, text, Token.Str))
        assertEquals(listOf("1"), tokens(Languages.Kotlin, text, Token.Number))
    }

    @Test
    fun shellCommentsVariablesAndCommands() {
        val text = "echo \"\$HOME\" # home\ncount=\$#\nif [ -f a ]; then rm a; fi"
        assertEquals(listOf("# home"), tokens(Languages.Shell, text, Token.Comment))
        assertEquals(listOf("\$#"), tokens(Languages.Shell, text, Token.Variable))
        assertEquals(listOf("echo", "rm"), tokens(Languages.Shell, text, Token.Function))
        assertEquals(listOf("if", "then", "fi"), tokens(Languages.Shell, text, Token.Keyword))
    }

    @Test
    fun luaBlockCommentIsNotALineComment() {
        val text = "--[[ a\nb ]] local x = 1"
        assertEquals(listOf("--[[ a", "b ]]"), tokens(Languages.Lua, text, Token.Comment))
        assertEquals(listOf("local"), tokens(Languages.Lua, text, Token.Keyword))
    }

    @Test
    fun yamlKeysValuesAndBlockText() {
        val text = "services:\n  web:\n    image: nginx:1.27 # pinned\n    ports:\n      - \"8080:80\"\n    command: |\n      run: this\n    restart: true"
        assertEquals(listOf("services", "web", "image", "ports", "command", "restart"), tokens(YamlSyntax, text, Token.Property))
        assertEquals(listOf("nginx:1.27", "\"8080:80\"", "run: this"), tokens(YamlSyntax, text, Token.Str))
        assertEquals(listOf("# pinned"), tokens(YamlSyntax, text, Token.Comment))
        assertEquals(listOf("true"), tokens(YamlSyntax, text, Token.Constant))
    }

    @Test
    fun jsonKeysApartFromValues() {
        val text = "{\"name\": \"nas\", \"disks\": 4, \"ok\": true}"
        assertEquals(listOf("\"name\"", "\"disks\"", "\"ok\""), tokens(JsonSyntax, text, Token.Property))
        assertEquals(listOf("\"nas\""), tokens(JsonSyntax, text, Token.Str))
        assertEquals(listOf("4"), tokens(JsonSyntax, text, Token.Number))
        assertEquals(listOf("true"), tokens(JsonSyntax, text, Token.Constant))
    }

    @Test
    fun htmlWithScriptAndStyle() {
        val text = "<p class=\"a\">Hi &amp; bye</p>\n<script>\nlet n = 1\n</script>\n<style>a { color: red; }</style>"
        // The style sheet's selector `a` is a tag name too.
        assertEquals(listOf("p", "p", "script", "script", "style", "a", "style"), tokens(Languages.Html, text, Token.Tag))
        assertEquals(listOf("class"), tokens(Languages.Html, text, Token.Attribute))
        assertEquals(listOf("&amp;"), tokens(Languages.Html, text, Token.Constant).filter { it.startsWith("&") })
        assertEquals(listOf("let"), tokens(Languages.Html, text, Token.Keyword))
        assertEquals(listOf("color"), tokens(Languages.Html, text, Token.Property))
    }

    @Test
    fun configFilesNamesAndValues() {
        val nginx = "server {\n    listen 443 ssl; # https\n    server_name nas.example;\n}"
        assertEquals(listOf("server", "listen", "server_name"), tokens(Languages.Config, nginx, Token.Keyword))
        assertEquals(listOf("443"), tokens(Languages.Config, nginx, Token.Number))
        assertEquals(listOf("# https"), tokens(Languages.Config, nginx, Token.Comment))
        val samba = "[global]\n    server string = %h server\n    workgroup = WORKGROUP"
        assertEquals(listOf("[global]"), tokens(Languages.Config, samba, Token.Section))
        assertEquals(listOf("server string", "workgroup"), tokens(Languages.Config, samba, Token.Property))
    }

    @Test
    fun logLevelsTimesAndPairs() {
        val text = "2026-12-06T21:04:05Z ERROR [disk] sda failed temp=61\nDec  6 21:04:05 nas WARNING low space"
        assertEquals(listOf("ERROR", "failed"), tokens(LogSyntax, text, Token.Error))
        assertEquals(listOf("WARNING"), tokens(LogSyntax, text, Token.Warning))
        assertEquals(listOf("2026-12-06T21:04:05Z", "Dec  6 21:04:05"), tokens(LogSyntax, text, Token.Time))
        assertEquals(listOf("temp"), tokens(LogSyntax, text, Token.Property))
    }

    @Test
    fun dockerfileRunsShellOverContinuedLines() {
        val text = "FROM alpine\nRUN apk add curl && \\\n    echo ready\n# note"
        assertEquals(listOf("FROM", "RUN"), tokens(Languages.Dockerfile, text, Token.Keyword))
        assertEquals(listOf("apk", "curl", "echo"), tokens(Languages.Dockerfile, text, Token.Function))
        assertEquals(listOf("# note"), tokens(Languages.Dockerfile, text, Token.Comment))
    }

    @Test
    fun csvQuotedFieldsOverLinesKeepTheirColumn() {
        val text = "a,\"b\nc\",d"
        val spans = Spans()
        CsvSyntax(',').colour(text, spans)
        val columns = (0 until spans.size).map { text.substring(spans.start(it), spans.end(it)) to spans.token(it) }
        assertEquals(columns[1].second, columns[2].second)
        assertEquals("d", columns[3].first)
    }

    @Test
    fun languagesFromNamesExtensionsAndFirstLines() {
        assertSame(Languages.Yaml, syntaxFor("docker-compose.yml"))
        assertSame(Languages.Dockerfile, syntaxFor("Dockerfile"))
        assertSame(Languages.Config, syntaxFor("nginx.conf"))
        assertSame(Languages.Config, syntaxFor("smb.conf"))
        assertSame(Languages.Shell, syntaxFor(".bashrc"))
        assertSame(Languages.Env, syntaxFor(".env.production"))
        assertSame(Languages.Log, syntaxFor("messages.1"))
        assertSame(Languages.Python, syntaxFor("backup", "#!/usr/bin/env python3"))
        assertSame(Languages.Xml, syntaxFor("feed", "<?xml version=\"1.0\"?>"))
        assertSame(PlainSyntax, syntaxFor("notes.txt", "#!/bin/sh"))
        assertEquals("CSV", syntaxFor("table.csv", "a;b;c").name)
        assertSame(Languages.Tsv, syntaxFor("table.csv", "a\tb\tc"))
    }

    @Test
    fun textNames() {
        assertTrue(isTextName("Notes.txt"))
        assertTrue(isTextName("compose.yaml"))
        assertTrue(isTextName("README"))
        assertTrue(isTextName("Dockerfile"))
        assertFalse(isTextName("Garden.jpg"))
        assertFalse(isTextName("backup.tar.gz"))
    }
}
