package com.dishanhai.gt_shanhai.api.structure

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.extension
import kotlin.io.path.isRegularFile
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.relativeTo
import kotlin.system.measureNanoTime

object GTStructureTool {
    @JvmStatic
    fun main(args: Array<String>) {
        val mode = args[0]
        val root = Path.of(args[1])
        val inputs = sources(root)
        check(inputs.isNotEmpty()) { "No multiblock sources in $root" }
        when (mode) {
            "compile" -> compile(root, Path.of(args[2]), inputs, args[3], args.getOrNull(4))
            "validate" -> inputs.forEach { source(it) }
            "verify" -> {
                val output = Path.of(args[2])
                inputs.forEach { verify(it, target(root, output, it)) }
                println("GTBSS verified ${inputs.size} structures, including every metadata field and grid row")
            }
            "analyze", "benchmark", "nativeProbe" -> report(inputs.filter { it.extension == "json" }, mode, args.getOrNull(2))
            else -> error("Unknown GTBSS task $mode")
        }
    }

    private fun sources(root: Path): List<Path> = Files.walk(root.resolve("assets")).use { paths ->
        paths.filter { file ->
            val path = file.relativeTo(root)
            path.nameCount >= 4 && path.getName(2).toString() == "multiblock"
                && file.extension in setOf("json", "mb") && file.isRegularFile()
        }.sorted().toList()
    }

    private fun target(root: Path, output: Path, file: Path): Path = output.resolve(file.relativeTo(root))
        .resolveSibling(file.nameWithoutExtension + GTStructureBinary.EXTENSION)

    private fun compile(root: Path, output: Path, inputs: List<Path>, compilerKey: String, nativeCli: String?) {
        Files.createDirectories(output)
        val marker = output.resolve(".compiler")
        val sameCompiler = marker.isRegularFile() && Files.readString(marker) == compilerKey
        val destinations = inputs.map { target(root, output, it) }.toSet()
        check(destinations.size == inputs.size) { "Duplicate multiblock ID across .mb and .json sources" }
        Files.walk(output).use { paths ->
            paths.filter { it.isRegularFile() && it.fileName.toString().endsWith(GTStructureBinary.EXTENSION) }
                .filter { !sameCompiler || it !in destinations }
                .forEach { Files.delete(it) }
        }
        if (nativeCli != null) {
            val process = ProcessBuilder(nativeCli, "compile-all", root.toString(), output.toString())
                .inheritIO().start()
            check(process.waitFor() == 0) { "GTBSS Rust batch failed" }
            inputs.filter { it.extension == "json" }.forEach { verify(it, target(root, output, it)) }
        }
        val jvmInputs = if (nativeCli == null) inputs else inputs.filter { it.extension == "mb" }
        if (jvmInputs.isNotEmpty()) {
            val workers = Runtime.getRuntime().availableProcessors().coerceIn(1, minOf(jvmInputs.size, 4))
            val compiled = Executors.newFixedThreadPool(workers).use { executor ->
                executor.invokeAll(jvmInputs.map { input ->
                    Callable {
                        contextual(input) {
                            val file = target(root, output, input)
                            val source = read(input, GTStructureBinary.MAX_SOURCE_BYTES)
                            val fingerprint = GTStructureBinary.fingerprint(source)
                            if (sameCompiler && file.isRegularFile() && valid(file, fingerprint)) {
                                return@contextual 0
                            }
                            val parsed = parse(input, source)
                            val raw = GTStructureBinary.encode(parsed, fingerprint, GTStructureBinary.Compression.NONE)
                            val bytes = if (input.extension == "mb") {
                                val deflated = GTStructureBinary.encode(parsed, fingerprint, GTStructureBinary.Compression.DEFLATE)
                                minOf(raw, deflated, compareBy(::zipSize))
                            } else raw
                            checkEqual(parsed, GTStructureBinary.decode(bytes, fingerprint))
                            atomicWrite(file, bytes)
                            1
                        }
                    }
                }).sumOf { it.get() }
            }
            println("GTBSS JVM structures=${jvmInputs.size} compiled=$compiled workers=$workers")
        }
        Files.writeString(marker, compilerKey)
    }

    private fun verify(input: Path, binary: Path) = contextual(input) {
        val source = read(input, GTStructureBinary.MAX_SOURCE_BYTES)
        val result = GTStructureBinary.decode(read(binary, GTStructureBinary.MAX_BINARY_BYTES),
            GTStructureBinary.fingerprint(source))
        checkEqual(parse(input, source), result)
        if (input.extension == "mb") {
            val original = source.toString(Charsets.UTF_8).lineSequence().filter { it.isNotEmpty() }
                .map { it.split(',').toTypedArray() }.toList().toTypedArray()
            check(original.contentDeepEquals(GTStructureMb.layers(result))) { "MB rows or layer lengths changed" }
        }
    }

    private fun source(input: Path) = contextual(input) {
        parse(input, read(input, GTStructureBinary.MAX_SOURCE_BYTES))
    }

    private fun parse(input: Path, bytes: ByteArray): GTStructure =
        if (input.extension == "mb") GTStructureMb.parse(bytes) else GTStructureBinary.parse(bytes)

    private fun checkEqual(expected: GTStructure, actual: GTStructure) {
        check(expected.metadata() == actual.metadata()) { "metadata mismatch" }
        check(expected.depth() == actual.depth() && expected.height() == actual.height()) { "grid dimensions" }
        for (z in 0 until expected.depth()) for (y in 0 until expected.height()) {
            check(expected.row(z, y) == actual.row(z, y)) { "grid differs at z=$z, y=$y" }
        }
    }

    private fun valid(file: Path, fingerprint: ByteArray): Boolean = try {
        GTStructureBinary.decode(read(file, GTStructureBinary.MAX_BINARY_BYTES), fingerprint)
        true
    } catch (_: IOException) {
        false
    }

    private fun read(file: Path, max: Int): ByteArray = Files.newInputStream(file).use { GTStructureCache.read(it, max) }

    private fun atomicWrite(file: Path, bytes: ByteArray) {
        Files.createDirectories(file.parent)
        val temporary = Files.createTempFile(file.parent, "gtbss-", ".tmp")
        try {
            Files.write(temporary, bytes)
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun <T> contextual(input: Path, task: () -> T): T = try {
        task()
    } catch (error: Exception) {
        throw IOException("$input: ${error.message}", error)
    }

    private fun report(inputs: List<Path>, mode: String, cli: String?) {
        for (input in inputs) contextual(input) {
            val json = read(input, GTStructureBinary.MAX_SOURCE_BYTES)
            val fingerprint = GTStructureBinary.fingerprint(json)
            val parsed = GTStructureBinary.parse(json)
            val raw = GTStructureBinary.encode(parsed, fingerprint, GTStructureBinary.Compression.NONE)
            val compressed = GTStructureBinary.encode(parsed, fingerprint, GTStructureBinary.Compression.DEFLATE)
            val minified = ByteArrayOutputStream().apply {
                val meta = parsed.metadata().toString()
                write(meta.dropLast(1).toByteArray(Charsets.UTF_8))
                write(",\"aisles\":[".toByteArray())
                val gson = com.google.gson.Gson()
                for (z in 0 until parsed.depth()) {
                    if (z > 0) write(','.code)
                    write(gson.toJson(parsed.aisle(z)).toByteArray(Charsets.UTF_8))
                }
                write("]}".toByteArray())
            }.toByteArray()
            println("${input.fileName} positions=${parsed.positions()} JSON=${json.size}/${zipSize(json)} " +
                "minified=${minified.size}/${zipSize(minified)} BIN=${raw.size}/${zipSize(raw)} " +
                "DeflateBIN=${compressed.size}/${zipSize(compressed)} (bytes/ZIP payload)")
            if (mode == "benchmark") {
                val parse = benchmark { GTStructureBinary.parse(json) }
                val compile = benchmark { GTStructureBinary.compile(json) }
                val decode = benchmark { GTStructureBinary.decode(raw, fingerprint) }
                val auto = benchmark { GTStructureBinary.decode(compressed, fingerprint) }
                println("  JVM parse=$parse compile=$compile decode=$decode decode_deflate=$auto")
            } else if (mode == "nativeProbe") {
                val nativeCache = Path.of(System.getProperty("java.io.tmpdir"))
                val native = checkNotNull(GTStructureNative.tryCompile(json, nativeCache)) { "JNI backend unavailable" }
                checkEqual(parsed, GTStructureBinary.decode(native, fingerprint))
                check(native.contentEquals(GTStructureNative.tryCompile(json, nativeCache))) { "non-deterministic JNI output" }
                val binary = Files.createTempFile("gtbss-cli-", GTStructureBinary.EXTENSION)
                try {
                    val command = ProcessBuilder(checkNotNull(cli), "compile", input.toString(), binary.toString())
                        .inheritIO().start()
                    check(command.waitFor() == 0 && native.contentEquals(Files.readAllBytes(binary))) {
                        "Rust CLI and JNI output differ"
                    }
                } finally {
                    Files.deleteIfExists(binary)
                }
                val time = benchmark { GTStructureNative.tryCompile(json, nativeCache) }
                println("  JNI BIN=${native.size} verify_and_compile=$time ${GTStructureNative.statistics()}")
            }
        }
    }

    private fun benchmark(operation: () -> Any?): String {
        repeat(5) { operation() }
        val nanos = LongArray(15) { measureNanoTime { operation() } }.sorted()
        return "%.3f ms median".format(java.util.Locale.ROOT, nanos[nanos.size / 2] / 1e6)
    }

    private fun zipSize(bytes: ByteArray): Long {
        val entry = ZipEntry("resource")
        ZipOutputStream(ByteArrayOutputStream()).use { zip ->
            zip.putNextEntry(entry)
            zip.write(bytes)
            zip.closeEntry()
        }
        return entry.compressedSize
    }
}
