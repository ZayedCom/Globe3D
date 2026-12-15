package com.app.nfusion.globe3d.data;

import android.content.Context;

import com.app.nfusion.globe3d.R;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.text.DateFormatSymbols;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;

// A total or hybrid solar eclipse: the Besselian elements that give the shadow on Earth and the view from the ground.
// The elements of four eclipses are exact (bundled in assets/eclipses.json), the other eclipses of the catalog in
// assets/total_eclipses.json get elements built from the catalog values of their point of greatest eclipse.
public class EclipseData {

    // Static constants
    private static final String EXACT_ASSET = "eclipses.json"; // File with the exact Besselian elements
    private static final String CATALOG_ASSET = "total_eclipses.json"; // File with every total and hybrid eclipse of the catalog
    private static final double FLATTENING = 1.0 / 298.257; // Flattening of the Earth ellipsoid
    private static final double SCAN_STEP_HOURS = 20.0 / 3600.0; // Step used to find the contacts at the observer
    private static final double SCAN_SPAN_HOURS = 3.0; // How far around the reference time the contacts are searched
    private static final double SHADOW_SPEED = 0.53; // Typical speed of the shadow axis along the fundamental plane (Earth radii per hour)
    private static final double PENUMBRA_RADIUS = 0.5375; // Typical penumbra radius on the fundamental plane (Earth radii)
    private static final double TAN_F1 = 0.00465; // Typical tangent of the penumbra cone angle
    private static final double TAN_F2 = 0.00463; // Typical tangent of the umbra cone angle

    // Public instance variables
    public final String id; // Identifier such as 2026-08-12
    public final boolean hybrid; // Whether the eclipse is a hybrid one, otherwise it is a total one
    public final String observerName; // Country where the eclipse is total the longest, shown in the UI
    public final String observerPlace; // Place of the ground observer
    public final double observerLatitude; // Latitude of the ground observer in degrees
    public final double observerLongitude; // Longitude of the ground observer in degrees (east positive)
    public final int timeZoneOffsetHours; // Offset of the local time of the observer from UTC
    private final String timeZoneName; // Name of the local time zone of the observer from the bundled data, or null to show the offset from UTC
    public final int utYear; // Astronomical year of the greatest eclipse in UT (year 0 is 1 BC)
    private final double[] dateParts; // Astronomical year, month and day of the greatest eclipse in UT, shown with displayDate

    // Private instance variables
    private final double referenceHours; // Reference time t0 of the polynomials in hours (TD) on the day of the catalog date
    private final double deltaTSeconds; // TD minus UT in seconds
    private final double[] x; // Polynomial of the x coordinate of the shadow axis (Earth radii)
    private final double[] y; // Polynomial of the y coordinate of the shadow axis (Earth radii)
    private final double[] d; // Polynomial of the declination of the shadow axis (degrees)
    private final double[] mu; // Polynomial of the hour angle of the shadow axis (degrees)
    private final double[] l1; // Polynomial of the penumbra radius on the fundamental plane (Earth radii)
    private final double[] l2; // Polynomial of the umbra radius on the fundamental plane (negative for a total eclipse)
    private final double tanF1; // Tangent of the penumbra cone angle
    private final double tanF2; // Tangent of the umbra cone angle
    private final double julianDayAtMidnight; // Julian date of 0h on the catalog date
    private boolean contactsReady = false; // Whether the contacts at the observer were searched
    private double firstContact; // C1: partial phase begins (hours on the catalog date, UT)
    private double secondContact; // C2: totality begins
    private double thirdContact; // C3: totality ends
    private double fourthContact; // C4: partial phase ends
    private double maximum; // Time of the greatest eclipse at the observer

    // Create an eclipse with exact Besselian elements, the catalog entry supplies the type and the country
    private EclipseData(JSONObject exact, JSONObject catalog) throws JSONException {
        id = exact.getString("id");
        hybrid = "H".equals(catalog.getString("t"));
        referenceHours = exact.getDouble("t0");
        deltaTSeconds = exact.getDouble("deltaT");
        x = readArray(exact.getJSONArray("x"));
        y = readArray(exact.getJSONArray("y"));
        d = readArray(exact.getJSONArray("d"));
        mu = readArray(exact.getJSONArray("mu"));
        l1 = readArray(exact.getJSONArray("l1"));
        l2 = readArray(exact.getJSONArray("l2"));
        tanF1 = exact.getDouble("tanF1");
        tanF2 = exact.getDouble("tanF2");
        JSONObject observer = exact.getJSONObject("observer");
        observerName = catalog.getString("c");
        observerPlace = observer.getString("place");
        observerLatitude = observer.getDouble("lat");
        observerLongitude = observer.getDouble("lon");
        timeZoneOffsetHours = observer.getInt("tzOffsetHours");
        timeZoneName = observer.getString("tzName");
        julianDayAtMidnight = julianDate(catalog.getInt("y"), catalog.getInt("m"), catalog.getInt("d"));
        double[] ut = utDate(julianDayAtMidnight + (referenceHours - deltaTSeconds / 3600.0) / 24.0);
        utYear = (int) ut[0];
        dateParts = ut;
    }

    // Create an eclipse from a catalog entry, with elements built so the shadow axis passes through its point of greatest eclipse
    private EclipseData(JSONObject catalog) throws JSONException {
        int year = catalog.getInt("y");
        int month = catalog.getInt("m");
        int day = catalog.getInt("d");
        id = year + "-" + month + "-" + day;
        hybrid = "H".equals(catalog.getString("t"));
        referenceHours = catalog.getDouble("td");
        deltaTSeconds = catalog.getDouble("dt");
        julianDayAtMidnight = julianDate(year, month, day);
        double greatest = julianDayAtMidnight + referenceHours / 24.0;
        double latitude = Math.toRadians(catalog.getDouble("lat"));
        double longitude = Math.toRadians(catalog.getDouble("lon"));
        double gamma = catalog.getDouble("g");

        // The Sun's declination and ecliptic longitude, and the node of the Moon, set the direction the shadow drifts
        double t = (greatest - 2451545.0) / 36525.0;
        double l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t;
        double m = Math.toRadians(357.52911 + 35999.05029 * t - 0.0001537 * t * t);
        double c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * Math.sin(m) + (0.019993 - 0.000101 * t) * Math.sin(2.0 * m)
                + 0.000289 * Math.sin(3.0 * m);
        double sunLongitude = Math.toRadians(l0 + c);
        double obliquity = Math.toRadians(23.4392911 - 0.0130042 * t);
        double declination = Math.asin(Math.sin(obliquity) * Math.sin(sunLongitude));
        double node = Math.toRadians(125.04452 - 1934.136261 * t + 0.0020708 * t * t);
        double yVelocity = SHADOW_SPEED * Math.sin(obliquity) * Math.cos(sunLongitude) / Math.cos(declination)
                + 0.05 * Math.signum(Math.cos(sunLongitude - node));

        // Longitude of the shadow axis from the distance of the axis to Earth's center (gamma) and the catalog point
        double zeta = Math.sqrt(Math.max(0.0, 1.0 - gamma * gamma));
        double cosH = Math.clamp((zeta - Math.sin(latitude) * Math.sin(declination)) / (Math.cos(latitude) * Math.cos(declination)), -1.0, 1.0);
        double hourAngle = Math.acos(cosH);
        double wanted = -Math.signum(yVelocity) * Math.signum(gamma == 0.0 ? 1.0 : gamma);
        if (Math.sin(hourAngle) * wanted < 0.0) {
            hourAngle = -hourAngle;
        }
        double mu0 = hourAngle - longitude;

        // Position of the catalog point on the fundamental plane is where the axis is at the time of greatest eclipse
        double axisLongitude = -mu0;
        double xi0 = Math.cos(latitude) * (-Math.cos(longitude) * Math.sin(axisLongitude) + Math.sin(longitude) * Math.cos(axisLongitude));
        double eta0 = Math.cos(latitude) * Math.cos(longitude) * (-Math.sin(declination) * Math.cos(axisLongitude))
                + Math.cos(latitude) * Math.sin(longitude) * (-Math.sin(declination) * Math.sin(axisLongitude))
                + Math.sin(latitude) * Math.cos(declination);
        x = new double[]{xi0, SHADOW_SPEED};
        y = new double[]{eta0, yVelocity};
        d = new double[]{Math.toDegrees(declination)};
        mu = new double[]{Math.toDegrees(mu0), 15.0};

        // Umbra radius from the magnitude at the point of greatest eclipse, where the Sun is catalog altitude high
        double sunHeight = Math.sin(Math.toRadians(catalog.getDouble("alt")));
        double penumbraThere = PENUMBRA_RADIUS - sunHeight * TAN_F1;
        double umbraThere = penumbraThere * (1.0 / catalog.getDouble("mag") - 1.0);
        l1 = new double[]{PENUMBRA_RADIUS};
        l2 = new double[]{umbraThere + sunHeight * TAN_F2};
        tanF1 = TAN_F1;
        tanF2 = TAN_F2;

        // The ground observer is the place inside the country where the eclipse is total the longest
        observerName = catalog.getString("c");
        observerPlace = observerName;
        observerLatitude = catalog.getDouble("sl");
        observerLongitude = catalog.getDouble("so");
        timeZoneOffsetHours = (int) Math.round(observerLongitude / 15.0);
        timeZoneName = null;
        double[] ut = utDate(greatest - deltaTSeconds / 86400.0);
        utYear = (int) ut[0];
        dateParts = ut;
    }

    // Get the name of the local time zone of the observer, such as CEST or UTC+3
    public String timeZoneLabel(Context context) {
        return timeZoneName != null ? timeZoneName : context.getString(R.string.utc_offset, timeZoneOffsetHours);
    }

    // Get the type of the eclipse as text in the language of the device
    public String typeName(Context context) {
        return context.getString(hybrid ? R.string.eclipse_type_hybrid : R.string.eclipse_type_total);
    }

    // Get the date of the greatest eclipse for the UI, such as 12 Aug 2026 or 12 Aug 2000 BC
    public String displayDate(Context context) {
        String[] months = new DateFormatSymbols(Locale.getDefault()).getShortMonths();
        return context.getString(R.string.eclipse_date, (int) dateParts[2], months[(int) dateParts[1] - 1], formatYear(context, (int) dateParts[0]));
    }

    // Read a JSON array of numbers
    private static double[] readArray(JSONArray array) throws JSONException {
        double[] values = new double[array.length()];
        for (int i = 0; i < values.length; i++) {
            values[i] = array.getDouble(i);
        }
        return values;
    }

    // Julian date of a calendar date (Julian calendar before 1582-10-15, like the NASA catalog) at 0h
    private static double julianDate(int year, int month, int day) {
        int y = year;
        int m = month;
        if (m <= 2) {
            y -= 1;
            m += 12;
        }
        boolean gregorian = year > 1582 || (year == 1582 && (month > 10 || (month == 10 && day >= 15)));
        int a = Math.floorDiv(y, 100);
        int b = gregorian ? 2 - a + Math.floorDiv(a, 4) : 0;
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + day + b - 1524.5;
    }

    // Get the calendar date of a Julian date in UT as {astronomical year, month 1 to 12, day}
    private static double[] utDate(double julianDate) {
        Calendar calendar = new GregorianCalendar(TimeZone.getTimeZone("UTC"), Locale.US);
        calendar.setTimeInMillis(SolarSystemData.millisFromJulianDate(julianDate));
        int yearOfEra = calendar.get(Calendar.YEAR);
        int astronomical = calendar.get(Calendar.ERA) == GregorianCalendar.BC ? 1 - yearOfEra : yearOfEra;
        return new double[]{astronomical, calendar.get(Calendar.MONTH) + 1, calendar.get(Calendar.DAY_OF_MONTH)};
    }

    // Format an astronomical year for the UI, such as 2026 or 2000 BC
    public static String formatYear(Context context, int year) {
        return year >= 1 ? String.valueOf(year) : context.getString(R.string.year_bc, 1 - year);
    }

    // Load every bundled eclipse, the four with exact elements first replaced in place, in date order
    public static List<EclipseData> loadAll(Context context) {
        List<EclipseData> list = new ArrayList<>();
        try {
            Map<String, JSONObject> exact = new HashMap<>();
            JSONArray exactArray = new JSONObject(readAsset(context, EXACT_ASSET)).getJSONArray("eclipses");
            for (int i = 0; i < exactArray.length(); i++) {
                JSONObject item = exactArray.getJSONObject(i);
                exact.put(item.getString("id"), item);
            }
            JSONArray catalog = new JSONObject(readAsset(context, CATALOG_ASSET)).getJSONArray("eclipses");
            for (int i = 0; i < catalog.length(); i++) {
                JSONObject entry = catalog.getJSONObject(i);
                String key = String.format(Locale.US, "%04d-%02d-%02d", entry.getInt("y"), entry.getInt("m"), entry.getInt("d"));
                JSONObject exactItem = exact.get(key);
                list.add(exactItem != null ? new EclipseData(exactItem, entry) : new EclipseData(entry));
            }
        } catch (IOException | JSONException e) {
            android.util.Log.e("Globe3D.EclipseData", "Could not read the eclipse data", e);
        }
        return list;
    }

    // Read a text asset
    private static String readAsset(Context context, String name) throws IOException {
        try (Reader reader = new InputStreamReader(context.getAssets().open(name), StandardCharsets.UTF_8)) {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[8192];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                text.append(buffer, 0, read);
            }
            return text.toString();
        }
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

    // Get the Julian date (UT) of a time in hours on the day of the catalog date
    public double julianDateOfHours(double hoursUt) {
        return julianDayAtMidnight + hoursUt / 24.0;
    }

    // Get the time in hours on the day of the catalog date of a Julian date (UT)
    public double hoursOfJulianDate(double julianDate) {
        return (julianDate - julianDayAtMidnight) * 24.0;
    }

    // Get the Julian date (UT) of the greatest eclipse
    public double getGreatestJulianDate() {
        return julianDayAtMidnight + (referenceHours - deltaTSeconds / 3600.0) / 24.0;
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

    // Scan the hours around the greatest eclipse for the contacts and the maximum at the observer
    private void findContacts() {
        double[] c = new double[6];
        double best = Double.MAX_VALUE;
        double first = 0.0;
        double second = 0.0;
        double third = 0.0;
        double fourth = 0.0;
        boolean wasPartial = false;
        boolean wasTotal = false;
        double center = referenceHours - deltaTSeconds / 3600.0;
        for (double hours = center - SCAN_SPAN_HOURS; hours <= center + SCAN_SPAN_HOURS; hours += SCAN_STEP_HOURS) {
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
        contactsReady = true;
    }

    // Search the contacts the first time one of them is needed
    private void ensureContacts() {
        if (!contactsReady) {
            findContacts();
        }
    }

    // Get the time in hours when the partial phase begins at the observer
    public double getFirstContact() {
        ensureContacts();
        return firstContact;
    }

    // Get the time in hours when totality begins at the observer
    public double getSecondContact() {
        ensureContacts();
        return secondContact;
    }

    // Get the time in hours when totality ends at the observer
    public double getThirdContact() {
        ensureContacts();
        return thirdContact;
    }

    // Get the time in hours when the partial phase ends at the observer
    public double getFourthContact() {
        ensureContacts();
        return fourthContact;
    }

    // Get the time in hours of the greatest eclipse at the observer
    public double getMaximum() {
        ensureContacts();
        return maximum;
    }
}
