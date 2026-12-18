package app.orcinus.shadow.core.model

/** TextureFilamentKind of TextureImportDialog: a filament of the project, or one the dialog adds when it is confirmed. */
enum class TextureFilamentKind {
    EXISTING_PHYSICAL,
    EXISTING_MIXED,
    NEW_PHYSICAL,
    NEW_MIXED;

    /** texture_entry_is_physical() */
    val physical: Boolean get() = this == EXISTING_PHYSICAL || this == NEW_PHYSICAL

    /** texture_entry_is_mixed() */
    val mixed: Boolean get() = !physical
}

/**
 * TextureFilamentEntry: a filament TextureImportDialog can map a colour to.
 * [projectIndex] is its place among the project's filaments, -1 for a new
 * one; [color] is "#RRGGBB"; [name] the preset's label, empty for "Filament
 * %d"; [presetName] the preset a new physical filament takes. A mixed one
 * names its components (1-based dialog indices) and their ratios in percent.
 */
data class TextureFilamentEntry(
    val kind: TextureFilamentKind,
    val projectIndex: Int = -1,
    val color: String,
    val name: String = "",
    val type: String = "",
    val presetName: String = "",
    val mixedComponents: List<Int> = emptyList(),
    val mixedRatios: List<Int> = emptyList(),
)

/**
 * What TextureImportDialog opens on: the project's [filaments], the preset a
 * new physical filament takes, and the textured mesh in its own colours for
 * the "Original" view (a mesh file and its colours file; null when they could
 * not be written), with its textures when it has them and no colours of its
 * own ([originalTexture], the texture file of set_texture_render_data()).
 */
data class TextureImportQuestion(
    val filaments: List<TextureFilamentEntry>,
    val defaultPreset: String = "",
    val originalMesh: ScenePath? = null,
    val originalColors: ScenePath? = null,
    val originalTexture: ScenePath? = null,
)

/**
 * The question of an OBJ file whose MTL files or textures the app could not
 * read (Android's document picker gives the app the picked file alone): the
 * file's [name], the names of the [missing] files as it gives them, and the
 * folder that holds it, for the folder picker to open in.
 */
data class ObjFolderQuestion(val name: String, val missing: List<String>, val folder: ExternalDocumentReference? = null)

/** The mesh repair question's answer (TexturePaintingSettings::MeshRepairDecision). */
enum class TextureMeshRepair { ASK, IMPORT_WITHOUT_REPAIR, REPAIR_AND_IMPORT }

/** TextureImportDialog's parameters for a computation: [colorCount] colours, 0 for "Auto", and the smooth level, 0 to 10. */
data class TexturePaintingRequest(
    val colorCount: Int = 0,
    val smooth: Int = TextureMapping.DEFAULT_SMOOTH,
    val repair: TextureMeshRepair = TextureMeshRepair.ASK,
)

/** A computation of TextureImportDialog. */
sealed interface TexturePaintingOutcome {
    /** The painting's colours ("#RRGGBB") and its mesh, whose colours file has them for palette. */
    data class Painted(val clusterColors: List<String>, val mesh: ScenePath, val colors: ScenePath) : TexturePaintingOutcome

    /** The mesh has open boundaries: the dialog asks whether it is repaired first. */
    data object RepairRequired : TexturePaintingOutcome

    data object Cancelled : TexturePaintingOutcome

    data object Failed : TexturePaintingOutcome
}

/**
 * TextureImportDialog's answer for a file: OK paints its objects with the
 * filament (from 0, among the project's filaments once the dialog's new ones
 * were added; -1 for none) of each colour of the last computation; "Skip
 * Matching" imports the geometry alone; a failed first computation imports the
 * geometry alone with a warning.
 */
data class TextureImportChoice(val answer: TextureImportAnswer, val clusterFilaments: List<Int> = emptyList())

enum class TextureImportAnswer { CONFIRMED, SKIPPED, FAILED }

/**
 * A row of the dialog's filament mapping (FilamentMatch): the colour of the
 * painting [cluster] and the dialog index of the filament it prints with, -1
 * for none, with their CIEDE2000 difference.
 */
data class TextureMatch(val cluster: Int, val clusterColor: String, val filament: Int = -1, val deltaE: Double = 0.0)

/**
 * The filaments of TextureImportDialog and its mapping: [entries] are
 * m_filament_entries, whose places are the dialog indices, the project's
 * [existingCount] first and then the ones the dialog adds; [matches] are
 * m_current_matches, one row per colour; [filamentsDropped] is
 * m_filaments_dropped, set when the last match ran into the filament limit.
 */
data class TextureMapping(
    val entries: List<TextureFilamentEntry>,
    val existingCount: Int = entries.size,
    val matches: List<TextureMatch> = emptyList(),
    val defaultPreset: String = "",
    val filamentsDropped: Boolean = false,
) {
    /** can_add_virtual_filament() */
    val canAddFilament: Boolean get() = entries.size < MAX_FILAMENTS

    /**
     * has_valid_result() without the painting: every row has a filament.
     */
    val valid: Boolean get() = matches.isNotEmpty() && matches.all { it.filament in 0 until minOf(entries.size, MAX_FILAMENTS) }

    /**
     * compute_display_numbers(): the number each filament will have once the
     * dialog's are added, as the sidebar orders them: the project's physical
     * ones, the new physical ones, the project's mixed ones, the new mixed ones.
     */
    fun displayNumbers(): List<Int> {
        val result = MutableList(entries.size) { 0 }
        var next = 1
        fun assign(kind: TextureFilamentKind, byProjectIndex: Boolean) {
            val group = entries.withIndex().filter { it.value.kind == kind }
            val ordered = if (byProjectIndex) group.sortedBy { it.value.projectIndex } else group
            for ((index, _) in ordered) {
                result[index] = next++
            }
        }
        assign(TextureFilamentKind.EXISTING_PHYSICAL, true)
        assign(TextureFilamentKind.NEW_PHYSICAL, false)
        assign(TextureFilamentKind.EXISTING_MIXED, true)
        assign(TextureFilamentKind.NEW_MIXED, false)
        return result
    }

    /**
     * on_computation_complete() for a painting of [clusterColors]: the
     * filaments the previous computation added go, and the colours are matched
     * anew and shown by filament.
     */
    fun computed(clusterColors: List<String>, autoMerge: Boolean): TextureMapping =
        edit {
            matches.clear()
            while (entries.size > existingCount) entries.removeAt(entries.lastIndex)
            doAutoMatch(clusterColors, autoMerge)
            compactUsedVirtualFilaments()
            sortCurrentMatchesByFilamentIndex()
        }

    /** on_auto_merge_toggled(): the colours are matched again, the rows keeping their order. */
    fun autoMerged(clusterColors: List<String>, autoMerge: Boolean): TextureMapping =
        edit {
            val previous = matches.toList()
            doAutoMatch(clusterColors, autoMerge)
            restoreCurrentMatchOrder(previous)
            compactUsedVirtualFilaments()
        }

    /** The filament popup's choice of the filament at [filament] for the row [row]. */
    fun select(row: Int, filament: Int): TextureMapping {
        if (row !in matches.indices || filament !in entries.indices) return this
        return copy(matches = matches.mapIndexed { at, match -> if (at == row) match.copy(filament = filament) else match })
    }

    /** The popup's "+ Add Material": a new physical filament of [color] for the row [row]. */
    fun addMaterial(row: Int, color: String): TextureMapping =
        edit {
            val added = addVirtualFilament(normalizeColor(color))
            if (added < 0) return@edit
            if (row in matches.indices) matches[row] = matches[row].copy(filament = added)
        }

    /**
     * apply_auto_standard_mix(): each row whose colour has a recipe of PLA
     * Basic base colours ([recipes], by row, from lookup_standard_recipe())
     * prints with a mix of them, made of the PLA Basic filaments of those
     * colours there are or new ones, and reusing a mix of the same components
     * and ratios. [changed] tells whether a row took a mix (m_auto_mix_applied).
     */
    fun autoMixed(recipes: List<StandardRecipe?>): AutoMix {
        var changed = false
        val mixed = edit {
            filamentsDropped = false
            fun findOrAddBasePhysical(color: String): Int {
                val normalized = normalizeColor(color)
                entries.indexOfFirst { it.kind.physical && normalizeColor(it.color) == normalized && it.plaBasic }.takeIf { it >= 0 }?.let { return it }
                val added = addVirtualFilament(normalized, defaultPreset)
                if (added in entries.indices) entries[added] = entries[added].copy(type = PLA_BASIC_TYPE, name = DEFAULT_VIRTUAL_FILAMENT_NAME)
                return added
            }

            fun findExistingMixed(components: List<Int>, ratios: List<Int>): Int = entries.indexOfFirst { entry ->
                entry.kind.mixed && entry.mixedComponents == components.map { it + 1 } && entry.mixedRatios == ratios
            }
            for (row in matches.indices) {
                val recipe = recipes.getOrNull(row) ?: continue
                if (recipe.colors.size < 2) continue
                val components = mutableListOf<Int>()
                val ratios = mutableListOf<Int>()
                for ((at, color) in recipe.colors.withIndex()) {
                    val component = findOrAddBasePhysical(color)
                    if (component < 0) {
                        components.clear()
                        break
                    }
                    components += component
                    ratios += recipe.ratios.getOrElse(at) { 0 }
                }
                if (components.size < 2 || components.size != ratios.size) continue
                var mix = findExistingMixed(components, ratios)
                if (mix < 0) mix = addVirtualMixedFilament(recipe.matchedColor, components, ratios)
                if (mix < 0) continue
                matches[row] = matched(matches[row], mix)
                changed = true
            }
            if (changed) compactUsedVirtualFilaments()
        }
        return AutoMix(mixed, changed)
    }

    /** apply_auto_standard_mix()'s result: the mapping, and whether a row took a mix. */
    data class AutoMix(val mapping: TextureMapping, val changed: Boolean)

    /**
     * reset_auto_mix(): the rows let go of their mixes and the colours are
     * matched again, as before the one-click mix, the rows keeping their order.
     */
    fun autoMixReset(clusterColors: List<String>, autoMerge: Boolean): TextureMapping =
        edit {
            for (index in matches.indices) {
                val filament = matches[index].filament
                if (filament in entries.indices && entries[filament].kind.mixed) matches[index] = matches[index].copy(filament = -1)
            }
            val previous = matches.toList()
            doAutoMatch(clusterColors, autoMerge)
            restoreCurrentMatchOrder(previous)
            compactUsedVirtualFilaments()
        }

    /**
     * set_missing_physical_calculator() of add_decomposed_mixed_filament(): the
     * base colours of [result] no physical filament of the dialog is an
     * official Bambu Lab basic one of; [official] tells it of the project's
     * physical filaments, by their place.
     */
    fun decomposeNewPhysical(result: ColorDecomposeResult, official: List<Boolean>): Int =
        result.components.count { component -> component.filament <= 0 && officialBasicOf(entries, component.color, official) < 0 }

    /** The first physical filament of [color] whose preset is an official Bambu Lab basic one (texture_entry_official_basic()), -1 for none. */
    private fun officialBasicOf(entries: List<TextureFilamentEntry>, color: String, official: List<Boolean>): Int {
        val normalized = normalizeColor(color)
        return entries.indexOfFirst { entry ->
            entry.kind.physical && normalizeColor(entry.color) == normalized &&
                when (entry.kind) {
                    TextureFilamentKind.NEW_PHYSICAL -> entry.name.contains(ColorDecomposeDialogState.BAMBU_PRESET_PREFIX + PLA_BASIC_TYPE) ||
                        entry.name.contains(ColorDecomposeDialogState.BAMBU_PRESET_PREFIX + PETG_BASIC_TYPE)
                    else -> official.getOrElse(entry.projectIndex) { false }
                }
        }
    }

    /**
     * add_decomposed_mixed_filament() after ColorDecomposeDialog's OK for the
     * row [row]: the components that are project filaments stay them, a base
     * colour takes an official basic filament of its colour or a new one, and
     * the row prints with a new mix of them in [result]'s colour.
     */
    fun decomposed(row: Int, result: ColorDecomposeResult, official: List<Boolean>): TextureMapping =
        edit {
            if (row !in matches.indices) return@edit
            val physical = entries.indices.filter { entries[it].kind == TextureFilamentKind.EXISTING_PHYSICAL }
            if (physical.isEmpty()) return@edit
            val components = mutableListOf<Int>()
            val ratios = mutableListOf<Int>()
            for (component in result.components) {
                ratios += component.ratio
                if (component.filament > 0) {
                    components += physical.getOrNull(component.filament - 1) ?: return@edit
                    continue
                }
                val hex = normalizeColor(component.color)
                var existing = officialBasicOf(entries, hex, official)
                if (existing < 0) {
                    existing = addVirtualFilament(hex)
                    if (existing < 0) return@edit
                }
                components += existing
            }
            if (components.size < 2 || components.size != ratios.size) return@edit
            val mix = addVirtualMixedFilament(normalizeColor(result.matchedColor), components, ratios)
            if (mix < 0) return@edit
            matches[row] = matches[row].copy(filament = mix)
        }

    /**
     * on_ok_clicked(): the rows' matches with their differences, and only the
     * added filaments the rows use.
     */
    fun confirmed(): TextureMapping =
        edit {
            for (index in matches.indices) {
                val match = matches[index]
                matches[index] =
                    if (match.filament in entries.indices) {
                        match.copy(deltaE = deltaE2000(match.clusterColor, entries[match.filament].color))
                    } else {
                        match.copy(filament = -1, deltaE = 0.0)
                    }
            }
            compactUsedVirtualFilaments()
        }

    private fun edit(change: Editor.() -> Unit): TextureMapping {
        val editor = Editor(entries.toMutableList(), matches.toMutableList(), filamentsDropped)
        editor.change()
        return copy(entries = editor.entries.toList(), matches = editor.matches.toList(), filamentsDropped = editor.filamentsDropped)
    }

    /** The dialog's members the matching changes, and its methods that change them. */
    private inner class Editor(
        val entries: MutableList<TextureFilamentEntry>,
        val matches: MutableList<TextureMatch>,
        var filamentsDropped: Boolean,
    ) {
        /** find_closest_filament_index() */
        fun findClosestFilamentIndex(color: String): Int {
            var best = -1
            var bestDelta = Double.MAX_VALUE
            for (index in 0 until minOf(entries.size, MAX_FILAMENTS)) {
                val delta = deltaE2000(color, entries[index].color)
                if (delta < bestDelta) {
                    bestDelta = delta
                    best = index
                }
            }
            return best
        }

        /** add_virtual_filament(): a new physical filament of [color], unless the limit is reached. */
        fun addVirtualFilament(color: String, presetName: String = ""): Int {
            if (entries.size >= MAX_FILAMENTS) {
                filamentsDropped = true
                return -1
            }
            entries += TextureFilamentEntry(
                kind = TextureFilamentKind.NEW_PHYSICAL,
                color = normalizeColor(color),
                name = DEFAULT_VIRTUAL_FILAMENT_NAME,
                presetName = presetName.ifEmpty { defaultPreset },
            )
            return entries.lastIndex
        }

        /**
         * add_virtual_mixed_filament(): a new mix of [components] (dialog
         * indices of physical filaments) in [ratios], of [color], unless the
         * limit is reached.
         */
        fun addVirtualMixedFilament(color: String, components: List<Int>, ratios: List<Int>): Int {
            if (components.size < 2 || components.size != ratios.size) return -1
            if (components.any { it !in entries.indices || !entries[it].kind.physical }) return -1
            if (entries.size >= MAX_FILAMENTS) {
                filamentsDropped = true
                return -1
            }
            entries += TextureFilamentEntry(
                kind = TextureFilamentKind.NEW_MIXED,
                color = normalizeColor(color),
                name = DEFAULT_VIRTUAL_FILAMENT_NAME,
                mixedComponents = components.map { it + 1 },
                mixedRatios = ratios,
            )
            return entries.lastIndex
        }

        /** A match of [cluster] to the filament at [filament], whose difference counts nothing for a filament the dialog adds. */
        fun matched(match: TextureMatch, filament: Int): TextureMatch {
            if (filament !in entries.indices) return match.copy(filament = filament)
            val delta = if (filament >= existingCount) 0.0 else deltaE2000(match.clusterColor, entries[filament].color)
            return match.copy(filament = filament, deltaE = delta)
        }

        /** do_auto_match() */
        fun doAutoMatch(clusterColors: List<String>, autoMerge: Boolean) {
            if (clusterColors.isEmpty()) return
            filamentsDropped = false
            compactUsedVirtualFilaments()
            val previousMatches = matches.toList()
            val previousVirtualByCluster = mutableMapOf<String, Int>()
            for (match in previousMatches) {
                if (match.filament >= existingCount && match.filament < entries.size && entries[match.filament].kind.physical) {
                    previousVirtualByCluster[match.clusterColor] = match.filament
                }
            }
            fun findVirtualFilamentByColor(color: String): Int =
                (existingCount until entries.size).firstOrNull { entries[it].color == color && entries[it].kind.physical } ?: -1

            fun getOrAddVirtualFilament(color: String): Int {
                previousVirtualByCluster[color]?.takeIf { it >= existingCount && it < entries.size }?.let { return it }
                val existing = findVirtualFilamentByColor(color)
                if (existing >= 0) return existing
                return addVirtualFilament(color)
            }

            matches.clear()
            if (autoMerge) {
                // match_clusters_to_filaments() over the project's filaments.
                clusterColors.forEachIndexed { cluster, color ->
                    var best = TextureMatch(cluster, color, deltaE = 1e9)
                    for (index in 0 until minOf(existingCount, entries.size)) {
                        val delta = deltaE2000(color, entries[index].color)
                        if (delta < best.deltaE) best = best.copy(filament = index, deltaE = delta)
                    }
                    matches += best
                }
                // A colour farther than NEW_FILAMENT_THRESHOLD from them gets a filament of its own.
                val virtualColorIndex = mutableMapOf<String, Int>()
                for (index in matches.indices) {
                    val match = matches[index]
                    if (match.deltaE <= NEW_FILAMENT_THRESHOLD) continue
                    val filament = virtualColorIndex[match.clusterColor] ?: run {
                        val added = getOrAddVirtualFilament(match.clusterColor)
                        if (added >= 0) virtualColorIndex[match.clusterColor] = added
                        if (added >= 0) added else findClosestFilamentIndex(match.clusterColor)
                    }
                    matches[index] = matched(match, filament)
                }
            } else {
                // Every colour a filament of its own, as long as the limit lets it.
                val virtualMap = mutableMapOf<String, Int>()
                clusterColors.forEachIndexed { cluster, color ->
                    val filament = virtualMap[color] ?: run {
                        val added = getOrAddVirtualFilament(color)
                        if (added >= 0) virtualMap[color] = added
                        if (added >= 0) added else findClosestFilamentIndex(color)
                    }
                    matches += matched(TextureMatch(cluster, color), filament)
                }
            }
        }

        /**
         * compact_used_virtual_filaments(): the filaments the dialog added that
         * no row uses (nor a mixed one a row uses) go, and the rest close up.
         */
        fun compactUsedVirtualFilaments() {
            if (matches.isEmpty()) return
            val oldEntries = entries.toList()
            fun validNewMixed(entry: TextureFilamentEntry): Boolean {
                if (entry.kind != TextureFilamentKind.NEW_MIXED) return true
                if (entry.mixedComponents.size < 2 || entry.mixedComponents.size != entry.mixedRatios.size) return false
                return entry.mixedComponents.all { component -> (component - 1) in oldEntries.indices && oldEntries[component - 1].kind.physical }
            }
            val used = sortedSetOf<Int>()
            for (match in matches) {
                if (match.filament >= existingCount && match.filament < oldEntries.size) {
                    if (oldEntries[match.filament].kind == TextureFilamentKind.NEW_MIXED && !validNewMixed(oldEntries[match.filament])) continue
                    used += match.filament
                }
            }
            var addedDependency = true
            while (addedDependency) {
                addedDependency = false
                for (index in used.toList()) {
                    val entry = oldEntries.getOrNull(index) ?: continue
                    if (entry.kind != TextureFilamentKind.NEW_MIXED || !validNewMixed(entry)) continue
                    for (component in entry.mixedComponents) {
                        val componentIndex = component - 1
                        if (componentIndex >= existingCount && componentIndex < oldEntries.size && used.add(componentIndex)) addedDependency = true
                    }
                }
            }
            val compact = oldEntries.take(minOf(existingCount, oldEntries.size)).toMutableList()
            val oldToNew = mutableMapOf<Int, Int>()
            for (oldIndex in used) {
                oldToNew[oldIndex] = compact.size
                compact += oldEntries[oldIndex]
            }
            val invalidMixed = mutableSetOf<Int>()
            for (index in compact.indices) {
                val entry = compact[index]
                if (entry.kind != TextureFilamentKind.NEW_MIXED) continue
                var valid = entry.mixedComponents.size >= 2 && entry.mixedComponents.size == entry.mixedRatios.size
                val components = mutableListOf<Int>()
                for (component in entry.mixedComponents) {
                    val oldComponent = component - 1
                    if (oldComponent < 0) {
                        valid = false
                        break
                    }
                    val newComponent = oldToNew[oldComponent] ?: oldComponent
                    if (newComponent !in compact.indices || !compact[newComponent].kind.physical) {
                        valid = false
                        break
                    }
                    components += newComponent + 1
                }
                if (!valid) {
                    invalidMixed += index
                    continue
                }
                compact[index] = entry.copy(mixedComponents = components)
            }
            entries.clear()
            entries += compact
            fun findClosestPhysicalFilamentIndex(color: String): Int {
                var best = -1
                var bestDelta = Double.MAX_VALUE
                for (index in 0 until minOf(entries.size, MAX_FILAMENTS)) {
                    if (!entries[index].kind.physical) continue
                    val delta = deltaE2000(color, entries[index].color)
                    if (delta < bestDelta) {
                        bestDelta = delta
                        best = index
                    }
                }
                return best
            }
            for (index in matches.indices) {
                val match = matches[index]
                var filament = match.filament
                val moved = oldToNew[filament]
                if (moved != null) {
                    filament = moved
                } else if (filament >= existingCount) {
                    filament = findClosestFilamentIndex(match.clusterColor)
                }
                if (filament in invalidMixed) {
                    val fallback = findClosestPhysicalFilamentIndex(match.clusterColor)
                    filament = if (fallback >= 0) fallback else findClosestFilamentIndex(match.clusterColor)
                }
                matches[index] = if (filament in entries.indices) matched(match, filament) else match.copy(filament = filament)
            }
        }

        /** sort_current_matches_by_filament_index(): by filament, the rows without one last. */
        fun sortCurrentMatchesByFilamentIndex() {
            val sorted = matches.sortedWith(compareBy<TextureMatch> { it.filament < 0 }.thenBy { if (it.filament < 0) 0 else it.filament })
            matches.clear()
            matches += sorted
        }

        /** restore_current_match_order(): the rows of the colours shown before keep their order, new ones after. */
        fun restoreCurrentMatchOrder(previous: List<TextureMatch>) {
            if (previous.isEmpty() || matches.size < 2) return
            val order = mutableMapOf<Int, Int>()
            previous.forEachIndexed { index, match -> if (match.cluster >= 0) order.putIfAbsent(match.cluster, index) }
            val sorted = matches.sortedWith(compareBy<TextureMatch> { it.cluster !in order }.thenBy { order[it.cluster] ?: 0 })
            matches.clear()
            matches += sorted
        }
    }

    /**
     * apply_textured_mesh_import_result(): where every filament of the dialog
     * stands among the project's filaments once the new physical ones were
     * added before the mixed ones and the new mixed ones after them (-1 for
     * none).
     */
    fun finalIndices(): List<Int> {
        val remap = MutableList(entries.size) { -1 }
        val existingPhysical = entries.count { it.kind == TextureFilamentKind.EXISTING_PHYSICAL }
        val newPhysical = entries.count { it.kind == TextureFilamentKind.NEW_PHYSICAL }
        val existingMixed = entries.count { it.kind == TextureFilamentKind.EXISTING_MIXED }
        var physicalOrder = 0
        var mixedOrder = 0
        entries.forEachIndexed { index, entry ->
            remap[index] = when (entry.kind) {
                TextureFilamentKind.EXISTING_PHYSICAL -> entry.projectIndex
                TextureFilamentKind.EXISTING_MIXED -> entry.projectIndex + newPhysical
                TextureFilamentKind.NEW_PHYSICAL -> existingPhysical + physicalOrder++
                TextureFilamentKind.NEW_MIXED -> existingPhysical + newPhysical + existingMixed + mixedOrder++
            }
        }
        return remap
    }

    /** The filament (from 0, among the project's once the new ones were added) of each colour of the painting. */
    fun clusterFilaments(clusterCount: Int): List<Int> {
        val remap = finalIndices()
        val result = MutableList(clusterCount) { -1 }
        for (match in matches) {
            if (match.cluster in result.indices) result[match.cluster] = remap.getOrElse(match.filament) { -1 }
        }
        return result
    }

    companion object {
        /** EnforcerBlockerType::ExtruderMax: max_filament_count(). */
        const val MAX_FILAMENTS = 32

        /** m_param_color_count and m_param_smooth to begin with. */
        const val DEFAULT_COLOR_COUNT = 4
        const val DEFAULT_SMOOTH = 5

        /** do_auto_match(): a colour farther than this from every filament gets its own (CIEDE2000). */
        const val NEW_FILAMENT_THRESHOLD = 5.0

        /** DEFAULT_VIRTUAL_FILAMENT_NAME */
        const val DEFAULT_VIRTUAL_FILAMENT_NAME = "Bambu PLA Basic"

        /** DEFAULT_VIRTUAL_FILAMENT_BASIC_TYPE and kDecomposePetgBasicType */
        const val PLA_BASIC_TYPE = "PLA Basic"
        const val PETG_BASIC_TYPE = "PETG Basic"

        /** DEFAULT_VIRTUAL_FILAMENT_SHORT_TYPE */
        const val PLA_SHORT_TYPE = "PLA"

        /** The dialog as it opens on [question]: the project's filaments. */
        fun opened(question: TextureImportQuestion): TextureMapping =
            TextureMapping(
                entries = question.filaments.map { it.copy(color = normalizeColor(it.color)) },
                defaultPreset = question.defaultPreset,
            )

        /** texture_normalize_color_hex(): "#RRGGBB", upper case; grey when empty. */
        fun normalizeColor(color: String): String {
            if (color.isEmpty()) return "#808080"
            val hex = if (color.startsWith("#")) color else "#$color"
            return hex.take(7).uppercase()
        }
    }
}

/** texture_entry_is_pla_basic(): a PLA filament, or one of a Bambu PLA Basic preset. */
val TextureFilamentEntry.plaBasic: Boolean
    get() = type == TextureMapping.PLA_SHORT_TYPE || type == TextureMapping.PLA_BASIC_TYPE ||
        name.contains(TextureMapping.PLA_BASIC_TYPE) || presetName.contains(TextureMapping.PLA_BASIC_TYPE)

/** TextureImportState of the dialog. */
enum class TextureImportPhase { IDLE, COMPUTING, READY, ERROR }

/**
 * The preview's views (TexturePreviewCanvas::RenderMode): the model in its own
 * colours, the painting's colours, and the colours of the filaments they map
 * to, which a computation shows.
 */
enum class TexturePreviewMode { ORIGINAL, MULTI_COLOR, FILAMENT_MAP }

/**
 * TextureImportDialog open on the file [source], waiting for the load. While
 * the [initial] computation runs, its Cancel cancels the load.
 * [colorCount] and [smooth] are the parameters the user set, and
 * [appliedColorCount] and [appliedSmooth] the ones of the last computation
 * (-1 before one); [clusterColors] and the painted mesh are its result.
 */
data class TextureImportDialogState(
    val source: ModelPath,
    val question: TextureImportQuestion,
    val mapping: TextureMapping = TextureMapping.opened(question),
    val phase: TextureImportPhase = TextureImportPhase.COMPUTING,
    val initial: Boolean = true,
    /** The running computation's percentage. */
    val progress: Int = 0,
    val colorCount: Int = TextureMapping.DEFAULT_COLOR_COUNT,
    val smooth: Int = TextureMapping.DEFAULT_SMOOTH,
    val appliedColorCount: Int = -1,
    val appliedSmooth: Int = -1,
    /** "Auto-merge same filament" */
    val autoMerge: Boolean = true,
    /** m_auto_mix_mode, the one-click auto-mix the button offers, and m_auto_mix_applied, which shows its reset. */
    val autoMixMode: TextureAutoMixMode = TextureAutoMixMode.CMYW,
    val autoMixApplied: Boolean = false,
    val clusterColors: List<String> = emptyList(),
    val paintedMesh: ScenePath? = null,
    val paintedColors: ScenePath? = null,
    val view: TexturePreviewMode = TexturePreviewMode.ORIGINAL,
    /** The mesh repair question shows. */
    val repairQuestion: Boolean = false,
    /** "Computation failed. Please adjust parameters and retry." shows. */
    val failed: Boolean = false,
) {
    /** is_params_dirty(): the parameters changed since the last computation, which Apply has to recompute. */
    val paramsDirty: Boolean get() = appliedColorCount >= 0 && (colorCount != appliedColorCount || smooth != appliedSmooth)

    /** has_valid_result() */
    val validResult: Boolean get() = paintedMesh != null && clusterColors.isNotEmpty() && mapping.valid

    /** on_ok_clicked() goes on only then. */
    val canConfirm: Boolean get() = phase == TextureImportPhase.READY && validResult && !paramsDirty

    val computing: Boolean get() = phase == TextureImportPhase.COMPUTING
}

/**
 * update_filament_color_map(): the filament map's colour of each colour of the
 * painting, the colour of the filament its row chose, or its own without one;
 * null outside the filament map, which shows the painting's own.
 */
fun TextureImportDialogState.previewPalette(): List<String>? {
    if (view != TexturePreviewMode.FILAMENT_MAP) return null
    return clusterColors.mapIndexed { cluster, own ->
        mapping.matches.firstOrNull { it.cluster == cluster }?.filament?.let { mapping.entries.getOrNull(it)?.color } ?: own
    }
}
