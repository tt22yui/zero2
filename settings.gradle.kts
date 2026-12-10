// zero2 · Android TV 启动器（Kotlin + Compose）
//
// 单 module 工程：第一版只落地原型里的 V1「带」（横向单排）。
// 依赖只到 Compose + androidx.core + appcompat 之外的极小集合，不引 leanback
// （TV 的焦点语言由我们自己用 FocusRequester + onKeyEvent 写死，与原型一致）。

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "zero2"

include(":app")
