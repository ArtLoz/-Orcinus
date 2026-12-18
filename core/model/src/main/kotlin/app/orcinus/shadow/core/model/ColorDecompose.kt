package app.orcinus.shadow.core.model

/** DecomposeMode of OrcaSlicer 2.5's ColorDecomposeDialog: a mix of the project's own filaments, or of the standard CMYW or RYBW base colours. */
enum class ColorDecomposeMode {
    MATERIAL_LIST,
    CMYW,
    RYBW,
}

/** DecomposeBaseColor; [msgid] is decompose_base_color_display()'s name of it. */
enum class DecomposeBaseColor(val msgid: String) {
    NONE(""),
    CYAN("Cyan"),
    MAGENTA("Magenta"),
    YELLOW("Yellow"),
    WHITE("White"),
    RED("Red"),
    GREEN("Green"),
    BLUE("Blue"),
}

/**
 * DecomposeComponent: its colour ("#RRGGBB"), its share in percent, the
 * physical filament it is (numbered from 1 among the physical filaments the
 * dialog was given, -1 for a standard base colour) and that base colour.
 */
data class DecomposeComponent(
    val color: String,
    val ratio: Int,
    val filament: Int = -1,
    val base: DecomposeBaseColor = DecomposeBaseColor.NONE,
)

/**
 * DecomposeMissingComponent: a standard base colour the project has no
 * filament of, which the sidebar's OK adds as a physical filament: the
 * component of the mix it becomes, its official colour, the preset it takes
 * (empty for the default one), and the colour and basic type the question
 * names it by ("%1% %2%", "Color and filament type").
 */
data class DecomposeMissingComponent(
    val component: Int,
    val color: String,
    val preset: String,
    val base: DecomposeBaseColor,
    val basicType: String,
)

/**
 * ColorDecomposeResult of a mode. [newPhysical] is
 * count_decompose_new_physical_filaments(), which the filament limit warning
 * counts; [mix] is what prepare_decompose_mixed_result() makes of it for the
 * sidebar (components numbered from 1 among all filaments, 0 for each one of
 * [missing]), null when it makes none.
 */
data class ColorDecomposeResult(
    val mode: ColorDecomposeMode,
    val matchedColor: String,
    val components: List<DecomposeComponent>,
    val newPhysical: Int = 0,
    val mix: MixedFilament? = null,
    val missing: List<DecomposeMissingComponent> = emptyList(),
)

/**
 * What ColorDecomposeDialog shows for [target]: the physical filaments with
 * the types the dialog goes by (filament_type_for_color_decompose()) and
 * whether their preset is an official Bambu Lab basic one; the [source]
 * filament among them, -1 for none; the number of filaments of the plate;
 * the type the [results] were computed for, and the result of each mode in
 * [ColorDecomposeMode]'s order.
 */
data class ColorDecomposition(
    val target: String,
    val colors: List<String>,
    val names: List<String>,
    val types: List<String>,
    val official: List<Boolean> = emptyList(),
    val source: Int = -1,
    val filamentCount: Int = colors.size,
    val preferredType: String,
    val results: List<ColorDecomposeResult>,
) {
    fun result(mode: ColorDecomposeMode): ColorDecomposeResult? = results.getOrNull(mode.ordinal)
}

/** lookup_standard_recipe() of a colour: the colour the recipe gives, and its base colours with their shares. */
data class StandardRecipe(val matchedColor: String, val colors: List<String>, val ratios: List<Int>)

/**
 * The texture import's one-click auto-mix (TextureAutoMixMode), with
 * auto_mix_mode_label()'s text; CMYW is the one the dialog starts with.
 */
enum class TextureAutoMixMode(val mode: ColorDecomposeMode, val msgid: String) {
    CMYW(ColorDecomposeMode.CMYW, "One-click CMYW auto-mix"),
    RYBW(ColorDecomposeMode.RYBW, "One-click RYBW auto-mix"),
}

/**
 * An entry of the dialog's type list (create_filament_selector()): a group
 * title, which cannot be chosen, or a type by the name of the filament that
 * has it.
 */
data class DecomposeTypeItem(val label: String, val type: String, val title: Boolean = false)

/**
 * ColorDecomposeDialog of OrcaSlicer 2.5 as it is used: the type its results
 * go by, the mode cards it shows, the mode chosen, and whether OK goes on or
 * the filament limit stops it.
 */
data class ColorDecomposeDialogState(
    val decomposition: ColorDecomposition,
    val selected: ColorDecomposeMode = ColorDecomposeMode.MATERIAL_LIST,
) {
    /** update_card_visibility(): the material list wants two other filaments of the type; CMYW and RYBW want PLA Basic. */
    val visible: List<ColorDecomposeMode>
        get() {
            val preferred = decomposition.preferredType
            val sameType = decomposition.types.withIndex().count { (index, type) -> index != decomposition.source && materialTypeMatches(type, preferred) }
            return buildList {
                if (sameType >= 2) add(ColorDecomposeMode.MATERIAL_LIST)
                if (preferred == PLA_BASIC_TYPE) {
                    add(ColorDecomposeMode.CMYW)
                    add(ColorDecomposeMode.RYBW)
                }
            }
        }

    /** m_result: the chosen mode's result. */
    val result: ColorDecomposeResult? get() = decomposition.result(selected)

    /** select_mode() */
    fun select(mode: ColorDecomposeMode): ColorDecomposeDialogState = copy(selected = mode)

    /**
     * update_card_visibility() after another type: a chosen mode whose card
     * hides gives way to the first one shown.
     */
    fun shown(): ColorDecomposeDialogState {
        val shown = visible
        return if (shown.isEmpty() || selected in shown) this else copy(selected = shown.first())
    }

    /**
     * update_filament_limit_warning(): a result of two components or more
     * makes a mixed filament, and the base colours [newPhysical] adds with it
     * must fit under [maxFilaments] beside the [filamentCount] there are.
     */
    fun limitExceeded(filamentCount: Int, maxFilaments: Int, newPhysical: Int): Boolean {
        val current = result ?: return false
        return current.components.size >= 2 && filamentCount + newPhysical + 1 > maxFilaments
    }

    /** update_ok_button_state(): a card shows and the limit lets the mix be made. */
    fun canConfirm(filamentCount: Int, maxFilaments: Int, newPhysical: Int): Boolean =
        visible.isNotEmpty() && !limitExceeded(filamentCount, maxFilaments, newPhysical)

    companion object {
        /** kDecomposePlaBasicType */
        const val PLA_BASIC_TYPE = "PLA Basic"

        /** kDecomposeBambuPresetPrefix */
        const val BAMBU_PRESET_PREFIX = "Bambu "

        /** The dialog as it opens on [decomposition], its first card shown chosen. */
        fun opened(decomposition: ColorDecomposition) = ColorDecomposeDialogState(decomposition).shown()

        /** material_type_matches() */
        fun materialTypeMatches(a: String, b: String): Boolean {
            if (a.isEmpty() || b.isEmpty()) return false
            return a == b || a == "$b Basic" || b == "$a Basic"
        }

        /**
         * create_filament_selector(): "Project Filament List" with a filament
         * of each type, then "Standard Mode Recommendations" with Bambu PLA
         * Basic; the titles are msgids.
         */
        fun typeItems(names: List<String>, types: List<String>): List<DecomposeTypeItem> = buildList {
            add(DecomposeTypeItem("Project Filament List", "", title = true))
            val seen = mutableSetOf<String>()
            names.forEachIndexed { index, name ->
                val type = types.getOrElse(index) { "PLA" }
                if (seen.add(type)) add(DecomposeTypeItem(name, type))
            }
            add(DecomposeTypeItem("Standard Mode Recommendations", "", title = true))
            add(DecomposeTypeItem(BAMBU_PRESET_PREFIX + PLA_BASIC_TYPE, PLA_BASIC_TYPE))
        }
    }
}
