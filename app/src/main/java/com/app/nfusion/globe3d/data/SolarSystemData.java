package com.app.nfusion.globe3d.data;


// Real solar system data and the position math that drives the simulation clock
public final class SolarSystemData {

    // Static constants - Body indices (shared by the camera target, the renderer and the info dialog)
    public static final int SUN = 0; // Index of the Sun
    public static final int MERCURY = 1; // Index of Mercury
    public static final int VENUS = 2; // Index of Venus
    public static final int EARTH = 3; // Index of Earth
    public static final int MOON = 4; // Index of the Moon
    public static final int MARS = 5; // Index of Mars
    public static final int JUPITER = 6; // Index of Jupiter
    public static final int SATURN = 7; // Index of Saturn
    public static final int URANUS = 8; // Index of Uranus
    public static final int NEPTUNE = 9; // Index of Neptune
    public static final int BODY_COUNT = 10; // Number of bodies
    public static final int SOLAR_SYSTEM = 10; // Index of the Solar System view, a camera target that is not a body
    public static final int MOON_FIRST = 11; // Index of the first major moon, moons are camera targets reached by tapping
    public static final int MOON_COUNT = 58; // Number of moons of Mars, Jupiter, Saturn, Uranus and Neptune, listed in MoonCatalog
    public static final int ALL_TARGET_COUNT = 69; // Number of camera targets including the moons

    // Static constants - Units and time
    public static final double KM_PER_UNIT = 1000.0; // One render unit is 1000 km
    public static final double UNITS_PER_AU = 149597.8707; // Render units in one astronomical unit
    public static final double J2000 = 2451545.0; // Julian date of the J2000.0 epoch
    public static final double DAYS_PER_CENTURY = 36525.0; // Days in a Julian century
    public static final double UNIX_EPOCH_JULIAN_DATE = 2440587.5; // Julian date of 1970-01-01 00:00 UTC
    public static final double SECONDS_PER_DAY = 86400.0; // Seconds in a day
    public static final long MIN_MILLIS = 631_152_000_000L; // Earliest simulated moment: 1 January 1990 00:00 UTC
    public static final long MAX_MILLIS = 2_240_611_199_000L; // Latest simulated moment: 31 December 2040 23:59:59 UTC

    // Static constants - Earth and Moon
    public static final double OBLIQUITY_DEGREES = 23.43928; // Tilt of Earth's axis relative to the ecliptic
    public static final double MOON_DISTANCE_UNITS = 384.4; // Mean distance from Earth to the Moon in render units
    public static final double MOON_ORBIT_PERIOD_DAYS = 27.321662; // Sidereal orbital period of the Moon
    public static final double MOON_INCLINATION_DEGREES = 5.145; // Tilt of the Moon's orbit relative to the ecliptic
    public static final double EARTH_TO_BARYCENTER = 0.0121505; // Fraction of the Moon's offset that Earth wobbles around the barycenter

    // Static constants - Moons (the details of every moon are in MoonCatalog, in the same order as these arrays)
    public static final MoonCatalog.Moon[] MOONS = MoonCatalog.ALL; // Every moon
    public static final int[] MOON_PARENT = new int[MOON_COUNT]; // Planet each moon orbits
    public static final double[] MOON_RADIUS_KM = new double[MOON_COUNT]; // Mean radius of each moon
    public static final double[] MOON_DISTANCE_KM = new double[MOON_COUNT]; // Distance of each moon from its planet
    public static final double[] MOON_PERIOD_DAYS = new double[MOON_COUNT]; // Orbital period of each moon, negative when it orbits backwards
    public static final double[] MOON_PHASE_DEGREES = new double[MOON_COUNT]; // Starting angle of each moon in its orbit at J2000 (illustrative, the arrangement is not tied to the real date)

    static {
        if (MOONS.length != MOON_COUNT) {
            throw new IllegalStateException("MOON_COUNT does not match MoonCatalog: " + MOONS.length);
        }
        for (int moon = 0; moon < MOON_COUNT; moon++) {
            MOON_PARENT[moon] = MOONS[moon].parent;
            MOON_RADIUS_KM[moon] = MOONS[moon].radiusKm;
            MOON_DISTANCE_KM[moon] = MOONS[moon].distanceKm;
            MOON_PERIOD_DAYS[moon] = MOONS[moon].periodDays;
            MOON_PHASE_DEGREES[moon] = MOONS[moon].phaseDegrees;
        }
    }

    private static final double[] PLANET_TILT_DEGREES = {0.0, 0.0, 0.0, 0.0, 0.0, 25.19, 3.13, 26.73, 0.0, 0.0}; // Tilt of each planet's equator, which the orbits of its moons follow

    // Static constants - Halley's Comet (bundled orbit)
    public static final double COMET_PERIHELION_AU = 0.586; // Closest distance to the Sun
    public static final double COMET_ECCENTRICITY = 0.967; // Eccentricity of the orbit
    public static final double COMET_INCLINATION_DEGREES = 162.3; // Tilt of the orbit (retrograde)
    public static final double COMET_NODE_DEGREES = 58.42; // Longitude of the ascending node
    public static final double COMET_ARGUMENT_DEGREES = 111.33; // Argument of perihelion
    public static final double COMET_PERIHELION_JULIAN_DATE = 2446470.5; // Julian date of the perihelion on 1986-02-09

    // Static constants - Body sizes (km)
    public static final double[] RADIUS_KM = {
            695700.0, // Sun
            2439.7, // Mercury
            6051.8, // Venus
            6371.0, // Earth
            1737.4, // Moon
            3389.5, // Mars
            69911.0, // Jupiter
            58232.0, // Saturn
            25362.0, // Uranus
            24622.0, // Neptune
            158397000.0 // Solar System view (not a body): sets the default camera distance to 9 au
    };

    // Static constants - Sidereal rotation periods in days (negative is retrograde, Earth uses sidereal time instead)
    public static final double[] ROTATION_PERIOD_DAYS = {
            25.38, // Sun
            58.646, // Mercury
            -243.025, // Venus
            0.99726968, // Earth
            MOON_ORBIT_PERIOD_DAYS, // Moon (locked to its orbit, so it always faces Earth)
            1.025957, // Mars
            0.41354, // Jupiter
            0.44401, // Saturn
            -0.71833, // Uranus
            0.67125 // Neptune
    };

    // Static constants - JPL "Approximate Positions of the Planets" Table 1, valid 1800 AD to 2050 AD, mean ecliptic and equinox of J2000
    // Each row is {a (au), e, I (deg), L (deg), long.peri. (deg), long.node. (deg)} followed by the same six rates per century
    // Earth uses the Earth-Moon barycenter row
    private static final double[][] ELEMENTS = {
            {}, // Sun
            {0.38709927, 0.20563593, 7.00497902, 252.25032350, 77.45779628, 48.33076593,
                    0.00000037, 0.00001906, -0.00594749, 149472.67411175, 0.16047689, -0.12534081}, // Mercury
            {0.72333566, 0.00677672, 3.39467605, 181.97909950, 131.60246718, 76.67984255,
                    0.00000390, -0.00004107, -0.00078890, 58517.81538729, 0.00268329, -0.27769418}, // Venus
            {1.00000261, 0.01671123, -0.00001531, 100.46457166, 102.93768193, 0.0,
                    0.00000562, -0.00004392, -0.01294668, 35999.37244981, 0.32327364, 0.0}, // Earth-Moon barycenter
            {}, // Moon (mean orbit, see moonOffset)
            {1.52371034, 0.09339410, 1.84969142, -4.55343205, -23.94362959, 49.55953891,
                    0.00001847, 0.00007882, -0.00813131, 19140.30268499, 0.44441088, -0.29257343}, // Mars
            {5.20288700, 0.04838624, 1.30439695, 34.39644051, 14.72847983, 100.47390909,
                    -0.00011607, -0.00013253, -0.00183714, 3034.74612775, 0.21252668, 0.20469106}, // Jupiter
            {9.53667594, 0.05386179, 2.48599187, 49.95424423, 92.59887831, 113.66242448,
                    -0.00125060, -0.00050991, 0.00193609, 1222.49362201, -0.41897216, -0.28867794}, // Saturn
            {19.18916464, 0.04725744, 0.77263783, 313.23810451, 170.95427630, 74.01692503,
                    -0.00196176, -0.00004397, -0.00242939, 428.48202785, 0.40805281, 0.04240589}, // Uranus
            {30.06992276, 0.00859048, 1.77004347, -55.12002969, 44.96476227, 131.78422574,
                    0.00026291, 0.00005105, 0.00035372, 218.45945325, -0.32241464, -0.00508664} // Neptune
    };

    // Not instantiable, only static data and math
    private SolarSystemData() {
    }

    // Get the radius of a body in render units
    public static double radiusUnits(int body) {
        if (body >= MOON_FIRST) {
            return MOON_RADIUS_KM[body - MOON_FIRST] / KM_PER_UNIT;
        }
        return RADIUS_KM[body] / KM_PER_UNIT;
    }

    // Get how many major moons a planet has
    public static int moonCountOf(int planet) {
        int count = 0;
        for (int moon = 0; moon < MOON_COUNT; moon++) {
            if (MOON_PARENT[moon] == planet) count++;
        }
        return count;
    }

    // Get the distance in render units of the farthest moon of a planet that the moons view frames (the far irregular moons are left out)
    public static double farthestMoonUnits(int planet) {
        double farthest = 0.0;
        for (int moon = 0; moon < MOON_COUNT; moon++) {
            if (MOON_PARENT[moon] == planet && MOONS[moon].framed) farthest = Math.max(farthest, MOON_DISTANCE_KM[moon] / KM_PER_UNIT);
        }
        return farthest;
    }

    // Get a point of the circular orbit of a moon relative to its planet, from the angle along the orbit (radians), in render units
    public static void moonOrbitOffset(int moon, double angle, double[] out) {
        double distance = MOON_DISTANCE_KM[moon] / KM_PER_UNIT;
        double along = distance * Math.cos(angle);
        double across = distance * Math.sin(angle);

        // Tilt the orbit plane around the x axis, then tilt everything with the equator of the planet around the z axis
        double planeTilt = Math.toRadians(MOONS[moon].tiltDegrees);
        double x = along;
        double y = across * Math.sin(planeTilt);
        double z = -across * Math.cos(planeTilt);
        double tilt = Math.toRadians(PLANET_TILT_DEGREES[MOON_PARENT[moon]]);
        out[0] = x * Math.cos(tilt) - y * Math.sin(tilt);
        out[1] = x * Math.sin(tilt) + y * Math.cos(tilt);
        out[2] = z;
    }

    // Get the heliocentric position of a major moon (a target index from MOON_FIRST) at a Julian date in render units
    public static void moonPosition(int moonTarget, double julianDate, double[] out) {
        int moon = moonTarget - MOON_FIRST;
        int parent = MOON_PARENT[moon];
        position(parent, julianDate, out);

        // Circular orbit around the planet, backwards for a negative period
        moonOrbitOffset(moon, majorMoonAngle(moonTarget, julianDate), moonOffsetScratch);
        out[0] += moonOffsetScratch[0];
        out[1] += moonOffsetScratch[1];
        out[2] += moonOffsetScratch[2];
    }

    private static final double[] moonOffsetScratch = new double[3]; // Reusable offset of a moon from its planet (only used on the render thread)

    // Get the heliocentric position of Halley's Comet at a Julian date in render units
    public static void cometPosition(double julianDate, double[] out) {
        double a = COMET_PERIHELION_AU / (1.0 - COMET_ECCENTRICITY);
        // Mean motion from Kepler's third law with the Gaussian gravitational constant (radians per day)
        double meanMotion = 0.01720209895 / (a * Math.sqrt(a));
        double meanAnomaly = (meanMotion * (julianDate - COMET_PERIHELION_JULIAN_DATE)) % (2.0 * Math.PI);
        if (meanAnomaly > Math.PI) meanAnomaly -= 2.0 * Math.PI;
        if (meanAnomaly < -Math.PI) meanAnomaly += 2.0 * Math.PI;

        // Solve Kepler's equation, starting at pi (or -pi before perihelion) on the side of the mean anomaly because the orbit is so eccentric.
        // Starting on the wrong side makes the first step overshoot and the iteration wander, so the comet jumps around while it is on the way in to perihelion, as it is now
        double eccentricAnomaly = meanAnomaly < 0.0 ? -Math.PI : Math.PI;
        for (int i = 0; i < 60; i++) {
            double delta = (meanAnomaly - (eccentricAnomaly - COMET_ECCENTRICITY * Math.sin(eccentricAnomaly)))
                    / (1.0 - COMET_ECCENTRICITY * Math.cos(eccentricAnomaly));
            eccentricAnomaly += delta;
            if (Math.abs(delta) < 1e-10) break;
        }
        orbitFromElements(a, COMET_ECCENTRICITY, Math.toRadians(COMET_INCLINATION_DEGREES),
                Math.toRadians(COMET_ARGUMENT_DEGREES), Math.toRadians(COMET_NODE_DEGREES), eccentricAnomaly, out);
    }

    // Convert a Unix time in milliseconds to a Julian date
    public static double julianDateFromMillis(long millis) {
        return millis / (SECONDS_PER_DAY * 1000.0) + UNIX_EPOCH_JULIAN_DATE;
    }

    // Convert a Julian date to a Unix time in milliseconds
    public static long millisFromJulianDate(double julianDate) {
        return Math.round((julianDate - UNIX_EPOCH_JULIAN_DATE) * SECONDS_PER_DAY * 1000.0);
    }

    // Get the heliocentric position of a body at a Julian date in render units, with y up (north of the ecliptic)
    public static void position(int body, double julianDate, double[] out) {
        switch (body) {
            case SUN -> {
                out[0] = 0.0;
                out[1] = 0.0;
                out[2] = 0.0;
            }
            case MOON -> {
                position(EARTH, julianDate, out);
                double[] offset = new double[3];
                moonOffset(julianDate, offset);
                out[0] += offset[0];
                out[1] += offset[1];
                out[2] += offset[2];
            }
            case EARTH -> {
                // The orbit elements describe the Earth-Moon barycenter, so remove the barycenter wobble
                double[] elementsOut = new double[3];
                double[] offset = new double[3];
                orbitPoint(EARTH, julianDate, solveEccentricAnomaly(EARTH, julianDate), elementsOut);
                moonOffset(julianDate, offset);
                out[0] = elementsOut[0] - offset[0] * EARTH_TO_BARYCENTER;
                out[1] = elementsOut[1] - offset[1] * EARTH_TO_BARYCENTER;
                out[2] = elementsOut[2] - offset[2] * EARTH_TO_BARYCENTER;
            }
            default -> orbitPoint(body, julianDate, solveEccentricAnomaly(body, julianDate), out);
        }
    }

    // Get the position of the Moon relative to Earth from its mean orbit (27.32 days, tilted 5.1 degrees)
    public static void moonOffset(double julianDate, double[] out) {
        double days = julianDate - J2000;
        double meanLongitude = Math.toRadians(218.3164477 + 360.0 / MOON_ORBIT_PERIOD_DAYS * days);
        double node = Math.toRadians(125.0445479 - 0.0529538083 * days); // The orbit plane turns once every 18.6 years
        moonOrbitPoint(julianDate, meanLongitude - node, out);
    }

    // Get the angle of the Moon along its orbit measured from the ascending node (radians), as used by moonOrbitPoint
    public static double moonAlong(double julianDate) {
        double days = julianDate - J2000;
        double meanLongitude = Math.toRadians(218.3164477 + 360.0 / MOON_ORBIT_PERIOD_DAYS * days);
        double node = Math.toRadians(125.0445479 - 0.0529538083 * days);
        return meanLongitude - node;
    }

    // Get the angle of a major moon along its circular orbit at a Julian date (radians), as used by moonPosition
    public static double majorMoonAngle(int moonTarget, double julianDate) {
        int moon = moonTarget - MOON_FIRST;
        return Math.toRadians(MOON_PHASE_DEGREES[moon] + 360.0 * (julianDate - J2000) / MOON_PERIOD_DAYS[moon]);
    }

    // Get a point on the Moon's mean orbit relative to Earth from the angle along the orbit measured from the ascending node (radians)
    public static void moonOrbitPoint(double julianDate, double along, double[] out) {
        double days = julianDate - J2000;
        double node = Math.toRadians(125.0445479 - 0.0529538083 * days);
        double inclination = Math.toRadians(MOON_INCLINATION_DEGREES);
        double planeX = Math.cos(along);
        double planeY = Math.sin(along);

        // Tilt the orbit plane, then turn it to the node, in ecliptic coordinates
        double x = Math.cos(node) * planeX - Math.sin(node) * Math.cos(inclination) * planeY;
        double y = Math.sin(node) * planeX + Math.cos(node) * Math.cos(inclination) * planeY;
        double z = Math.sin(inclination) * planeY;
        toRenderAxes(x * MOON_DISTANCE_UNITS / UNITS_PER_AU, y * MOON_DISTANCE_UNITS / UNITS_PER_AU,
                z * MOON_DISTANCE_UNITS / UNITS_PER_AU, out);
    }

    // Get a point on the heliocentric orbit of a planet from its eccentric anomaly (radians), in render units
    public static void orbitPoint(int body, double julianDate, double eccentricAnomaly, double[] out) {
        double[] el = ELEMENTS[body];
        double centuries = (julianDate - J2000) / DAYS_PER_CENTURY;
        double a = el[0] + el[6] * centuries;
        double e = el[1] + el[7] * centuries;
        double inclination = Math.toRadians(el[2] + el[8] * centuries);
        double periapsis = el[4] + el[10] * centuries;
        double node = Math.toRadians(el[5] + el[11] * centuries);
        orbitFromElements(a, e, inclination, Math.toRadians(periapsis) - node, node, eccentricAnomaly, out);
    }

    // Get a heliocentric position in render units from orbit elements (au and radians) and the eccentric anomaly
    private static void orbitFromElements(double a, double e, double inclination, double argument, double node,
                                          double eccentricAnomaly, double[] out) {
        // Position in the orbital plane with x pointing from the Sun to perihelion
        double planeX = a * (Math.cos(eccentricAnomaly) - e);
        double planeY = a * Math.sqrt(1.0 - e * e) * Math.sin(eccentricAnomaly);

        // Rotate into the J2000 ecliptic frame
        double cosArg = Math.cos(argument);
        double sinArg = Math.sin(argument);
        double cosNode = Math.cos(node);
        double sinNode = Math.sin(node);
        double cosInc = Math.cos(inclination);
        double sinInc = Math.sin(inclination);
        double x = (cosArg * cosNode - sinArg * sinNode * cosInc) * planeX
                + (-sinArg * cosNode - cosArg * sinNode * cosInc) * planeY;
        double y = (cosArg * sinNode + sinArg * cosNode * cosInc) * planeX
                + (-sinArg * sinNode + cosArg * cosNode * cosInc) * planeY;
        double z = (sinArg * sinInc) * planeX + (cosArg * sinInc) * planeY;
        toRenderAxes(x, y, z, out);
    }

    // Solve Kepler's equation for the eccentric anomaly (radians) of a planet at a Julian date
    public static double solveEccentricAnomaly(int body, double julianDate) {
        double[] el = ELEMENTS[body];
        double centuries = (julianDate - J2000) / DAYS_PER_CENTURY;
        double e = el[1] + el[7] * centuries;
        double meanLongitude = el[3] + el[9] * centuries;
        double periapsis = el[4] + el[10] * centuries;

        // Mean anomaly reduced to the range -180 to 180 degrees
        double meanAnomaly = Math.toRadians(wrapDegrees180(meanLongitude - periapsis));
        double eccentricAnomaly = meanAnomaly + e * Math.sin(meanAnomaly);
        for (int i = 0; i < 12; i++) {
            double delta = (meanAnomaly - (eccentricAnomaly - e * Math.sin(eccentricAnomaly)))
                    / (1.0 - e * Math.cos(eccentricAnomaly));
            eccentricAnomaly += delta;
            if (Math.abs(delta) < 1e-10) break;
        }
        return eccentricAnomaly;
    }

    // Get the spin angle in degrees of a body around its own axis at a Julian date (positive is eastward)
    public static float spinDegrees(int body, double julianDate) {
        if (body == EARTH) {
            // Greenwich mean sidereal time, plus 180 degrees because the prime meridian sits at the texture center
            double days = julianDate - J2000;
            return (float) wrapDegrees360(280.46061837 + 360.98564736629 * days + 180.0);
        }
        return (float) wrapDegrees360(360.0 * (julianDate - J2000) / ROTATION_PERIOD_DAYS[body]);
    }

    // Convert ecliptic coordinates in au (z north) to render axes in render units (y north)
    private static void toRenderAxes(double x, double y, double z, double[] out) {
        out[0] = x * UNITS_PER_AU;
        out[1] = z * UNITS_PER_AU;
        out[2] = -y * UNITS_PER_AU;
    }

    // Wrap degrees to the range 0 to 360
    private static double wrapDegrees360(double degrees) {
        double wrapped = degrees % 360.0;
        return wrapped < 0.0 ? wrapped + 360.0 : wrapped;
    }

    // Wrap degrees to the range -180 to 180
    private static double wrapDegrees180(double degrees) {
        double wrapped = wrapDegrees360(degrees);
        return wrapped > 180.0 ? wrapped - 360.0 : wrapped;
    }
}
