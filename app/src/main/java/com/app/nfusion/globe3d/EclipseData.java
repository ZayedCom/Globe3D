package com.app.nfusion.globe3d;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.TimeZone;

// Besselian elements of solar eclipses bundled in assets/eclipses.json, and the math that turns them into the shadow on Earth and the view from the ground
public class EclipseData {

    // Static constants
    private static final String ASSET_NAME = "eclipses.json"; // File with the bundled eclipses
    private static final double FLATTENING = 1.0 / 298.257; // Flattening of the Earth ellipsoid
    private static final double SCAN_STEP_HOURS = 20.0 / 3600.0; // Step used to find the contacts at the observer
    private static final double SCAN_SPAN_HOURS = 3.0; // How far around the reference time the contacts are searched

    // Public instance variables
    public final String id; // Identifier such as 2026-08-12
    public final String date; // ISO date of the eclipse
    public final String type; // Type such as Total solar eclipse
    public final String observerName; // Region name of the ground observer, shown in the UI
    public final String observerPlace; // Place of the ground observer
    public final double observerLatitude; // Latitude of the ground observer in degrees
    public final double observerLongitude; // Longitude of the ground observer in degrees (east positive)
    public final int timeZoneOffsetHours; // Offset of the local time of the observer from UTC
    public final String timeZoneName; // Name of the local time zone of the observer

    // Private instance variables
    private final double referenceHours; // Reference time t0 of the polynomials in hours (TD)
    private final double deltaTSeconds; // TD minus UT in seconds
    private final double[] x; // Polynomial of the x coordinate of the shadow axis (Earth radii)
    private final double[] y; // Polynomial of the y coordinate of the shadow axis (Earth radii)
    private final double[] d; // Polynomial of the declination of the shadow axis (degrees)
    private final double[] mu; // Polynomial of the hour angle of the shadow axis (degrees)
    private final double[] l1; // Polynomial of the penumbra radius on the fundamental plane (Earth radii)
    private final double[] l2; // Polynomial of the umbra radius on the fundamental plane (negative for a total eclipse)
    private final double tanF1; // Tangent of the penumbra cone angle
    private final double tanF2; // Tangent of the umbra cone angle
    private final double julianDayAtMidnight; // Julian date of 0h UT on the day of the eclipse

    // Contact times at the observer in hours UT, 0 when the observer does not see that contact
    private double firstContact; // C1: partial phase begins
    private double secondContact; // C2: totality begins
    private double thirdContact; // C3: totality ends
    private double fourthContact; // C4: partial phase ends
    private double maximum; // Time of the greatest eclipse at the observer

    // Create the eclipse from its parsed values and find its contacts at the observer
    private EclipseData(JSONObject json) throws JSONException {
        id = json.getString("id");
        date = json.getString("date");
        type = json.getString("type");
        referenceHours = json.getDouble("t0");
        deltaTSeconds = json.getDouble("deltaT");
        x = readArray(json.getJSONArray("x"));
        y = readArray(json.getJSONArray("y"));
        d = readArray(json.getJSONArray("d"));
        mu = readArray(json.getJSONArray("mu"));
        l1 = readArray(json.getJSONArray("l1"));
        l2 = readArray(json.getJSONArray("l2"));
        tanF1 = json.getDouble("tanF1");
        tanF2 = json.getDouble("tanF2");
        JSONObject observer = json.getJSONObject("observer");
        observerName = observer.getString("name");
        observerPlace = observer.getString("place");
        observerLatitude = observer.getDouble("lat");
        observerLongitude = observer.getDouble("lon");
        timeZoneOffsetHours = observer.getInt("tzOffsetHours");
        timeZoneName = observer.getString("tzName");

        // Julian date of midnight UT of the eclipse day, from the ISO date
        String[] parts = date.split("-");
        Calendar midnight = new GregorianCalendar(TimeZone.getTimeZone("UTC"));
        midnight.clear();
        midnight.set(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) - 1, Integer.parseInt(parts[2]));
        julianDayAtMidnight = SolarSystemData.julianDateFromMillis(midnight.getTimeInMillis());
        findContacts();
    }

    // Read a JSON array of numbers
    private static double[] readArray(JSONArray array) throws JSONException {
        double[] values = new double[array.length()];
        for (int i = 0; i < values.length; i++) {
            values[i] = array.getDouble(i);
        }
        return values;
    }

    // Load every bundled eclipse from the assets
    public static List<EclipseData> loadAll(Context context) {
        List<EclipseData> list = new ArrayList<>();
        try (InputStream stream = context.getAssets().open(ASSET_NAME)) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int read;
            while ((read = stream.read(buffer)) != -1) {
                bytes.write(buffer, 0, read);
            }
            JSONArray array = new JSONObject(bytes.toString(StandardCharsets.UTF_8.name())).getJSONArray("eclipses");
            for (int i = 0; i < array.length(); i++) {
                list.add(new EclipseData(array.getJSONObject(i)));
            }
        } catch (IOException | JSONException e) {
            android.util.Log.e("Globe3D.EclipseData", "Could not read " + ASSET_NAME, e);
        }
        return list;
    }

    // Evaluate a polynomial with the coefficients in ascending order
    private static double polynomial(double[] coefficients, double t) {
        double value = 0.0;
        for (int i = coefficients.length - 1; i >= 0; i--) {
            value = value * t + coefficients[i];
        }
        return value;
    }

    // Convert a Julian date (UT) to hours since the reference time in TD, the variable of the polynomials
    private double hoursSinceReference(double julianDate) {
        double hoursUt = (julianDate - julianDayAtMidnight) * 24.0;
        return hoursUt + deltaTSeconds / 3600.0 - referenceHours;
    }

    // Get the Julian date (UT) of a time in hours UT on the eclipse day
    public double julianDateOfHours(double hoursUt) {
        return julianDayAtMidnight + hoursUt / 24.0;
    }

    // Get the time in hours UT on the eclipse day of a Julian date
    public double hoursOfJulianDate(double julianDate) {
        return (julianDate - julianDayAtMidnight) * 24.0;
    }

    // Get x, y, d (radians), mu (radians), l1, l2 of the shadow at a Julian date (UT)
    public void elements(double julianDate, double[] out) {
        double t = hoursSinceReference(julianDate);
        out[0] = polynomial(x, t);
        out[1] = polynomial(y, t);
        out[2] = Math.toRadians(polynomial(d, t));
        out[3] = Math.toRadians(polynomial(mu, t));
        out[4] = polynomial(l1, t);
        out[5] = polynomial(l2, t);
    }

    // Get the tangent of the penumbra cone angle
    public double getTanF1() {
        return tanF1;
    }

    // Get the tangent of the umbra cone angle
    public double getTanF2() {
        return tanF2;
    }

    // Local circumstances of the observer at a Julian date: separation m, radii L1 and L2 and the sun altitude sine zeta,
    // plus the offset of the Moon from the Sun center (east and north, in Earth radii on the fundamental plane)
    public void localCircumstances(double julianDate, double[] out) {
        double[] el = new double[6];
        elements(julianDate, el);
        double u1 = Math.atan((1.0 - FLATTENING) * Math.tan(Math.toRadians(observerLatitude)));
        double rhoSin = (1.0 - FLATTENING) * Math.sin(u1);
        double rhoCos = Math.cos(u1);
        double hourAngle = el[3] + Math.toRadians(observerLongitude);
        double xi = rhoCos * Math.sin(hourAngle);
        double eta = rhoSin * Math.cos(el[2]) - rhoCos * Math.sin(el[2]) * Math.cos(hourAngle);
        double zeta = rhoSin * Math.sin(el[2]) + rhoCos * Math.cos(el[2]) * Math.cos(hourAngle);
        double u = el[0] - xi;
        double v = el[1] - eta;
        out[0] = Math.sqrt(u * u + v * v);
        out[1] = el[4] - zeta * tanF1;
        out[2] = el[5] - zeta * tanF2;
        out[3] = zeta;
        out[4] = u;
        out[5] = v;
    }

    // Scan the day around the reference time for the contacts and the maximum at the observer
    private void findContacts() {
        double[] c = new double[6];
        double best = Double.MAX_VALUE;
        double first = 0.0;
        double second = 0.0;
        double third = 0.0;
        double fourth = 0.0;
        boolean wasPartial = false;
        boolean wasTotal = false;
        double start = referenceHours - deltaTSeconds / 3600.0 - SCAN_SPAN_HOURS;
        double end = referenceHours - deltaTSeconds / 3600.0 + SCAN_SPAN_HOURS;
        for (double hours = start; hours <= end; hours += SCAN_STEP_HOURS) {
            localCircumstances(julianDateOfHours(hours), c);
            if (c[0] < best) {
                best = c[0];
                maximum = hours;
            }
            boolean partial = c[0] < c[1];
            boolean total = c[0] < Math.abs(c[2]) && c[2] < 0.0;
            if (partial && !wasPartial && first == 0.0) first = hours;
            if (total && !wasTotal && second == 0.0) second = hours;
            if (!total && wasTotal && third == 0.0) third = hours;
            if (!partial && wasPartial && fourth == 0.0) fourth = hours;
            wasPartial = partial;
            wasTotal = total;
        }
        firstContact = first;
        secondContact = second;
        thirdContact = third;
        fourthContact = fourth;
    }

    // Get the time in hours UT when the partial phase begins at the observer
    public double getFirstContact() {
        return firstContact;
    }

    // Get the time in hours UT when totality begins at the observer
    public double getSecondContact() {
        return secondContact;
    }

    // Get the time in hours UT when totality ends at the observer
    public double getThirdContact() {
        return thirdContact;
    }

    // Get the time in hours UT when the partial phase ends at the observer
    public double getFourthContact() {
        return fourthContact;
    }

    // Get the time in hours UT of the greatest eclipse at the observer
    public double getMaximum() {
        return maximum;
    }
}
