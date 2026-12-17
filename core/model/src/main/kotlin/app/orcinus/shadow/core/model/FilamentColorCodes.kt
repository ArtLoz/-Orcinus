package app.orcinus.shadow.core.model

/*
 * Bambu Lab's official filament colours (EncodedFilament.hpp,
 * resources/profiles/BBL/filament/filaments_color_codes.json), which
 * FilamentPickerDialog offers for the filament of a sidebar slot.
 */

/** FilamentColor::ColorType */
enum class FilamentColorType {
    SINGLE,
    MULTI,
    GRADIENT,
}

/** A colour of the catalogue (FilamentColorCode). */
data class FilamentColorCode(
    /** fila_color_code, e.g. "10300". */
    val code: String,
    /** The FilamentColor's colours, "#RRGGBBAA" in the order its set keeps them (by hue, saturation, value and alpha). */
    val colors: List<String>,
    val type: FilamentColorType,
    /** fila_color_name: the name by language code ("en", "de", ...). */
    val names: Map<String, String>,
) {
    /**
     * FilamentColorCode::GetFilaColorName(): the name in the app's [language]
     * ("uk_UA" goes by "uk"), or else the English one; null where neither is
     * (_L("Unknown")).
     */
    fun name(language: String): String? = names[language.substringBefore('_')]?.takeIf(String::isNotEmpty) ?: names["en"]
}

/** What PlaterPresetComboBox's clr_picker hands FilamentPickerDialog for the filament of a slot. */
data class FilamentColorCodes(
    /** fila_type: the combo box's value without the modified mark. */
    val filamentType: String,
    /** is_official: the preset's name starts with "Bambu", and the dialog is offered instead of ColorPickerDialog. */
    val official: Boolean,
    /** get_cur_color_info(): the slot's colours, as [FilamentColorCode.colors], and their type. */
    val currentColors: List<String>,
    val currentType: FilamentColorType,
    /**
     * The catalogue's colours of the preset's filament, in the order the
     * dialog's grid shows them; none: IsDataLoaded() is false, and the
     * general colour picker opens instead.
     */
    val codes: List<FilamentColorCode>,
    /** GetColorCode() of the slot's colours: their entry of [codes], or -1. */
    val currentCode: Int = -1,
) {
    /** IsDataLoaded() */
    val dataLoaded: Boolean get() = codes.isNotEmpty()
}

sealed interface FilamentColorCodesOutcome {
    data class Success(val codes: FilamentColorCodes) : FilamentColorCodesOutcome

    data class Failure(val message: String) : FilamentColorCodesOutcome
}
