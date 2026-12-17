package app.orcinus.shadow.domain.plate

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Plater::priv::show_xray: the canvas menu's "X-Ray", which the Prepare
 * page's 3D views draw the volumes see-through with and the preview's menu
 * shows; one for the whole app as long as it runs, not kept in OrcaSlicer.conf
 * (Plater::toggle_show_xray()).
 */
class XrayViewStore {
    private val state = MutableStateFlow(false)
    val shown: StateFlow<Boolean> = state.asStateFlow()

    /** Plater::toggle_show_xray() */
    fun toggle() = state.update { !it }
}
