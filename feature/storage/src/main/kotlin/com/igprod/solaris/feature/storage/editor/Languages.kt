package com.igprod.solaris.feature.storage.editor

import java.util.Locale

/*
 * The languages the editor colours, and which one a file is: by its name, by its extension, then by
 * its first line (`#!/bin/bash`, `<?xml`). Each lexer is made the first time a file needs it.
 */

private const val C_KEYWORDS = "auto break case const continue default do else enum extern for goto if inline register " +
    "restrict return sizeof static struct switch typedef union volatile while _Alignas _Alignof _Atomic _Bool _Complex " +
    "_Generic _Imaginary _Noreturn _Static_assert _Thread_local"
private const val C_TYPES = "char double float int long short signed unsigned void bool size_t ssize_t off_t time_t pid_t " +
    "uid_t gid_t mode_t int8_t int16_t int32_t int64_t uint8_t uint16_t uint32_t uint64_t intptr_t uintptr_t ptrdiff_t " +
    "wchar_t FILE"
private const val JS_KEYWORDS = "async await break case catch class const continue debugger default delete do else export " +
    "extends finally for from function get if import in instanceof let new of return set static super switch this throw " +
    "try typeof var void while with yield as"
private const val JS_CONSTANTS = "true false null undefined NaN Infinity"
private const val SHELL_COMMANDS = "echo printf cd pwd read test true false kill wait jobs bg fg umask ulimit type which " +
    "command builtin getopts mapfile readarray hash pushd popd dirs shopt sudo su grep egrep sed awk find xargs cat ls cp " +
    "mv rm mkdir rmdir chmod chown chgrp ln tar gzip gunzip zip unzip curl wget ssh scp rsync docker systemctl service " +
    "synoservice synopkg synoshare apt apt-get yum dnf apk pip pip3 npm node python python3 git make head tail sort uniq " +
    "wc cut tr tee touch date sleep env basename dirname realpath stat df du mount umount ps top free uname whoami id " +
    "crontab nohup exec logger"

internal object Languages {
    val Kotlin: Syntax by lazy {
        CodeSyntax(
            "Kotlin",
            keywords = "as break class continue do else for fun if in interface is object package return super this throw " +
                "try typealias typeof val var when while by catch constructor finally import init where actual abstract " +
                "annotation companion const crossinline enum expect external final infix inline inner internal lateinit " +
                "noinline open operator out override private protected public reified sealed suspend tailrec vararg",
            constants = "true false null",
            multiline = listOf("\"\"\""),
            annotation = '@',
            capitalTypes = true,
            charQuote = true,
        )
    }
    val Java: Syntax by lazy {
        CodeSyntax(
            "Java",
            keywords = "abstract assert break case catch class const continue default do else enum extends final finally " +
                "for goto if implements import instanceof interface native new package private protected public return " +
                "static strictfp super switch synchronized this throw throws transient try volatile while var record " +
                "sealed permits yield module requires exports opens uses provides with to transitive",
            types = "boolean byte char double float int long short void",
            constants = "true false null",
            multiline = listOf("\"\"\""),
            annotation = '@',
            capitalTypes = true,
            charQuote = true,
        )
    }
    val JavaScript: Syntax by lazy {
        CodeSyntax("JavaScript", keywords = JS_KEYWORDS, constants = JS_CONSTANTS, quotes = "\"'", multiline = listOf("`"), capitalTypes = true)
    }
    val TypeScript: Syntax by lazy {
        CodeSyntax(
            "TypeScript",
            keywords = "$JS_KEYWORDS abstract declare enum implements interface keyof module namespace private protected " +
                "public readonly type infer is asserts satisfies override accessor unique",
            types = "any bigint boolean never number object string symbol unknown",
            constants = JS_CONSTANTS,
            quotes = "\"'",
            multiline = listOf("`"),
            annotation = '@',
            capitalTypes = true,
        )
    }
    val Python: Syntax by lazy {
        CodeSyntax(
            "Python",
            keywords = "and as assert async await break class continue def del elif else except finally for from global if " +
                "import in is lambda nonlocal not or pass raise return try while with yield match case self cls",
            types = "int float str bool bytes list dict set tuple object type complex frozenset bytearray range",
            constants = "True False None NotImplemented Ellipsis __name__ __main__ __file__",
            lineComments = listOf("#"),
            block = null,
            multiline = listOf("\"\"\"", "'''"),
            annotation = '@',
            capitalTypes = true,
        )
    }
    val Go: Syntax by lazy {
        CodeSyntax(
            "Go",
            keywords = "break case chan const continue default defer else fallthrough for func go goto if import interface " +
                "map package range return select struct switch type var",
            types = "bool byte complex64 complex128 error float32 float64 int int8 int16 int32 int64 rune string uint uint8 " +
                "uint16 uint32 uint64 uintptr any comparable",
            constants = "true false nil iota",
            quotes = "\"'",
            multiline = listOf("`"),
            capitalTypes = true,
            charQuote = true,
        )
    }
    val Rust: Syntax by lazy {
        CodeSyntax(
            "Rust",
            keywords = "as async await break const continue crate dyn else enum extern fn for if impl in let loop match mod " +
                "move mut pub ref return self Self static struct super trait type union unsafe use where while yield",
            types = "i8 i16 i32 i64 i128 isize u8 u16 u32 u64 u128 usize f32 f64 bool char str",
            constants = "true false None Some Ok Err",
            capitalTypes = true,
            charQuote = true,
        )
    }
    val C: Syntax by lazy {
        CodeSyntax("C", keywords = C_KEYWORDS, types = C_TYPES, constants = "NULL true false EOF stdin stdout stderr", preprocessor = true, charQuote = true)
    }
    val Cpp: Syntax by lazy {
        CodeSyntax(
            "C++",
            keywords = "$C_KEYWORDS alignas alignof and and_eq asm bitand bitor catch class compl concept consteval constexpr " +
                "constinit const_cast co_await co_return co_yield decltype delete dynamic_cast explicit export final friend " +
                "mutable namespace new noexcept not not_eq operator or or_eq override private protected public " +
                "reinterpret_cast requires static_assert static_cast template this thread_local throw try typeid typename " +
                "using virtual xor xor_eq",
            types = "$C_TYPES char8_t char16_t char32_t string vector map set unordered_map unordered_set unique_ptr shared_ptr",
            constants = "true false nullptr NULL",
            preprocessor = true,
            charQuote = true,
        )
    }
    val CSharp: Syntax by lazy {
        CodeSyntax(
            "C#",
            keywords = "abstract as base break case catch checked class const continue default delegate do else enum event " +
                "explicit extern finally fixed for foreach goto if implicit in interface internal is lock namespace new " +
                "operator out override params private protected public readonly ref return sealed sizeof stackalloc static " +
                "struct switch this throw try typeof unchecked unsafe using virtual volatile while async await var dynamic " +
                "get set init value when where yield record required global partial nameof with not and or",
            types = "bool byte char decimal double float int long object sbyte short string uint ulong ushort void nint nuint",
            constants = "true false null",
            preprocessor = true,
            capitalTypes = true,
            charQuote = true,
        )
    }
    val Swift: Syntax by lazy {
        CodeSyntax(
            "Swift",
            keywords = "associatedtype class deinit enum extension fileprivate func import init inout internal let open " +
                "operator private precedencegroup protocol public rethrows static struct subscript typealias var break case " +
                "catch continue default defer do else fallthrough for guard if in repeat return throw switch where while as " +
                "async await is super self Self throws try any some actor nonisolated convenience final lazy mutating " +
                "nonmutating optional override required unowned weak willSet didSet",
            constants = "true false nil",
            quotes = "\"",
            multiline = listOf("\"\"\""),
            annotation = '@',
            capitalTypes = true,
        )
    }
    val Dart: Syntax by lazy {
        CodeSyntax(
            "Dart",
            keywords = "abstract as assert async await base break case catch class const continue covariant default deferred " +
                "do else enum export extends extension external factory final finally for get hide if implements import in " +
                "interface is late library mixin new on operator part required rethrow return sealed set show static super " +
                "switch sync this throw try typedef var when while with yield",
            types = "int double num bool dynamic void Never Null Function",
            constants = "true false null",
            multiline = listOf("\"\"\"", "'''"),
            annotation = '@',
            capitalTypes = true,
        )
    }
    val Php: Syntax by lazy {
        CodeSyntax(
            "PHP",
            keywords = "abstract and array as break callable case catch class clone const continue declare default do echo " +
                "else elseif empty enddeclare endfor endforeach endif endswitch endwhile enum eval exit extends final finally " +
                "fn for foreach function global goto if implements include include_once instanceof insteadof interface " +
                "isset list match namespace new or print private protected public readonly require require_once return " +
                "static switch throw trait try unset use var while xor yield",
            types = "int float bool string void mixed never object iterable self parent",
            constants = "true false null __class__ __dir__ __file__ __function__ __line__ __method__ __namespace__ __trait__",
            lineComments = listOf("//", "#"),
            variable = '$',
            ignoreCase = true,
        )
    }
    val Ruby: Syntax by lazy {
        CodeSyntax(
            "Ruby",
            keywords = "BEGIN END alias and begin break case class def defined? do else elsif end ensure for if in module " +
                "next not or redo rescue retry return self super then undef unless until when while yield require " +
                "require_relative include extend attr_accessor attr_reader attr_writer private protected public raise puts " +
                "lambda proc loop",
            constants = "true false nil",
            lineComments = listOf("#"),
            block = "=begin" to "=end",
            quotes = "\"'`",
            annotation = '@',
            capitalTypes = true,
            wordExtra = "?!",
        )
    }
    val Shell: Syntax by lazy {
        CodeSyntax(
            "Shell",
            keywords = "if then else elif fi case esac for select while until do done in function time coproc return exit " +
                "break continue local export readonly declare typeset unset shift source alias set trap eval",
            builtins = SHELL_COMMANDS,
            lineComments = listOf("#"),
            block = null,
            quotes = "\"'`",
            variable = '$',
            hashComment = true,
        )
    }
    val PowerShell: Syntax by lazy {
        CodeSyntax(
            "PowerShell",
            keywords = "begin break catch class continue data define do dynamicparam else elseif end enum exit filter finally " +
                "for foreach from function hidden if in param process return static switch throw trap try until using var " +
                "while workflow parallel sequence configuration",
            builtins = "get-childitem set-location get-location write-host write-output write-error write-warning get-content " +
                "set-content add-content new-item remove-item copy-item move-item rename-item test-path invoke-webrequest " +
                "invoke-restmethod start-process get-process stop-process where-object foreach-object select-object " +
                "sort-object group-object measure-object import-module get-service start-service stop-service restart-service " +
                "get-item set-item get-date start-sleep read-host out-file out-null format-table format-list convertto-json " +
                "convertfrom-json join-path split-path resolve-path get-help get-command new-object",
            lineComments = listOf("#"),
            block = "<#" to "#>",
            variable = '$',
            ignoreCase = true,
            wordExtra = "-",
        )
    }
    val Batch: Syntax by lazy {
        CodeSyntax(
            "Batch",
            keywords = "if else for in do goto call exit set setlocal endlocal echo pause shift start cd chdir pushd popd not " +
                "exist defined errorlevel equ neq lss leq gtr geq nul title cls copy del erase move ren rename mkdir md rmdir " +
                "rd type choice timeout",
            lineComments = listOf("rem ", "::", "@rem "),
            block = null,
            quotes = "\"",
            variable = '%',
            ignoreCase = true,
        )
    }
    val Perl: Syntax by lazy {
        CodeSyntax(
            "Perl",
            keywords = "my our local sub package use require no if elsif else unless while until for foreach do last next redo " +
                "return and or not xor eq ne lt gt le ge cmp print printf say die warn eval defined undef ref scalar " +
                "wantarray qw BEGIN END",
            lineComments = listOf("#"),
            block = "=pod" to "=cut",
            variable = '$',
            hashComment = true,
        )
    }
    val Lua: Syntax by lazy {
        CodeSyntax(
            "Lua",
            keywords = "and break do else elseif end for function goto if in local not or repeat return then until while",
            constants = "true false nil",
            builtins = "print pairs ipairs require type tostring tonumber setmetatable getmetatable error assert pcall select " +
                "table string math os io coroutine",
            lineComments = listOf("--"),
            block = "--[[" to "]]",
        )
    }
    val Sql: Syntax by lazy {
        CodeSyntax(
            "SQL",
            keywords = "select from where and or not insert into values update set delete create table drop alter add column " +
                "index view trigger procedure function begin end if else case when then join inner left right full outer " +
                "cross on as distinct group by order having limit offset union all exists in is like between primary key " +
                "foreign references unique default check constraint database schema grant revoke commit rollback " +
                "transaction with returning asc desc truncate replace explain use show describe auto_increment engine " +
                "charset collate cascade natural using over partition window rows range declare return returns language",
            types = "int integer bigint smallint tinyint decimal numeric float real double char varchar nvarchar text blob " +
                "date time timestamp datetime interval boolean bool serial bigserial json jsonb uuid bytea",
            constants = "null true false",
            builtins = "count sum avg min max coalesce nullif cast concat substring lower upper now length round trim ifnull",
            lineComments = listOf("--", "#"),
            quotes = "'\"`",
            ignoreCase = true,
        )
    }
    val Groovy: Syntax by lazy {
        CodeSyntax(
            "Groovy",
            keywords = "abstract as assert break case catch class const continue def default do else enum extends final " +
                "finally for goto if implements import in instanceof interface native new package private protected public " +
                "return static super switch synchronized this throw throws trait transient try var void volatile while",
            types = "boolean byte char double float int long short",
            constants = "true false null",
            multiline = listOf("\"\"\"", "'''"),
            annotation = '@',
            capitalTypes = true,
        )
    }
    val Scala: Syntax by lazy {
        CodeSyntax(
            "Scala",
            keywords = "abstract case catch class def do else enum export extends final finally for forSome given if implicit " +
                "import lazy match new object override package private protected return sealed super then this throw trait " +
                "try type using val var while with yield",
            constants = "true false null",
            multiline = listOf("\"\"\""),
            annotation = '@',
            capitalTypes = true,
            charQuote = true,
        )
    }
    val Css: Syntax by lazy { CssSyntax("CSS", scss = false) }
    val Scss: Syntax by lazy { CssSyntax("SCSS", scss = true) }
    val Html: Syntax by lazy { MarkupSyntax("HTML", script = JavaScript, style = Css) }
    val Xml: Syntax by lazy { MarkupSyntax("XML", script = null, style = null) }
    val Json: Syntax get() = JsonSyntax
    val Yaml: Syntax get() = YamlSyntax
    val Ini: Syntax by lazy { IniSyntax("INI") }
    val Toml: Syntax by lazy { IniSyntax("TOML") }
    val Properties: Syntax by lazy { IniSyntax("Properties") }
    val Env: Syntax by lazy { IniSyntax(".env") }
    val Systemd: Syntax by lazy { IniSyntax("systemd") }
    /** nginx, Apache, Samba, SSH and the other `.conf` files: a setting's name, then its values. */
    val Config: Syntax by lazy { IniSyntax("Config", directives = true) }
    val Markdown: Syntax get() = MarkdownSyntax
    val Diff: Syntax get() = DiffSyntax
    val Log: Syntax get() = LogSyntax
    val Dockerfile: Syntax by lazy { DockerfileSyntax(Shell) }
    val Makefile: Syntax by lazy { MakefileSyntax(Shell) }
    val Csv: Syntax by lazy { CsvSyntax(',') }
    val Tsv: Syntax by lazy { CsvSyntax('\t') }

    /** What the owner can pick for a file the editor does not know, or knows wrong. */
    val choices: List<Pair<String, () -> Syntax>> = listOf(
        "Text" to { PlainSyntax },
        "Batch" to { Batch },
        "C" to { C },
        "C#" to { CSharp },
        "C++" to { Cpp },
        "Config (nginx, Apache, Samba…)" to { Config },
        "CSS" to { Css },
        "CSV" to { Csv },
        "Dart" to { Dart },
        "Diff" to { Diff },
        "Dockerfile" to { Dockerfile },
        ".env" to { Env },
        "Go" to { Go },
        "Groovy" to { Groovy },
        "HTML" to { Html },
        "INI" to { Ini },
        "Java" to { Java },
        "JavaScript" to { JavaScript },
        "JSON" to { Json },
        "Kotlin" to { Kotlin },
        "Log" to { Log },
        "Lua" to { Lua },
        "Makefile" to { Makefile },
        "Markdown" to { Markdown },
        "Perl" to { Perl },
        "PHP" to { Php },
        "PowerShell" to { PowerShell },
        "Properties" to { Properties },
        "Python" to { Python },
        "Ruby" to { Ruby },
        "Rust" to { Rust },
        "Scala" to { Scala },
        "SCSS" to { Scss },
        "Shell" to { Shell },
        "SQL" to { Sql },
        "Swift" to { Swift },
        "systemd" to { Systemd },
        "TOML" to { Toml },
        "TSV" to { Tsv },
        "TypeScript" to { TypeScript },
        "XML" to { Xml },
        "YAML" to { Yaml },
    )
}

/** The lexer for the file [name] whose text starts with [firstLine]. */
internal fun syntaxFor(name: String, firstLine: String = ""): Syntax {
    val lower = name.lowercase(Locale.ROOT)
    byName(lower)?.let { return it }
    val extension = lower.substringAfterLast('.', "")
    if (extension == "csv") return csvFor(firstLine)
    byExtension(extension)?.let { return it }
    if (extension in PlainExtensions) return PlainSyntax
    return byFirstLine(firstLine) ?: PlainSyntax
}

/** True when the file [name] is text the editor opens at a tap; other files open in the phone's apps. */
internal fun isTextName(name: String): Boolean {
    val lower = name.lowercase(Locale.ROOT)
    if (byName(lower) != null || lower in PlainNames) return true
    val extension = lower.substringAfterLast('.', "")
    return extension == "csv" || extension in PlainExtensions || byExtension(extension) != null
}

private fun byName(lower: String): Syntax? = when {
    lower == "dockerfile" || lower == "containerfile" || lower.startsWith("dockerfile.") || lower.endsWith(".dockerfile") -> Languages.Dockerfile
    lower == "makefile" || lower == "gnumakefile" -> Languages.Makefile
    lower in ShellNames -> Languages.Shell
    lower == ".env" || lower.startsWith(".env.") -> Languages.Env
    lower == "jenkinsfile" -> Languages.Groovy
    lower in RubyNames -> Languages.Ruby
    lower in IniNames -> Languages.Ini
    lower in ConfigNames -> Languages.Config
    lower == "procfile" -> Languages.Properties
    RotatedLog.matches(lower) -> Languages.Log
    else -> null
}

private fun byExtension(extension: String): Syntax? = when (extension) {
    "kt", "kts" -> Languages.Kotlin
    "java" -> Languages.Java
    "js", "mjs", "cjs", "jsx" -> Languages.JavaScript
    "ts", "mts", "cts", "tsx" -> Languages.TypeScript
    "py", "pyw", "pyi" -> Languages.Python
    "go" -> Languages.Go
    "rs" -> Languages.Rust
    "c", "h" -> Languages.C
    "cpp", "cc", "cxx", "c++", "hpp", "hh", "hxx", "h++", "ino" -> Languages.Cpp
    "cs", "csx" -> Languages.CSharp
    "swift" -> Languages.Swift
    "dart" -> Languages.Dart
    "php", "phtml", "php3", "php4", "php5", "php7", "php8", "phps" -> Languages.Php
    "rb", "rake", "gemspec", "ru" -> Languages.Ruby
    "sh", "bash", "zsh", "ksh", "ash", "dash", "command", "bats", "ebuild" -> Languages.Shell
    "ps1", "psm1", "psd1" -> Languages.PowerShell
    "bat", "cmd" -> Languages.Batch
    "pl", "pm" -> Languages.Perl
    "lua" -> Languages.Lua
    "sql", "ddl", "dml", "psql", "mysql" -> Languages.Sql
    "groovy", "gradle", "gvy" -> Languages.Groovy
    "scala", "sc", "sbt" -> Languages.Scala
    "html", "htm", "xhtml", "shtml", "vue", "svelte", "astro", "jsp", "asp", "aspx", "cshtml", "razor", "erb", "ejs",
    "hbs", "handlebars", "mustache", "njk", "twig", "liquid", "tpl" -> Languages.Html
    "xml", "xsd", "xsl", "xslt", "svg", "plist", "xaml", "csproj", "vbproj", "fsproj", "vcxproj", "props", "targets", "rss",
    "atom", "kml", "gpx", "opf", "wsdl", "resx", "storyboard", "xib", "fxml", "iml", "xul", "tld", "nuspec", "dtd", "rdf",
    "nfo", "xspf", "xmp" -> Languages.Xml
    "css" -> Languages.Css
    "scss", "sass", "less", "styl" -> Languages.Scss
    "json", "jsonc", "json5", "geojson", "topojson", "webmanifest", "har", "ipynb", "jsonl", "ndjson", "babelrc", "eslintrc",
    "code-workspace", "avsc" -> Languages.Json
    "yaml", "yml" -> Languages.Yaml
    "toml" -> Languages.Toml
    "ini", "cfg", "inf", "reg", "desktop", "url", "editorconfig", "gitconfig", "prefs" -> Languages.Ini
    "properties" -> Languages.Properties
    "env" -> Languages.Env
    "service", "socket", "timer", "mount", "automount", "target", "path", "slice", "network", "netdev", "link" -> Languages.Systemd
    "conf", "cnf", "htaccess", "nginx", "vhost", "ovpn" -> Languages.Config
    "md", "markdown", "mdown", "mkd", "mkdn", "mdx", "rmd" -> Languages.Markdown
    "diff", "patch", "rej" -> Languages.Diff
    "log" -> Languages.Log
    "tsv", "tab" -> Languages.Tsv
    "mk", "mak", "make" -> Languages.Makefile
    "dockerfile" -> Languages.Dockerfile
    else -> null
}

/** A file whose name says nothing: its first line may (`#!/usr/bin/env python3`, `<?xml …?>`). */
private fun byFirstLine(firstLine: String): Syntax? {
    val line = firstLine.trimStart('\uFEFF').trim()
    val lower = line.lowercase(Locale.ROOT)
    return when {
        lower.startsWith("#!") -> when {
            "python" in lower -> Languages.Python
            "node" in lower || "deno" in lower || "bun" in lower -> Languages.JavaScript
            "perl" in lower -> Languages.Perl
            "ruby" in lower -> Languages.Ruby
            "php" in lower -> Languages.Php
            "lua" in lower -> Languages.Lua
            "pwsh" in lower || "powershell" in lower -> Languages.PowerShell
            else -> Languages.Shell
        }
        lower.startsWith("<?php") -> Languages.Php
        lower.startsWith("<!doctype html") || lower.startsWith("<html") -> Languages.Html
        lower.startsWith("<?xml") || lower.startsWith("<svg") -> Languages.Xml
        lower.startsWith("diff --git") -> Languages.Diff
        else -> null
    }
}

/** A table with commas, semicolons (a spreadsheet in French or German) or tabs, as its first line shows. */
private fun csvFor(firstLine: String): Syntax {
    val separators = listOf(',', ';', '\t')
    val counts = separators.map { separator -> firstLine.count { it == separator } }
    val best = counts.indices.maxByOrNull { counts[it] }
    return when {
        best == null || counts[best] == 0 || separators[best] == ',' -> Languages.Csv
        separators[best] == '\t' -> Languages.Tsv
        else -> CsvSyntax(';')
    }
}

private val ShellNames = setOf(
    ".bashrc", ".bash_profile", ".bash_aliases", ".bash_logout", ".profile", ".zshrc", ".zprofile", ".zshenv", ".kshrc",
    "profile", "bashrc", "rc.local", "crontab", ".xinitrc", ".xprofile",
)
private val RubyNames = setOf("vagrantfile", "gemfile", "rakefile", "podfile", "fastfile", "brewfile", "guardfile", "capfile")
private val IniNames = setOf(
    ".gitconfig", ".editorconfig", ".gitmodules", ".npmrc", ".yarnrc", ".pylintrc", ".flake8", "setup.cfg", "tox.ini",
    ".coveragerc", ".gitignore", ".dockerignore", ".npmignore", ".gitattributes", ".hgignore", ".eslintignore",
    ".prettierignore",
)
private val ConfigNames = setOf(
    "hosts", "fstab", "exports", "resolv.conf", "sshd_config", "ssh_config", "caddyfile", ".htaccess", "authorized_keys",
    "known_hosts", "crypttab", "inittab", "services", "protocols", "networks", "nsswitch.conf",
)
private val PlainNames = setOf(
    "readme", "license", "licence", "changelog", "changes", "authors", "contributors", "copying", "notice", "todo", "install",
    "version", "news", "history", "thanks", "credits", "manifest",
)
private val PlainExtensions = setOf(
    "txt", "text", "readme", "srt", "vtt", "sub", "ass", "ssa", "lrc", "cue", "m3u", "m3u8", "pls", "asc", "me", "1st", "tex",
    "bib", "rst", "adoc", "asciidoc", "org", "wiki", "textile", "man", "list", "lst", "sum", "md5", "sha1", "sha256",
    "sha512", "sfv", "pem", "crt", "cer", "csr", "pub", "key", "vbs", "vb", "bas", "asm", "s", "f90", "r", "jl", "hs", "ex",
    "exs", "erl", "clj", "lisp", "el", "scm", "ml", "fs", "nim", "zig", "sv", "vhd", "tf", "tfvars", "hcl", "proto",
    "graphql", "gql", "prisma", "cmake", "bzl", "nix", "awk", "sed", "vim", "fish", "lock", "mod", "gitkeep", "out",
)

/** Logs that the system rotated: `messages.1`, `nginx.log.2`. */
private val RotatedLog = Regex(".+\\.log\\.\\d+|messages(\\.\\d+)?|syslog(\\.\\d+)?|dmesg(\\.\\d+)?|kern\\.log(\\.\\d+)?")
