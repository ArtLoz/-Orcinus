package app.orcinus.shadow.slicing.service;

/** PlateDescriptionOutcome flattened; a non-null error means failure. Points are x, y pairs. */
parcelable PlateDescriptionParcel {
    @nullable String error;
    @nullable double[] printableArea;
    double printableHeight;
    @nullable double[] plateTriangles;
    @nullable double[] excludeTriangles;
    @nullable double[] thinGridLines;
    @nullable double[] boldGridLines;
    @nullable String bedModel;
    @nullable String bedTexture;
    /** Red, green, blue, alpha. */
    @nullable float[] filamentColor;
    /** BuildVolumeShape name, and the circle of a circular bed: x, y, radius. */
    @nullable String buildVolumeShape;
    @nullable double[] circle;
    /** The mesh of the printer's hotend, the preview's tool marker. */
    @nullable String hotendModel;
    /** The bed is drawn grey for want of a model (Bed3D::render_default()). */
    boolean defaultBed;
    /** A Bambu Lab plate shows the pictures of its plate type, each its BedLogoKind name, plate type, rectangle (x, y, width, height) and PNG. */
    boolean bedTypeLogo;
    @nullable String[] logoKinds;
    @nullable String[] logoBedTypes;
    @nullable double[] logoRects;
    @nullable String[] logoTextures;
    /** The IDEX/IQEX zones: each one's mode, ImexZoneKind name and corner count; the corners, x and y; and the ImexVizTheme name. */
    @nullable String[] imexZoneModes;
    @nullable String[] imexZoneKinds;
    @nullable int[] imexZoneCounts;
    @nullable double[] imexZoneTriangles;
    @nullable String imexTheme;
}
