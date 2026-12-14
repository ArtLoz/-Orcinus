package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.AppConfigKeys
import app.orcinus.shadow.core.model.AppConfigOutcome
import app.orcinus.shadow.core.model.PrimitiveSizeAnswer
import app.orcinus.shadow.core.model.PrimitiveSizeQuestion
import app.orcinus.shadow.core.model.primitiveSide
import app.orcinus.shadow.core.model.primitiveSizeFields
import app.orcinus.shadow.core.model.primitiveSizeText
import app.orcinus.shadow.core.model.withSavedSize
import app.orcinus.shadow.domain.preferences.AppPreferences
import app.orcinus.shadow.slicing.api.AppConfigStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * primitive_size() of GUI_ObjectList.cpp with interactive on: the size a
 * shape is added at, as an object or a part. It starts from the size the
 * user saved for the shape (AppConfig "primitive_size" section) and, while
 * "Show options when adding a primitive" is on, asks for it in
 * PrimitiveSizeDialog ([question]), which can save it as the default or turn
 * itself off.
 */
class PrimitiveSizePrompt(
    private val preferences: AppPreferences,
    private val store: AppConfigStore,
    private val repository: PlateRepository,
) {
    private val state = MutableStateFlow<PrimitiveSizeQuestion?>(null)
    val question: StateFlow<PrimitiveSizeQuestion?> = state.asStateFlow()

    private var reply: CompletableDeferred<PrimitiveSizeAnswer?>? = null

    /** The size of [shape] in primitive_size_fields() order; null when the dialog was cancelled, empty for a shape without one. */
    suspend fun size(shape: String): List<Double>? {
        val defaults = primitiveSizeFields(shape, repository.state.value.primitiveSide())
        if (defaults.isEmpty()) return emptyList()
        val saved = (store.appConfigValues(listOf(shape), PRIMITIVE_SIZE_SECTION) as? AppConfigOutcome.Success)?.values?.get(shape).orEmpty()
        val fields = defaults.withSavedSize(saved)
        // AppConfig's default turns it on.
        val asks = preferences.values.value[AppConfigKeys.ENABLE_PRIMITIVE_SIZE_DIALOG]?.let(AppConfigKeys::bool) ?: true
        if (!asks) return fields.map { it.value }
        reply?.complete(null)
        val answer = CompletableDeferred<PrimitiveSizeAnswer?>()
        reply = answer
        state.value = PrimitiveSizeQuestion(shape, fields)
        val chosen = try {
            answer.await()
        } finally {
            if (reply === answer) {
                reply = null
                state.value = null
            }
        } ?: return null
        if (chosen.dontShowAgain) preferences.set(AppConfigKeys.ENABLE_PRIMITIVE_SIZE_DIALOG, "false")
        if (chosen.saveAsDefault) store.setAppConfigValue(shape, primitiveSizeText(chosen.values), PRIMITIVE_SIZE_SECTION)
        return chosen.values
    }

    /** OK. */
    fun answer(answer: PrimitiveSizeAnswer) {
        reply?.complete(answer)
    }

    /** Cancel: the shape is not added. */
    fun cancel() {
        reply?.complete(null)
    }

    private companion object {
        const val PRIMITIVE_SIZE_SECTION = "primitive_size"
    }
}
