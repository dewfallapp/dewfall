package io.github.dewfallapp

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith

/** `:core:download`'s DownloadWorker, which is internal there. */
private const val DOWNLOAD_WORKER = "io.github.dewfallapp.core.download.DownloadWorker"

/** `:core:download`'s OvernightWorker, which is internal there. */
private const val OVERNIGHT_WORKER = "io.github.dewfallapp.core.download.OvernightWorker"

/**
 * DownloadWorkerFactory from the app's Hilt graph, the factory that WorkManager's configuration
 * gets, makes both of the app's workers, with everything they need from Hilt. Neither has the
 * constructor that WorkManager's default factory calls, so a factory that made neither would make
 * TestListenableWorkerBuilder fail. The emulator tests run DownloadWorker on Android 10 to 13, but
 * no test runs OvernightWorker through the factory. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class WorkerFactoryTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @BeforeTest
    fun inject() {
        hilt.inject()
    }

    /** Builds the worker of class [name] as WorkManager would, with the app's factory. */
    private fun worker(name: String): ListenableWorker {
        val factory =
            EntryPointAccessors.fromApplication(
                    context.applicationContext as Application,
                    WorkerFactoryEntryPoint::class.java,
                )
                .workerFactory()
        val workerClass = Class.forName(name).asSubclass(ListenableWorker::class.java)
        return TestListenableWorkerBuilder.from(context, workerClass)
            .setWorkerFactory(factory)
            .build()
    }

    @Test
    fun theFactoryMakesTheDownloadWorker() {
        assertEquals(DOWNLOAD_WORKER, worker(DOWNLOAD_WORKER).javaClass.name)
    }

    @Test
    fun theFactoryMakesTheOvernightWorker() {
        assertEquals(OVERNIGHT_WORKER, worker(OVERNIGHT_WORKER).javaClass.name)
    }
}
