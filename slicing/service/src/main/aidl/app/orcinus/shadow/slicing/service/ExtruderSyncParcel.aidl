package app.orcinus.shadow.slicing.service;

import app.orcinus.shadow.slicing.service.ExtruderSyncRowParcel;
import app.orcinus.shadow.slicing.service.OrcaTextParcel;

/** ExtruderSyncOutcome: what the copy button's dialog offers (Tab::sync_excluder()). */
parcelable ExtruderSyncParcel {
    /** Why it could not be described; null on success. */
    @nullable String error;
    @nullable String[] columns;
    int source;
    @nullable OrcaTextParcel[] title;
    @nullable OrcaTextParcel[] header;
    @nullable ExtruderSyncRowParcel[] rows;
}
