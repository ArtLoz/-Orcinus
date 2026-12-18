package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.ExtruderSyncCellParcel;
import app.orcinus.shadow.slicing.service.OrcaTextParcel;

/** ExtruderSyncRow: an option of the copy, and its value in every column. */
parcelable ExtruderSyncRowParcel {
    String key;
    @nullable OrcaTextParcel[] category;
    @nullable OrcaTextParcel[] group;
    @nullable OrcaTextParcel[] label;
    @nullable ExtruderSyncCellParcel[] cells;
}
