package com.app.nfusion.globe3d.data;

import com.app.nfusion.globe3d.R;

// The moons the app shows: Jupiter, Mars, Saturn, Uranus and Neptune. Each one has its own real texture
public final class MoonCatalog {

    // Everything the app needs to know about one moon
    public static final class Moon {
        public final int parent; // Body index of the planet the moon orbits
        public final String key; // Short lowercase name, the same as in the texture file tex_<key>
        public final int nameResource; // Name of the moon
        public final int factsResource; // Array with the facts shown in the info card
        public final int textureResource; // Real texture of the moon
        public final double radiusKm; // Mean radius
        public final double distanceKm; // Distance from the planet (the orbit is drawn as a circle with this radius)
        public final double periodDays; // Orbital period, negative when the moon orbits backwards (retrograde)
        public final double phaseDegrees; // Starting angle in the orbit at J2000 (illustrative, not tied to the real date)
        public final double tiltDegrees; // Tilt of the orbit plane against the equator of the planet
        public final boolean framed; // Whether the moons view zooms out far enough to show this moon
        public final boolean lumpy; // Whether the moon is small and irregular, drawn with a lumpy surface
        public final float shapeX; // Size along the line to the planet compared to the mean radius
        public final float shapeY; // Size along the poles compared to the mean radius
        public final float shapeZ; // Size along the orbit compared to the mean radius
        public final int tint; // Average color, shown until the texture of the moon is loaded
        public final boolean rim; // Whether the moon has an atmosphere that glows at the rim (Titan)

        private Moon(int parent, String key, int nameResource, int factsResource, int textureResource, double radiusKm,
                     double distanceKm, double periodDays, double phaseDegrees, double tiltDegrees, boolean framed,
                     boolean lumpy, float shapeX, float shapeY, float shapeZ, int tint, boolean rim) {
            this.parent = parent;
            this.key = key;
            this.nameResource = nameResource;
            this.factsResource = factsResource;
            this.textureResource = textureResource;
            this.radiusKm = radiusKm;
            this.distanceKm = distanceKm;
            this.periodDays = periodDays;
            this.phaseDegrees = phaseDegrees;
            this.tiltDegrees = tiltDegrees;
            this.framed = framed;
            this.lumpy = lumpy;
            this.shapeX = shapeX;
            this.shapeY = shapeY;
            this.shapeZ = shapeZ;
            this.tint = tint;
            this.rim = rim;
        }
    }

    // All moons, the first seven (Io, Europa, Ganymede, Callisto, Titan, Phobos, Deimos) keep their order
    public static final Moon[] ALL = {
        m(SolarSystemData.JUPITER, "io", R.string.io_name, R.array.io_facts, R.drawable.tex_io, 1821.6, 421800.0, 1.769138, 40.0, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFFAA9264, false),
        m(SolarSystemData.JUPITER, "europa", R.string.europa_name, R.array.europa_facts, R.drawable.tex_europa, 1560.8, 671100.0, 3.551181, 200.0, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFFB7A181, false),
        m(SolarSystemData.JUPITER, "ganymede", R.string.ganymede_name, R.array.ganymede_facts, R.drawable.tex_ganymede, 2631.2, 1070400.0, 7.154553, 300.0, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFF978C7F, false),
        m(SolarSystemData.JUPITER, "callisto", R.string.callisto_name, R.array.callisto_facts, R.drawable.tex_callisto, 2410.3, 1882700.0, 16.689018, 120.0, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFF725B3A, false),
        m(SolarSystemData.SATURN, "titan", R.string.titan_name, R.array.titan_facts, R.drawable.tex_titan, 2574.7, 1221870.0, 15.945421, 250.0, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFF9A805A, true),
        m(SolarSystemData.MARS, "phobos", R.string.phobos_name, R.array.phobos_facts, R.drawable.tex_phobos, 11.267, 9376.0, 0.31891, 60.0, 0.0, true, true, 1.2072f, 0.8288f, 1.0090f, 0xFF9A6445, false),
        m(SolarSystemData.MARS, "deimos", R.string.deimos_name, R.array.deimos_facts, R.drawable.tex_deimos, 6.2, 23463.0, 1.2624, 330.0, 0.0, true, true, 1.1905f, 0.8254f, 0.9683f, 0xFFF4EDC3, false),
        m(SolarSystemData.JUPITER, "metis", R.string.metis_name, R.array.metis_facts, R.drawable.tex_metis, 21.5, 128000.0, 0.2959, 242.6, 0.0, true, true, 1.3953f, 0.7907f, 0.9302f, 0xFF625850, false),
        m(SolarSystemData.JUPITER, "adrastea", R.string.adrastea_name, R.array.adrastea_facts, R.drawable.tex_adrastea, 8.2, 129000.0, 0.2994, 20.1, 0.0, true, true, 1.2195f, 0.8537f, 0.9756f, 0xFF939293, false),
        m(SolarSystemData.JUPITER, "amalthea", R.string.amalthea_name, R.array.amalthea_facts, R.drawable.tex_amalthea, 83.5, 181366.0, 0.4990, 157.6, 0.0, false, false, 1.4970f, 0.7665f, 0.8743f, 0xFF7A3425, false),
        m(SolarSystemData.JUPITER, "thebe", R.string.thebe_name, R.array.thebe_facts, R.drawable.tex_thebe, 49.3, 221889.0, 0.6753, 295.1, 0.0, true, true, 1.1765f, 0.8519f, 0.9939f, 0xFF828282, false),
        m(SolarSystemData.JUPITER, "himalia", R.string.himalia_name, R.array.himalia_facts, R.drawable.tex_himalia, 69.8, 11439000.0, 249.91, 72.6, 28.0, false, false, 1.0745f, 0.8596f, 0.8596f, 0xFF4F4F4F, false),
        m(SolarSystemData.JUPITER, "elara", R.string.elara_name, R.array.elara_facts, R.drawable.tex_elara, 39.95, 11710700.0, 258.89, 210.1, 28.0, false, false, 1.0f, 1.0f, 1.0f, 0xFF393939, false),
        m(SolarSystemData.JUPITER, "pandia", R.string.pandia_name, R.array.pandia_facts, R.drawable.tex_pandia, 1.5, 11479600.0, 251.23, 347.6, 29.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF626262, false),
        m(SolarSystemData.JUPITER, "lysithea", R.string.lysithea_name, R.array.lysithea_facts, R.drawable.tex_lysithea, 21.1, 11699100.0, 258.50, 125.1, 28.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF8C4444, false),
        m(SolarSystemData.JUPITER, "leda", R.string.leda_name, R.array.leda_facts, R.drawable.tex_leda, 10.75, 11145200.0, 240.33, 262.6, 28.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF5C5C5C, false),
        m(SolarSystemData.JUPITER, "dia", R.string.dia_name, R.array.dia_facts, R.drawable.tex_dia, 2.0, 12257900.0, 277.25, 40.1, 29.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF737373, false),
        m(SolarSystemData.JUPITER, "carpo", R.string.carpo_name, R.array.carpo_facts, R.drawable.tex_carpo, 1.5, 17039500.0, 454.40, 177.6, 53.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF2F2F2F, false),
        m(SolarSystemData.JUPITER, "mneme", R.string.mneme_name, R.array.mneme_facts, R.drawable.tex_mneme, 1.0, 20815800.0, -613.61, 315.1, 32.0, false, true, 1.0f, 1.0f, 1.0f, 0xFFBABABA, false),
        m(SolarSystemData.JUPITER, "praxidike", R.string.praxidike_name, R.array.praxidike_facts, R.drawable.tex_praxidike, 3.5, 20931100.0, -618.72, 92.7, 32.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF939393, false),
        m(SolarSystemData.JUPITER, "autonoe", R.string.autonoe_name, R.array.autonoe_facts, R.drawable.tex_autonoe, 2.0, 23785200.0, -749.61, 230.2, 29.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF474745, false),
        m(SolarSystemData.JUPITER, "callirhoe", R.string.callirhoe_name, R.array.callirhoe_facts, R.drawable.tex_callirhoe, 4.8, 23789400.0, -749.79, 7.7, 35.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF292826, false),
        m(SolarSystemData.JUPITER, "kallichore", R.string.kallichore_name, R.array.kallichore_facts, R.drawable.tex_kallichore, 1.9, 23017100.0, -713.59, 145.2, 15.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF716A64, false),
        m(SolarSystemData.JUPITER, "kalyke", R.string.kalyke_name, R.array.kalyke_facts, R.drawable.tex_kalyke, 3.45, 23298000.0, -726.70, 282.7, 15.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF7F7F7F, false),
        m(SolarSystemData.JUPITER, "carme", R.string.carme_name, R.array.carme_facts, R.drawable.tex_carme, 23.35, 23139200.0, -719.28, 60.2, 15.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF333230, false),
        m(SolarSystemData.SATURN, "pan", R.string.pan_name, R.array.pan_facts, R.drawable.tex_pan, 14.1, 133600.0, 0.57505, 197.7, 0.0, true, true, 1.2411f, 0.7447f, 0.9929f, 0xFF818181, false),
        m(SolarSystemData.SATURN, "daphnis", R.string.daphnis_name, R.array.daphnis_facts, R.drawable.tex_daphnis, 3.8, 136500.0, 0.59408, 335.2, 0.0, true, true, 1.2895f, 0.7368f, 1.1053f, 0xFF6C6C6C, false),
        m(SolarSystemData.SATURN, "atlas", R.string.atlas_name, R.array.atlas_facts, R.drawable.tex_atlas, 15.1, 137700.0, 0.60460, 112.7, 0.0, true, true, 1.3576f, 0.6291f, 1.1589f, 0xFF848484, false),
        m(SolarSystemData.SATURN, "prometheus", R.string.prometheus_name, R.array.prometheus_facts, R.drawable.tex_prometheus, 43.1, 139400.0, 0.61588, 250.2, 0.0, true, true, 1.5893f, 0.6497f, 0.9397f, 0xFFDBDBDB, false),
        m(SolarSystemData.SATURN, "pandora", R.string.pandora_name, R.array.pandora_facts, R.drawable.tex_pandora, 40.7, 141700.0, 0.63137, 27.7, 0.0, true, true, 1.2776f, 0.7862f, 0.9951f, 0xFF969696, false),
        m(SolarSystemData.SATURN, "epimetheus", R.string.epimetheus_name, R.array.epimetheus_facts, R.drawable.tex_epimetheus, 58.1, 151400.0, 0.69701, 165.2, 0.0, true, true, 1.1188f, 0.9122f, 0.9811f, 0xFF837E79, false),
        m(SolarSystemData.SATURN, "janus", R.string.janus_name, R.array.janus_facts, R.drawable.tex_janus, 89.5, 151500.0, 0.69735, 302.7, 0.0, true, false, 1.1341f, 0.8547f, 1.0335f, 0xFFB4B4B4, false),
        m(SolarSystemData.SATURN, "mimas", R.string.mimas_name, R.array.mimas_facts, R.drawable.tex_mimas, 198.2, 186000.0, 0.94242, 80.3, 0.0, true, false, 1.0494f, 0.9612f, 0.9914f, 0xFFA68A80, false),
        m(SolarSystemData.SATURN, "methone", R.string.methone_name, R.array.methone_facts, R.drawable.tex_methone, 1.45, 194700.0, 1.00955, 217.8, 0.0, true, true, 1.3793f, 0.8276f, 0.8966f, 0xFFB0B0AF, false),
        m(SolarSystemData.SATURN, "enceladus", R.string.enceladus_name, R.array.enceladus_facts, R.drawable.tex_enceladus, 252.1, 238400.0, 1.37022, 355.3, 0.0, true, false, 1.0175f, 0.9857f, 0.9976f, 0xFFB1AEA9, false),
        m(SolarSystemData.SATURN, "tethys", R.string.tethys_name, R.array.tethys_facts, R.drawable.tex_tethys, 531.1, 294619.0, 1.887802, 132.8, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFF8E7A6D, false),
        m(SolarSystemData.SATURN, "dione", R.string.dione_name, R.array.dione_facts, R.drawable.tex_dione, 561.4, 377700.0, 2.73692, 270.3, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFFC9A863, false),
        m(SolarSystemData.SATURN, "rhea", R.string.rhea_name, R.array.rhea_facts, R.drawable.tex_rhea, 763.8, 527200.0, 4.51750, 47.8, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFFA68C6A, false),
        m(SolarSystemData.SATURN, "hyperion", R.string.hyperion_name, R.array.hyperion_facts, R.drawable.tex_hyperion, 135.0, 1481500.0, 21.2767, 185.3, 0.0, true, false, 1.3333f, 0.7593f, 0.9852f, 0xFF998A67, false),
        m(SolarSystemData.SATURN, "iapetus", R.string.iapetus_name, R.array.iapetus_facts, R.drawable.tex_iapetus, 734.3, 3561700.0, 79.3310, 322.8, 8.0, false, false, 1.0153f, 0.9696f, 1.0153f, 0xFF826C56, false),
        m(SolarSystemData.SATURN, "kiviuq", R.string.kiviuq_name, R.array.kiviuq_facts, R.drawable.tex_kiviuq, 8.5, 11307400.0, 448.91, 100.3, 48.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF494948, false),
        m(SolarSystemData.SATURN, "albiorix", R.string.albiorix_name, R.array.albiorix_facts, R.drawable.tex_albiorix, 14.3, 16329200.0, 779.07, 237.8, 37.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF3F3D3C, false),
        m(SolarSystemData.SATURN, "siarnaq", R.string.siarnaq_name, R.array.siarnaq_facts, R.drawable.tex_siarnaq, 19.65, 17881100.0, 892.68, 15.3, 48.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF413D3A, false),
        m(SolarSystemData.SATURN, "phoebe", R.string.phoebe_name, R.array.phoebe_facts, R.drawable.tex_phoebe, 106.5, 12929400.0, -550.30, 152.8, 5.0, false, false, 1.0282f, 0.9577f, 1.0188f, 0xFF565656, false),
        m(SolarSystemData.SATURN, "ymir", R.string.ymir_name, R.array.ymir_facts, R.drawable.tex_ymir, 9.5, 22955600.0, -1298.68, 290.4, 8.0, false, true, 1.0f, 1.0f, 1.0f, 0xFF454545, false),
        m(SolarSystemData.URANUS, "cordelia", R.string.cordelia_name, R.array.cordelia_facts, R.drawable.tex_cordelia, 19.8, 49755.0, 0.3347, 67.9, 0.0, true, true, 1.2626f, 0.9091f, 0.9091f, 0xFFA7A7A7, false),
        m(SolarSystemData.URANUS, "cressida", R.string.cressida_name, R.array.cressida_facts, R.drawable.tex_cressida, 39.5, 61770.0, 0.4639, 205.4, 0.0, true, true, 1.1646f, 0.9367f, 0.9367f, 0xFF7A7A7A, false),
        m(SolarSystemData.URANUS, "cupid", R.string.cupid_name, R.array.cupid_facts, R.drawable.tex_cupid, 8.9, 74396.0, 0.6125, 342.9, 0.0, true, true, 1.0f, 1.0f, 1.0f, 0xFFDBAE90, false),
        m(SolarSystemData.URANUS, "puck", R.string.puck_name, R.array.puck_facts, R.drawable.tex_puck, 81.0, 86004.0, 0.76183, 120.4, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFF7C7C7C, false),
        m(SolarSystemData.URANUS, "miranda", R.string.miranda_name, R.array.miranda_facts, R.drawable.tex_miranda, 235.8, 129846.0, 1.4135, 257.9, 0.0, true, false, 1.0199f, 0.9881f, 0.9924f, 0xFFC1C1C1, false),
        m(SolarSystemData.URANUS, "ariel", R.string.ariel_name, R.array.ariel_facts, R.drawable.tex_ariel, 578.9, 190929.0, 2.5204, 35.4, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFF8B7B66, false),
        m(SolarSystemData.URANUS, "umbriel", R.string.umbriel_name, R.array.umbriel_facts, R.drawable.tex_umbriel, 582.4, 265986.0, 4.1442, 172.9, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFFA69991, false),
        m(SolarSystemData.URANUS, "titania", R.string.titania_name, R.array.titania_facts, R.drawable.tex_titania, 788.4, 436298.0, 8.7059, 310.4, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFF8C8279, false),
        m(SolarSystemData.URANUS, "oberon", R.string.oberon_name, R.array.oberon_facts, R.drawable.tex_oberon, 761.4, 583511.0, 13.463, 87.9, 0.0, true, false, 1.0f, 1.0f, 1.0f, 0xFF807775, false),
        m(SolarSystemData.URANUS, "sycorax", R.string.sycorax_name, R.array.sycorax_facts, R.drawable.tex_sycorax, 78.5, 12193200.0, -1286.0, 225.4, 23.0, false, false, 1.0f, 1.0f, 1.0f, 0xFFA07E6D, false),
        m(SolarSystemData.NEPTUNE, "proteus", R.string.proteus_name, R.array.proteus_facts, R.drawable.tex_proteus, 210.0, 117647.0, 1.12231, 2.9, 0.0, true, false, 1.0381f, 0.9571f, 0.9905f, 0xFF3D3D3D, false),
        m(SolarSystemData.NEPTUNE, "triton", R.string.triton_name, R.array.triton_facts, R.drawable.tex_triton, 1352.6, 354758.0, -5.876854, 140.4, 23.0, true, false, 1.0f, 1.0f, 1.0f, 0xFFBDA093, false),
        m(SolarSystemData.NEPTUNE, "nereid", R.string.nereid_name, R.array.nereid_facts, R.drawable.tex_nereid, 170.0, 5513782.0, 360.1336, 278.0, 7.0, false, false, 1.0f, 1.0f, 1.0f, 0xFF8D7862, false),
    };

    // Not instantiable, only static data
    private MoonCatalog() {
    }

    // Create one moon
    private static Moon m(int parent, String key, int nameResource, int factsResource, int textureResource, double radiusKm,
                          double distanceKm, double periodDays, double phaseDegrees, double tiltDegrees, boolean framed,
                          boolean lumpy, float shapeX, float shapeY, float shapeZ, int tint, boolean rim) {
        return new Moon(parent, key, nameResource, factsResource, textureResource, radiusKm, distanceKm, periodDays,
                phaseDegrees, tiltDegrees, framed, lumpy, shapeX, shapeY, shapeZ, tint, rim);
    }
}
