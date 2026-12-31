package io.github.dewfallapp.buildlogic.licenses

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * Compares licenses.json with the artifacts that the release build uses. See
 * docs/testing.md#the-license-checks.
 */
@CacheableTask
abstract class CheckReleaseLicensesTask : DefaultTask() {
    /** The artifacts that ship, as `group:artifact:version`. */
    @get:Input abstract val components: ListProperty<String>

    /** The artifacts' POMs. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val poms: ConfigurableFileCollection

    /** The path of each component's POM. The files themselves are [poms]. */
    @get:Internal abstract val pomPaths: MapProperty<String, String>

    /** licenses.json. */
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val list: RegularFileProperty

    /** The files in the folders that hold the license texts. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val texts: ConfigurableFileCollection

    /** Says what the check compared. Gradle needs an output to skip a check that has run. */
    @get:OutputFile abstract val report: RegularFileProperty

    /** Fails with one message for each difference. */
    @TaskAction
    fun check() {
        val paths = pomPaths.get()
        val shipped =
            components.get().map { name ->
                val pom = checkNotNull(paths[name]) { "Gradle found no POM for $name." }
                componentOf(name).copy(licenses = pomLicenses(File(pom)))
            }
        val listFile = list.get().asFile
        val entries = readLicenseList(listFile)
        val textNames = texts.files.map { it.name }.toSet() - listFile.name
        failOn(licenseProblems(entries, shipped, textNames))
        report.get().asFile.writeText("${entries.size} entries, ${shipped.size} artifacts\n")
    }
}

/**
 * Compares the `removed` marks in licenses.json with the finished release APK, and fails on a trace
 * of the four classes that may never ship. See docs/testing.md#the-license-checks.
 */
@CacheableTask
abstract class CheckReleaseApkLicensesTask : DefaultTask() {
    /** The folder with the release APK. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val apkFolder: DirectoryProperty

    /** R8's mapping file. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mapping: RegularFileProperty

    /** The jars and aars of the release build. */
    @get:Classpath abstract val artifacts: ConfigurableFileCollection

    /** The path of each component's jar or aar. The files themselves are [artifacts]. */
    @get:Internal abstract val artifactPaths: MapProperty<String, String>

    /** The components of core library desugaring, as `group:artifact:version`. */
    @get:Input abstract val desugaring: ListProperty<String>

    /** licenses.json. */
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val list: RegularFileProperty

    /** Says what the check found. */
    @get:OutputFile abstract val report: RegularFileProperty

    /** Fails with one message for each difference. */
    @TaskAction
    fun check() {
        val apkFile =
            apkFolder.get().asFile.walk().filter { it.extension == "apk" }.toList().single()
        val apk = readApk(apkFile, mapping.get().asFile)
        val desugared = desugaring.get().toSet()
        val contents =
            artifactPaths.get().map { (name, path) ->
                readArtifact(componentOf(name), File(path), name in desugared)
            }
        failOn(apkProblems(readLicenseList(list.get().asFile), contents, apk))
        report
            .get()
            .asFile
            .writeText(
                "${apk.classes.size} classes in the APK, ${apk.mapped.size} in the mapping\n",
            )
    }
}

/** The component that [name], a `group:artifact:version`, stands for. */
private fun componentOf(name: String): Component {
    val (group, artifact, version) = name.split(':')
    return Component(group, artifact, version)
}

private fun failOn(problems: List<String>) {
    if (problems.isNotEmpty()) {
        throw GradleException(
            "The open-source licenses don't match the release build. See " +
                "docs/testing.md#the-license-checks.\n\n" +
                problems.joinToString("\n\n") { "- $it" },
        )
    }
}
