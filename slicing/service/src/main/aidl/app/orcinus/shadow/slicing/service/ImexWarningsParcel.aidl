package app.orcinus.shadow.slicing.service;

/** collect_imex_warnings() of the plates asked for: every plate's count of warnings, then the warnings one after another. */
parcelable ImexWarningsParcel {
    @nullable int[] counts;
    @nullable String[] texts;
}
