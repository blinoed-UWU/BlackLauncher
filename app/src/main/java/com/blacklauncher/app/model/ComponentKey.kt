package com.blacklauncher.app.model

import android.content.ComponentName

data class ComponentKey(
    val packageName: String,
    val className: String,
    val userSerial: Long = 0L
) {
    fun flatten(): String = "$packageName/$className#$userSerial"

    fun componentShortKey(): String = "$packageName/$className"

    fun toComponentName(): ComponentName = ComponentName(packageName, className)

    companion object {
        fun parse(raw: String): ComponentKey? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null
            val hashIndex = trimmed.lastIndexOf('#')
            val (compPart, userSerial) = if (hashIndex > 0) {
                val serial = trimmed.substring(hashIndex + 1).toLongOrNull() ?: return null
                trimmed.substring(0, hashIndex) to serial
            } else {
                trimmed to 0L
            }
            val slashIndex = compPart.indexOf('/')
            if (slashIndex <= 0 || slashIndex == compPart.length - 1) return null
            val pkg = compPart.substring(0, slashIndex)
            val clsRaw = compPart.substring(slashIndex + 1)
            val cls = if (clsRaw.startsWith(".")) pkg + clsRaw else clsRaw
            return ComponentKey(pkg, cls, userSerial)
        }
    }
}
