package io.github.dewfallapp.buildlogic.licenses

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

private const val APP = "io/github/dewfallapp/MainActivity"
private const val CLASS = "org/example/Thing"

private val ENTRY = LicenseEntry("example", "Apache-2.0", listOf("a.txt"), listOf("org.example.*"))
private val REMOVED = ENTRY.copy(removed = true)
private val ARTIFACT =
    ArtifactContents(
        Component("org.example", "library", "1.0"),
        classes = setOf(CLASS, "org/example/Other"),
        files = mapOf("assets/data.bin" to 7L),
    )
private val EMPTY_APK = ApkContents(setOf(APP), setOf(APP), emptyMap())

private val FOUR = listOf("GuardedBy", "Immutable", "NotThreadSafe", "ThreadSafe")

private val JSR305 =
    LicenseEntry(
        "jsr305",
        "Apache-2.0",
        listOf("a.txt"),
        listOf("com.google.code.findbugs:jsr305"),
        removed = true,
    )
private val JSR305_ARTIFACT =
    ArtifactContents(
        Component("com.google.code.findbugs", "jsr305", "3.0.2"),
        FOUR.map { "javax/annotation/concurrent/$it" }.toSet() + "javax/annotation/Nullable",
        emptyMap(),
    )

class ApkRulesTest {
    private fun problems(entry: LicenseEntry, apk: ApkContents) =
        apkProblems(listOf(entry), listOf(ARTIFACT), apk)

    @Test
    fun `a listed project passes with a class, inlined code or a file in the APK`() {
        val traces =
            listOf(
                EMPTY_APK.copy(classes = setOf(APP, CLASS)),
                EMPTY_APK.copy(mapped = setOf(APP, CLASS)),
                EMPTY_APK.copy(files = mapOf("assets/data.bin" to 7L)),
            )

        for (apk in traces) {
            assertEquals(emptyList(), problems(ENTRY, apk))
        }
    }

    @Test
    fun `a listed project that is gone fails and names the mark to add`() {
        val problem = problems(ENTRY, EMPTY_APK).single()

        assertContains(problem, "holds nothing of the entry \"example\" in $LIST_FILE")
        assertContains(problem, "Add \"removed\": true to that entry")
    }

    @Test
    fun `a removed project that is gone passes`() {
        assertEquals(emptyList(), problems(REMOVED, EMPTY_APK))
    }

    @Test
    fun `a removed project that is back fails and names the trace and the mark to remove`() {
        val traces =
            mapOf(
                "the class $CLASS" to EMPTY_APK.copy(classes = setOf(APP, CLASS)),
                "code of the class $CLASS" to EMPTY_APK.copy(mapped = setOf(APP, CLASS)),
                "the file assets/data.bin" to
                    EMPTY_APK.copy(files = mapOf("assets/data.bin" to 7L)),
            )

        for ((trace, apk) in traces) {
            val problem = problems(REMOVED, apk).single()
            assertContains(problem, "The entry \"example\" in $LIST_FILE says \"removed\"")
            assertContains(problem, "$trace from org.example:library")
            assertContains(problem, "Remove \"removed\" from that entry")
        }
    }

    @Test
    fun `another file with the same name isn't a trace`() {
        val apk = EMPTY_APK.copy(files = mapOf("assets/data.bin" to 8L))

        assertEquals(emptyList(), problems(REMOVED, apk))
    }

    @Test
    fun `an entry without artifacts has nothing to look for`() {
        val font = LicenseEntry("manrope", "OFL-1.1", listOf("OFL.txt"))

        assertEquals(emptyList(), apkProblems(listOf(font), emptyList(), EMPTY_APK))
    }

    @Test
    fun `data inside an artifact is looked for as its file`() {
        val data =
            LicenseEntry("data", "MPL-2.0", listOf("m.txt"), inside = Inside("a:b", "assets/list"))
        val held = EMPTY_APK.copy(files = mapOf("assets/list" to 1L))

        assertEquals(emptyList(), apkProblems(listOf(data), emptyList(), held))
        val gone = apkProblems(listOf(data), emptyList(), EMPTY_APK).single()
        assertContains(gone, "doesn't hold assets/list, which the entry \"data\"")
        val marked = data.copy(removed = true)
        assertEquals(emptyList(), apkProblems(listOf(marked), emptyList(), EMPTY_APK))
        val back = apkProblems(listOf(marked), emptyList(), held).single()
        assertContains(back, "Remove \"removed\" from that entry")
    }

    @Test
    fun `each of the four annotations always fails, as a class and as inlined code`() {
        for (annotation in FOUR) {
            val name = "javax/annotation/concurrent/$annotation"
            val traces =
                listOf(
                    EMPTY_APK.copy(classes = setOf(APP, name)),
                    EMPTY_APK.copy(mapped = setOf(APP, name)),
                )
            for (apk in traces) {
                // Without the mark, the list itself has nothing against jsr305.
                val listed = JSR305.copy(removed = false)
                val problem = apkProblems(listOf(listed), listOf(JSR305_ARTIFACT), apk).single()
                assertContains(problem, "STOP.")
                assertContains(problem, "javax.annotation.concurrent.$annotation")
                assertContains(problem, "ask the maintainer")

                val marked = apkProblems(listOf(JSR305), listOf(JSR305_ARTIFACT), apk)
                assertContains(marked.single(), "ask the maintainer")

                // Nor without an entry or the artifact.
                val without = apkProblems(emptyList(), emptyList(), apk).single()
                assertContains(without, "ask the maintainer")
            }
        }
    }

    @Test
    fun `another part of jsr305 fails through its mark`() {
        val apk = EMPTY_APK.copy(classes = setOf(APP, "javax/annotation/Nullable"))

        val problem = apkProblems(listOf(JSR305), listOf(JSR305_ARTIFACT), apk).single()

        assertContains(problem, "The entry \"jsr305\"")
        assertContains(problem, "javax/annotation/Nullable")
    }

    @Test
    fun `an APK or a mapping file without the app's own class can't pass`() {
        for (apk in
            listOf(EMPTY_APK.copy(classes = emptySet()), EMPTY_APK.copy(mapped = emptySet()))) {
            assertContains(problems(REMOVED, apk).single(), "found no $APP")
        }
    }
}
