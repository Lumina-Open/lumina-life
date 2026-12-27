package org.lumina.ledger

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Static regression guards preventing recurring UI text-clipping and SQLite WAL
 * uncommitted-read bugs across lumina-life.
 */
class UiAndDbGuardTest {

    private fun resolveAppModuleRoot(): File {
        val cwd = File(".").canonicalFile
        val candidates = listOf(
            cwd,
            File(cwd, "app"),
            File(cwd, "lumina-life/app")
        )
        return candidates.firstOrNull { File(it, "src/main/java/org/lumina/ledger").isDirectory }
            ?: error("Unable to locate app module root from $cwd")
    }

    private fun extractCallArgumentBlock(source: String, openParenIndex: Int): String {
        var depth = 0
        var inSingleQuote = false
        var inDoubleQuote = false
        var inLineComment = false
        var inBlockComment = false
        var i = openParenIndex
        while (i < source.length) {
            val c = source[i]
            val next = if (i + 1 < source.length) source[i + 1] else '\u0000'
            when {
                inLineComment -> {
                    if (c == '\n') inLineComment = false
                }
                inBlockComment -> {
                    if (c == '*' && next == '/') {
                        inBlockComment = false
                        i++
                    }
                }
                inSingleQuote -> {
                    if (c == '\\') i++ else if (c == '\'') inSingleQuote = false
                }
                inDoubleQuote -> {
                    if (c == '\\') i++ else if (c == '"') inDoubleQuote = false
                }
                else -> {
                    when {
                        c == '/' && next == '/' -> {
                            inLineComment = true
                            i++
                        }
                        c == '/' && next == '*' -> {
                            inBlockComment = true
                            i++
                        }
                        c == '\'' -> inSingleQuote = true
                        c == '"' -> inDoubleQuote = true
                        c == '(' -> depth++
                        c == ')' -> {
                            depth--
                            if (depth == 0) {
                                return source.substring(openParenIndex, i + 1)
                            }
                        }
                    }
                }
            }
            i++
        }
        return source.substring(openParenIndex)
    }

    private fun findViolatingCalls(
        uiDir: File,
        callRegex: Regex
    ): List<String> {
        val violations = mutableListOf<String>()
        val fixedHeightRegex = Regex("""\.height\s*\(""")

        uiDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .forEach { file ->
                val content = file.readText()
                for (match in callRegex.findAll(content)) {
                    val openParenIndex = match.range.last
                    val argsBlock = extractCallArgumentBlock(content, openParenIndex)
                    if (fixedHeightRegex.containsMatchIn(argsBlock)) {
                        val lineNum = content.substring(0, match.range.first).count { it == '\n' } + 1
                        violations.add("${file.name}:$lineNum (${match.value.trim()})")
                    }
                }
            }
        return violations
    }

    @Test
    fun noFixedHeightOnMaterialTextFields() {
        val uiDir = File(resolveAppModuleRoot(), "src/main/java/org/lumina/ledger/ui")
        val textFieldCallRegex = Regex("""(?<![A-Za-z0-9_])(OutlinedTextField|TextField)\s*\(""")
        val violations = findViolatingCalls(uiDir, textFieldCallRegex)
        assertTrue(
            "Material TextField/OutlinedTextField must not use fixed .height(...) " +
                "(use LuminaCompactTextField or heightIn(min = ...)): $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun noTightFixedHeightOnMaterialButtons() {
        val uiDir = File(resolveAppModuleRoot(), "src/main/java/org/lumina/ledger/ui")
        val buttonCallRegex = Regex(
            """(?<![A-Za-z0-9_])(Button|FilledTonalButton|OutlinedButton|ElevatedButton|TextButton)\s*\("""
        )
        val violations = findViolatingCalls(uiDir, buttonCallRegex)
        assertTrue(
            "Material buttons must use .heightIn(min = ...) instead of fixed .height(...): $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun noRefreshAllInsideOpenSqliteTransaction() {
        val dbFile = File(
            resolveAppModuleRoot(),
            "src/main/java/org/lumina/ledger/data/db/LedgerDatabase.kt"
        )
        val lines = dbFile.readLines()
        var inOpenTransaction = false
        var beginLine = -1
        val refreshCallRegex = Regex("""\brefresh[A-Za-z]*\s*\(""")
        val violations = mutableListOf<String>()

        lines.forEachIndexed { idx, line ->
            val lineNumber = idx + 1
            if (line.contains("db.beginTransaction()")) {
                inOpenTransaction = true
                beginLine = lineNumber
            }
            if (inOpenTransaction && refreshCallRegex.containsMatchIn(line)) {
                violations.add("LedgerDatabase.kt:$lineNumber (inside transaction starting at line $beginLine)")
            }
            if (line.contains("db.endTransaction()")) {
                inOpenTransaction = false
                beginLine = -1
            }
        }

        assertTrue(
            "refresh*() must only be called AFTER db.endTransaction() commits in WAL mode: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun noBlockingSqliteWritesOnMainThreadFromRepository() {
        val repoFile = File(
            resolveAppModuleRoot(),
            "src/main/java/org/lumina/ledger/data/repository/LedgerRepository.kt"
        )
        val content = repoFile.readText()
        val writeMethodRegex = Regex(
            """(?m)^\s*(suspend\s+)?fun\s+(add|update|delete|transfer|reorder|recordDebtRepayment|setRecurring|executeRecurringNow)[A-Za-z0-9_]*\s*\("""
        )
        val violations = mutableListOf<String>()
        for (match in writeMethodRegex.findAll(content)) {
            val isSuspend = match.groupValues[1].isNotBlank()
            val bodyStart = content.indexOf('{', match.range.last)
            if (bodyStart < 0) continue
            var depth = 0
            var i = bodyStart
            var bodyEnd = content.length
            while (i < content.length) {
                if (content[i] == '{') depth++
                else if (content[i] == '}') {
                    depth--
                    if (depth == 0) {
                        bodyEnd = i + 1
                        break
                    }
                }
                i++
            }
            val body = content.substring(bodyStart, bodyEnd)
            val usesAsyncDispatch = body.contains("database.enqueueWrite") ||
                (isSuspend && body.contains("Async("))
            if (!usesAsyncDispatch) {
                val lineNum = content.substring(0, match.range.first).count { it == '\n' } + 1
                violations.add("LedgerRepository.kt:$lineNum (${match.value.trim()})")
            }
        }
        assertTrue(
            "Repository write methods must dispatch asynchronously via database.enqueueWrite or suspend *Async(): $violations",
            violations.isEmpty()
        )
    }
}
