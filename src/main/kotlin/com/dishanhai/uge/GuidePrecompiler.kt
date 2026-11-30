package com.dishanhai.uge

import java.nio.file.Files
import java.nio.file.Path

/** Offline entry point for a source resource pack. Outputs UGB alongside the resources supplied by the pack. */
object GuidePrecompiler {
    @JvmStatic fun main(args: Array<String>) {
        require(args.size >= 3) { "Usage: GuidePrecompiler <assets folder> <output assets folder> <locale> [document IDs...]" }
        val root = Path.of(args[0]).toRealPath()
        val output = Path.of(args[1]).toAbsolutePath().normalize()
        require(!output.startsWith(root)) { "Choose an output directory outside the source assets" }
        val locale = args[2]
        require(Regex("[a-z]{2,3}_[a-z0-9]{2,8}").matches(locale)) { "Invalid guide locale" }
        val resources = Files.walk(root).use { paths ->
            paths.filter { Files.isRegularFile(it) }.map { path ->
                val relative = root.relativize(path)
                if (relative.nameCount < 3 || relative.getName(1).toString() != "guide") return@map null
                if (path.fileName.toString().substringAfterLast('.') !in GuideResourceResolver.documentExtensions
                    && path.fileName.toString().substringAfterLast('.') !in GuideResourceResolver.vectorExtensions) return@map null
                val id = GuideId(relative.getName(0).toString(), relative.subpath(1, relative.nameCount).joinToString("/"))
                GuideResource(id, "precompile", Files.newInputStream(path).use { it.readNBytes(GuideResource.MAX_BYTES + 1) })
            }.toList().filterNotNull()
        }
        val build = GuideWorkspace(GuideCompiler(GuideComponents.standard())).reload(resources, locale)
        val requested = if (args.size == 3) build.library.documents.values.asSequence()
            .filter { it.origin?.resource?.path?.startsWith("guide/documents/$locale/") == true }
            .map(GuideDocument::id).toSortedSet()
        else args.drop(3).map(GuideId::parse).toSortedSet()
        require(requested.isNotEmpty()) { "No guide documents found for $locale" }
        val pack = requested.associateWith { id ->
            val document = requireNotNull(build.library.documents[id]) { "Could not compile $id" }
            val resource = requireNotNull(document.origin).resource
            require(resource.path.startsWith("guide/documents/$locale/")) { "$id fell back to a different locale" }
            val diagnostics = document.diagnostics + build.library.linkDiagnostics.filter { it.origin?.resource == resource }
            require(diagnostics.isEmpty()) {
                diagnostics.joinToString("\n") { "${it.origin?.resource}:${it.line}:${it.column} ${it.message}" }
            }
            java.io.ByteArrayOutputStream().also { GuideBinary.write(document, it) }.toByteArray()
        }
        for ((id, bytes) in pack) {
            val destination = output.resolve(id.namespace).resolve("guide/documents/$locale/${id.path}.ugb")
            Files.createDirectories(destination.parent)
            Files.write(destination, bytes)
            println(destination)
        }
    }
}
