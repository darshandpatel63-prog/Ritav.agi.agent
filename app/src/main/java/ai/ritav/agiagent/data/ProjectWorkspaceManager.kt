package ai.ritav.agiagent.data

import android.content.Context
import ai.ritav.agiagent.domain.Project
import ai.ritav.agiagent.domain.ProjectArtifactFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Local-first Project Code Workspace, Artifact Extractor, Live Web/App Preview Composer,
 * and Real .ZIP Exporter (zero cloud cost, zero broad storage permissions).
 */
object ProjectWorkspaceManager {

    private val CODE_FENCE_REGEX = Regex(
        pattern = """```([A-Za-z0-9_.\-/+:]*)\s*\n([\s\S]*?)```""",
        option = RegexOption.MULTILINE
    )

    /**
     * Parses fenced code blocks from any agent response into structured ProjectArtifactFile records.
     * Supports both named fences (e.g. ```html:index.html, ```kotlin:App.kt) and standard language fences.
     */
    fun extractArtifactsFromReply(
        projectId: String,
        agentName: String,
        replyText: String,
        existingArtifacts: List<ProjectArtifactFile>
    ): List<ProjectArtifactFile> {
        val matches = CODE_FENCE_REGEX.findAll(replyText).toList()
        if (matches.isEmpty()) return emptyList()

        val now = System.currentTimeMillis()
        val extracted = mutableListOf<ProjectArtifactFile>()
        val usedPaths = mutableSetOf<String>()

        matches.forEachIndexed { idx, match ->
            val rawHeader = match.groupValues[1].trim()
            val body = match.groupValues[2].trimEnd()
            if (body.isBlank()) return@forEachIndexed

            val (lang, explicitPath) = parseFenceHeader(rawHeader)
            val safePath = sanitizeRelativePath(
                explicitPath ?: defaultFileNameForLanguage(lang, idx, usedPaths)
            )
            usedPaths += safePath

            val existingId = existingArtifacts.firstOrNull {
                it.projectId == projectId && it.relativePath.equals(safePath, ignoreCase = true)
            }?.id

            val isWebPreview = safePath.endsWith(".html", ignoreCase = true) ||
                safePath.endsWith(".htm", ignoreCase = true) ||
                lang.equals("html", ignoreCase = true) ||
                body.contains("<!DOCTYPE html", ignoreCase = true) ||
                body.contains("<html", ignoreCase = true)

            extracted += ProjectArtifactFile(
                id = existingId ?: "art_${UUID.randomUUID().toString().take(8)}",
                projectId = projectId,
                relativePath = safePath,
                language = lang.ifBlank { extensionToLanguage(safePath) },
                content = body,
                createdByAgent = agentName,
                updatedAtMs = now + idx,
                isPreviewableWeb = isWebPreview
            )
        }
        return extracted
    }

    /**
     * Writes project artifact files physically into app-private storage (filesDir/ritav_projects/<projectId>/).
     */
    fun syncArtifactsToDisk(context: Context, projectId: String, artifacts: List<ProjectArtifactFile>) {
        runCatching {
            val root = File(File(context.filesDir, "ritav_projects"), sanitizeFolderSegment(projectId))
            if (!root.exists()) root.mkdirs()
            artifacts.filter { it.projectId == projectId }.forEach { art ->
                val rel = sanitizeRelativePath(art.relativePath)
                val target = File(root, rel)
                target.parentFile?.mkdirs()
                target.writeText(art.content, Charsets.UTF_8)
            }
        }
    }

    /**
     * Composes a complete, standalone interactive HTML document for the in-app WebView Live Preview.
     * Automatically injects sibling CSS and JS artifacts if present.
     */
    fun buildLiveWebPreviewHtml(
        projectName: String,
        artifacts: List<ProjectArtifactFile>,
        focusedArtifact: ProjectArtifactFile? = null
    ): String {
        val htmlArtifact = focusedArtifact?.takeIf { it.isPreviewableWeb }
            ?: artifacts.firstOrNull { it.relativePath.equals("index.html", ignoreCase = true) }
            ?: artifacts.firstOrNull { it.isPreviewableWeb }

        val cssBundle = artifacts
            .filter { it.relativePath.endsWith(".css", ignoreCase = true) || it.language.equals("css", ignoreCase = true) }
            .joinToString("\n") { it.content }

        val jsBundle = artifacts
            .filter {
                it.relativePath.endsWith(".js", ignoreCase = true) ||
                    it.language.equals("js", ignoreCase = true) ||
                    it.language.equals("javascript", ignoreCase = true)
            }
            .joinToString("\n") { it.content }

        if (htmlArtifact != null) {
            var html = htmlArtifact.content
            if (!html.contains("<html", ignoreCase = true)) {
                html = """
                    <!DOCTYPE html>
                    <html lang="en">
                    <head>
                      <meta charset="UTF-8" />
                      <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                      <title>${escapeHtml(projectName)} • Live Preview</title>
                      <style>
                        body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; margin: 0; padding: 16px; background: #0B1220; color: #F1F5F9; }
                        $cssBundle
                      </style>
                    </head>
                    <body>
                      $html
                      <script>$jsBundle</script>
                    </body>
                    </html>
                """.trimIndent()
            } else {
                if (cssBundle.isNotBlank() && !html.contains(cssBundle.take(24))) {
                    html = html.replace("</head>", "<style>\n$cssBundle\n</style>\n</head>", ignoreCase = true)
                }
                if (jsBundle.isNotBlank() && !html.contains(jsBundle.take(24))) {
                    html = html.replace("</body>", "<script>\n$jsBundle\n</script>\n</body>", ignoreCase = true)
                }
            }
            return html
        }

        // Fallback rich interactive preview showing generated project blueprint & files
        val fileCards = artifacts.joinToString("\n") { art ->
            """
            <div class="card">
              <div class="card-head"><strong>${escapeHtml(art.relativePath)}</strong><span>${escapeHtml(art.language.uppercase())}</span></div>
              <pre><code>${escapeHtml(art.content.take(900))}</code></pre>
            </div>
            """.trimIndent()
        }
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
              <meta charset="UTF-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>${escapeHtml(projectName)} • Project Preview</title>
              <style>
                * { box-sizing: border-box; }
                body { margin: 0; padding: 18px; font-family: system-ui, -apple-system, sans-serif; background: linear-gradient(155deg, #07101E, #0F1D36); color: #F1F7FF; }
                h1 { font-size: 20px; margin: 0 0 6px; color: #18F7DE; }
                p { font-size: 13px; color: #9FB4D1; margin: 0 0 16px; }
                .card { background: rgba(255,255,255,0.06); border: 1px solid rgba(24,247,222,0.28); border-radius: 14px; padding: 12px; margin-bottom: 12px; }
                .card-head { display: flex; justify-content: space-between; font-size: 12px; margin-bottom: 8px; color: #FFC457; }
                pre { margin: 0; overflow-x: auto; font-size: 11px; color: #E2F1F8; background: rgba(5,10,20,0.75); padding: 10px; border-radius: 10px; }
              </style>
            </head>
            <body>
              <h1>${escapeHtml(projectName)}</h1>
              <p>${artifacts.size} generated local project file(s). Ask an agent to build a web app, landing page, calculator, or dashboard to interact with it live right here!</p>
              $fileCards
            </body>
            </html>
        """.trimIndent()
    }

    /**
     * Packages all project files + README.md + project_manifest.json into a clean standard .ZIP archive.
     */
    fun buildProjectZipBytes(project: Project, artifacts: List<ProjectArtifactFile>): ByteArray {
        val baos = ByteArrayOutputStream()
        val projectFiles = artifacts.filter { it.projectId == project.id }
        val rootSlug = sanitizeFolderSegment(project.name.ifBlank { "ritav_project" })

        ZipOutputStream(baos).use { zos ->
            val addedEntries = mutableSetOf<String>()

            fun writeEntry(path: String, text: String) {
                val entryName = "$rootSlug/${sanitizeRelativePath(path)}"
                if (!addedEntries.add(entryName)) return
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(text.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            // 1. Project README.md
            val readme = buildString {
                appendLine("# ${project.name}")
                appendLine()
                appendLine(project.description)
                appendLine()
                appendLine("## Generated Files (${projectFiles.size})")
                projectFiles.forEach { art ->
                    appendLine("- `${art.relativePath}` (${art.language.uppercase()}) — by ${art.createdByAgent}")
                }
                appendLine()
                appendLine("_Exported 100% locally from Ritav Agi-Agent (zero cloud fees)._")
            }
            writeEntry("README.md", readme)

            // 2. Project Manifest JSON
            val manifest = buildString {
                appendLine("{")
                appendLine("""  "projectId": "${project.id.replace("\"", "")}",""")
                appendLine("""  "projectName": "${project.name.replace("\"", "")}",""")
                appendLine("""  "fileCount": ${projectFiles.size},""")
                appendLine("""  "exportedAtMs": ${System.currentTimeMillis()}""")
                appendLine("}")
            }
            writeEntry("project_manifest.json", manifest)

            // 3. All Generated Code & Document Files
            projectFiles.forEach { art ->
                writeEntry(art.relativePath, art.content)
            }
        }
        return baos.toByteArray()
    }

    /**
     * Writes the .ZIP into cacheDir/ritav_exports/ for zero-permission FileProvider sharing.
     */
    fun writeProjectZipToCache(
        context: Context,
        project: Project,
        artifacts: List<ProjectArtifactFile>
    ): File {
        val exportDir = File(context.cacheDir, "ritav_exports").apply { mkdirs() }
        val slug = sanitizeFolderSegment(project.name.ifBlank { "ritav_project" })
        val outFile = File(exportDir, "${slug}_project.zip")
        outFile.writeBytes(buildProjectZipBytes(project, artifacts))
        return outFile
    }

    fun suggestedZipFileName(projectName: String): String {
        val slug = sanitizeFolderSegment(projectName.ifBlank { "ritav_project" })
        return "${slug}_project.zip"
    }

    private fun parseFenceHeader(header: String): Pair<String, String?> {
        if (header.isBlank()) return "txt" to null
        if (":" in header) {
            val parts = header.split(":", limit = 2)
            return parts[0].trim().lowercase() to parts[1].trim().takeIf { it.isNotBlank() }
        }
        if ("." in header && !header.contains(" ")) {
            return extensionToLanguage(header) to header
        }
        return header.lowercase() to null
    }

    private fun defaultFileNameForLanguage(lang: String, index: Int, used: Set<String>): String {
        val base = when (lang.lowercase()) {
            "html", "htm" -> "index.html"
            "css" -> "styles.css"
            "js", "javascript" -> "app.js"
            "ts", "typescript" -> "app.ts"
            "tsx", "jsx" -> "App.tsx"
            "kotlin", "kt" -> "MainActivity.kt"
            "python", "py" -> "server.py"
            "java" -> "Main.java"
            "json" -> "config.json"
            "sql" -> "schema.sql"
            "xml" -> "layout.xml"
            "yaml", "yml" -> "workflow.yml"
            "sh", "bash" -> "setup.sh"
            "md", "markdown" -> "DOCUMENT.md"
            "policy" -> "security_policy.txt"
            else -> "snippet_${index + 1}.txt"
        }
        if (base !in used) return base
        val dot = base.lastIndexOf('.')
        return if (dot > 0) {
            "${base.substring(0, dot)}_${index + 1}${base.substring(dot)}"
        } else {
            "${base}_${index + 1}"
        }
    }

    private fun extensionToLanguage(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "html", "htm" -> "html"
        "css" -> "css"
        "js" -> "javascript"
        "ts" -> "typescript"
        "kt" -> "kotlin"
        "py" -> "python"
        "json" -> "json"
        "sql" -> "sql"
        "md" -> "markdown"
        else -> "text"
    }

    private fun sanitizeRelativePath(raw: String): String {
        val cleaned = raw.replace('\\', '/')
            .split('/')
            .filter { it.isNotBlank() && it != "." && it != ".." }
            .map { seg -> seg.replace(Regex("""[^A-Za-z0-9._\-]"""), "_") }
            .joinToString("/")
        return cleaned.ifBlank { "file.txt" }
    }

    private fun sanitizeFolderSegment(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""[^a-z0-9_\-]"""), "_")
            .trim('_')
            .take(36)
            .ifBlank { "ritav_project" }
    }

    private fun escapeHtml(input: String): String = input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
