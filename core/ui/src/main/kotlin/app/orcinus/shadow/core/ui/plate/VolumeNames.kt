package app.orcinus.shadow.core.ui.plate

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.orcinus.shadow.core.model.PlateObject
import app.orcinus.shadow.core.model.VolumeType
import app.orcinus.shadow.core.model.volumeAt
import app.orcinus.shadow.core.ui.R
import app.orcinus.shadow.core.ui.displayName
import app.orcinus.shadow.core.ui.orca.orcaString

/**
 * ObjectDataViewModel names a volume of the object by its own name, the one
 * at [at] here; the object's own mesh is named after the object unless the
 * file named it.
 */
@Composable
fun PlateObject.volumeName(at: Int): String {
    val part = volumeAt(at) ?: return displayName()
    return when {
        at == 0 -> part.name.ifEmpty { displayName() }
        // A volume of no shape that has no name of its own goes by its object's.
        part.shape.isEmpty() -> part.name.ifEmpty { displayName() }
        else -> part.name.ifEmpty { partName(part.type, stringResource(shapeName(part.shape))) }
    }
}

/** What a row of the list calls a part of an object (ObjectDataViewModel) of the [shape] named so. */
@Composable
private fun partName(type: VolumeType, shape: String): String = when (type) {
    VolumeType.PART -> stringResource(R.string.object_part_name, shape)
    VolumeType.NEGATIVE -> stringResource(R.string.object_part_negative, shape)
    VolumeType.MODIFIER -> stringResource(R.string.object_part_modifier, shape)
    VolumeType.SUPPORT_BLOCKER -> stringResource(R.string.object_part_support_blocker, shape)
    VolumeType.SUPPORT_ENFORCER -> stringResource(R.string.object_part_support_enforcer, shape)
    // A Precise Seam modifier by its subtype, as the "Precise Seam Type" submenu names it.
    VolumeType.PRECISE_SEAM_CENTER,
    VolumeType.PRECISE_SEAM_LEFT,
    VolumeType.PRECISE_SEAM_RIGHT,
    VolumeType.PRECISE_SEAM_ENFORCED,
    VolumeType.PRECISE_SEAM_BLOCKED,
    VolumeType.PRECISE_SEAM_NEUTRAL,
    -> "${orcaString(PRECISE_SEAM_TYPES.getValue(type))} ($shape)"
}
