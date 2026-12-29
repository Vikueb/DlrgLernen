plugins {
    `kotlin-dsl`
}

dependencies {
    compileOnly(libs.android.gradle.plugin)
    compileOnly(libs.kotlin.gradle.plugin)
    compileOnly(libs.compose.compiler.gradle.plugin)
    compileOnly(libs.ksp.gradle.plugin)
    compileOnly(libs.hilt.gradle.plugin)
    compileOnly(libs.kover.gradle.plugin)
    testImplementation(libs.junit)
    testImplementation(libs.truth)
}

gradlePlugin {
    plugins {
        fun conventionPlugin(id: String, implementationClass: String) =
            register(id) {
                this.id = id
                this.implementationClass = implementationClass
            }
        conventionPlugin("dlrg.android.application", "AndroidApplicationConventionPlugin")
        conventionPlugin("dlrg.android.library", "AndroidLibraryConventionPlugin")
        conventionPlugin("dlrg.jvm.library", "JvmLibraryConventionPlugin")
        conventionPlugin("dlrg.compose", "ComposeConventionPlugin")
        conventionPlugin("dlrg.hilt", "HiltConventionPlugin")
        conventionPlugin("dlrg.skill", "SkillConventionPlugin")
    }
}
