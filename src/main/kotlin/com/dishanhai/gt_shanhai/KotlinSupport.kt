package com.dishanhai.gt_shanhai

/**
 * Kotlin 运行时接入标记。
 *
 * 编译使用 libs/kotlinforforge-4.12.0-all.jar，客户端和服务端将其独立安装到 mods。
 */
object KotlinSupport {
    const val STDLIB_VERSION: String = "2.2.21"

    @JvmStatic
    fun isAvailable(): Boolean = true
}
