package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.OrcaTextParcel;

/** ExtruderSyncCell: an option's value in the column of an extruder. */
parcelable ExtruderSyncCellParcel {
    int index;
    boolean copies;
    @nullable OrcaTextParcel[] value;
}
