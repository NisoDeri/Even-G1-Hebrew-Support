package com.mentra.core.featurelib.voice

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject

/**
 * All actions the app can run by voice. Thread-safe for registration and lookup.
 *
 * [toJsonSchema] exports the actions as a list of function declarations
 * (`name`, `description`, `parameters` as a JSON-schema object), the format accepted by
 * Gemma/LiteRT-LM tool calling and most function-calling LLMs.
 */
class ActionRegistry {
    private val actions = LinkedHashMap<String, Action>()

    @Synchronized
    fun register(action: Action): ActionRegistry {
        require(action.id.matches(Regex("[a-z][a-z0-9_]*"))) { "action id must be snake_case: ${action.id}" }
        require(action.id !in actions) { "duplicate action id: ${action.id}" }
        val names = action.params.map { it.name }
        require(names.size == names.toSet().size) { "duplicate param names in ${action.id}" }
        actions[action.id] = action
        return this
    }

    @Synchronized
    fun registerAll(vararg list: Action): ActionRegistry { list.forEach { register(it) }; return this }

    @Synchronized
    fun unregister(id: String) { actions.remove(id) }

    @Synchronized
    fun get(id: String): Action? = actions[id]

    @Synchronized
    fun all(): List<Action> = actions.values.toList()

    /**
     * Validates [params] against the action's specs and runs it.
     * Unknown action or missing required params give a failed result rather than an exception.
     */
    fun execute(id: String, params: Map<String, Any?>): ActionResult {
        val action = get(id) ?: return ActionResult.fail("Unknown action: $id")
        val missing = action.params.filter { it.required && params[it.name] == null }.map { it.name }
        if (missing.isNotEmpty()) return ActionResult(false, listOf("Missing: ${missing.joinToString()}"))
        return try {
            action.execute(ActionParams(params))
        } catch (e: ActionParamException) {
            ActionResult(false, listOf(e.message ?: "bad params"))
        }
    }

    /** Runs a parsed intent. */
    fun execute(intent: ParsedIntent): ActionResult = execute(intent.actionId, intent.params)

    fun toJsonSchemaTree(): JsonArray {
        val arr = JsonArray()
        for (a in all()) {
            val fn = JsonObject()
            fn.addProperty("name", a.id)
            fn.addProperty("description", "${a.descriptionEn} / ${a.descriptionHe}")
            val parameters = JsonObject()
            parameters.addProperty("type", "object")
            val props = JsonObject()
            val required = JsonArray()
            for (p in a.params) {
                val po = JsonObject()
                po.addProperty("type", p.type.jsonType)
                po.addProperty("description", "${p.descriptionEn} / ${p.descriptionHe}")
                p.allowed?.let { vals -> po.add("enum", JsonArray().also { e -> vals.forEach(e::add) }) }
                props.add(p.name, po)
                if (p.required) required.add(p.name)
            }
            parameters.add("properties", props)
            parameters.add("required", required)
            fn.add("parameters", parameters)
            arr.add(fn)
        }
        return arr
    }

    /** Pretty-printed JSON array of function declarations; non-ASCII (Hebrew) kept as-is. */
    fun toJsonSchema(): String =
        GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(toJsonSchemaTree())
}
