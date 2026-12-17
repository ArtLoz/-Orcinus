package app.orcinus.shadow.slicing.service;

/** PresetChangeAnswer: the PresetChangeAction's name, and the ids of the changes left unticked. */
parcelable PresetChangeAnswerParcel {
    String action;
    @nullable String[] unticked;
}
