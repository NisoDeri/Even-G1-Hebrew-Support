package com.mentra.core.featurelib.lists

import com.mentra.core.featurelib.text.DisplaySpec
import com.mentra.core.featurelib.text.TextFit
import com.mentra.core.featurelib.voice.Action
import com.mentra.core.featurelib.voice.ActionIds
import com.mentra.core.featurelib.voice.ActionParams
import com.mentra.core.featurelib.voice.ActionResult
import com.mentra.core.featurelib.voice.ParamSpec
import com.mentra.core.featurelib.voice.ParamType

/**
 * Named lists ("קניות", "shopping", default list) held in memory. Persistence is the caller's job:
 * [snapshot]/[restore] give a plain map to save in prefs or a file.
 */
class ListStore(val defaultList: String = DEFAULT) {

    companion object {
        const val DEFAULT = "רשימה"
        private val ALIASES = mapOf("shopping" to "קניות", "groceries" to "קניות", "todo" to "משימות", "to-do" to "משימות")
    }

    private val lists = LinkedHashMap<String, MutableList<String>>()

    fun canonical(name: String?): String {
        val n = name?.trim()?.lowercase().orEmpty()
        if (n.isEmpty()) return defaultList
        return ALIASES[n] ?: n
    }

    @Synchronized
    fun add(item: String, list: String? = null): Boolean {
        val key = canonical(list)
        val items = lists.getOrPut(key) { ArrayList() }
        val clean = item.trim()
        if (clean.isEmpty() || items.any { it.equals(clean, ignoreCase = true) }) return false
        items += clean
        return true
    }

    @Synchronized
    fun remove(item: String, list: String? = null): Boolean =
        lists[canonical(list)]?.removeIf { it.equals(item.trim(), ignoreCase = true) } ?: false

    @Synchronized
    fun items(list: String? = null): List<String> = lists[canonical(list)]?.toList() ?: emptyList()

    @Synchronized
    fun snapshot(): Map<String, List<String>> = lists.mapValues { it.value.toList() }

    @Synchronized
    fun restore(data: Map<String, List<String>>) {
        lists.clear(); data.forEach { (k, v) -> lists[k] = v.toMutableList() }
    }

    /** Title line then items, newest last, each cut to the line width. */
    fun lines(list: String? = null, spec: DisplaySpec = DisplaySpec.DEFAULT): List<String> {
        val key = canonical(list)
        val items = items(list)
        val title = TextFit.truncate("$key (${items.size})", spec.maxCharsPerLine)
        val body = items.takeLast(spec.maxLines - 1).map { TextFit.truncate("• $it", spec.maxCharsPerLine) }
        return listOf(title) + body
    }

    fun addAction(spec: DisplaySpec = DisplaySpec.DEFAULT): Action = object : Action {
        override val id = ActionIds.ADD_TO_LIST
        override val descriptionEn = "Add an item to a list (shopping list by default name)"
        override val descriptionHe = "הוספת פריט לרשימה"
        override val params = listOf(
            ParamSpec("item", ParamType.STRING, "Item to add", "הפריט להוספה"),
            ParamSpec("list", ParamType.STRING, "List name", "שם הרשימה", required = false),
        )
        override fun execute(params: ActionParams): ActionResult {
            val item = params.string("item")
            val list = params.stringOrNull("list")
            val added = add(item, list)
            val head = TextFit.truncate(if (added) "נוסף: $item" else "כבר ברשימה: $item", spec.maxCharsPerLine)
            return ActionResult(true, listOf(head) + lines(list, spec).take(spec.maxLines - 1))
        }
    }
}
