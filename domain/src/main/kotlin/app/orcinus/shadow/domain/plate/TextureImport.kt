package app.orcinus.shadow.domain.plate

import app.orcinus.shadow.core.model.ColorDecomposeResult
import app.orcinus.shadow.core.model.ColorDecomposition
import app.orcinus.shadow.core.model.MixedFilament
import app.orcinus.shadow.core.model.ModelPath
import app.orcinus.shadow.core.model.ScenePath
import app.orcinus.shadow.core.model.TextureAutoMixMode
import app.orcinus.shadow.core.model.TextureFilamentKind
import app.orcinus.shadow.core.model.TextureImportAnswer
import app.orcinus.shadow.core.model.TextureImportChoice
import app.orcinus.shadow.core.model.TextureImportDialogState
import app.orcinus.shadow.core.model.TextureImportPhase
import app.orcinus.shadow.core.model.TextureImportQuestion
import app.orcinus.shadow.core.model.TextureMapping
import app.orcinus.shadow.core.model.TextureMeshRepair
import app.orcinus.shadow.core.model.TexturePaintingOutcome
import app.orcinus.shadow.core.model.TexturePaintingRequest
import app.orcinus.shadow.core.model.TexturePreviewMode
import app.orcinus.shadow.slicing.api.PlateInspector
import app.orcinus.shadow.slicing.api.PresetManager
import app.orcinus.shadow.storage.api.SceneFiles
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * apply_textured_mesh_import_result()'s new filaments while the load waits:
 * each physical one ("#RRGGBB" to its preset), then each mixed one; answers
 * whether they all joined (PlateFilamentsUseCase.addForImport()).
 */
fun interface ImportedFilaments {
    suspend fun add(physical: List<Pair<String, String>>, mixed: List<MixedFilament>): Boolean
}

/**
 * TextureImportDialog: a load of a file with a texture or colours (an OBJ file
 * with a texture, vertex or material colours, or a GLB, GLTF or FBX file) asks
 * how its colours become filaments before it goes on. The dialog waits on the
 * plate for its answer, as the desktop app's modal dialog waits. It opens on
 * its first computation with "Auto" colours, whose Cancel cancels the load and
 * whose failure loads the geometry alone; its parameters, Apply and "Auto"
 * compute again, and its mapping rows choose the filament of each colour.
 * Confirm adds the filaments it made up (apply_textured_mesh_import_result())
 * before the load goes on, which paints the objects; "Skip Matching" loads the
 * geometry alone, and closing it cancels the load.
 */
class TextureImportPrompt(
    private val inspector: PlateInspector,
    private val filaments: ImportedFilaments,
    private val repository: PlateRepository,
    private val applicationScope: CoroutineScope,
    private val sceneFiles: SceneFiles? = null,
    /** The engine's ColorDecompose recipes, which the one-click auto-mix and "Decompose Color" ask. */
    private val presets: PresetManager? = null,
) {
    /** How the dialog ended. */
    private sealed interface Reply {
        data object Cancel : Reply

        data object Skip : Reply

        data object Failed : Reply

        data class Confirm(val mapping: TextureMapping, val clusterCount: Int) : Reply
    }

    private var reply: CompletableDeferred<Reply>? = null

    // m_current_computation_auto_color and m_mesh_repair_decision.
    private var computationAuto = true
    private var repairDecision = TextureMeshRepair.ASK

    // The files of the painting shown, which the next one replaces.
    private var paintingPrefix: ScenePath? = null

    /** The answer for the file [source], which the dialog opens on [question]; null when the load is cancelled. */
    suspend fun ask(source: ModelPath, question: TextureImportQuestion): TextureImportChoice? {
        val answer = CompletableDeferred<Reply>()
        reply = answer
        repairDecision = TextureMeshRepair.ASK
        repository.update { it.copy(textureImport = TextureImportDialogState(source, question)) }
        // ShowModal(): the first computation, with "Auto" colours.
        start(auto = true, initial = true)
        val ended = try {
            answer.await()
        } finally {
            reply = null
            // cancel_computation()
            if (repository.state.value.textureImport?.computing == true) inspector.cancelTexturePainting()
            repository.update { it.copy(textureImport = null) }
            paintingPrefix?.let { sceneFiles?.deleteImport(it) }
            paintingPrefix = null
        }
        return when (ended) {
            Reply.Cancel -> null
            Reply.Skip -> TextureImportChoice(TextureImportAnswer.SKIPPED)
            Reply.Failed -> TextureImportChoice(TextureImportAnswer.FAILED)
            is Reply.Confirm -> confirm(ended.mapping, ended.clusterCount)
        }
    }

    /**
     * apply_textured_mesh_import_result(): the dialog's new physical
     * filaments join before the mixed ones, its new mixed ones after them,
     * and every colour of the painting gets the filament its row chose, where
     * it now stands. Filaments that cannot join load the geometry alone.
     */
    private suspend fun confirm(mapping: TextureMapping, clusterCount: Int): TextureImportChoice {
        val remap = mapping.finalIndices()
        val physical = mapping.entries.filter { it.kind == TextureFilamentKind.NEW_PHYSICAL }.map { it.color to it.presetName }
        val mixed = mapping.entries.filter { it.kind == TextureFilamentKind.NEW_MIXED }.mapNotNull { entry ->
            val components = entry.mixedComponents.map { remap.getOrElse(it - 1) { -1 } + 1 }
            if (components.size < 2 || components.any { it <= 0 } || components.size != entry.mixedRatios.size) {
                null
            } else {
                MixedFilament(components = components, ratios = entry.mixedRatios)
            }
        }
        if (!filaments.add(physical, mixed)) return TextureImportChoice(TextureImportAnswer.FAILED)
        return TextureImportChoice(TextureImportAnswer.CONFIRMED, mapping.clusterFilaments(clusterCount))
    }

    /**
     * start_computation(): the engine paints the mesh with the dialog's
     * parameters, or with "Auto" colours; the dialog waits meanwhile.
     */
    private fun start(auto: Boolean, initial: Boolean) {
        val dialog = repository.state.value.textureImport ?: return
        val files = sceneFiles ?: return
        computationAuto = auto
        update { it.copy(phase = TextureImportPhase.COMPUTING, initial = initial, progress = 0, repairQuestion = false, failed = false) }
        val request = TexturePaintingRequest(if (auto) 0 else dialog.colorCount, dialog.smooth, repairDecision)
        applicationScope.launch {
            val prefix = files.newImportPrefix()
            val outcome = try {
                inspector.texturePainting(dialog.source, request, prefix) { percent ->
                    update { if (it.computing) it.copy(progress = percent) else it }
                }
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                TexturePaintingOutcome.Failed
            }
            if (outcome !is TexturePaintingOutcome.Painted || repository.state.value.textureImport?.source != dialog.source) {
                files.deleteImport(prefix)
            }
            if (repository.state.value.textureImport?.source != dialog.source) return@launch
            when (outcome) {
                is TexturePaintingOutcome.Painted -> computed(outcome, prefix)
                TexturePaintingOutcome.RepairRequired -> update { it.copy(repairQuestion = true) }
                TexturePaintingOutcome.Cancelled -> cancelled(initial)
                TexturePaintingOutcome.Failed -> failed(initial)
            }
        }
    }

    /**
     * on_computation_complete(): the colour count follows the colours found,
     * the colours are matched anew, and the preview shows the filaments.
     */
    private fun computed(painting: TexturePaintingOutcome.Painted, prefix: ScenePath) {
        update { dialog ->
            val found = painting.clusterColors.size
            val count = if (found in 2..TextureMapping.MAX_FILAMENTS) found else dialog.colorCount
            dialog.copy(
                phase = TextureImportPhase.READY,
                initial = false,
                progress = 100,
                mapping = dialog.mapping.computed(painting.clusterColors, dialog.autoMerge),
                // do_auto_match() reverts the one-click mix.
                autoMixApplied = false,
                clusterColors = painting.clusterColors,
                paintedMesh = painting.mesh,
                paintedColors = painting.colors,
                colorCount = count,
                appliedColorCount = count,
                appliedSmooth = dialog.smooth,
                view = TexturePreviewMode.FILAMENT_MAP,
            )
        }
        paintingPrefix?.let { sceneFiles?.deleteImport(it) }
        paintingPrefix = prefix
    }

    /**
     * on_computation_error() of a cancelled computation: the first one cancels
     * the load; any other leaves the last result with its parameters.
     */
    private fun cancelled(initial: Boolean) {
        if (initial) {
            reply?.complete(Reply.Cancel)
            return
        }
        update { dialog ->
            if (dialog.validResult) {
                dialog.copy(phase = TextureImportPhase.READY, colorCount = dialog.appliedColorCount, smooth = dialog.appliedSmooth)
            } else {
                dialog.copy(phase = TextureImportPhase.IDLE)
            }
        }
    }

    /**
     * on_computation_error() of a failed computation: the first one loads the
     * geometry alone with a warning; any other tells the user to retry.
     */
    private fun failed(initial: Boolean) {
        if (initial) {
            reply?.complete(Reply.Failed)
            return
        }
        update { it.copy(phase = TextureImportPhase.ERROR, failed = true) }
    }

    /**
     * on_mesh_repair_decision_required(): the mesh repair question's answer,
     * null for its Cancel; the computation runs again with it.
     */
    fun answerRepair(decision: TextureMeshRepair?) {
        val dialog = repository.state.value.textureImport ?: return
        if (!dialog.repairQuestion) return
        if (decision == null) {
            if (dialog.initial) {
                reply?.complete(Reply.Cancel)
                return
            }
            update { it.copy(repairQuestion = false, phase = if (it.validResult) TextureImportPhase.READY else TextureImportPhase.IDLE) }
            return
        }
        repairDecision = decision
        start(computationAuto, dialog.initial)
    }

    /** The error message box's OK. */
    fun dismissFailure() = update { it.copy(failed = false) }

    /** The progress dialog's Cancel: the computation stops at its next check. */
    fun cancelComputation() {
        if (repository.state.value.textureImport?.computing == true) inspector.cancelTexturePainting()
    }

    /** set_color_count_value(): the colour count, from 1 up to the filament limit. */
    fun setColorCount(count: Int) = updateIdle { it.copy(colorCount = count.coerceIn(1, TextureMapping.MAX_FILAMENTS)) }

    /** set_smooth_value(): the smooth level, from 0 to 10. */
    fun setSmooth(smooth: Int) = updateIdle { it.copy(smooth = smooth.coerceIn(0, 10)) }

    /** on_apply_clicked(): a computation with the parameters. */
    fun apply() {
        if (repository.state.value.textureImport?.computing != false) return
        start(auto = false, initial = false)
    }

    /** The "Auto" button: a computation that finds the colour count itself. */
    fun auto() {
        if (repository.state.value.textureImport?.computing != false) return
        start(auto = true, initial = false)
    }

    /** on_auto_merge_toggled() */
    fun setAutoMerge(autoMerge: Boolean) = updateIdle { dialog ->
        val merged = dialog.copy(autoMerge = autoMerge)
        if (dialog.phase == TextureImportPhase.READY) {
            merged.copy(mapping = dialog.mapping.autoMerged(dialog.clusterColors, autoMerge), autoMixApplied = false)
        } else {
            merged
        }
    }

    /** The preview's view. */
    fun setView(view: TexturePreviewMode) = update { it.copy(view = view) }

    /** The filament popup chose the filament at [filament] for the row [row]. */
    fun select(row: Int, filament: Int) = updateIdle { it.copy(mapping = it.mapping.select(row, filament)) }

    /** The popup's "+ Add Material" with the colour the user picked. */
    fun addMaterial(row: Int, color: String) = updateIdle { it.copy(mapping = it.mapping.addMaterial(row, color)) }

    /**
     * set_auto_mix_mode() from the auto-mix popup: the button shows [mode],
     * and apply_auto_standard_mix() makes the rows' colours mixes of its base
     * colours, from the engine's standard recipes.
     */
    fun autoMix(mode: TextureAutoMixMode) {
        val dialog = repository.state.value.textureImport ?: return
        if (dialog.computing) return
        update { it.copy(autoMixMode = mode) }
        val engine = presets ?: return
        val colors = dialog.mapping.matches.map { it.clusterColor }
        if (colors.isEmpty()) return
        applicationScope.launch {
            val recipes = engine.standardRecipes(colors, mode.mode) ?: return@launch
            updateIdle { current ->
                if (current.source != dialog.source || current.mapping.matches.map { it.clusterColor } != colors) return@updateIdle current
                val mixed = current.mapping.autoMixed(recipes)
                current.copy(mapping = mixed.mapping, autoMixApplied = current.autoMixApplied || mixed.changed)
            }
        }
    }

    /** reset_auto_mix(): the mapping as it was before the one-click mix. */
    fun resetAutoMix() = updateIdle { dialog ->
        if (dialog.phase != TextureImportPhase.READY || !dialog.autoMixApplied) return@updateIdle dialog
        dialog.copy(mapping = dialog.mapping.autoMixReset(dialog.clusterColors, dialog.autoMerge), autoMixApplied = false)
    }

    /**
     * add_decomposed_mixed_filament()'s ColorDecomposeDialog for the colour
     * of the row [row], with no source filament, for [preferredType].
     */
    suspend fun decomposition(row: Int, preferredType: String): ColorDecomposition? {
        val color = repository.state.value.textureImport?.mapping?.matches?.getOrNull(row)?.clusterColor ?: return null
        return presets?.decomposeColor(-1, color, preferredType)
    }

    /** add_decomposed_mixed_filament() after the dialog's OK: the row prints with a new mix of [result]. */
    fun decompose(row: Int, result: ColorDecomposeResult, official: List<Boolean>) =
        updateIdle { it.copy(mapping = it.mapping.decomposed(row, result, official)) }

    /** on_skip_clicked(): the model loads without colours. */
    fun skip() {
        cancelComputation()
        reply?.complete(Reply.Skip)
    }

    /** on_ok_clicked(): only with a result its parameters made. */
    fun confirm() {
        val dialog = repository.state.value.textureImport ?: return
        if (!dialog.canConfirm) return
        val mapping = dialog.mapping.confirmed()
        if (mapping.matches.isEmpty()) return
        reply?.complete(Reply.Confirm(mapping, dialog.clusterColors.size))
    }

    /** The dialog closed: the load is cancelled. */
    fun cancel() {
        cancelComputation()
        reply?.complete(Reply.Cancel)
    }

    private fun update(change: (TextureImportDialogState) -> TextureImportDialogState) {
        repository.update { state -> state.textureImport?.let { state.copy(textureImport = change(it)) } ?: state }
    }

    /** The parameters and the mapping change only while no computation runs. */
    private fun updateIdle(change: (TextureImportDialogState) -> TextureImportDialogState) = update { if (it.computing) it else change(it) }
}
