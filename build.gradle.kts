// 根构建脚本：只声明插件版本，不 apply。
//
// AGP 8.9.1 / Kotlin 2.1.10：后者自带 compose 编译器插件
// （org.jetbrains.kotlin.plugin.compose 与 Kotlin 同版本号），
// 不再需要 composeOptions.kotlinCompilerExtensionVersion 那一套老写法。
plugins {
    id("com.android.application") version "8.9.1" apply false
    id("org.jetbrains.kotlin.android") version "2.1.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.10" apply false
}
