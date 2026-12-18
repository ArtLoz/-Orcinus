package app.orcinus.shadow.slicing.service;

/** describe_object_masses(): what the center of mass markers weigh of every object, in its own coordinates. */
parcelable ObjectMassesParcel {
    /** Per object: 1 for an assembly, and its solid count. */
    @nullable int[] assembly;
    @nullable int[] solidCounts;
    /** Per solid: mass, volume, center x, y, z and the spread row by row. */
    @nullable double[] solids;
    /** Per solid: its hull's point count, the points' x and y, and its z range. */
    @nullable int[] hullCounts;
    @nullable double[] hulls;
    @nullable double[] zRanges;
}
