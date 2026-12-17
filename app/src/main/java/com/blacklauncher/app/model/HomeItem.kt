package com.blacklauncher.app.model

sealed class HomeItem {
    abstract val id: Long
    abstract val page: Int
    abstract val cellX: Int
    abstract val cellY: Int
    abstract val spanX: Int
    abstract val spanY: Int
    abstract val isDock: Boolean

    data class AppShortcut(
        override val id: Long,
        override val page: Int,
        override val cellX: Int,
        override val cellY: Int,
        override val isDock: Boolean,
        val key: ComponentKey,
        val customTitle: String? = null
    ) : HomeItem() {
        override val spanX: Int = 1
        override val spanY: Int = 1
    }

    data class PinnedShortcut(
        override val id: Long,
        override val page: Int,
        override val cellX: Int,
        override val cellY: Int,
        override val isDock: Boolean,
        val packageName: String,
        val shortcutId: String,
        val label: String
    ) : HomeItem() {
        override val spanX: Int = 1
        override val spanY: Int = 1
    }

    data class Folder(
        override val id: Long,
        override val page: Int,
        override val cellX: Int,
        override val cellY: Int,
        override val isDock: Boolean,
        val title: String,
        val members: List<ComponentKey>,
        val isCoverFolder: Boolean = false
    ) : HomeItem() {
        override val spanX: Int = 1
        override val spanY: Int = 1
    }

    data class Widget(
        override val id: Long,
        override val page: Int,
        override val cellX: Int,
        override val cellY: Int,
        override val spanX: Int,
        override val spanY: Int,
        val appWidgetId: Int,
        val provider: String,
        val isFocusSlot: Boolean = false
    ) : HomeItem() {
        override val isDock: Boolean = false
        val isUnboundPlaceholder: Boolean
            get() = appWidgetId == UNBOUND_WIDGET_ID

        companion object {
            const val UNBOUND_WIDGET_ID = -1
        }
    }

    data class NeuralWidget(
        override val id: Long,
        override val page: Int,
        override val cellX: Int,
        override val cellY: Int,
        override val spanX: Int = 4,
        override val spanY: Int = 1,
        val extensionId: String
    ) : HomeItem() {
        override val isDock: Boolean = false
    }
}
