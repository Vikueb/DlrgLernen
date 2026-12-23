import com.android.build.api.variant.ApplicationAndroidComponentsExtension
import org.gradle.api.DefaultTask
import org.gradle.api.Project
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.register

/** The asset name of the privacy notice; the app reads it under this name. */
private const val ASSET = "datenschutz.md"

/**
 * Bundles `docs/datenschutz.md` as the asset [ASSET] of every variant, generated on each build: the notice in the app
 * and the one in the repository (the public privacy URL) are the same file, so they cannot drift apart.
 */
internal fun Project.bundlePrivacyNotice() {
    val copy =
        tasks.register<CopyPrivacyNoticeTask>("copyPrivacyNotice") {
            source.set(rootProject.layout.projectDirectory.file("docs/$ASSET"))
            output.set(layout.buildDirectory.dir("generated/privacyNotice"))
        }
    extensions.getByType<ApplicationAndroidComponentsExtension>().onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copy, CopyPrivacyNoticeTask::output)
    }
}

/** Copies [source] as the only file of [output]. */
abstract class CopyPrivacyNoticeTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val source: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun copy() {
        val directory = output.get().asFile
        directory.deleteRecursively()
        directory.mkdirs()
        source.get().asFile.copyTo(directory.resolve(ASSET))
    }
}
