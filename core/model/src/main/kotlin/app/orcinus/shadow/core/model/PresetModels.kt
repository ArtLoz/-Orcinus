package app.orcinus.shadow.core.model

/** The sections of OrcaSlicer's preset combo boxes. */
enum class PresetGroup {
    /** "User presets" */
    USER,

    /** "Bundle presets": presets of a subscribed preset bundle. */
    BUNDLE,

    /** "System presets" */
    SYSTEM,

    /** "Project-inside presets": the presets an opened project brought. */
    PROJECT,

    /** "Unsupported presets": incompatible with the printer; listed, not selectable. */
    UNSUPPORTED,
}

/** An entry of a preset combo box of OrcaSlicer's sidebar, in the combo box's order. */
data class PresetListItem(
    /** What choosing the entry selects: the preset name, or for a system printer its printer model. */
    val name: String,
    /** The text the combo box shows. */
    val label: String,
    val group: PresetGroup,
    /** The submenu: the vendor of a system filament, the bundle of a bundle preset; empty for none. */
    val subgroup: String,
    val selected: Boolean,
    /** The submenu is one of OrcaSlicer's msgids ("Custom", "Unspecified", "Project", "Unsupported"). */
    val subgroupMsgid: Boolean = false,
    /**
     * PresetComboBox::get_bmp(preset): the default colour of a filament
     * ("#RRGGBB"), whose square the entry shows; empty for none.
     */
    val color: String = "",
)

/** The presets OrcaSlicer's sidebar offers, for the selection its app configuration remembers. */
data class Presets(
    /** The selected printer, first filament, and process. */
    val selection: SlicingProfileSelection,
    /** OrcaSlicer would run its Setup Wizard: nothing was set up yet, or only default printers are installed. */
    val setupRequired: Boolean,
    val printers: List<PresetListItem>,
    val filaments: List<PresetListItem>,
    val processes: List<PresetListItem>,
    /**
     * TabPresetComboBox::update() of the printer and filament tabs: every
     * visible preset by its own name, without the sidebar's printer models.
     */
    val tabPrinters: List<PresetListItem> = emptyList(),
    val tabFilaments: List<PresetListItem> = emptyList(),
    /** project_config's filament_colour: the colour of every filament of the plate, "#RRGGBB". */
    val filamentColors: List<String> = emptyList(),
    /**
     * project_config's filament_multi_colour as it is: the colours of every
     * filament, space separated ("#RRGGBB" or "#RRGGBBAA").
     */
    val filamentMultiColors: List<String> = emptyList(),
    /** project_config's filament_colour_type as it is: "0" where a filament's colours fade, "1" where they stand apart. */
    val filamentColorTypes: List<String> = emptyList(),
    /** filament_type of every filament of the plate ("PLA", "PETG" ...), in the same order. */
    val filamentTypes: List<String> = emptyList(),
    /** DynamicPrintConfig::get_filament_type()'s displayed type of every filament ("Sup.PLA" for a support PLA). */
    val filamentDisplayTypes: List<String> = emptyList(),
    /** The nozzle diameters of the selected printer model, "0.4". */
    val nozzleDiameters: List<String>,
    /** The nozzle diameter of the selected printer. */
    val nozzleDiameter: String,
    /**
     * The plate types the selected printer model supports (curr_bed_type), as
     * the sidebar's plate type combo box and PlateSettingsDialog list them.
     */
    val bedTypes: List<BedTypeChoice> = emptyList(),
    /** The plate type the project prints on (project_config's curr_bed_type), one of [bedTypes]' values. */
    val bedType: String = "",
    /** The sidebar chooses the plate type: a Bambu Lab printer, or one that supports several (support_multi_bed_types). */
    val bedTypeSelectable: Boolean = false,
    /** PlateSettingsDialog chooses a plate's own type: a Bambu Lab printer. */
    val plateBedTypeSelectable: Boolean = false,
    /**
     * Sidebar::should_show_SEMM_buttons(): one extruder printing several
     * materials, or a Bambu Lab printer, whose sidebar adds filaments, and
     * with several takes them away, merges them and edits their flushing
     * volumes; another printer's filaments stay as many as its extruders.
     */
    val multiMaterialButtons: Boolean = false,
    /** printer_structure is i3: the arrangement aligns to the Y axis (Sidebar::update_presets()). */
    val i3Structure: Boolean = false,
    /** The process preset prints by object (GUI_App::global_print_sequence()), which picks the arrange settings. */
    val sequentialPrint: Boolean = false,
    /** The printer's min_layer_height of each extruder, which get_min_layer_height() of the object list reads. */
    val minLayerHeights: List<Double> = emptyList(),
    /** Sidebar::update_printer_thumbnail(): the cover picture of the printer's model; empty for the placeholder. */
    val printerCover: String = "",
    /** label_nozzle_type: the nozzle type of the first extruder ("Hardened Steel" ...), "-" for none known. */
    val nozzleType: String = "",
    /** PresetBundle::get_printer_extruder_count() */
    val extruderCount: Int = 1,
    /** pellet_modded_printer: the printer prints pellets, which the filament section is titled after. */
    val pelletPrinter: Boolean = false,
    /**
     * PresetBundle::num_physical_filaments(): the filaments of the plate that
     * are real ones come first, as many as this; the mixed ones follow.
     */
    val physicalFilaments: Int = 0,
    /** The mixed filaments of the plate, as the sidebar lists them. */
    val mixedFilaments: List<MixedFilamentSlot> = emptyList(),
    /**
     * An IDEX/IQEX printer (is_imex): the modes a plate can be set to, in the
     * order the plate's mode icon cycles them, Primary first; empty for
     * another printer.
     */
    val imexModes: List<ImexModeChoice> = emptyList(),
    /** imex_parallel_mode of the process preset, which a plate on Primary prints in. */
    val imexProcessMode: String = "",
    /**
     * effective_physical_extruder_map() of an IDEX/IQEX printer: the physical
     * head of every nozzle slot, which a head's filament is resolved with
     * (resolve_filament_for_head()); empty for another printer.
     */
    val imexPhysicalExtruderMap: List<Int> = emptyList(),
    /**
     * Sidebar::priv::layout_printer(): the left and right cards of a Bambu Lab
     * printer with two extruders, extruder 0 left; the one card of another
     * printer whose nozzle has flow variants; none otherwise.
     */
    val extruderCards: List<ExtruderCard> = emptyList(),
)

/**
 * An ExtruderGroup of the sidebar's printer section, as Sidebar::update_presets()
 * fills it for the selected printer.
 */
data class ExtruderCard(
    /** The extruder its combo boxes edit; -1 for the card of a printer that is not a dual one. */
    val extruder: Int,
    /** Its title, an OrcaSlicer msgid: "Left Nozzle", "Right Nozzle", "Main Nozzle", "Nozzle" ... */
    val title: String,
    /** combo_diameter of a dual card: the printer variants of the model with the extruder's own nozzle. */
    val diameters: List<String> = emptyList(),
    /** The one it selects, "" for none. */
    val diameter: String = "",
    /** combo_flow: the nozzle volume types the extruder offers. */
    val flowTypes: List<NozzleFlowType> = emptyList(),
    /** The NozzleVolumeType project_config's nozzle_volume_type selects, -1 for none. */
    val flowType: Int = -1,
    /** The card shows combo_flow: the printer has flow variants. */
    val flowShown: Boolean = false,
    /** The AMS of four slots and of one slot installed on a dual card's extruder (AMSCountPopupWindow). */
    val ams4: Int = 0,
    val ams1: Int = 0,
)

/** A nozzle volume type of combo_flow: its NozzleVolumeType value and label (an msgid). */
data class NozzleFlowType(val value: Int, val label: String)

/**
 * A point of a mixed filament's gradient curve (GradientAnchor of
 * FilamentMixer.hpp): [x] the height from 0 to 1, [y] the first component's
 * share, between 0.1 and 0.9, and the tangents a user bent it to, NaN for the
 * ones the curve derives.
 */
data class GradientPoint(val x: Double, val y: Double, val tangentIn: Double = Double.NaN, val tangentOut: Double = Double.NaN)

/**
 * MixedFilamentResult of OrcaSlicer's MixedFilamentDialog: two or three
 * physical filaments printed in alternating sublayers.
 */
data class MixedFilament(
    /** The physical filaments, numbered from 1; 0 for a component not chosen yet. */
    val components: List<Int>,
    /** The share of each, in percent, summing to 100. */
    val ratios: List<Int>,
    /** A blend that changes with the height (two components only). */
    val gradient: Boolean = false,
    /** 0: from the first component's 90 % at the bottom to 10 % at the top; 1: the other way. */
    val gradientDirection: Int = 0,
    /** The gradient runs over each part's own height rather than the plate's. */
    val perPartGradient: Boolean = false,
    /** A custom curve of the first component's share over the height; empty for the straight line. */
    val gradientCurve: List<GradientPoint> = emptyList(),
)

/** A mixed filament of the plate, as Sidebar::update_mixed_filament_list() shows it. */
data class MixedFilamentSlot(
    /** Its slot among all filaments of the plate, from 0. */
    val slot: Int,
    val mix: MixedFilament,
    /** A component was deleted or is of another type than the others. */
    val broken: Boolean = false,
    /** The colours of a gradient from the bottom up; empty for one blend. */
    val ramp: List<String> = emptyList(),
)

/** A blend MixedFilamentDialog's "Mixing Recommendations" offer. */
data class MixedFilamentRecommendation(
    val components: List<Int>,
    val ratios: List<Int>,
    val color: String,
    /** The components' names joined by " + ". */
    val names: String,
)

/** What MixedFilamentDialog shows for a mix as it is edited. */
data class MixedFilamentPreview(
    /** The blended colour, "#RRGGBB". */
    val color: String,
    /** A two-colour gradient's colours from the bottom up. */
    val ramp: List<String> = emptyList(),
    /** A component is not chosen yet: OK waits for it. */
    val hasUnselected: Boolean = false,
    /** With components of several types, the components ([mismatchedSlots]) of each type. */
    val mismatchedTypes: List<String> = emptyList(),
    val mismatchedSlots: List<List<Int>> = emptyList(),
    val recommendations: List<MixedFilamentRecommendation> = emptyList(),
) {
    /** update_ok_button_state() */
    val canConfirm: Boolean get() = !hasUnselected && mismatchedTypes.size <= 1
}

/** A plate type: curr_bed_type's [value] and OrcaSlicer's [label] for it. */
data class BedTypeChoice(val value: String, val label: String)

/**
 * A preset a settings tab edits with unsaved changes, as OrcaSlicer's
 * UnsavedChangesDialog lists it when a project is created or another one is
 * loaded. A preset that [canOverwrite] is saved under its own [name]; any
 * other is saved under a name the user gives, which the dialog suggests as
 * [saveName].
 */
data class DirtyPreset(
    val kind: PresetKind,
    val name: String,
    val canOverwrite: Boolean,
    val saveName: String,
    val saveNameCopySuffix: Boolean,
    val changes: List<PresetChange>,
)

sealed interface DirtyPresetsOutcome {
    data class Success(val presets: List<DirtyPreset>) : DirtyPresetsOutcome

    data class Failure(val message: String) : DirtyPresetsOutcome
}

sealed interface PresetsOutcome {
    data class Success(val presets: Presets) : PresetsOutcome

    /**
     * Nothing was selected: the edited preset of [kind], [presetName], has
     * unsaved changes. The app asks what happens to them and selects again
     * with the answers to this question and the ones before it
     * ([PresetChangeAnswer]).
     */
    data class UnsavedChanges(
        val presets: Presets,
        val kind: PresetKind,
        val changes: List<PresetChange>,
        val canTransfer: Boolean,
        /** The name the dialog's Save button suggests. */
        val saveName: String,
        val saveNameCopySuffix: Boolean,
        /** Save keeps the preset's own name, [saveName], without asking one. */
        val saveCanOverwrite: Boolean = false,
        val presetName: String = "",
        /**
         * The preset depends on the printer that is left for one of other
         * extruder variants: the ids of the changes Transfer leaves behind,
         * the values of the variants. It warns "Use Modified Value" when one
         * of them is ticked.
         */
        val transferDropped: List<String> = emptyList(),
        /** Cancel goes on with the selection: the preset depends on the selected one, which keeps it. */
        val cancelSelects: Boolean = false,
    ) : PresetsOutcome

    data class Failure(val message: String) : PresetsOutcome
}

/** What a choice in OrcaSlicer's sidebar selects. */
sealed interface PresetChoice {
    /** A printer preset; the process and filament the printer used last come with it. */
    data class Printer(val preset: ProfileId) : PresetChoice

    /** A system printer model, with the nozzle of the selected printer when it has one. */
    data class PrinterModel(val model: String) : PresetChoice

    /** Another nozzle diameter of the selected printer model. */
    data class NozzleDiameter(val diameter: String) : PresetChoice

    /**
     * The diameters the left and right cards of a Bambu Lab printer with two
     * extruders show (Sidebar::priv::switch_diameter(false)): equal ones
     * select the printer of that variant, different ones go into the edited
     * printer's nozzle_diameter as an unsaved change.
     */
    data class ExtruderDiameters(val diameters: List<String>) : PresetChoice

    /** A filament preset as the filament tab selects it: the slot it edits takes it, or the only one. */
    data class Filament(val preset: ProfileId) : PresetChoice

    data class Process(val preset: ProfileId) : PresetChoice

    /**
     * The preset of the only filament, chosen in the combo box of its slot: the
     * slot takes the preset's colour, then the filament tab selects it.
     */
    data class SlotFilament(val preset: ProfileId) : PresetChoice

    /**
     * The edit button of filament slot [slot] (Sidebar::edit_filament()): the
     * filament tab selects the slot's preset and edits that slot.
     */
    data class EditFilament(val slot: Int) : PresetChoice
}

/** A printer model the Setup Wizard offers. */
data class SetupPrinterModel(
    /** The vendor bundle, for example "Creality". */
    val vendor: String,
    /** The model id, for example "Creality K2 Plus". */
    val id: String,
    val name: String,
    val nozzleDiameters: List<String>,
    /** Filament presets the wizard selects with the model. */
    val defaultMaterials: List<String>,
    /** The model's picture in the engine's resources. */
    val cover: String,
    /** The nozzle diameters already installed; empty for a model that is not. */
    val installedNozzles: List<String>,
)

sealed interface SetupPrintersOutcome {
    data class Success(val models: List<SetupPrinterModel>) : SetupPrintersOutcome

    data class Failure(val message: String) : SetupPrintersOutcome
}

/** A filament preset the Setup Wizard offers for the printer models chosen on its printer page. */
data class SetupFilament(
    val name: String,
    val vendor: String,
    val type: String,
    /** Indices of the chosen printer models the filament is for; empty for every printer. */
    val models: List<Int>,
    /** Installed, or a default material of a chosen model. */
    val selected: Boolean,
)

sealed interface SetupFilamentsOutcome {
    data class Success(val filaments: List<SetupFilament>) : SetupFilamentsOutcome

    data class Failure(val message: String) : SetupFilamentsOutcome
}
