package com.app.nfusion.globe3d.data;

import android.content.SharedPreferences;

import java.util.Arrays;

// The layer toggles, saved as one entry named "layers" in the shared preferences file
// The entry is a list with one number per layer, in the order of the indexes below: 1 is on and 0 is off, for example "1,1,0,1,1,1,1,1,1,1"
public final class LayerPrefs {
    public static final String KEY = "layers"; // Key of the saved list

    // Position of every layer in the saved list, never change these or the saved lists change meaning
    public static final int ORBITS = 0; // Orbit lines
    public static final int BELT = 1; // Asteroid belt
    public static final int COMETS = 2; // Comets
    public static final int MOONS = 3; // Major moons
    public static final int LABELS = 4; // Names next to the markers
    public static final int ATMOSPHERE = 5; // Earth's atmosphere glow
    public static final int CLOUDS = 6; // Earth's clouds
    public static final int CITY_LIGHTS = 7; // Earth's city lights
    public static final int VENUS_CLOUDS = 8; // Venus shows its clouds instead of its surface
    public static final int BLUR = 9; // Blur of the zoom, the motion, the info card and the panels
    public static final int PERFORMANCE = 10; // Performance info (FPS, memory and the frame graph), off until switched on
    private static final int COUNT = 11; // Number of layers

    // The separate keys the toggles were saved under before the list existed
    private static final String[] LEGACY_KEYS = {"layerOrbits", "layerBelt", "layerComets", "layerMoons", "layerLabels",
            "layerAtmosphere", "layerClouds", "layerCityLights", "venusClouds", "layerBlur", "layerPerformance"};

    private LayerPrefs() {
    }

    // Whether a layer is on, every layer is on until it is switched off
    public static boolean get(SharedPreferences prefs, int layer) {
        return read(prefs)[layer];
    }

    // Switch a layer on or off and save the whole list
    public static void set(SharedPreferences prefs, int layer, boolean on) {
        boolean[] values = read(prefs);
        values[layer] = on;
        StringBuilder list = new StringBuilder();
        for (int i = 0; i < COUNT; i++) {
            if (i > 0) list.append(',');
            list.append(values[i] ? '1' : '0');
        }
        SharedPreferences.Editor editor = prefs.edit().putString(KEY, list.toString());
        for (String legacyKey : LEGACY_KEYS) {
            editor.remove(legacyKey);
        }
        editor.apply();
    }

    // Read the saved list, or the old separate keys when the list was not saved yet
    private static boolean[] read(SharedPreferences prefs) {
        boolean[] values = new boolean[COUNT];
        Arrays.fill(values, true);
        values[PERFORMANCE] = false;
        String list = prefs.getString(KEY, null);
        if (list != null) {
            String[] parts = list.split(",");
            for (int i = 0; i < Math.min(parts.length, COUNT); i++) {
                values[i] = !parts[i].trim().equals("0");
            }
        } else {
            for (int i = 0; i < COUNT; i++) {
                values[i] = prefs.getBoolean(LEGACY_KEYS[i], values[i]);
            }
        }
        return values;
    }
}
