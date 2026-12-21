// 纯 Kotlin 模块：放需要 @Serializable 的类型。
// :app 里不能出现 @Serializable（KSP 2.3.16 + Room 2.8.5 会报 MissingType），所以序列化插件只应用在这里，:app 只用运行库。
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// 和 :app 的编译目标一致（:app 编出来是 class 版本 55，也就是 Java 11）
java {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
}
kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11
    }
}

dependencies {
    api(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
}
