package com.dishanhai.gt_shanhai.client.guide

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.common.machine.starlifter.ArchiveEngineeringSvg
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog
import com.dishanhai.uge.*
import com.dishanhai.sh_better_ui.client.visual.DynamicSvg
import net.minecraft.client.Minecraft
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import org.snakeyaml.engine.v2.exceptions.YamlEngineException
import java.io.IOException
import java.io.DataInputStream
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object GuideResources : SimplePreparableReloadListener<GuideBuild>() {
    private val extensions = ConcurrentHashMap(GuideComponents.standard())
    @Volatile var latestBuild: GuideBuild? = null
        private set
    val library get() = latestBuild?.library ?: GuideLibrary.EMPTY
    private var workspace = GuideWorkspace(compiler())
    private var componentSnapshot = extensions.toMap()
    private val providers = ConcurrentHashMap<GuideId, GuideResourceProvider>()
    private data class Vector(val hash: String, val scene: DynamicSvg?)
    private val vectors = mutableMapOf<GuideId, Vector>()
    private val previousVersions = linkedMapOf<GuideId, GuideDocument>()
    private data class PreparedAssets(val build: GuideBuild, val sizes: Map<GuideId, Pair<Int, Int>>,
                                      val archives: List<EngineeringCatalog.Archive>)
    @Volatile private var pendingAssets: PreparedAssets? = null
    private var imageSizes = emptyMap<GuideId, Pair<Int, Int>>()

    internal fun previousVersion(document: GuideId) = previousVersions[document]

    private fun texture(node: GuideNode, document: GuideDocument): GuideId? {
        val source = node.origin?.resource ?: document.origin?.resource ?: return null
        val direct = runCatching { GuideId.parse(node.target) }.getOrNull()?.takeIf { it.path.startsWith("textures/") }
        val target = direct ?: runCatching { GuideResourceResolver.parse(node.target, ResolveContext(document.id, source)) }
            .getOrNull()?.id ?: return null
        return target.takeIf { it.path.startsWith("textures/") && it.path.endsWith(".png") }
    }

    internal fun image(node: GuideNode, document: GuideDocument): GuideRichContent.Image? {
        val id = texture(node, document) ?: return null
        val (width, height) = imageSizes[id] ?: return null
        val fit = minOf(1.0, 176.0 / width, 116.0 / height)
        return GuideRichContent.Image(id, (width * fit).toInt().coerceAtLeast(1), (height * fit).toInt().coerceAtLeast(1))
    }

    private fun collectImages(build: GuideBuild, resources: ResourceManager): Map<GuideId, Pair<Int, Int>> {
        val textures = linkedSetOf<GuideId>()
        fun visit(node: GuideNode, doc: GuideDocument) {
            if (node.kind == GuideKind.IMAGE) texture(node, doc)?.let(textures::add)
            node.children.forEach { visit(it, doc) }
        }
        for (doc in build.library.documents.values) if (doc.publiclyReadable) doc.body.forEach { visit(it, doc) }
        return textures.mapNotNull { id ->
            val resource = resources.getResource(ResourceLocation(id.namespace, id.path)).orElse(null) ?: return@mapNotNull null
            try {
                DataInputStream(resource.open()).use { input ->
                    if (input.readLong() != 0x89504e470d0a1a0aUL.toLong() ||
                        input.readInt() != 13 || input.readInt() != 0x49484452) return@use null
                    val width = input.readInt()
                    val height = input.readInt()
                    if (width in 1..8192 && height in 1..8192) id to (width to height) else null
                }
            } catch (error: IOException) {
                GTDishanhaiMod.LOGGER.warn("Could not read guide image {}", id, error)
                null
            }
        }.toMap()
    }

    /** Native paths are realized lazily on the render thread and shared by document and fullscreen views. */
    internal fun vector(id: GuideId): DynamicSvg? {
        val file = latestBuild?.resources?.get(id) ?: return null
        return vectors.getOrPut(id) {
            val scene = try {
                DynamicSvg.compile(file.open(), id.path.endsWith(".svgz")).also {
                    if (it.diagnostics().isNotEmpty()) GTDishanhaiMod.LOGGER.warn("Guide SVG {}: {}", id, it.diagnostics())
                }
            } catch (error: Exception) {
                GTDishanhaiMod.LOGGER.warn("Could not compile guide SVG {}", id, error)
                null
            } catch (error: LinkageError) {
                GTDishanhaiMod.LOGGER.warn("Vector backend unavailable for guide SVG {}", id, error)
                null
            }
            Vector(file.hash, scene)
        }.scene
    }

    /** Register during client setup, before the first resource reload. */
    @JvmStatic fun registerComponent(id: GuideId, component: GuideComponent) {
        require(extensions.putIfAbsent(id, component.copy(parameters = component.parameters.toMap())) == null) {
            "Guide component already registered: $id"
        }
    }

    internal fun compiler() = GuideCompiler(extensions.toMap())

    /** Providers are registered during client setup and called on the reload preparation thread. */
    @JvmStatic fun registerResourceProvider(id: GuideId, provider: GuideResourceProvider) {
        require(providers.putIfAbsent(id, provider) == null) { "Guide resource provider already registered: $id" }
    }

    @Synchronized
    override fun prepare(resources: ResourceManager, profiler: ProfilerFiller): GuideBuild {
        val language = Minecraft.getInstance().languageManager.selected.lowercase(Locale.ROOT)
        val newComponents = extensions.toMap()
        if (newComponents != componentSnapshot) {
            workspace = GuideWorkspace(GuideCompiler(newComponents))
            componentSnapshot = newComponents
        }
        val files = mutableMapOf<GuideId, GuideResource>()
        for ((provider, source) in providers.toSortedMap()) {
            for (resource in source.resources(language)) {
                require(resource.id.path.startsWith("guide/")) { "Guide provider $provider supplied a resource outside guide/" }
                files[resource.id] = resource
            }
        }
        val overrides = mutableMapOf<GuideId, List<String>>()
        for ((location, stack) in resources.listResourceStacks("guide") {
            it.path.substringAfterLast('.') in GuideResourceResolver.documentExtensions + GuideResourceResolver.vectorExtensions
        }) {
            val resource = stack.lastOrNull() ?: continue
            try {
                val id = GuideId(location.namespace, location.path)
                val bytes = resource.open().use { it.readNBytes(GuideResource.MAX_BYTES + 1) }
                files[id] = GuideResource(id, resource.sourcePackId(), bytes)
                overrides[id] = stack.map { it.sourcePackId() }
            } catch (error: IOException) {
                GTDishanhaiMod.LOGGER.warn("Could not load guide {}", location, error)
            } catch (error: IllegalArgumentException) {
                GTDishanhaiMod.LOGGER.warn("Invalid guide {}", location, error)
            }
        }
        val themes = buildMap {
            val root = "guide/text_themes"
            for ((location, resource) in resources.listResources(root) { it.path.endsWith(".yaml") }) {
                try {
                    val bytes = resource.open().use { it.readNBytes(65_537) }
                    require(bytes.size <= 65_536) { "Rich text theme is too large" }
                    val id = GuideId(location.namespace, location.path.removePrefix("$root/").removeSuffix(".yaml"))
                    put(id, GuideCompiler.compileTheme(bytes.toString(Charsets.UTF_8)))
                } catch (error: IOException) {
                    GTDishanhaiMod.LOGGER.warn("Could not read rich text theme {}", location, error)
                } catch (error: IllegalArgumentException) {
                    GTDishanhaiMod.LOGGER.warn("Invalid rich text theme {}", location, error)
                } catch (error: YamlEngineException) {
                    GTDishanhaiMod.LOGGER.warn("Invalid rich text theme YAML {}", location, error)
                }
            }
        }
        val build = workspace.reload(files.values, language, listOf(language.substringBefore('_') + "_us"), themes)
            .copy(overrides = overrides.toMap())
        val archives = resources.listResources("engineering/archives") { it.path.endsWith(".json") }
            .toSortedMap().mapNotNull { (id, resource) ->
                try {
                    val archive = resource.openAsReader().use(EngineeringCatalog::readExtension)
                    require(build.library.documents[GuideId.parse(archive.document)]?.publiclyReadable == true)
                    require(GuideId.parse(archive.vector) in build.resources)
                    archive
                } catch (error: Exception) {
                    GTDishanhaiMod.LOGGER.warn("Ignored invalid engineering archive {}", id, error)
                    null
                }
            }
        pendingAssets = PreparedAssets(build, collectImages(build, resources), archives)
        for (diagnostic in build.diagnostics) {
            val origin = diagnostic.origin
            val error = diagnostic.resolution
            GTDishanhaiMod.LOGGER.warn("Guide {}:{}:{}{} in {} [{}] {} | {} -> {} via {} {}",
                origin?.resource, diagnostic.line, diagnostic.column, origin?.pointer.orEmpty(),
                origin?.provider, error?.code ?: "validation", diagnostic.message,
                error?.expression, error?.normalized, error?.trace, error?.suggestedFix.orEmpty())
        }
        return build
    }

    override fun apply(prepared: GuideBuild, resources: ResourceManager, profiler: ProfilerFiller) {
        KnowledgeTypography.reload(resources)
        ArchiveEngineeringSvg.resetBackendFailure()
        vectors.entries.removeIf { (id, vector) ->
            (prepared.resources[id]?.hash != vector.hash).also { changed -> if (changed) vector.scene?.close() }
        }
        val old = latestBuild?.library?.documents.orEmpty()
        val next = prepared.library.documents
        previousVersions.entries.removeIf { (id, version) ->
            next[id]?.takeIf(GuideDocument::publiclyReadable)?.origin?.resource != version.origin?.resource
        }
        for (id in prepared.rebuilt) {
            val before = old[id] ?: continue
            val after = next[id] ?: continue
            if (!before.publiclyReadable || !after.publiclyReadable || before.origin?.resource != after.origin?.resource ||
                before === after) continue
            previousVersions.remove(id)
            previousVersions[id] = before
        }
        while (previousVersions.size > 24) previousVersions.remove(previousVersions.keys.first())
        pendingAssets?.takeIf { it.build === prepared }?.let {
            imageSizes = it.sizes
            EngineeringCatalog.publishExtensions(it.archives) { archive ->
                GTDishanhaiMod.LOGGER.warn("Ignored engineering identity conflict for {}", archive.id)
            }
            pendingAssets = null
        }
        latestBuild = prepared
    }
}
