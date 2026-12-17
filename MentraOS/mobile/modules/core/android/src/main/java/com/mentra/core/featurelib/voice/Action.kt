package com.mentra.core.featurelib.voice

/** JSON-schema type of an action parameter. */
enum class ParamType(val jsonType: String) {
    STRING("string"),
    INTEGER("integer"),
    NUMBER("number"),
    BOOLEAN("boolean"),
}

/** One typed parameter of an [Action]. */
data class ParamSpec(
    val name: String,
    val type: ParamType,
    val descriptionEn: String,
    val descriptionHe: String,
    val required: Boolean = true,
    /** Optional closed set of allowed values (exported as a JSON-schema enum). */
    val allowed: List<String>? = null,
)

/** What an action returns: whether it worked, and the lines to show on the glasses. */
data class ActionResult(
    val ok: Boolean,
    val lines: List<String>,
    /** Short spoken/log message in the utterance language, if any. */
    val message: String? = null,
) {
    companion object {
        fun ok(vararg lines: String) = ActionResult(true, lines.toList())
        fun ok(lines: List<String>) = ActionResult(true, lines)
        fun fail(vararg lines: String) = ActionResult(false, lines.toList())
    }
}

/** Thrown by [ActionParams] accessors when a required parameter is missing or has the wrong type. */
class ActionParamException(message: String) : IllegalArgumentException(message)

/** Typed read access to the parameter map handed to [Action.execute]. */
class ActionParams(val values: Map<String, Any?>) {
    fun has(name: String) = values[name] != null

    fun string(name: String): String =
        stringOrNull(name) ?: throw ActionParamException("missing string param '$name'")

    fun stringOrNull(name: String): String? = when (val v = values[name]) {
        null -> null
        is String -> v.takeIf { it.isNotBlank() }
        else -> v.toString()
    }

    fun number(name: String): Double =
        numberOrNull(name) ?: throw ActionParamException("missing number param '$name'")

    fun numberOrNull(name: String): Double? = when (val v = values[name]) {
        null -> null
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull() ?: throw ActionParamException("param '$name' is not a number: $v")
        else -> throw ActionParamException("param '$name' is not a number: $v")
    }

    fun int(name: String): Int = number(name).toInt()
    fun intOrNull(name: String): Int? = numberOrNull(name)?.toInt()

    fun boolOrNull(name: String): Boolean? = when (val v = values[name]) {
        null -> null
        is Boolean -> v
        is String -> v.equals("true", true)
        else -> null
    }

    override fun toString() = values.toString()
}

/**
 * A voice- or LLM-callable operation. Implementations live next to their feature
 * (e.g. timers.StartTimerAction) and are registered in an [ActionRegistry].
 */
interface Action {
    /** Stable snake_case id, used as the function name in the LLM schema. */
    val id: String
    val descriptionEn: String
    val descriptionHe: String
    val params: List<ParamSpec> get() = emptyList()

    fun execute(params: ActionParams): ActionResult
}

/** Convenience base for actions defined inline. */
class SimpleAction(
    override val id: String,
    override val descriptionEn: String,
    override val descriptionHe: String,
    override val params: List<ParamSpec> = emptyList(),
    private val body: (ActionParams) -> ActionResult,
) : Action {
    override fun execute(params: ActionParams): ActionResult = body(params)
}
