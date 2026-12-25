import com.xuncorp.spw.workshop.gradle.PluginPermission

plugins {
    `java-library`
    kotlin("jvm") version "2.4.20"
    kotlin("plugin.compose") version "2.4.20"
    id("com.xuncorp.spw.workshop") version "0.1.0-dev22"
}

group = "io.saltpv"
version = "1.1.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

dependencies {
    // Kotlin 标准库与 SPW Workshop API 由宿主提供，compileOnly 避免重复打包
    compileOnly(kotlin("stdlib"))
    compileOnly("com.github.Moriafly:spw-workshop-api:0.1.0-dev22")

    // Compose / Skiko 仅用于编译期，运行时由 Salt 提供
    compileOnly("org.jetbrains.compose.foundation:foundation-desktop:1.10.3")
    compileOnly("androidx.compose.runtime:runtime-desktop:1.10.5")

    // Salt 宿主类路径（com.moriafly.salt.* / com.xuncorp.voxzen.* 等），通过 -PsaltHostPackage=... 传入
    providers.gradleProperty("saltHostPackage").orNull?.let {
        compileOnly(files(it))
    }
}

sourceSets {
    main {
        kotlin.srcDir("src/main/kotlin")
        java.srcDir("src/main/java")
        resources.srcDir("src/main/resources")
    }
}

spmod {
    PluginClass = "io.saltpv.PvPlugin"
    PluginId = "saltpv"
    PluginVersion = "1.1.0"
    PluginProvider = "Mirabilis"
    PluginName = "SALT PV"
    PluginDescription = "在歌曲详情页播放 PV，支持自选视频、B站、网易云和 YouTube"
    PluginHasConfig = true
    PluginPermissions = listOf(PluginPermission.CLASS_TRANSFORM, PluginPermission.LIBRARY_READ)
    PluginOpenSourceUrl = "https://github.com/C3Mira/SPW-Salt-PV"
}
