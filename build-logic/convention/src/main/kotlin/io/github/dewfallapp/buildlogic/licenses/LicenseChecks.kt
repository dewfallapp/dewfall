package io.github.dewfallapp.buildlogic.licenses

import com.android.build.api.artifact.SingleArtifact
import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedArtifactResult
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.assign
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register
import org.gradle.language.base.plugins.LifecycleBasePlugin

/** AGP's configuration of core library desugaring's own artifacts. */
private const val DESUGARING = "coreLibraryDesugaring"

/** The assets folders with the license texts. The APK merges them into one. */
private val textFolderPaths =
    listOf("core/data/src/main/assets/licenses", "core/designsystem/src/main/assets/licenses")

/**
 * Adds the two checks that keep licenses.json right: checkReleaseLicenses, which `lint` runs, and
 * checkReleaseApkLicenses, which builds the release APK and reads it. See
 * docs/testing.md#the-license-checks.
 */
internal fun Project.addLicenseChecks() {
    val root = isolated.rootProject.projectDirectory
    val listFile = root.file(LIST_FILE)
    // A copy, because AGP's own configuration only collects the dependencies.
    val desugaring =
        configurations.resolvable("releaseLicensesDesugaring") {
            extendsFrom(configurations.getByName(DESUGARING))
        }

    extensions.getByType<ApplicationAndroidComponentsExtension>().apply {
        onVariants(selector().withBuildType("release")) { variant ->
            val shipped = listOf(variant.runtimeConfiguration, desugaring.get())
            val names = componentNames(shipped)
            val poms = pomsOf(names)

            val checkList =
                tasks.register<CheckReleaseLicensesTask>("checkReleaseLicenses") {
                    group = LifecycleBasePlugin.VERIFICATION_GROUP
                    description = "Checks that licenses.json covers what the release build uses."
                    components = names
                    this.poms.from(poms.incoming.artifacts.artifactFiles)
                    pomPaths = pathsOf(poms.incoming.artifacts.resolvedArtifacts)
                    list = listFile
                    textFolders.from(textFolderPaths.map { root.dir(it) })
                    report = layout.buildDirectory.file("reports/licenses/list.txt")
                }
            tasks.named { it == "lint" }.configureEach { dependsOn(checkList) }

            val libraries = shipped.map { it.externalArtifacts() }
            tasks.register<CheckReleaseApkLicensesTask>("checkReleaseApkLicenses") {
                group = LifecycleBasePlugin.VERIFICATION_GROUP
                description = "Checks licenses.json's removed marks against the release APK."
                apkFolder = variant.artifacts.get(SingleArtifact.APK)
                mapping = variant.artifacts.get(SingleArtifact.OBFUSCATION_MAPPING_FILE)
                for (library in libraries) {
                    artifacts.from(library.artifactFiles)
                    artifactPaths.putAll(pathsOf(library.resolvedArtifacts))
                }
                this.desugaring = componentNames(listOf(desugaring.get()))
                list = listFile
                report = layout.buildDirectory.file("reports/licenses/apk.txt")
            }
        }
    }
}

/** Every external component that [configurations] resolve to, as `group:artifact:version`. */
private fun Project.componentNames(configurations: List<Configuration>): Provider<List<String>> {
    val roots = objects.listProperty(ResolvedComponentResult::class.java)
    for (configuration in configurations) {
        roots.add(configuration.incoming.resolutionResult.rootComponent)
    }
    return roots.map { components -> components.flatMap(::externalNames).distinct().sorted() }
}

private fun externalNames(root: ResolvedComponentResult): List<String> {
    val seen = mutableSetOf(root)
    val waiting = ArrayDeque(seen)
    while (waiting.isNotEmpty()) {
        waiting
            .removeFirst()
            .dependencies
            .filterIsInstance<ResolvedDependencyResult>()
            .map { it.selected }
            .filter { seen.add(it) }
            .forEach { waiting.add(it) }
    }
    return seen.mapNotNull { (it.id as? ModuleComponentIdentifier)?.name }
}

/** A configuration of its own with the POM of each of [names], and nothing that they need. */
private fun Project.pomsOf(names: Provider<List<String>>): Configuration {
    val poms = configurations.detachedConfiguration()
    poms.isTransitive = false
    poms.dependencies.addAllLater(
        names.map { all -> all.map { dependencies.create("$it@pom") } },
    )
    return poms
}

/** The jars and aars themselves, without Dewfall's own modules. */
private fun Configuration.externalArtifacts() =
    incoming.artifactView { componentFilter { it is ModuleComponentIdentifier } }.artifacts

private fun pathsOf(
    artifacts: Provider<Set<ResolvedArtifactResult>>,
): Provider<Map<String, String>> = artifacts.map { results ->
    results.associate { result ->
        (result.id.componentIdentifier as ModuleComponentIdentifier).name to result.file.path
    }
}

private val ModuleComponentIdentifier.name: String
    get() = "$group:$module:$version"
