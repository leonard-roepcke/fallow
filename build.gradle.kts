plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

val detekt = configurations.create("detekt")


dependencies {
    detekt(libs.detekt.cli)
    detekt(libs.detekt.formatting)
}

fun registerDetekt(name: String, vararg extraArguments: String) =
    tasks.register<JavaExec>(name) {
        group = "verification"
        classpath = detekt
        mainClass.set("io.gitlab.arturbosch.detekt.cli.Main")
        args("--input", "app/src", "--config", "detekt.yml", "--build-upon-default-config", *extraArguments)
    }

registerDetekt("lintKotlin")
registerDetekt("formatKotlin", "--auto-correct")
