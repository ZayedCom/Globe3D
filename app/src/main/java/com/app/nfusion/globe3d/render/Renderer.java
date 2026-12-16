package com.app.nfusion.globe3d.render;

import com.app.nfusion.globe3d.R;
import com.app.nfusion.globe3d.data.EclipseData;
import com.app.nfusion.globe3d.data.MoonCatalog;
import com.app.nfusion.globe3d.data.PlanetData;
import com.app.nfusion.globe3d.data.SolarSystemData;

import android.content.Context;
import android.opengl.GLES32;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

import javax.microedition.khronos.opengles.GL10;

public class Renderer implements GLSurfaceView.Renderer {

    // Static constants - Camera
    private static final float baseCameraDistance = 8.5f; // Default camera distance from target in radii of the target
    private static final float minCameraDistanceRadii = 1.3f; // Minimum safe distance in radii of the target to prevent collision
    private static final float moonMinDistanceFactor = 1.25f; // The Moon's minimum distance is larger so the zoom stops earlier
    private static final float fieldOfView = 45.0f; // Vertical field of view in degrees when zoomed out
    private static final float telephotoFieldOfView = 15.0f; // Vertical field of view in degrees at the closest zoom, like a telephoto lens
    private static final float telephotoSmoothing = 0.12f; // Share of the gap to the wanted lens that is closed each frame
    private static final float minElevation = -1.4f; // Minimum camera vertical angle
    private static final float maxElevation = 1.4f; // Maximum camera vertical angle
    private static final float fullTurn = (float) (Math.PI * 2.0f); // Full rotation in radians
    private static final float minScale = 0.1f; // Minimum allowed zoom level
    private static final float maxScale = 5.0f; // Maximum allowed zoom level
    private static final float solarSystemMinScale = 0.05f; // Minimum zoom level of the Solar System view, so Neptune's orbit fits
    private static final float solarSystemMinDistanceRadii = 0.28f; // Closest the Solar System view can zoom in (about 0.3 au)
    private static final float solarSystemElevation = (float) Math.toRadians(70.0); // Camera tilt of the Solar System view
    private static final float moonsViewElevation = 0.6f; // Camera tilt of the moons view
    private static final float moonsViewSpan = 7.0f; // Camera distance of the moons view in distances of the farthest moon
    private static final float zoomOutPullLimit = 0.75f; // Accumulated pinch-out at Neptune's farthest zoom that opens the Solar System view
    private static final float focusShiftNdc = 0.42f; // How far the focused planet moves up the screen (screen height is 2) while a card is shown below it
    private static final float focusZoomFactor = 0.85f; // Distance factor that makes the planet a little smaller while it is moved to the top
    private static final float zoomBlurStart = 0.3f; // Zoom progress where the blur behind the focused body starts to appear
    private static final float zoomBlurFull = 0.7f; // Zoom progress where that blur is complete
    private static final float focusBlurRadiusDp = 7.0f; // Radius of the blur behind the focused planet
    private static final float focusSpinDegreesPerSecond = 14.0f; // Visible spin of the planet while its info is shown
    private static final float MOON_TEXTURE_MIN_PIXELS = 4.0f; // Radius on the screen in pixels from which a moon loads its texture
    private static final float MOON_MIN_DRAW_PIXELS = 0.3f; // Radius on the screen in pixels under which a moon is not drawn
    private static final int MOON_TEXTURE_CACHE = 12; // Most moon textures that stay loaded, the ones unused for the longest time are dropped
    private static final float focusAnimationSpeed = 6.0f; // How quickly the shift and the blur fade in and out

    // Static constants - Picking and markers
    public static final int NO_BODY = -1; // Result of a pick that did not hit a body
    public static final int MARKER_BELT = SolarSystemData.BODY_COUNT; // Marker slot of the asteroid belt label
    public static final int MARKER_COMET = SolarSystemData.BODY_COUNT + 1; // Marker slot of the comet label
    public static final int MARKER_MOON_FIRST = SolarSystemData.BODY_COUNT + 2; // Marker slot of the first major moon
    public static final int MARKER_SITE_FIRST = MARKER_MOON_FIRST + SolarSystemData.MOON_COUNT; // Marker slot of the first eclipse site on Earth
    public static final int MARKER_SITE_COUNT = 3; // Number of eclipse sites that can be marked at once (eclipses of one year)
    public static final int MARKER_COUNT = MARKER_SITE_FIRST + MARKER_SITE_COUNT; // Number of marker slots
    private static final double BELT_LABEL_AU = 3.0; // Distance from the Sun of the point the belt label is attached to

    // Static constants - Timing
    private static final float MAX_FRAME_DELTA_SECONDS = 0.1f; // Largest time step simulated in a single frame

    // Static constants - Depth range
    private static final double NEAR_PLANE_FRACTION = 0.1; // Near plane distance as a fraction of the gap between camera and target surface
    private static final double FAR_PLANE_MARGIN = 1.05; // Far plane margin beyond the farthest body

    // Static constants - Appearance
    private static final float saturnRingScale = 1.135f; // Ring disc scale so the outer edge sits at 2.27 Saturn radii
    private static final float saturnRingTilt = 26.73f; // Saturn's axial tilt applied to the rings in degrees
    private static final float cloudDriftDegreesPerDay = 3.0f; // Cloud layer drift relative to Earth's surface per simulated day
    private static final float cloudAlpha = 0.5f; // Cloud layer transparency level
    private static final float earthShellScale = 1.09f; // Earth atmosphere shell radius in Earth radii
    private static final float venusCloudScale = 1.015f; // Venus cloud sphere radius in Venus radii
    private static final float venusHazeScale = 1.06f; // Venus haze shell radius in Venus radii
    private static final float venusCloudDriftDegreesPerDay = 90.0f; // Venus cloud drift per simulated day (the clouds circle the planet in four days)
    private static final float[] EARTH_SHELL_COLOR = {0.353f, 0.627f, 1.0f}; // Earth atmosphere scattering color #5AA0FF
    private static final float[] VENUS_HAZE_COLOR = {1.0f, 0.851f, 0.627f}; // Venus haze color #FFD9A0
    private static final float[] TITAN_RIM_COLOR = {0.88f, 0.55f, 0.2f}; // Orange rim glow of Titan

    // Static constants - Orbit lines
    private static final int ORBIT_SEGMENTS = 180; // Number of segments for smooth orbit lines
    private static final float SELECTED_ORBIT_ALPHA = 0.7f; // Opacity of the orbit line of the focused body
    private static final float ORBIT_APPEAR_SECONDS = 0.8f; // Time the orbit lines take to fade in or out
    private static final float ORBIT_FADE_DISTANCES = 8.0f; // Distance, in camera distances to the focused body, where the orbit line is half as visible
    private static final float[][] ORBIT_GLOW_RINGS = {{2.0f, 0.05f}, {4.0f, 0.03f}, {7.0f, 0.015f}}; // Glow rings as {radius in pixels at 1080 px wide, opacity of each pass}
    private static final int ORBIT_GLOW_DIRECTIONS = 8; // Number of offset copies drawn around each glow ring
    private static final float SYSTEM_ORBIT_ALPHA = 0.22f; // Opacity of the orbit lines in the Solar System view

    // Final instance fields
    private final Context context; // Android context for loading resources
    private final float density; // Screen density used to size points
    private final float[] mvpMatrix = new float[16]; // Model-view-projection transformation matrix
    private final float[] earthViewMatrix = new float[16]; // Camera view transformation matrix (the camera sits at the origin)
    private final float[] earthProjectionMatrix = new float[16]; // Perspective projection matrix
    private final float[] viewProjMatrix = new float[16]; // Combined projection and view matrix of the frame
    private final float[] modelMatrix = new float[16]; // Position and scale matrix of the body being drawn
    private final float[] rotationMatrix = new float[16]; // Spin matrix of the body being drawn
    private final float[] tiltMatrix = new float[16]; // Axis tilt matrix of Earth

    // Private instance variables - Core components
    private Sphere sphere; // Sphere geometry and shader manager
    private SmallBodies smallBodies; // Asteroid belt and comet

    // Private instance variables - Textures
    private final int[] bodyTextures = new int[SolarSystemData.BODY_COUNT]; // Surface texture ID of every body
    private final int[] moonTextures = new int[SolarSystemData.MOON_COUNT]; // Texture ID of every moon, 0 while it is not loaded (moon textures are loaded when they are needed)
    private final long[] moonTextureFrames = new long[SolarSystemData.MOON_COUNT]; // Frame in which every moon texture was last used
    private final int[] textureDeleteScratch = new int[1]; // Reusable array to delete one texture
    private int moonTextureCount = 0; // Number of moon textures that are loaded
    private int moonPlaceholderTexture = 0; // One white pixel, drawn tinted with the average color of a moon until its texture is loaded
    private long drawnFrames = 0; // Number of frames drawn so far
    private boolean moonTextureLoadedThisFrame = false; // Whether a moon texture was loaded in this frame (only one is loaded per frame)
    private final float[] moonNormalMatrix = new float[16]; // Reusable matrix for the lighting of a moon that is not round
    private int backgroundTexture; // Space background texture ID
    private int cloudTexture; // Earth cloud layer texture ID
    private int earthSpecularTexture; // Earth specular reflection map ID
    private int earthNormalTexture; // Earth normal map for surface detail ID
    private int earthNightTexture; // Earth night lights texture ID
    private int saturnRingTexture; // Saturn ring texture ID
    private int venusCloudTexture; // Venus cloud layer texture ID

    // Private instance variables - Layers (toggled from the layers panel)
    private volatile boolean layerOrbits = true; // Whether orbit lines are drawn
    private volatile boolean layerBelt = true; // Whether the asteroid belt is drawn
    private volatile boolean layerComets = true; // Whether the comet is drawn
    private volatile boolean layerMoons = true; // Whether the major moons are drawn in every view
    private volatile boolean layerLabels = true; // Whether names are drawn next to the markers
    private volatile boolean layerAtmosphere = true; // Whether Earth's atmosphere glow is drawn
    private volatile boolean layerClouds = true; // Whether Earth's clouds are drawn
    private volatile boolean layerCityLights = true; // Whether Earth's city lights are drawn
    private volatile boolean venusCloudsVisible = true; // Whether Venus shows its cloud layer (false shows the surface)
    private volatile boolean blurEnabled = true; // Whether the zoom, motion, info card and panel blurs are drawn

    // Private instance variables - Simulation clock
    private double julianDate = SolarSystemData.julianDateFromMillis(System.currentTimeMillis()); // Simulated date as a Julian date (guarded by this)
    private volatile double timeRate = 1000.0; // Simulated seconds per real second

    // Private instance variables - Positions (double precision, heliocentric, in render units)
    private final double[][] bodyPositions = new double[SolarSystemData.ALL_TARGET_COUNT][3]; // Position of every target at the simulated date (the Solar System view stays at the Sun)
    private final double[] cometPosition = new double[3]; // Position of Halley's Comet
    private final double[] beltLabelPosition = new double[3]; // Position the asteroid belt label is attached to
    private final double[] cameraTargetPosition = new double[3]; // Position the camera looks at (interpolated during transitions)
    private final double[] cameraEyePosition = new double[3]; // Position of the camera
    private final float[] cameraEyeFloat = new float[3]; // Position of the camera as floats for shaders
    private final double[] scratchPosition = new double[3]; // Reusable position for orbit points
    private final double[] scratchOffset = new double[3]; // Reusable offset for the Moon

    // Private instance variables - Camera
    private volatile float cameraAzimuth = (float) Math.PI; // Camera horizontal rotation angle
    private volatile float cameraElevation = 0.0f; // Camera vertical tilt angle
    private volatile int cameraTarget = SolarSystemData.EARTH; // Current camera focus: 0=Sun, 1=Mercury, 2=Venus, 3=Earth, 4=Moon, 5=Mars, 6=Jupiter, 7=Saturn, 8=Uranus, 9=Neptune, 10=Solar System, 11 and above=major moons
    private volatile int moonsViewPlanet = NO_BODY; // Planet whose moons are framed, or NO_BODY
    private volatile int highlightedTarget = NO_BODY; // Moon that was just tapped and is being flown to
    private float currentFieldOfView = fieldOfView; // Vertical field of view of this frame, it narrows while zooming in
    private float telephotoFactor = 1.0f; // How many times the camera is pulled back while the view is narrowed, so the focused body keeps its size
    private float zoomScale = 1.0f; // Current zoom level multiplier
    private volatile float targetScreenX; // Screen x of the focused body in pixels
    private volatile float targetScreenY; // Screen y of the focused body in pixels
    private volatile float targetScreenRadius; // Apparent radius of the focused body in pixels, 0 in the Solar System view
    private float zoomOutPull = 1.0f; // Accumulated pinch-out past the farthest zoom of Neptune
    private float nearPlane = 0.1f; // Near clipping plane distance of the current frame
    private float farPlane = 1000.0f; // Far clipping plane distance of the current frame
    private int surfaceWidth = 1; // Width of the surface in pixels
    private int surfaceHeight = 1; // Height of the surface in pixels

    // Private instance variables - Planet focus (planet at the top with a card below, used by the planet info and the quiz)
    private volatile boolean focusShifted = false; // Whether the planet is moved to the top of the screen
    private volatile boolean focusBlurred = false; // Whether everything behind the planet is blurred
    private volatile boolean focusSpinning = false; // Whether the planet spins visibly
    private volatile float tabletopShiftTarget = 0.0f; // Shift (NDC) that centers the view in the top half in tabletop
    private float tabletopShiftAmount = 0.0f; // Animated value of the tabletop shift
    private float focusShiftAmount = 0.0f; // Animated amount of the shift (0 to 1)
    private float focusBlurAmount = 0.0f; // Animated amount of the blur (0 to 1)
    private boolean dateAnimating = false; // Whether the date is gliding to the device clock
    private double dateStart; // Julian date where the glide started
    private float dateElapsed; // Seconds since the glide started
    private float dateDuration = 1.0f; // Seconds the glide takes
    private static final float DATE_GLIDE_MIN_SECONDS = 0.6f; // Shortest glide to the current time
    private static final float DATE_GLIDE_SECONDS_PER_DECADE = 0.35f; // Extra seconds for every tenfold increase in the distance in days
    private static final float DATE_GLIDE_MAX_SECONDS = 2.5f; // Longest glide to the current time
    private float zoomBlurWanted = 0.0f; // Blur the closest zoom asks for this frame (0 to 1)
    private float zoomBlurAmount = 0.0f; // Animated amount of the blur of the closest zoom (0 to 1)
    private float focusSpinAngle = 0.0f; // Extra spin angle of the focused planet in degrees
    private boolean focusAnglesSaved = false; // Whether the camera angles from before the focus are saved
    private float savedAzimuth; // Camera horizontal angle from before the focus
    private float savedElevation; // Camera vertical angle from before the focus
    private final float[] shiftMatrix = new float[16]; // Reusable matrix that moves the picture up the screen
    private int gaussProgram; // Shader program that blurs the scene behind the focused planet
    private int gaussSceneHandler; // Shader uniform location for the scene texture
    private int gaussRadiusHandler; // Shader uniform location for the blur radius in texture coordinates

    // Private instance variables - Eclipse replay
    private volatile EclipseData eclipse; // Eclipse being replayed, or null
    private volatile boolean eclipseGround; // Whether the eclipse is shown from the ground instead of from space
    private EclipseGround eclipseGroundView; // Renderer of the ground view
    private EclipseSwipeListener eclipseSwipeListener; // Listener that is told about swipes while an eclipse is replayed
    private final double[] eclipseElements = new double[6]; // Elements of the eclipse at the simulated date
    private final double[] eclipseCircumstances = new double[6]; // Local circumstances at the observer at the simulated date
    private final double[] eclipseAxisPoint = new double[3]; // Where the shadow axis crosses the fundamental plane, from Earth's center in render units
    private final double[] eclipseAxisDirection = new double[3]; // Direction of the shadow axis towards the Sun
    private final double[] eclipseSite = new double[3]; // Direction from Earth's center to the observer in world space
    private volatile double[] eclipseSiteCoordinates = new double[0]; // Latitude and longitude in degrees of every marked eclipse site, the replayed eclipse first
    private final double[][] eclipseSiteDirections = new double[MARKER_SITE_COUNT][3]; // Directions from Earth's center to every marked eclipse site in world space
    private float eclipseSpinDegrees = 0.0f; // Spin of Earth that puts the shadow axis towards the Sun while an eclipse is replayed
    private final float[] eclipseRotation = new float[16]; // Rotation of Earth at the simulated date
    private final float[] shadowPointFloat = new float[3]; // Shadow axis point for the shader
    private final float[] shadowDirectionFloat = new float[3]; // Shadow axis direction for the shader
    private final float[] shadowParamsFloat = new float[4]; // Shadow cone parameters for the shader
    private final float[] shadowCenterFloat = new float[3]; // Earth's center for the shader
    private final float[] vectorScratch = new float[4]; // Reusable vector for rotating Earth-fixed directions
    private final float[] vectorResult = new float[4]; // Reusable result of rotating Earth-fixed directions

    // Private instance variables - State
    private volatile boolean isPaused = false; // Whether the simulation clock is paused
    private LoadingCallback loadingCallback; // Callback to notify when assets are loaded
    private boolean assetsLoaded = false; // Whether all textures have been uploaded
    private boolean loadingCallbackDelivered = false; // Whether the loading callback has already fired

    // Final instance fields - Scratch arrays
    private final float[] scratchMatrix = new float[16]; // Reusable matrix to avoid per-frame allocations
    private final float[] shellMatrix = new float[16]; // Reusable model matrix for atmosphere shells
    private final float[] ringModelScratch = new float[16]; // Reusable model matrix for Saturn's rings
    private final float[] lightDirection = new float[3]; // Direction of sunlight (from Sun to the body being drawn)
    private final float[] sunInverseMatrix = new float[16]; // Inverse of the Sun's model matrix, it gives the camera in the Sun's own frame
    private final float[] sunCameraLocal = new float[3]; // Camera position in the Sun's own frame, in Sun radii
    private final float[] sunGlowRight = new float[3]; // Direction of the right of the screen in space, for the glow quad
    private final float[] sunGlowUp = new float[3]; // Direction of the top of the screen in space, for the glow quad
    private static final float SUN_TIME_WRAP_SECONDS = 4096.0f; // Animation time of the Sun restarts after this many seconds
    private static final float SUN_GLOW_RADII = 7.0f; // Half size of the glow quad in Sun radii
    private static final float SUN_GLOW_MIN_DISTANCE_FRACTION = 0.02f; // Smallest half size of the glow quad as a share of its distance, so the far Sun still glows
    private static final float SUN_GLOW_STRENGTH = 0.9f; // Brightness of the glow
    private final float[] lightColor = new float[]{1.2f, 1.1f, 0.9f}; // Color of sunlight (warm white)
    private final float[] relativePosition = new float[4]; // Reusable position of a body relative to the camera
    private final float[] clipPosition = new float[4]; // Reusable clip space position of a body
    private final float[] tintColor = new float[3]; // Reusable tint color of a moon

    // Private instance variables - FPS tracking
    private long lastFrameNanos = 0; // Timestamp of the previous frame (0 = no frame rendered yet)
    private int frameCount = 0; // Number of frames rendered since last FPS calculation
    private long lastFpsTime = System.currentTimeMillis(); // Time of last FPS calculation
    private float currentFps = 60.0f; // Current frames per second
    public static final int FRAME_HISTORY_SIZE = 120; // Number of frame times kept for the frame graph
    private final float[] frameTimesMs = new float[FRAME_HISTORY_SIZE]; // Ring buffer of frame times (ms)
    private int frameTimeIndex = 0; // Next slot to write, guarded by frameTimesMs
    private int frameTimeCount = 0; // Number of valid entries, guarded by frameTimesMs

    // Interface for loading callback
    @FunctionalInterface
    public interface LoadingCallback {
        void onAssetsLoaded();
    }

    // Interface for swipes while an eclipse is replayed (a swipe switches the eclipse instead of the planet)
    @FunctionalInterface
    public interface EclipseSwipeListener {
        void onEclipseSwipe(boolean forward);
    }

    // Set the listener that is told about swipes while an eclipse is replayed
    public void setEclipseSwipeListener(EclipseSwipeListener listener) {
        eclipseSwipeListener = listener;
    }

    // Set the latitude and longitude in degrees of the sites to mark on Earth, the replayed eclipse first (up to three sites)
    public void setEclipseSites(double[] latitudeLongitudePairs) {
        eclipseSiteCoordinates = latitudeLongitudePairs.clone();
    }

    // Get the eclipse being replayed, or null
    public EclipseData getEclipse() {
        return eclipse;
    }

    // Whether the replayed eclipse is shown from the ground
    public boolean isEclipseGround() {
        return eclipseGround;
    }

    // Start replaying an eclipse (or stop with null) and choose between the view from space and from the ground
    public synchronized void setEclipse(EclipseData data, boolean ground) {
        eclipse = data;
        eclipseGround = ground;
        if (data != null) {
            moonsViewPlanet = NO_BODY;
            if (!isTransitioning && cameraTarget != SolarSystemData.EARTH) {
                startTransition(SolarSystemData.EARTH);
            }
            cameraElevation = 0.0f;
            zoomScale = 0.8f;
        }
    }

    // Reset frame timing so the next frame does not simulate the time spent paused
    public void resetFrameTiming() {
        lastFrameNanos = 0;
    }

    // Set loading callback
    public void setLoadingCallback(LoadingCallback callback) {
        synchronized (this) {
            this.loadingCallback = callback;
        }
        // If the assets finished loading before the callback was registered, deliver it now
        deliverLoadingCallback();
    }

    // Fire the loading callback exactly once, on the main thread, after assets are loaded
    private void deliverLoadingCallback() {
        LoadingCallback callback;
        synchronized (this) {
            if (!assetsLoaded || loadingCallbackDelivered || loadingCallback == null) {
                return;
            }
            loadingCallbackDelivered = true;
            callback = loadingCallback;
        }
        callback.onAssetsLoaded();
    }

    // Approximate triangle count drawn per frame: 10 bodies + the background sphere, plus Saturn's ring
    public int getTriangleCount() {
        return Sphere.TRIANGLES_PER_SPHERE * 11 + Sphere.RING_TRIANGLES;
    }

    // Get the name of a camera target
    public String getBodyName(int body) {
        if (body >= SolarSystemData.MOON_FIRST) {
            return context.getString(PlanetData.MOON_NAME_RESOURCES[body - SolarSystemData.MOON_FIRST]);
        }
        int nameResource = switch (body) {
            case SolarSystemData.SUN -> R.string.sun_name;
            case SolarSystemData.MERCURY -> R.string.mercury_name;
            case SolarSystemData.VENUS -> R.string.venus_name;
            case SolarSystemData.EARTH -> R.string.earth_name;
            case SolarSystemData.MOON -> R.string.moon_name;
            case SolarSystemData.MARS -> R.string.mars_name;
            case SolarSystemData.JUPITER -> R.string.jupiter_name;
            case SolarSystemData.SATURN -> R.string.saturn_name;
            case SolarSystemData.URANUS -> R.string.uranus_name;
            case SolarSystemData.NEPTUNE -> R.string.neptune_name;
            case SolarSystemData.SOLAR_SYSTEM -> R.string.solar_system;
            default -> R.string.planet_name_default;
        };
        return context.getString(nameResource);
    }

    // Get current camera target name
    public String getCameraTargetName() {
        return getBodyName(cameraTarget);
    }

    public int getCameraTarget() {
        return cameraTarget;
    }

    // Whether a screen point is on the focused body or within a margin of it, drags there turn the view instead of switching bodies
    public boolean isOnFocusedBody(float x, float y, float margin) {
        // The Solar System view has nobody in the middle of the screen, a drag there always turns the view
        if (cameraTarget == SolarSystemData.SOLAR_SYSTEM) return true;
        float dx = x - targetScreenX;
        float dy = y - targetScreenY;
        float reach = targetScreenRadius + margin;
        return dx * dx + dy * dy <= reach * reach;
    }

    // Get the vertical tilt angle of the camera
    public float getCameraElevation() {
        return cameraElevation;
    }

    // Get the camera horizontal rotation angle
    public float getCameraAzimuth() {
        return cameraAzimuth;
    }

    // Whether the camera is currently flying between targets
    public boolean isTransitioning() {
        return isTransitioning;
    }

    public float getFps() {
        return currentFps;
    }

    // Copy the recent frame times (ms), oldest first, into out and return how many were copied
    public int copyFrameTimes(float[] out) {
        synchronized (frameTimesMs) {
            int count = Math.min(frameTimeCount, out.length);
            int start = (frameTimeIndex - count + FRAME_HISTORY_SIZE) % FRAME_HISTORY_SIZE;
            for (int i = 0; i < count; i++) {
                out[i] = frameTimesMs[(start + i) % FRAME_HISTORY_SIZE];
            }
            return count;
        }
    }

    // Get the simulated date as a Julian date
    public synchronized double getJulianDate() {
        return julianDate;
    }

    // Set the simulated date as a Julian date
    public synchronized void setJulianDate(double julianDate) {
        this.julianDate = julianDate;
        dateAnimating = false;
    }

    // Whether the simulated date is gliding to the device clock
    public synchronized boolean isDateGliding() {
        return dateAnimating;
    }

    // Glide the simulated date to the device clock instead of jumping, the longer the trip the longer it takes
    public synchronized void animateToNow() {
        dateStart = julianDate;
        double distanceDays = Math.abs(SolarSystemData.julianDateFromMillis(System.currentTimeMillis()) - julianDate);
        dateDuration = (float) Math.min(DATE_GLIDE_MAX_SECONDS, DATE_GLIDE_MIN_SECONDS + DATE_GLIDE_SECONDS_PER_DECADE * Math.log10(1.0 + distanceDays));
        dateElapsed = 0.0f;
        dateAnimating = true;
    }

    // Get the simulated seconds that pass per real second
    public double getTimeRate() {
        return timeRate;
    }

    // Set the simulated seconds that pass per real second (negative runs time backwards)
    public void setTimeRate(double timeRate) {
        this.timeRate = timeRate;
    }

    // Whether the simulation clock is paused
    public boolean isPaused() {
        return isPaused;
    }

    // Set whether the orbit lines are drawn
    public void setLayerOrbits(boolean visible) {
        layerOrbits = visible;
    }

    // Set whether the asteroid belt is drawn
    public void setLayerBelt(boolean visible) {
        layerBelt = visible;
    }

    // Set whether the comet is drawn
    public void setLayerComets(boolean visible) {
        layerComets = visible;
    }

    // Set whether the major moons are drawn in every view
    public void setLayerMoons(boolean visible) {
        layerMoons = visible;
    }

    // Set whether any blur is drawn: the camera blur when zooming in, the motion blur between bodies, the blur behind the info card and behind the panels
    public void setBlurEnabled(boolean enabled) {
        blurEnabled = enabled;
    }

    // Set the panels to blur the scene behind, six numbers each: left, top, right, bottom, corner radius and opacity (pixels from the top left of the surface)
    public float[] getPanelRects() {
        return panelRects;
    }

    public void setPanelRects(float[] rects) {
        panelRects = rects;
    }

    // Set whether names are drawn next to the markers
    public void setLayerLabels(boolean visible) {
        layerLabels = visible;
    }

    // Whether names are drawn next to the markers
    public boolean isLabelsVisible() {
        return layerLabels;
    }

    // Set whether Earth's atmosphere glow is drawn
    public void setLayerAtmosphere(boolean visible) {
        layerAtmosphere = visible;
    }

    // Set whether Earth's clouds are drawn
    public void setLayerClouds(boolean visible) {
        layerClouds = visible;
    }

    // Set whether Earth's city lights are drawn
    public void setLayerCityLights(boolean visible) {
        layerCityLights = visible;
    }

    // Set whether Venus shows its cloud layer or its surface
    public void setVenusCloudsVisible(boolean visible) {
        venusCloudsVisible = visible;
    }

    // Move the focused planet to the top of the screen, blur everything behind it and spin it, or put everything back
    public synchronized void setPlanetFocus(boolean shifted, boolean blurred, boolean spinning) {
        boolean active = shifted || blurred || spinning;
        if (active && !focusAnglesSaved) {
            // Remember the view so it can be restored afterward
            savedAzimuth = cameraAzimuth;
            savedElevation = cameraElevation;
            focusAnglesSaved = true;
        } else if (!active && focusAnglesSaved) {
            cameraAzimuth = savedAzimuth;
            cameraElevation = savedElevation;
            focusAnglesSaved = false;
        }
        if (!spinning) {
            focusSpinAngle = 0.0f;
        }
        focusShifted = shifted;
        focusBlurred = blurred;
        focusSpinning = spinning;
    }

    // Move the picture up so the view is centered in the top part of the screen (0 puts it back), in NDC units
    public void setTabletopShift(float ndc) {
        tabletopShiftTarget = ndc;
    }

    // Get the planet whose moons are framed, or NO_BODY
    public int getMoonsViewPlanet() {
        return moonsViewPlanet;
    }

    // Frame a planet together with its major moons, or leave the moons view when given NO_BODY
    public synchronized void setMoonsView(int planet) {
        if (planet != NO_BODY && SolarSystemData.moonCountOf(planet) > 0) {
            moonsViewPlanet = planet;
            cameraElevation = moonsViewElevation;
        } else {
            moonsViewPlanet = NO_BODY;
            cameraElevation = 0.0f;
        }
        zoomScale = 1.0f;
    }

    // Get the marker data of the latest frame: x, y, apparent radius in pixels and visibility for every marker slot, then the highlighted slot
    public float[] getMarkers() {
        return markerSnapshot;
    }

    // Find the body under a screen position, using at least the given touch radius in pixels (call on the GL thread)
    public int pickBody(float x, float y, float minRadiusPx) {
        float[] markers = markerSnapshot;
        int best = NO_BODY;
        float bestDistance = Float.MAX_VALUE;
        for (int slot = 0; slot < MARKER_COUNT; slot++) {
            int target = targetOfSlot(slot);
            if (target == NO_BODY) continue;

            // The focused body is not a target: tapping it pauses the simulation, only the markers of other bodies are tapped to fly
            if (target == cameraTarget || markers[slot * 4 + 3] == 0.0f) continue;
            float bodyX = markers[slot * 4];
            float bodyY = markers[slot * 4 + 1];
            float bodyRadius = markers[slot * 4 + 2];
            float distance = (float) Math.hypot(x - bodyX, y - bodyY);
            if (distance <= Math.max(minRadiusPx, bodyRadius) && distance < bestDistance) {
                best = target;
                bestDistance = distance;
            }
        }
        return best;
    }

    // Get the camera target a marker slot stands for, or NO_BODY for the belt and comet labels
    private static int targetOfSlot(int slot) {
        if (slot < SolarSystemData.BODY_COUNT) return slot;
        if (slot >= MARKER_MOON_FIRST && slot < MARKER_SITE_FIRST) return SolarSystemData.MOON_FIRST + slot - MARKER_MOON_FIRST;
        return NO_BODY;
    }

    // Get the marker slot of a camera target
    private static int slotOfTarget(int target) {
        return target >= SolarSystemData.MOON_FIRST ? MARKER_MOON_FIRST + target - SolarSystemData.MOON_FIRST : target;
    }

    // Fly the camera to a body with the same transition and blur as swiping
    public synchronized void flyTo(int target) {
        if (isTransitioning || target == cameraTarget || eclipse != null) return;
        zoomScale = 1.0f;
        highlightedTarget = target >= SolarSystemData.MOON_FIRST ? target : NO_BODY;
        startTransition(target);
    }

    // Static constants - Transitions
    private static final float TRANSITION_SPEED = 0.015f; // Speed of camera transition per frame (slower for better blur visibility)

    // Final instance fields - Transitions and markers
    private final double[] transitionStartPos = new double[3]; // Camera target position at start of transition
    private double transitionStartRadius; // Radius of the camera target at start of transition
    private final float[][] markerBuffers = new float[2][MARKER_COUNT * 4 + 1]; // Marker data being written and the last published one
    private volatile float[] markerSnapshot = markerBuffers[0]; // Marker data of the latest completed frame
    private int markerWriteIndex = 1; // Index of the marker buffer being written

    // Private instance variable - Transitions
    private volatile boolean isTransitioning = false; // Whether camera is transitioning between targets
    private volatile float transitionProgress = 0.0f; // Progress of camera transition (0.0 to 1.0)
    private float motionBlurIntensity = 0.0f; // Motion blur strength during transitions

    // Private instance variables - Full-frame blur post-process
    private int blurProgram; // Shader program that blurs the rendered frame
    private int blurPositionHandler; // Shader attribute location for the fullscreen quad
    private int blurSceneHandler; // Shader uniform location for the scene texture
    private int blurIntensityHandler; // Shader uniform location for the blur strength
    private int blurFramebuffer; // Offscreen framebuffer the scene is rendered into during transitions
    private int blurColorTexture; // Color attachment of the offscreen framebuffer
    private int blurDepthBuffer; // Depth attachment of the offscreen framebuffer
    private FloatBuffer blurQuadBuffer; // Fullscreen quad vertices

    // Private instance variables - Blur of the scene behind the panels and buttons
    private final PanelBlur panelBlur = new PanelBlur(); // Blurs the finished frame inside the panels
    private volatile float[] panelRects = new float[0]; // Rectangles to blur behind (see setPanelRects)

    // Private instance variables - Orbit rendering
    private int orbitProgram; // Shader program for drawing orbit paths
    private int orbitPositionHandler; // Shader attribute location for orbit vertex positions
    private int orbitMatrixHandler; // Shader uniform location for orbit transformation matrix
    private int orbitAlphaHandler; // Shader uniform location for orbit line opacity
    private int orbitOffsetHandler; // Shader uniform location for the screen offset of a glow pass
    private int orbitFadeHandler; // Shader uniform location for the distance where the orbit line fades
    private int orbitFocusHandler; // Shader uniform location for the point the orbit line fades away from
    private float orbitVisibility = 0.0f; // Animated opacity of all orbit lines (0 to 1)
    private int orbitColorHandler; // Shader uniform location for the orbit line color
    private FloatBuffer orbitBuffer; // Buffer containing orbit path vertex data

    // Initialize the renderer with context and set up identity matrices
    public Renderer(Context context) {
        this.context = context;
        this.density = context.getResources().getDisplayMetrics().density;
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.setIdentityM(rotationMatrix, 0);
        Matrix.setIdentityM(earthProjectionMatrix, 0);
        Matrix.setIdentityM(earthViewMatrix, 0);
        Matrix.setIdentityM(viewProjMatrix, 0);
        updatePositions();

        // Start with the camera a quarter turn away from the Sun so Earth shows its day side with a terminator
        double[] earthPosition = bodyPositions[SolarSystemData.EARTH];
        cameraAzimuth = normalizeAzimuth((float) (Math.atan2(-earthPosition[0], -earthPosition[2]) - Math.PI / 2.0));
    }

    // Render a single frame, then blur the scene behind the open panels on top of whatever the frame ended with
    @Override
    public void onDrawFrame(GL10 gl) {
        drawScene();
        if (blurEnabled) {
            panelBlur.draw(panelRects);
        }
    }

    // Advance the simulation, handle transitions, and draw all objects
    private void drawScene() {
        // Measure the real time since the previous frame so animation speed does not depend on the frame rate
        drawnFrames++;
        moonTextureLoadedThisFrame = false;
        long nowNanos = System.nanoTime();
        float deltaSeconds = lastFrameNanos == 0 ? (1.0f / 60.0f) : (nowNanos - lastFrameNanos) / 1_000_000_000.0f;
        if (deltaSeconds > 0.0f && deltaSeconds < 1.0f) {
            synchronized (frameTimesMs) {
                frameTimesMs[frameTimeIndex] = deltaSeconds * 1000.0f;
                frameTimeIndex = (frameTimeIndex + 1) % FRAME_HISTORY_SIZE;
                frameTimeCount = Math.min(frameTimeCount + 1, FRAME_HISTORY_SIZE);
            }
        }
        lastFrameNanos = nowNanos;
        // Clamp so a stall (app resume, GC pause) never makes the planets jump
        deltaSeconds = Math.clamp(deltaSeconds, 0.0f, MAX_FRAME_DELTA_SECONDS);
        float frames = deltaSeconds * 60.0f; // Elapsed time in "60 fps frames"

        // Track FPS
        frameCount++;
        long currentTime = System.currentTimeMillis();
        if (currentTime - lastFpsTime >= 1000) {
            currentFps = frameCount;
            frameCount = 0;
            lastFpsTime = currentTime;
        }

        // Advance the simulation clock and place every body
        updateSimulation(deltaSeconds);

        if (isTransitioning) {
            updateTransition(frames);
        }

        // The scene behind a focused planet is rendered offscreen and blurred, then the planet is drawn sharp on top
        // With the blur switched off the planet is drawn as usual, only the names stay hidden around it
        boolean focusActive = Math.max(focusBlurAmount, zoomBlurAmount) > 0.02f && eclipse == null
                && cameraTarget != SolarSystemData.SOLAR_SYSTEM;
        boolean gaussian = focusActive && blurEnabled && blurFramebuffer != 0;

        // During a transition, render the whole scene offscreen so the blur can be applied to the full frame
        boolean applyBlur = !gaussian && blurEnabled && isTransitioning && motionBlurIntensity > 0.01f && blurFramebuffer != 0;
        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, applyBlur || gaussian ? blurFramebuffer : 0);
        GLES32.glClear(GLES32.GL_COLOR_BUFFER_BIT | GLES32.GL_DEPTH_BUFFER_BIT);

        // The ground view of an eclipse is drawn on its own, without any of the 3D scene
        if (eclipse != null && eclipseGround) {
            drawEclipseGround();
            clearMarkers();
            if (applyBlur) {
                drawBlurPass();
            }
            return;
        }

        // The orbit lines fade out while the orbit layer is off or a planet card is shown, and fade back in afterward
        float orbitTarget = layerOrbits && !focusShifted ? 1.0f : 0.0f;
        float orbitStep = deltaSeconds / ORBIT_APPEAR_SECONDS;
        orbitVisibility = orbitVisibility < orbitTarget
                ? Math.min(orbitTarget, orbitVisibility + orbitStep)
                : Math.max(orbitTarget, orbitVisibility - orbitStep);

        // Place the camera, then build the view and projection matrices for this frame
        updateCamera();

        drawBackground();

        // Draw orbit path for the selected object
        drawOrbitPaths();

        // Draw the Sun and all planets in order from the Sun, the Moon right after Earth, then the major moons
        for (int body = 0; body < SolarSystemData.BODY_COUNT; body++) {
            if (!gaussian || body != cameraTarget) {
                drawBody(body);
            }
        }
        for (int moon = 0; moon < SolarSystemData.MOON_COUNT; moon++) {
            if (isMoonVisible(moon) && (!gaussian || SolarSystemData.MOON_FIRST + moon != cameraTarget)) {
                drawMajorMoon(moon);
            }
        }

        // The asteroid belt and the comet only show in the Solar System view
        if (cameraTarget == SolarSystemData.SOLAR_SYSTEM) {
            drawSmallBodies();
        }

        // The glow goes after every body so planets in front of the Sun hide it, while the focused Sun gets its own glow after the blur
        if (!gaussian || cameraTarget != SolarSystemData.SUN) {
            drawSunGlow();
        }

        if (gaussian) {
            // No names or rings are drawn over the focused planet's blurred surroundings
            clearMarkers();
            drawGaussianPass();
            GLES32.glClear(GLES32.GL_DEPTH_BUFFER_BIT);
            if (cameraTarget >= SolarSystemData.MOON_FIRST) {
                drawMajorMoon(cameraTarget - SolarSystemData.MOON_FIRST);
            } else {
                drawBody(cameraTarget);
                if (cameraTarget == SolarSystemData.SUN) {
                    drawSunGlow();
                }
            }
            return;
        }
        if (focusActive) {
            clearMarkers();
        } else {
            updateMarkers();
        }

        if (applyBlur) {
            drawBlurPass();
        }
    }

    // Initialize OpenGL state and load textures when surface is created
    @Override
    public void onSurfaceCreated(GL10 gl, javax.microedition.khronos.egl.EGLConfig config) {
        GLES32.glClearColor(0.0f, 0.0f, 0.0f, 1.0f);        // Set the clear color to black with full opacity
        GLES32.glEnable(GLES32.GL_DEPTH_TEST);                                    // Enable depth testing for accurate 3D rendering
        GLES32.glEnable(GLES32.GL_BLEND);                                         // Enable blending for transparency effects
        GLES32.glBlendFunc(GLES32.GL_SRC_ALPHA, GLES32.GL_ONE_MINUS_SRC_ALPHA);   // Set the blending function to use the source alpha value for transparency blending

        sphere = new Sphere();
        sphere.init();
        smallBodies = new SmallBodies();
        smallBodies.init();
        eclipseGroundView = new EclipseGround();
        eclipseGroundView.init();

        bodyTextures[SolarSystemData.SUN] = TextureHelper.loadTexture(context, R.drawable.tex_sun);
        bodyTextures[SolarSystemData.MERCURY] = TextureHelper.loadTexture(context, R.drawable.tex_mercury);
        bodyTextures[SolarSystemData.VENUS] = TextureHelper.loadTexture(context, R.drawable.tex_venus_surface);
        bodyTextures[SolarSystemData.EARTH] = TextureHelper.loadTexture(context, R.drawable.tex_earth);
        bodyTextures[SolarSystemData.MOON] = TextureHelper.loadTexture(context, R.drawable.tex_moon);
        bodyTextures[SolarSystemData.MARS] = TextureHelper.loadTexture(context, R.drawable.tex_mars);
        bodyTextures[SolarSystemData.JUPITER] = TextureHelper.loadTexture(context, R.drawable.tex_jupiter);
        bodyTextures[SolarSystemData.SATURN] = TextureHelper.loadTexture(context, R.drawable.tex_saturn);
        bodyTextures[SolarSystemData.URANUS] = TextureHelper.loadTexture(context, R.drawable.tex_uranus);
        bodyTextures[SolarSystemData.NEPTUNE] = TextureHelper.loadTexture(context, R.drawable.tex_neptune);
        backgroundTexture = TextureHelper.loadTexture(context, R.drawable.tex_milky_way);
        cloudTexture = TextureHelper.loadHighQualityTexture(context, R.drawable.tex_earth_clouds);
        earthSpecularTexture = TextureHelper.loadTexture(context, R.drawable.map_earth_specular);
        earthNormalTexture = TextureHelper.loadAdaptiveTexture(context, R.drawable.map_earth_normal);
        earthNightTexture = TextureHelper.loadTexture(context, R.drawable.tex_earth_night);
        saturnRingTexture = TextureHelper.loadTexture(context, R.drawable.tex_saturn_ring_alpha);
        venusCloudTexture = TextureHelper.loadTexture(context, R.drawable.tex_venus_atmosphere);

        // The moon textures are loaded when a moon is big enough on the screen. After the surface is re-created the old ones are gone
        java.util.Arrays.fill(moonTextures, 0);
        moonTextureCount = 0;
        moonPlaceholderTexture = createPlaceholderTexture();

        initOrbitRendering();
        initBlurPass();

        // Restart frame timing so the first frame after (re)creation does not see a huge time step
        lastFrameNanos = 0;

        // Notify that all assets are loaded (delivered once, on the main thread)
        synchronized (this) {
            assetsLoaded = true;
        }
        new android.os.Handler(android.os.Looper.getMainLooper()).post(this::deliverLoadingCallback);
    }

    // Create a texture of one white pixel
    private static int createPlaceholderTexture() {
        int[] handle = new int[1];
        GLES32.glGenTextures(1, handle, 0);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, handle[0]);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MIN_FILTER, GLES32.GL_NEAREST);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MAG_FILTER, GLES32.GL_NEAREST);
        ByteBuffer white = ByteBuffer.allocateDirect(4);
        white.put(new byte[]{(byte) 255, (byte) 255, (byte) 255, (byte) 255}).position(0);
        GLES32.glTexImage2D(GLES32.GL_TEXTURE_2D, 0, GLES32.GL_RGBA, 1, 1, 0, GLES32.GL_RGBA, GLES32.GL_UNSIGNED_BYTE, white);
        return handle[0];
    }

    // Get the texture of a moon. It is loaded the first time the moon is big enough on the screen, one per frame, and the
    // textures that were not used for the longest time are deleted, so the 58 moons never need much memory at once. Returns 0 while not loaded
    private int getMoonTexture(int moon, float pixelRadius) {
        int texture = moonTextures[moon];
        if (texture != 0) {
            moonTextureFrames[moon] = drawnFrames;
            return texture;
        }
        if (pixelRadius < MOON_TEXTURE_MIN_PIXELS || moonTextureLoadedThisFrame) return 0;

        if (moonTextureCount >= MOON_TEXTURE_CACHE) {
            int oldest = -1;
            for (int other = 0; other < SolarSystemData.MOON_COUNT; other++) {
                if (moonTextures[other] != 0 && moonTextureFrames[other] < drawnFrames
                        && (oldest == -1 || moonTextureFrames[other] < moonTextureFrames[oldest])) {
                    oldest = other;
                }
            }
            if (oldest != -1) {
                textureDeleteScratch[0] = moonTextures[oldest];
                GLES32.glDeleteTextures(1, textureDeleteScratch, 0);
                moonTextures[oldest] = 0;
                moonTextureCount--;
            }
        }
        texture = TextureHelper.loadAdaptiveTexture(context, SolarSystemData.MOONS[moon].textureResource);
        moonTextures[moon] = texture;
        moonTextureFrames[moon] = drawnFrames;
        moonTextureCount++;
        moonTextureLoadedThisFrame = true;
        return texture;
    }

    // Initialize orbit path rendering
    private void initOrbitRendering() {
        // Simple vertex shader for orbit lines
        String orbitVertexShaderCode =
                "uniform mat4 uMVPMatrix;" +
                        "uniform vec2 uOffset;" + // Screen offset in normalized device units, used to smear the line into a glow
                        "uniform float uFadeDistance;" + // Distance where the line is half as visible, or 0 for no fade
                        "uniform vec3 uFocus;" + // Point the line fades away from, relative to the camera
                        "attribute vec4 aPosition;" +
                        "varying float vFade;" +
                        "void main() {" +
                        "  vec4 clip = uMVPMatrix * aPosition;" +
                        "  clip.xy += uOffset * clip.w;" +
                        "  gl_Position = clip;" +
                        "  float scaled = length(aPosition.xyz - uFocus) / max(uFadeDistance, 1.0e-6);" + // Fading from the body keeps the visible arc in place while the camera moves
                        "  vFade = uFadeDistance > 0.0 ? 1.0 / (1.0 + scaled * scaled) : 1.0;" +
                        "}";

        // Simple fragment shader for white orbit lines with adjustable opacity
            String orbitFragmentShaderCode =
                "precision mediump float;" +
                        "uniform float uAlpha;" +
                        "uniform vec3 uColor;" +
                        "varying float vFade;" +
                        "void main() {" +
                        "  gl_FragColor = vec4(uColor, uAlpha * vFade);" + // The requested opacity, fading with distance
                        "}";

        int orbitVertexShader = loadShader(GLES32.GL_VERTEX_SHADER, orbitVertexShaderCode);
        int orbitFragmentShader = loadShader(GLES32.GL_FRAGMENT_SHADER, orbitFragmentShaderCode);

        orbitProgram = GLES32.glCreateProgram();
        GLES32.glAttachShader(orbitProgram, orbitVertexShader);
        GLES32.glAttachShader(orbitProgram, orbitFragmentShader);
        GLES32.glLinkProgram(orbitProgram);
        int[] linkStatus = new int[1];
        GLES32.glGetProgramiv(orbitProgram, GLES32.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] == 0) {
            android.util.Log.e("Globe3D.Renderer", "Orbit program failed to link: " + GLES32.glGetProgramInfoLog(orbitProgram));
        }

        orbitPositionHandler = GLES32.glGetAttribLocation(orbitProgram, "aPosition");
        orbitMatrixHandler = GLES32.glGetUniformLocation(orbitProgram, "uMVPMatrix");
        orbitAlphaHandler = GLES32.glGetUniformLocation(orbitProgram, "uAlpha");
        orbitOffsetHandler = GLES32.glGetUniformLocation(orbitProgram, "uOffset");
        orbitFadeHandler = GLES32.glGetUniformLocation(orbitProgram, "uFadeDistance");
        orbitColorHandler = GLES32.glGetUniformLocation(orbitProgram, "uColor");
        orbitFocusHandler = GLES32.glGetUniformLocation(orbitProgram, "uFocus");

        // The orbit vertices are rewritten every frame, relative to the camera
        ByteBuffer bb = ByteBuffer.allocateDirect(ORBIT_SEGMENTS * 3 * 4);
        bb.order(ByteOrder.nativeOrder());
        orbitBuffer = bb.asFloatBuffer();
    }

    // Load a shader
    private int loadShader(int type, String shaderCode) {
        int shader = GLES32.glCreateShader(type);
        GLES32.glShaderSource(shader, shaderCode);
        GLES32.glCompileShader(shader);
        int[] compileStatus = new int[1];
        GLES32.glGetShaderiv(shader, GLES32.GL_COMPILE_STATUS, compileStatus, 0);
        if (compileStatus[0] == 0) {
            android.util.Log.e("Globe3D.Renderer", "Shader compile failed: " + GLES32.glGetShaderInfoLog(shader));
        }
        return shader;
    }

    // Fill the orbit buffer with the orbit of a body as seen from the camera
    private void fillOrbitBuffer(int body) {
        orbitBuffer.position(0);

        // The line is sampled densely around the body itself and more coarsely far away from it. At real scale one segment of an
        // evenly sampled orbit is thousands of Mm long, which would cut several planet radii inside the true path up close
        double currentAngle;
        if (body == SolarSystemData.MOON) {
            currentAngle = SolarSystemData.moonAlong(julianDate);
        } else if (body >= SolarSystemData.MOON_FIRST) {
            currentAngle = SolarSystemData.majorMoonAngle(body, julianDate);
        } else {
            currentAngle = SolarSystemData.solveEccentricAnomaly(body, julianDate);
        }
        for (int i = 0; i < ORBIT_SEGMENTS; i++) {
            double spread = (double) i / ORBIT_SEGMENTS - 0.5;
            double stretch = Math.abs(2.0 * spread);
            double angle = currentAngle + Math.signum(spread) * stretch * stretch * stretch * Math.PI;
            if (body == SolarSystemData.MOON) {
                // The Moon's orbit is a circle around Earth
                SolarSystemData.moonOrbitPoint(julianDate, angle, scratchPosition);
                for (int axis = 0; axis < 3; axis++) {
                    scratchPosition[axis] += bodyPositions[SolarSystemData.EARTH][axis];
                }
            } else if (body >= SolarSystemData.MOON_FIRST) {
                // A moon's orbit is a circle around its planet
                int moon = body - SolarSystemData.MOON_FIRST;
                double[] parent = bodyPositions[SolarSystemData.MOON_PARENT[moon]];
                SolarSystemData.moonOrbitOffset(moon, angle, scratchOffset);
                for (int axis = 0; axis < 3; axis++) {
                    scratchPosition[axis] = parent[axis] + scratchOffset[axis];
                }
            } else {
                SolarSystemData.orbitPoint(body, julianDate, angle, scratchPosition);
                if (body == SolarSystemData.EARTH) {
                    // The elements describe the Earth-Moon barycenter, so shift the line to pass through Earth
                    SolarSystemData.moonOffset(julianDate, scratchOffset);
                    for (int axis = 0; axis < 3; axis++) {
                        scratchPosition[axis] -= scratchOffset[axis] * SolarSystemData.EARTH_TO_BARYCENTER;
                    }
                }
            }
            for (int axis = 0; axis < 3; axis++) {
                orbitBuffer.put((float) (scratchPosition[axis] - cameraEyePosition[axis]));
            }
        }
        orbitBuffer.position(0);
    }

    // Draw orbit paths for the selected object, or all planets in the Solar System view
    private void drawOrbitPaths() {
        // Sun (cameraTarget == 0) has no orbit - it's at the center
        if (orbitVisibility <= 0.001f || cameraTarget == SolarSystemData.SUN) return;

        GLES32.glUseProgram(orbitProgram);
        GLES32.glDisable(GLES32.GL_DEPTH_TEST); // Draw orbits on top
        GLES32.glEnableVertexAttribArray(orbitPositionHandler);
        GLES32.glUniformMatrix4fv(orbitMatrixHandler, 1, false, viewProjMatrix, 0);

        if (cameraTarget == SolarSystemData.SOLAR_SYSTEM) {
            // Thin faint orbit lines for every planet
            GLES32.glLineWidth(1.0f);
            GLES32.glUniform1f(orbitFadeHandler, 0.0f);
            for (int body = SolarSystemData.MERCURY; body <= SolarSystemData.NEPTUNE; body++) {
                if (body != SolarSystemData.MOON) {
                    drawOrbit(body, SYSTEM_ORBIT_ALPHA);
                }
            }
        } else if (moonsViewPlanet != NO_BODY) {
            // The moons view shows the orbits of the framed moons
            GLES32.glLineWidth(1.0f);
            GLES32.glUniform1f(orbitFadeHandler, 0.0f);
            for (int moon = 0; moon < SolarSystemData.MOON_COUNT; moon++) {
                if (SolarSystemData.MOON_PARENT[moon] == moonsViewPlanet && SolarSystemData.MOONS[moon].framed) {
                    drawOrbit(SolarSystemData.MOON_FIRST + moon, SYSTEM_ORBIT_ALPHA);
                }
            }
        } else {
            // The Moon shows its orbit around Earth, planets show their orbit around the Sun
            // The line fades with distance from the camera. Seen from close to the body the rest of the orbit flattens into a
            // horizon line, which would otherwise look like a broken corner
            GLES32.glLineWidth(2.0f);
            double[] focus = bodyPositions[cameraTarget];
            double dx = focus[0] - cameraEyePosition[0];
            double dy = focus[1] - cameraEyePosition[1];
            double dz = focus[2] - cameraEyePosition[2];
            double focusDistance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            GLES32.glUniform1f(orbitFadeHandler, (float) (focusDistance * ORBIT_FADE_DISTANCES));
            GLES32.glUniform3f(orbitFocusHandler, (float) dx, (float) dy, (float) dz);
            drawOrbit(cameraTarget, SELECTED_ORBIT_ALPHA);
        }

        GLES32.glDisableVertexAttribArray(orbitPositionHandler);
        GLES32.glEnable(GLES32.GL_DEPTH_TEST);
    }

    // Draw the orbit line of one body
    private void drawOrbit(int body, float baseAlpha) {
        fillOrbitBuffer(body);
        float alpha = baseAlpha * orbitVisibility;
        GLES32.glVertexAttribPointer(orbitPositionHandler, 3, GLES32.GL_FLOAT, false, 0, orbitBuffer);

        // A soft glow: the line is redrawn faintly with small screen offsets in rings around its true position
        float pixelScale = surfaceWidth / 1080.0f;
        float glowScale = alpha / SELECTED_ORBIT_ALPHA;
        GLES32.glUniform3f(orbitColorHandler, 0.6f, 0.8f, 1.0f);
        for (float[] ring : ORBIT_GLOW_RINGS) {
            GLES32.glUniform1f(orbitAlphaHandler, ring[1] * glowScale);
            for (int direction = 0; direction < ORBIT_GLOW_DIRECTIONS; direction++) {
                double angle = 2.0 * Math.PI * direction / ORBIT_GLOW_DIRECTIONS;
                float offsetX = (float) (Math.cos(angle) * ring[0] * pixelScale * 2.0 / surfaceWidth);
                float offsetY = (float) (Math.sin(angle) * ring[0] * pixelScale * 2.0 / surfaceHeight);
                GLES32.glUniform2f(orbitOffsetHandler, offsetX, offsetY);
                GLES32.glDrawArrays(GLES32.GL_LINE_LOOP, 0, ORBIT_SEGMENTS);
            }
        }

        // The crisp line itself on top
        GLES32.glUniform3f(orbitColorHandler, 1.0f, 1.0f, 1.0f);
        GLES32.glUniform2f(orbitOffsetHandler, 0.0f, 0.0f);
        GLES32.glUniform1f(orbitAlphaHandler, alpha);
        GLES32.glDrawArrays(GLES32.GL_LINE_LOOP, 0, ORBIT_SEGMENTS);
    }

    // Update viewport size when surface size changes (the projection is rebuilt every frame)
    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES32.glViewport(0, 0, width, height);
        createBlurFramebuffer(width, height);
        panelBlur.resize(width, height);
        surfaceWidth = width;
        surfaceHeight = height;
    }

    // Toggle pause state - freezes the simulation clock when paused
    public synchronized void togglePause() {
        isPaused = !isPaused;
    }

    // Set the pause state of the simulation clock
    public synchronized void setPaused(boolean paused) {
        isPaused = paused;
    }

    // Advance the simulation clock by the elapsed real time and place every body at the simulated date
    private void updateSimulation(float deltaSeconds) {
        // Fade the planet focus in and out and keep the focused planet spinning
        float blend = Math.min(1.0f, deltaSeconds * focusAnimationSpeed);
        focusShiftAmount += ((focusShifted ? 1.0f : 0.0f) - focusShiftAmount) * blend;
        tabletopShiftAmount += (tabletopShiftTarget - tabletopShiftAmount) * blend;
        focusBlurAmount += ((focusBlurred ? 1.0f : 0.0f) - focusBlurAmount) * blend;
        zoomBlurAmount += (zoomBlurWanted - zoomBlurAmount) * blend;
        if (focusSpinning) {
            focusSpinAngle = (focusSpinAngle + focusSpinDegreesPerSecond * deltaSeconds) % 360.0f;
        }
        synchronized (this) {
            if (dateAnimating) {
                // Ease out of the old date and into the current time, which is read again each frame so the glide lands exactly on it
                dateElapsed += deltaSeconds;
                float progress = Math.min(1.0f, dateElapsed / dateDuration);
                float eased = progress * progress * (3.0f - 2.0f * progress);
                double now = SolarSystemData.julianDateFromMillis(System.currentTimeMillis());
                julianDate = dateStart + (now - dateStart) * eased;
                if (progress >= 1.0f) {
                    dateAnimating = false;
                }
            } else if (!isPaused) {
                julianDate += deltaSeconds * timeRate / SolarSystemData.SECONDS_PER_DAY;
            }
            // The clock stays between 1990 and 2040, an eclipse replay may go outside that range
            if (eclipse == null) {
                julianDate = Math.clamp(julianDate, SolarSystemData.julianDateFromMillis(SolarSystemData.MIN_MILLIS),
                        SolarSystemData.julianDateFromMillis(SolarSystemData.MAX_MILLIS));
            }
        }
        updatePositions();
        if (eclipse != null) {
            updateEclipseGeometry();
        }
    }

    // Place the shadow axis of the replayed eclipse on Earth and put the Moon on that axis
    private void updateEclipseGeometry() {
        EclipseData data = eclipse;
        double date;
        synchronized (this) {
            date = julianDate;
        }
        data.elements(date, eclipseElements);
        double x = eclipseElements[0];
        double y = eclipseElements[1];
        double declination = eclipseElements[2];
        double axisLongitude = -eclipseElements[3]; // The hour angle of the axis is measured westwards
        double earthRadius = SolarSystemData.radiusUnits(SolarSystemData.EARTH);

        // Axes of the fundamental plane in Earth-fixed coordinates: z towards the Sun, east and north in the plane
        double cosD = Math.cos(declination);
        double sinD = Math.sin(declination);
        double cosL = Math.cos(axisLongitude);
        double sinL = Math.sin(axisLongitude);
        double[] axis = {cosD * cosL, cosD * sinL, sinD};
        double[] point = {x * -sinL + y * (-sinD * cosL), x * cosL + y * (-sinD * sinL), y * cosD};

        // Turn Earth so the shadow axis points at the Sun: the Earth-fixed axis must end up along the direction of the Sun
        double[] earthToSun = {-bodyPositions[SolarSystemData.EARTH][0], -bodyPositions[SolarSystemData.EARTH][1], -bodyPositions[SolarSystemData.EARTH][2]};
        double sunLength = Math.sqrt(earthToSun[0] * earthToSun[0] + earthToSun[1] * earthToSun[1] + earthToSun[2] * earthToSun[2]);
        Matrix.setRotateM(tiltMatrix, 0, (float) SolarSystemData.OBLIQUITY_DEGREES, 1.0f, 0.0f, 0.0f); // The inverse of Earth's tilt
        vectorScratch[0] = (float) (earthToSun[0] / sunLength);
        vectorScratch[1] = (float) (earthToSun[1] / sunLength);
        vectorScratch[2] = (float) (earthToSun[2] / sunLength);
        vectorScratch[3] = 0.0f;
        Matrix.multiplyMV(vectorResult, 0, tiltMatrix, 0, vectorScratch, 0);
        double axisAngle = Math.atan2(cosD * sinL, -cosD * cosL); // Direction of the axis around Earth's pole in the sphere's own frame
        double sunAngle = Math.atan2(vectorResult[2], vectorResult[0]);
        eclipseSpinDegrees = (float) Math.toDegrees(axisAngle - sunAngle);

        // Rotate to world space with the same rotation Earth is drawn with
        updateRotation(SolarSystemData.EARTH);
        System.arraycopy(rotationMatrix, 0, eclipseRotation, 0, 16);
        rotateEarthFixed(axis, eclipseAxisDirection, 1.0);
        rotateEarthFixed(point, eclipseAxisPoint, earthRadius);

        // The Moon sits on the shadow axis, which is what puts the shadow on Earth
        double[] earthPosition = bodyPositions[SolarSystemData.EARTH];
        for (int i = 0; i < 3; i++) {
            bodyPositions[SolarSystemData.MOON][i] = earthPosition[i] + eclipseAxisPoint[i]
                    + eclipseAxisDirection[i] * SolarSystemData.MOON_DISTANCE_UNITS;
        }

        // Direction from Earth's center to the observer
        double latitude = Math.toRadians(data.observerLatitude);
        double longitude = Math.toRadians(data.observerLongitude);
        double[] observer = {Math.cos(latitude) * Math.cos(longitude), Math.cos(latitude) * Math.sin(longitude), Math.sin(latitude)};
        rotateEarthFixed(observer, eclipseSite, 1.0);

        // Directions to every marked site (the replayed eclipse is the first one)
        double[] sites = eclipseSiteCoordinates;
        for (int site = 0; site < Math.min(sites.length / 2, MARKER_SITE_COUNT); site++) {
            double siteLatitude = Math.toRadians(sites[site * 2]);
            double siteLongitude = Math.toRadians(sites[site * 2 + 1]);
            double[] earthFixed = {Math.cos(siteLatitude) * Math.cos(siteLongitude), Math.cos(siteLatitude) * Math.sin(siteLongitude), Math.sin(siteLatitude)};
            rotateEarthFixed(earthFixed, eclipseSiteDirections[site], 1.0);
        }
    }

    // Turn an Earth-fixed vector (x to longitude 0, y to longitude 90 east, z to the North Pole) into world space, scaled
    private void rotateEarthFixed(double[] earthFixed, double[] out, double scale) {
        // The sphere texture has longitude 0 at local -x and the pole at local y
        vectorScratch[0] = (float) -earthFixed[0];
        vectorScratch[1] = (float) earthFixed[2];
        vectorScratch[2] = (float) earthFixed[1];
        vectorScratch[3] = 0.0f;
        Matrix.multiplyMV(vectorResult, 0, eclipseRotation, 0, vectorScratch, 0);
        out[0] = vectorResult[0] * scale;
        out[1] = vectorResult[1] * scale;
        out[2] = vectorResult[2] * scale;
    }

    // Draw the eclipse as seen from the ground at the simulated date
    private void drawEclipseGround() {
        EclipseData data = eclipse;
        double date;
        synchronized (this) {
            date = julianDate;
        }
        data.localCircumstances(date, eclipseCircumstances);
        double separation = eclipseCircumstances[0];
        double penumbra = eclipseCircumstances[1];
        double umbra = eclipseCircumstances[2];
        double sunRadius = (penumbra + umbra) / 2.0;
        double moonRadius = (penumbra - umbra) / 2.0;

        // The Moon moves east relative to the Sun, and east is on the left when looking at the Sun
        float moonX = (float) (-eclipseCircumstances[4] / sunRadius);
        float moonY = (float) (eclipseCircumstances[5] / sunRadius);
        float coverage = (float) Math.clamp((penumbra - separation) / (penumbra + umbra), 0.0, 1.0);
        float totality = 0.0f;
        if (umbra < 0.0) {
            double edge = -umbra;
            totality = (float) (1.0 - Math.clamp((separation - edge * 0.85) / (edge * 0.3), 0.0, 1.0));
        }
        float altitude = (float) Math.toDegrees(Math.asin(Math.clamp(eclipseCircumstances[3], -1.0, 1.0)));
        eclipseGroundView.draw((float) surfaceWidth / surfaceHeight, altitude, moonX, moonY, (float) (moonRadius / sunRadius), coverage, totality);
    }

    // Hide every marker
    private void clearMarkers() {
        float[] markers = markerBuffers[markerWriteIndex];
        java.util.Arrays.fill(markers, 0.0f);
        markers[MARKER_COUNT * 4] = -1.0f;
        markerSnapshot = markers;
        markerWriteIndex = 1 - markerWriteIndex;
    }

    // Place every body, the major moons and the small bodies at the simulated date
    private void updatePositions() {
        double date;
        synchronized (this) {
            date = julianDate;
        }
        for (int body = 0; body < SolarSystemData.BODY_COUNT; body++) {
            SolarSystemData.position(body, date, bodyPositions[body]);
        }
        for (int moon = 0; moon < SolarSystemData.MOON_COUNT; moon++) {
            SolarSystemData.moonPosition(SolarSystemData.MOON_FIRST + moon, date, bodyPositions[SolarSystemData.MOON_FIRST + moon]);
        }
        SolarSystemData.cometPosition(date, cometPosition);
        beltLabelPosition[0] = BELT_LABEL_AU * SolarSystemData.UNITS_PER_AU * Math.cos(Math.toRadians(100.0));
        beltLabelPosition[1] = 0.0;
        beltLabelPosition[2] = -BELT_LABEL_AU * SolarSystemData.UNITS_PER_AU * Math.sin(Math.toRadians(100.0));
    }

    // Whether a major moon is drawn: the layer is on, its planet's moons are framed, or it is the camera target
    private boolean isMoonVisible(int moon) {
        return layerMoons || moonsViewPlanet == SolarSystemData.MOON_PARENT[moon]
                || cameraTarget == SolarSystemData.MOON_FIRST + moon;
    }

    // Get how many radii of the target the camera must stay away from it
    private float getMinDistanceRadii(int target) {
        if (target == SolarSystemData.SOLAR_SYSTEM) return solarSystemMinDistanceRadii;
        return target == SolarSystemData.MOON ? minCameraDistanceRadii * moonMinDistanceFactor : minCameraDistanceRadii;
    }

    // Get the smallest zoom level of a camera target
    private float getMinScale(int target) {
        return target == SolarSystemData.SOLAR_SYSTEM ? solarSystemMinScale : minScale;
    }

    // Get the size the camera frames for a target: its radius, or a size that fits all moons while the moons view is on
    private double getFocusRadius(int target) {
        if (target == moonsViewPlanet && target < SolarSystemData.BODY_COUNT) {
            return moonsViewSpan * SolarSystemData.farthestMoonUnits(target) / baseCameraDistance;
        }
        return SolarSystemData.radiusUnits(target);
    }

    // Place the camera at the origin and build the view and projection matrices for this frame
    private void updateCamera() {
        // While an eclipse is replayed from space the camera looks from halfway between the observer's site and the Sun,
        // so the site stays in view while the Moon's shadow falls on the sunlit side of Earth
        if (eclipse != null && !isTransitioning) {
            double lookX = eclipseSite[0] + eclipseAxisDirection[0];
            double lookY = eclipseSite[1] + eclipseAxisDirection[1];
            double lookZ = eclipseSite[2] + eclipseAxisDirection[2];
            double length = Math.sqrt(lookX * lookX + lookY * lookY + lookZ * lookZ);
            if (length > 0.0) {
                cameraAzimuth = (float) Math.atan2(lookX, lookZ);
                cameraElevation = clampElevation((float) Math.asin(lookY / length));
            }
        }

        // Calculate camera target based on current focus, interpolating during transitions
        double focusRadius = getFocusRadius(cameraTarget);
        double[] endPos = bodyPositions[cameraTarget];
        if (isTransitioning) {
            float t = transitionProgress;
            // Use smooth easing function (ease-in-out)
            double easedT = t * t * (3.0f - 2.0f * t);
            for (int axis = 0; axis < 3; axis++) {
                cameraTargetPosition[axis] = transitionStartPos[axis] + (endPos[axis] - transitionStartPos[axis]) * easedT;
            }
            focusRadius = transitionStartRadius + (focusRadius - transitionStartRadius) * easedT;
        } else {
            System.arraycopy(endPos, 0, cameraTargetPosition, 0, 3);
        }

        // Calculate camera distance with collision detection
        double minDistance = focusRadius * getMinDistanceRadii(cameraTarget);
        double cameraDistance = baseCameraDistance * focusRadius / (zoomScale * (1.0f - (1.0f - focusZoomFactor) * focusShiftAmount));
        if (cameraDistance < minDistance) {
            cameraDistance = minDistance;
            float maxZoomForDistance = baseCameraDistance / getMinDistanceRadii(cameraTarget);
            if (zoomScale > maxZoomForDistance) {
                zoomScale = maxZoomForDistance;
            }
        }

        // Zooming in narrows the field of view and moves the camera back by the same factor, so the focused body keeps its size
        // while the bodies behind it look larger and closer, like a telephoto lens
        float maxZoom = Math.min(maxScale, baseCameraDistance / getMinDistanceRadii(cameraTarget)); // The closest zoom that can be reached
        float zoomProgress = maxZoom > 1.001f ? Math.clamp((float) (Math.log(zoomScale) / Math.log(maxZoom)), 0.0f, 1.0f) : 0.0f;
        float blurProgress = Math.clamp((zoomProgress - zoomBlurStart) / (zoomBlurFull - zoomBlurStart), 0.0f, 1.0f);
        zoomBlurWanted = blurProgress * blurProgress * (3.0f - 2.0f * blurProgress); // Eased again in updateSimulation, so it fades in and out smoothly
        zoomProgress = zoomProgress * zoomProgress * (3.0f - 2.0f * zoomProgress);
        float maxFactor = (float) (Math.tan(Math.toRadians(fieldOfView / 2.0)) / Math.tan(Math.toRadians(telephotoFieldOfView / 2.0)));
        float wantedFactor = 1.0f + (maxFactor - 1.0f) * zoomProgress;
        telephotoFactor += (wantedFactor - telephotoFactor) * telephotoSmoothing; // Eased so a jump of the zoom never snaps the lens
        currentFieldOfView = (float) Math.toDegrees(2.0 * Math.atan(Math.tan(Math.toRadians(fieldOfView / 2.0)) / telephotoFactor));
        cameraDistance *= telephotoFactor;

        double offsetX = cameraDistance * Math.cos(cameraElevation) * Math.sin(cameraAzimuth);
        double offsetY = cameraDistance * Math.sin(cameraElevation);
        double offsetZ = cameraDistance * Math.cos(cameraElevation) * Math.cos(cameraAzimuth);
        cameraEyePosition[0] = cameraTargetPosition[0] + offsetX;
        cameraEyePosition[1] = cameraTargetPosition[1] + offsetY;
        cameraEyePosition[2] = cameraTargetPosition[2] + offsetZ;
        for (int axis = 0; axis < 3; axis++) {
            cameraEyeFloat[axis] = (float) cameraEyePosition[axis];
        }

        // Everything is drawn relative to the camera, so the camera sits at the origin and looks back at the target
        Matrix.setLookAtM(earthViewMatrix, 0,
                0.0f, 0.0f, 0.0f,
                (float) -offsetX, (float) -offsetY, (float) -offsetZ,
                0.0f, 1.0f, 0.0f);

        // Pick the depth range of this frame: just in front of the target surface to just beyond the farthest body
        double targetRadius = SolarSystemData.radiusUnits(cameraTarget);
        double surfaceGap = Math.max(cameraDistance - targetRadius, targetRadius * 0.05);
        double farthest = 0.0;
        for (int body = 0; body < SolarSystemData.BODY_COUNT; body++) {
            double dx = bodyPositions[body][0] - cameraEyePosition[0];
            double dy = bodyPositions[body][1] - cameraEyePosition[1];
            double dz = bodyPositions[body][2] - cameraEyePosition[2];
            farthest = Math.max(farthest, Math.sqrt(dx * dx + dy * dy + dz * dz) + SolarSystemData.radiusUnits(body));
        }
        nearPlane = (float) (surfaceGap * NEAR_PLANE_FRACTION);
        farPlane = (float) Math.max(farthest * FAR_PLANE_MARGIN, nearPlane * 100.0);

        float ratio = (float) surfaceWidth / surfaceHeight;
        Matrix.perspectiveM(earthProjectionMatrix, 0, currentFieldOfView, ratio, nearPlane, farPlane);

        // Move the picture up so the focused planet sits above the card
        // In tabletop the whole picture sits in the top half, the screen below it stays space
        float shiftNdc = Math.max(focusShiftNdc * focusShiftAmount, tabletopShiftAmount);
        if (shiftNdc > 0.001f) {
            Matrix.setIdentityM(shiftMatrix, 0);
            shiftMatrix[13] = shiftNdc;
            Matrix.multiplyMM(scratchMatrix, 0, shiftMatrix, 0, earthProjectionMatrix, 0);
            System.arraycopy(scratchMatrix, 0, earthProjectionMatrix, 0, 16);
        }
        Matrix.multiplyMM(viewProjMatrix, 0, earthProjectionMatrix, 0, earthViewMatrix, 0);
    }

    // Get the position of a target relative to the camera as a float vector
    private void setRelativePosition(int target) {
        relativePosition[0] = (float) (bodyPositions[target][0] - cameraEyePosition[0]);
        relativePosition[1] = (float) (bodyPositions[target][1] - cameraEyePosition[1]);
        relativePosition[2] = (float) (bodyPositions[target][2] - cameraEyePosition[2]);
        relativePosition[3] = 1.0f;
    }

    // Calculate the light direction from the Sun to a target into the shared light direction
    private void updateLightDirection(int target) {
        double x = bodyPositions[target][0];
        double y = bodyPositions[target][1];
        double z = bodyPositions[target][2];
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length > 0.001) {
            lightDirection[0] = (float) (x / length);
            lightDirection[1] = (float) (y / length);
            lightDirection[2] = (float) (z / length);
        }
    }

    // Build the rotation that keeps the center face of a body that is locked to its orbit pointing at its parent
    private void setLockedRotation(int body, int parent) {
        double towardParentX = bodyPositions[parent][0] - bodyPositions[body][0];
        double towardParentZ = bodyPositions[parent][2] - bodyPositions[body][2];
        float lockDegrees = (float) Math.toDegrees(Math.atan2(towardParentZ, -towardParentX)) + focusSpinOffset(body);
        Matrix.setRotateM(rotationMatrix, 0, lockDegrees, 0.0f, 1.0f, 0.0f);
    }

    // Build the spin matrix of a body at the simulated date
    private void updateRotation(int body) {
        if (body == SolarSystemData.EARTH) {
            // Earth spins by sidereal time (or as the eclipse replay needs) around an axis tilted by the obliquity of the ecliptic
            float spin = eclipse != null ? eclipseSpinDegrees : SolarSystemData.spinDegrees(body, julianDate);
            Matrix.setRotateM(scratchMatrix, 0, spin + focusSpinOffset(body), 0.0f, 1.0f, 0.0f);
            Matrix.setRotateM(tiltMatrix, 0, (float) -SolarSystemData.OBLIQUITY_DEGREES, 1.0f, 0.0f, 0.0f);
            Matrix.multiplyMM(rotationMatrix, 0, tiltMatrix, 0, scratchMatrix, 0);
        } else if (body == SolarSystemData.MOON) {
            // The Moon is locked to its orbit, so its center face always points at Earth
            setLockedRotation(body, SolarSystemData.EARTH);
        } else {
            Matrix.setRotateM(rotationMatrix, 0, SolarSystemData.spinDegrees(body, julianDate) + focusSpinOffset(body), 0.0f, 1.0f, 0.0f);
        }
    }

    // Seconds that drive the animation of the Sun, wrapped so the float keeps its precision
    private static float getSunTime() {
        return (float) ((System.nanoTime() / 1.0e9) % SUN_TIME_WRAP_SECONDS);
    }

    // Draw the glow of the Sun on top of the scene: a camera facing quad that is larger than the Sun and never smaller than a share of its distance
    private void drawSunGlow() {
        setRelativePosition(SolarSystemData.SUN);
        float distance = (float) Math.sqrt(relativePosition[0] * relativePosition[0]
                + relativePosition[1] * relativePosition[1] + relativePosition[2] * relativePosition[2]);
        float sunRadius = (float) SolarSystemData.radiusUnits(SolarSystemData.SUN);
        float halfSize = Math.max(sunRadius * SUN_GLOW_RADII, distance * SUN_GLOW_MIN_DISTANCE_FRACTION);

        // The screen's right and up directions are the first two rows of the view rotation
        sunGlowRight[0] = earthViewMatrix[0];
        sunGlowRight[1] = earthViewMatrix[4];
        sunGlowRight[2] = earthViewMatrix[8];
        sunGlowUp[0] = earthViewMatrix[1];
        sunGlowUp[1] = earthViewMatrix[5];
        sunGlowUp[2] = earthViewMatrix[9];
        sphere.drawSunGlow(viewProjMatrix, relativePosition, sunGlowRight, sunGlowUp, halfSize, sunRadius, getSunTime(), SUN_GLOW_STRENGTH);
    }

    // Get the extra spin of a body while its planet info is shown (only the focused body spins)
    private float focusSpinOffset(int body) {
        return body == cameraTarget ? focusSpinAngle : 0.0f;
    }

    // Draw one body with its real size, position and rotation
    private void drawBody(int body) {
        setRelativePosition(body);
        float radius = (float) SolarSystemData.radiusUnits(body);
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, relativePosition[0], relativePosition[1], relativePosition[2]);
        Matrix.scaleM(modelMatrix, 0, radius, radius, radius);
        updateRotation(body);

        // The rotated model matrix is also used to light the surface, so the lit side stays fixed while the surface spins
        float[] tempMatrix = scratchMatrix;
        Matrix.multiplyMM(tempMatrix, 0, modelMatrix, 0, rotationMatrix, 0);
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, tempMatrix, 0);
        updateLightDirection(body);

        if (body == SolarSystemData.SUN) {
            // Draw the animated Sun, the shader needs the camera in the Sun's own frame to darken the edge of the disc
            float glowIntensity = 0.5f + (float) (Math.sin(System.currentTimeMillis() / 1000.0) * 0.2);
            Matrix.invertM(sunInverseMatrix, 0, tempMatrix, 0);
            sunCameraLocal[0] = sunInverseMatrix[12];
            sunCameraLocal[1] = sunInverseMatrix[13];
            sunCameraLocal[2] = sunInverseMatrix[14];
            sphere.drawSun(bodyTextures[body], mvpMatrix, glowIntensity, sunCameraLocal, getSunTime());
        } else if (body == SolarSystemData.EARTH) {
            // Draw the Earth with specular, normal maps, and lighting, honoring the layer toggles
            float cloudRotationDegrees = (float) (((julianDate - SolarSystemData.J2000) * cloudDriftDegreesPerDay) % 360.0);
            if (eclipse != null) {
                // The Moon's shadow: axis point and direction in world space, Earth's center relative to the camera
                for (int i = 0; i < 3; i++) {
                    shadowPointFloat[i] = (float) eclipseAxisPoint[i];
                    shadowDirectionFloat[i] = (float) eclipseAxisDirection[i];
                    shadowCenterFloat[i] = relativePosition[i];
                }
                shadowParamsFloat[0] = (float) eclipseElements[4];
                shadowParamsFloat[1] = (float) eclipseElements[5];
                shadowParamsFloat[2] = (float) eclipse.getTanF1();
                shadowParamsFloat[3] = (float) eclipse.getTanF2();
                sphere.setEarthShadow(shadowPointFloat, shadowDirectionFloat, shadowParamsFloat, shadowCenterFloat, radius);
            } else {
                sphere.setEarthShadow(null, null, null, null, 0.0f);
            }
            sphere.drawEarth(bodyTextures[body], earthNightTexture, cloudTexture, earthSpecularTexture, earthNormalTexture,
                    cloudRotationDegrees, layerClouds ? cloudAlpha : 0.0f, mvpMatrix, tempMatrix,
                    lightDirection, lightColor, layerAtmosphere ? 1.0f : 0.0f, layerCityLights ? 1.0f : 0.0f);
            if (layerAtmosphere) {
                drawShell(radius * earthShellScale, EARTH_SHELL_COLOR, 1.6f);
            }
        } else {
            sphere.drawPlanet(bodyTextures[body], mvpMatrix, tempMatrix, lightDirection, lightColor);
        }

        if (body == SolarSystemData.VENUS && venusCloudsVisible) {
            drawVenusClouds(radius);
        }
        if (body == SolarSystemData.SATURN) {
            drawSaturnRings(radius);
        }
    }

    // Draw an additive atmosphere shell around the body that was just drawn (its position is still in the relative position)
    private void drawShell(float shellRadius, float[] color, float strength) {
        Matrix.setIdentityM(shellMatrix, 0);
        Matrix.translateM(shellMatrix, 0, relativePosition[0], relativePosition[1], relativePosition[2]);
        Matrix.scaleM(shellMatrix, 0, shellRadius, shellRadius, shellRadius);
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, shellMatrix, 0);
        sphere.drawShell(mvpMatrix, shellMatrix, lightDirection, color, strength);
    }

    // Draw Venus's drifting cloud sphere and pale yellow haze over the surface
    private void drawVenusClouds(float venusRadius) {
        float drift = (float) (((julianDate - SolarSystemData.J2000) * venusCloudDriftDegreesPerDay) % 360.0);
        float cloudRadius = venusRadius * venusCloudScale;
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, relativePosition[0], relativePosition[1], relativePosition[2]);
        Matrix.scaleM(modelMatrix, 0, cloudRadius, cloudRadius, cloudRadius);
        Matrix.setRotateM(rotationMatrix, 0, drift, 0.0f, 1.0f, 0.0f);
        Matrix.multiplyMM(scratchMatrix, 0, modelMatrix, 0, rotationMatrix, 0);
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, scratchMatrix, 0);
        sphere.drawPlanet(venusCloudTexture, mvpMatrix, scratchMatrix, lightDirection, lightColor);
        drawShell(venusRadius * venusHazeScale, VENUS_HAZE_COLOR, 1.0f);
    }

    // Draw one moon with its own texture, its real shape (long along the line to its planet, lumpy for the small irregular moons)
    private void drawMajorMoon(int moon) {
        MoonCatalog.Moon info = SolarSystemData.MOONS[moon];
        int target = SolarSystemData.MOON_FIRST + moon;
        setRelativePosition(target);
        float radius = (float) SolarSystemData.radiusUnits(target);

        // A moon smaller than a pixel is not drawn, and one that is small keeps a plain color instead of loading its texture
        float distance = (float) Math.sqrt(relativePosition[0] * relativePosition[0] + relativePosition[1] * relativePosition[1]
                + relativePosition[2] * relativePosition[2]);
        float pixelRadius = radius / Math.max(distance, 1.0e-6f) * (surfaceHeight / 2.0f) / (float) Math.tan(Math.toRadians(currentFieldOfView / 2.0));
        if (pixelRadius < MOON_MIN_DRAW_PIXELS && cameraTarget != target) return;

        // The model is the shape scaled in its own axes, then turned so its long axis points at the planet, then moved
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.translateM(modelMatrix, 0, relativePosition[0], relativePosition[1], relativePosition[2]);
        setLockedRotation(target, SolarSystemData.MOON_PARENT[moon]);
        Matrix.multiplyMM(scratchMatrix, 0, modelMatrix, 0, rotationMatrix, 0);
        System.arraycopy(scratchMatrix, 0, moonNormalMatrix, 0, 16);
        Matrix.scaleM(scratchMatrix, 0, radius * info.shapeX, radius * info.shapeY, radius * info.shapeZ);
        // The lighting needs the opposite scale, so the surface of a stretched moon is shaded as the stretched surface it is
        Matrix.scaleM(moonNormalMatrix, 0, radius / info.shapeX, radius / info.shapeY, radius / info.shapeZ);
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, scratchMatrix, 0);
        updateLightDirection(target);

        int texture = getMoonTexture(moon, pixelRadius);
        if (texture == 0) {
            // Not loaded yet: the average color of the moon on one white pixel
            texture = moonPlaceholderTexture;
            tintColor[0] = ((info.tint >> 16) & 0xFF) / 255.0f;
            tintColor[1] = ((info.tint >> 8) & 0xFF) / 255.0f;
            tintColor[2] = (info.tint & 0xFF) / 255.0f;
        } else {
            tintColor[0] = 1.0f;
            tintColor[1] = 1.0f;
            tintColor[2] = 1.0f;
        }
        sphere.drawPlanet(texture, mvpMatrix, moonNormalMatrix, lightDirection, lightColor,
                tintColor, TITAN_RIM_COLOR, info.rim ? 1.4f : 0.0f, info.lumpy);
    }

    // Draw Saturn's rings around its current position with the proper tilt
    private void drawSaturnRings(float saturnRadius) {
        float[] ringModelMatrix = ringModelScratch;
        Matrix.setIdentityM(ringModelMatrix, 0);
        Matrix.translateM(ringModelMatrix, 0, relativePosition[0], relativePosition[1], relativePosition[2]);
        // Apply Saturn's axial tilt to the rings
        Matrix.rotateM(ringModelMatrix, 0, saturnRingTilt, 0.0f, 0.0f, 1.0f); // Tilt around Z-axis
        float ringRadius = saturnRadius * saturnRingScale;
        Matrix.scaleM(ringModelMatrix, 0, ringRadius, ringRadius * 0.01f, ringRadius); // Flatten rings
        sphere.drawRings(saturnRingTexture, viewProjMatrix, ringModelMatrix);
    }

    // Draw the asteroid belt and Halley's Comet with its tails, honoring the layer toggles
    private void drawSmallBodies() {
        if (layerBelt) {
            smallBodies.drawBelt(viewProjMatrix, cameraEyeFloat, (float) (julianDate - SolarSystemData.J2000), density);
        }
        if (layerComets) {
            float strength = smallBodies.updateComet(julianDate, cometPosition);
            smallBodies.drawComet(viewProjMatrix, cameraEyePosition, julianDate, strength, density);
        }
    }

    // Project a world position to the screen into one marker slot, returns false when it is behind the camera
    private boolean writeMarker(float[] markers, int slot, double x, double y, double z, double radiusUnits, float projectionScale) {
        relativePosition[0] = (float) (x - cameraEyePosition[0]);
        relativePosition[1] = (float) (y - cameraEyePosition[1]);
        relativePosition[2] = (float) (z - cameraEyePosition[2]);
        relativePosition[3] = 1.0f;
        Matrix.multiplyMV(clipPosition, 0, viewProjMatrix, 0, relativePosition, 0);
        if (clipPosition[3] <= 0.0f) return false;

        int base = slot * 4;
        markers[base] = (clipPosition[0] / clipPosition[3] * 0.5f + 0.5f) * surfaceWidth;
        markers[base + 1] = (0.5f - clipPosition[1] / clipPosition[3] * 0.5f) * surfaceHeight;
        markers[base + 2] = (float) radiusUnits * projectionScale / clipPosition[3];
        markers[base + 3] = 1.0f;
        return true;
    }

    // Publish where every other body appears on screen so the marker overlay can draw rings and names
    private void updateMarkers() {
        float[] markers = markerBuffers[markerWriteIndex];
        float projectionScale = (surfaceHeight / 2.0f) / (float) Math.tan(Math.toRadians(currentFieldOfView / 2.0));

        // Find where the focused body is so markers hidden behind it can be skipped (the Solar System view has nothing to hide behind)
        setRelativePosition(cameraTarget);
        Matrix.multiplyMV(clipPosition, 0, viewProjMatrix, 0, relativePosition, 0);
        float targetX = (clipPosition[0] / clipPosition[3] * 0.5f + 0.5f) * surfaceWidth;
        float targetY = (0.5f - clipPosition[1] / clipPosition[3] * 0.5f) * surfaceHeight;
        float targetDepth = clipPosition[3];
        float targetRadius = cameraTarget == SolarSystemData.SOLAR_SYSTEM ? 0.0f
                : (float) SolarSystemData.radiusUnits(cameraTarget) * projectionScale / targetDepth;
        targetScreenX = targetX;
        targetScreenY = targetY;
        targetScreenRadius = targetRadius;

        for (int slot = 0; slot < MARKER_COUNT; slot++) {
            markers[slot * 4 + 3] = 0.0f;
            int target = targetOfSlot(slot);
            if (target == cameraTarget) continue;

            if (slot >= MARKER_SITE_FIRST) {
                // The eclipse sites show on the side of Earth that faces the camera
                int site = slot - MARKER_SITE_FIRST;
                if (eclipse != null && site * 2 < eclipseSiteCoordinates.length) {
                    double[] earthPosition = bodyPositions[SolarSystemData.EARTH];
                    double[] direction = eclipseSiteDirections[site];
                    double towardCamera = (cameraEyePosition[0] - earthPosition[0]) * direction[0]
                            + (cameraEyePosition[1] - earthPosition[1]) * direction[1]
                            + (cameraEyePosition[2] - earthPosition[2]) * direction[2];
                    double earthRadius = SolarSystemData.radiusUnits(SolarSystemData.EARTH);
                    if (towardCamera > earthRadius) {
                        writeMarker(markers, slot, earthPosition[0] + direction[0] * earthRadius,
                                earthPosition[1] + direction[1] * earthRadius, earthPosition[2] + direction[2] * earthRadius, 0.0, projectionScale);
                    }
                }
                continue;
            }
            if (target == NO_BODY) {
                // The belt and comet labels only show in the Solar System view
                if (cameraTarget != SolarSystemData.SOLAR_SYSTEM) continue;
                if (slot == MARKER_BELT && layerBelt) {
                    writeMarker(markers, slot, beltLabelPosition[0], beltLabelPosition[1], beltLabelPosition[2], 0.0, projectionScale);
                } else if (slot == MARKER_COMET && layerComets) {
                    writeMarker(markers, slot, cometPosition[0], cometPosition[1], cometPosition[2], 0.0, projectionScale);
                }
                continue;
            }

            // The Moon sits on top of Earth in the Solar System view, so only its planet is marked
            if (target == SolarSystemData.MOON && cameraTarget == SolarSystemData.SOLAR_SYSTEM) continue;
            // Major moons are only marked when they are drawn, and never in the Solar System view where they sit on their planets
            if (target >= SolarSystemData.MOON_FIRST && (cameraTarget == SolarSystemData.SOLAR_SYSTEM
                    || !isMoonVisible(target - SolarSystemData.MOON_FIRST))) continue;

            if (!writeMarker(markers, slot, bodyPositions[target][0], bodyPositions[target][1], bodyPositions[target][2],
                    SolarSystemData.radiusUnits(target), projectionScale)) continue;

            // A body behind the focused body is hidden by it
            if (clipPosition[3] > targetDepth && Math.hypot(markers[slot * 4] - targetX, markers[slot * 4 + 1] - targetY) < targetRadius) {
                markers[slot * 4 + 3] = 0.0f;
            }
        }
        markers[MARKER_COUNT * 4] = highlightedTarget == NO_BODY ? -1.0f : slotOfTarget(highlightedTarget);
        markerSnapshot = markers;
        markerWriteIndex = 1 - markerWriteIndex;
    }

    // Scale the zoom level and clamp it to valid range with collision detection
    public void scaleSphere(float scaleFactor) {
        float newZoomScale = zoomScale * scaleFactor;

        // Apply collision detection based on current camera target
        float maxZoomForDistance = baseCameraDistance / getMinDistanceRadii(cameraTarget);
        if (newZoomScale > maxZoomForDistance) {
            newZoomScale = maxZoomForDistance;
        }

        // Zooming out past Neptune opens the Solar System view
        if (cameraTarget == SolarSystemData.NEPTUNE && zoomScale <= minScale * 1.001f && scaleFactor < 1.0f) {
            zoomOutPull *= scaleFactor;
            if (zoomOutPull < zoomOutPullLimit) {
                zoomOutPull = 1.0f;
                cycleCameraTarget(true);
                return;
            }
        } else {
            zoomOutPull = 1.0f;
        }

        // Clamp to general min/max scale
        float smallestScale = getMinScale(cameraTarget);
        if (newZoomScale < smallestScale) {
            zoomScale = smallestScale;
        } else zoomScale = Math.min(newZoomScale, maxScale);
    }

    // Set camera angles for orbiting around the current target
    public void setCameraAngles(float azimuth, float elevation) {
        cameraAzimuth = normalizeAzimuth(azimuth);
        cameraElevation = clampElevation(elevation);
    }

    // Cycle camera target through all celestial bodies: Sun → Mercury → Venus → Earth → Moon → Mars → Jupiter → Saturn → Uranus → Neptune → Solar System → Sun
    public synchronized void cycleCameraTarget(boolean swipeLeft) {
        // While an eclipse is replayed a swipe switches the eclipse
        if (eclipse != null) {
            if (eclipseSwipeListener != null) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> eclipseSwipeListener.onEclipseSwipe(swipeLeft));
            }
            return;
        }
        if (!isTransitioning) {
            // From a major moon the cycle continues from its planet
            int current = cameraTarget >= SolarSystemData.MOON_FIRST
                    ? SolarSystemData.MOON_PARENT[cameraTarget - SolarSystemData.MOON_FIRST] : cameraTarget;
            highlightedTarget = NO_BODY;
            // The Solar System view is in the menu, not in the swipe cycle, so a swipe from it goes to the Sun or Neptune
            int count = SolarSystemData.BODY_COUNT;
            if (current >= count) {
                startTransition(swipeLeft ? 0 : count - 1);
            } else if (swipeLeft) {
                // Swipe left: forward through all planets
                startTransition((current + 1) % count);
            } else {
                // Swipe right: backward through all planets
                startTransition((current + count - 1) % count);
            }
        }
    }

    // Start flying the camera from the current target to a new one
    private void startTransition(int newTarget) {
        // Store the current camera target position as the start of transition
        System.arraycopy(bodyPositions[cameraTarget], 0, transitionStartPos, 0, 3);
        transitionStartRadius = getFocusRadius(cameraTarget);

        isTransitioning = true;
        int previousTarget = cameraTarget;
        cameraTarget = newTarget;

        // Leaving a planet and its moons ends the moons view
        if (moonsViewPlanet != NO_BODY && newTarget != moonsViewPlanet
                && !(newTarget >= SolarSystemData.MOON_FIRST && SolarSystemData.MOON_PARENT[newTarget - SolarSystemData.MOON_FIRST] == moonsViewPlanet)) {
            moonsViewPlanet = NO_BODY;
            cameraElevation = 0.0f;
            zoomScale = 1.0f;
        }

        // The Solar System view looks down at the orbits, every other view looks from the side
        if (cameraTarget == SolarSystemData.SOLAR_SYSTEM) {
            cameraElevation = solarSystemElevation;
            zoomScale = 1.0f;
        } else if (previousTarget == SolarSystemData.SOLAR_SYSTEM) {
            cameraElevation = 0.0f;
            zoomScale = 1.0f;
        }
        transitionProgress = 0.0f;
    }

    // Update transition progress and motion blur intensity during camera movement
    private synchronized void updateTransition(float frames) {
        float newProgress = transitionProgress + TRANSITION_SPEED * frames;
        if (newProgress >= 1.0f) {
            transitionProgress = 1.0f;
            isTransitioning = false;
            motionBlurIntensity = 0.0f;
            highlightedTarget = NO_BODY;
        } else {
            transitionProgress = newProgress;
            motionBlurIntensity = (float) Math.sin(transitionProgress * Math.PI) * 1.2f;
        }
    }

    // Draw the background space texture as a large sphere centered on the camera
    private void drawBackground() {
        // Sit halfway through the depth range (geometrically) so the sphere is never clipped
        float backgroundScale = (float) Math.sqrt((double) nearPlane * farPlane);
        Matrix.setIdentityM(modelMatrix, 0);
        Matrix.scaleM(modelMatrix, 0, backgroundScale, backgroundScale, backgroundScale);
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0);
        sphere.drawBackground(backgroundTexture, mvpMatrix);
    }

    // Create the shader program used to blur the full rendered frame
    private void initBlurPass() {
        // The old GL objects died with the previous context, so just forget their ids
        blurFramebuffer = 0;
        blurColorTexture = 0;
        blurDepthBuffer = 0;

        String vertexCode =
                "attribute vec2 aPosition;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  vTexCoord = aPosition * 0.5 + 0.5;" +
                        "  gl_Position = vec4(aPosition, 0.0, 1.0);" +
                        "}";
        // Radial (zoom) blur towards the screen center, strongest at the edges
        String fragmentCode =
                "precision mediump float;" +
                        "uniform sampler2D uScene;" +
                        "uniform float uBlurIntensity;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  vec2 dir = vec2(0.5) - vTexCoord;" +
                        "  vec4 sum = vec4(0.0);" +
                        "  for (int i = 0; i < 12; i++) {" +
                        "    float t = float(i) / 12.0;" +
                        "    sum += texture2D(uScene, vTexCoord + dir * t * uBlurIntensity * 0.12);" +
                        "  }" +
                        "  gl_FragColor = vec4((sum / 12.0).rgb, 1.0);" +
                        "}";

        int vs = loadShader(GLES32.GL_VERTEX_SHADER, vertexCode);
        int fs = loadShader(GLES32.GL_FRAGMENT_SHADER, fragmentCode);
        blurProgram = GLES32.glCreateProgram();
        GLES32.glAttachShader(blurProgram, vs);
        GLES32.glAttachShader(blurProgram, fs);
        GLES32.glLinkProgram(blurProgram);
        int[] linkStatus = new int[1];
        GLES32.glGetProgramiv(blurProgram, GLES32.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] == 0) {
            android.util.Log.e("Globe3D.Renderer", "Blur program failed to link: " + GLES32.glGetProgramInfoLog(blurProgram));
        }
        blurPositionHandler = GLES32.glGetAttribLocation(blurProgram, "aPosition");
        blurSceneHandler = GLES32.glGetUniformLocation(blurProgram, "uScene");
        blurIntensityHandler = GLES32.glGetUniformLocation(blurProgram, "uBlurIntensity");

        // Soft blur of the scene behind the focused planet: samples spread over a disc
        String gaussFragmentCode =
                "precision mediump float;" +
                        "uniform sampler2D uScene;" +
                        "uniform vec2 uRadius;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  vec4 sum = texture2D(uScene, vTexCoord);" +
                        "  for (int i = 0; i < 24; i++) {" +
                        "    float r = sqrt((float(i) + 0.5) / 24.0);" +
                        "    float a = float(i) * 2.39996;" +
                        "    sum += texture2D(uScene, vTexCoord + vec2(cos(a), sin(a)) * r * uRadius);" +
                        "  }" +
                        "  gl_FragColor = vec4((sum / 25.0).rgb, 1.0);" +
                        "}";
        int gaussFragment = loadShader(GLES32.GL_FRAGMENT_SHADER, gaussFragmentCode);
        gaussProgram = GLES32.glCreateProgram();
        GLES32.glAttachShader(gaussProgram, vs);
        GLES32.glAttachShader(gaussProgram, gaussFragment);
        GLES32.glBindAttribLocation(gaussProgram, 0, "aPosition");
        GLES32.glLinkProgram(gaussProgram);
        GLES32.glGetProgramiv(gaussProgram, GLES32.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] == 0) {
            android.util.Log.e("Globe3D.Renderer", "Blur program failed to link: " + GLES32.glGetProgramInfoLog(gaussProgram));
        }
        gaussSceneHandler = GLES32.glGetUniformLocation(gaussProgram, "uScene");
        gaussRadiusHandler = GLES32.glGetUniformLocation(gaussProgram, "uRadius");

        float[] quad = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
        ByteBuffer bb = ByteBuffer.allocateDirect(quad.length * 4);
        bb.order(ByteOrder.nativeOrder());
        blurQuadBuffer = bb.asFloatBuffer();
        blurQuadBuffer.put(quad);
        blurQuadBuffer.position(0);

        panelBlur.init();
    }

    // (Re)create the offscreen framebuffer the scene is rendered into while blurring
    private void createBlurFramebuffer(int width, int height) {
        int[] ids = new int[1];
        if (blurFramebuffer != 0) {
            ids[0] = blurFramebuffer;
            GLES32.glDeleteFramebuffers(1, ids, 0);
            ids[0] = blurColorTexture;
            GLES32.glDeleteTextures(1, ids, 0);
            ids[0] = blurDepthBuffer;
            GLES32.glDeleteRenderbuffers(1, ids, 0);
            blurFramebuffer = 0;
        }

        GLES32.glGenTextures(1, ids, 0);
        blurColorTexture = ids[0];
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, blurColorTexture);
        GLES32.glTexImage2D(GLES32.GL_TEXTURE_2D, 0, GLES32.GL_RGBA, width, height, 0, GLES32.GL_RGBA, GLES32.GL_UNSIGNED_BYTE, null);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MIN_FILTER, GLES32.GL_LINEAR);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MAG_FILTER, GLES32.GL_LINEAR);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_WRAP_S, GLES32.GL_CLAMP_TO_EDGE);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_WRAP_T, GLES32.GL_CLAMP_TO_EDGE);

        GLES32.glGenRenderbuffers(1, ids, 0);
        blurDepthBuffer = ids[0];
        GLES32.glBindRenderbuffer(GLES32.GL_RENDERBUFFER, blurDepthBuffer);
        GLES32.glRenderbufferStorage(GLES32.GL_RENDERBUFFER, GLES32.GL_DEPTH_COMPONENT24, width, height);

        GLES32.glGenFramebuffers(1, ids, 0);
        blurFramebuffer = ids[0];
        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, blurFramebuffer);
        GLES32.glFramebufferTexture2D(GLES32.GL_FRAMEBUFFER, GLES32.GL_COLOR_ATTACHMENT0, GLES32.GL_TEXTURE_2D, blurColorTexture, 0);
        GLES32.glFramebufferRenderbuffer(GLES32.GL_FRAMEBUFFER, GLES32.GL_DEPTH_ATTACHMENT, GLES32.GL_RENDERBUFFER, blurDepthBuffer);
        if (GLES32.glCheckFramebufferStatus(GLES32.GL_FRAMEBUFFER) != GLES32.GL_FRAMEBUFFER_COMPLETE) {
            android.util.Log.e("Globe3D.Renderer", "Blur framebuffer incomplete; blur disabled");
            blurFramebuffer = 0;
        }
        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, 0);
    }

    // Draw the offscreen scene to the screen with a radial motion blur applied to the whole frame
    private void drawBlurPass() {
        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, 0);
        GLES32.glClear(GLES32.GL_COLOR_BUFFER_BIT | GLES32.GL_DEPTH_BUFFER_BIT);
        GLES32.glDisable(GLES32.GL_DEPTH_TEST);
        GLES32.glDisable(GLES32.GL_BLEND);

        GLES32.glUseProgram(blurProgram);
        GLES32.glActiveTexture(GLES32.GL_TEXTURE0);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, blurColorTexture);
        GLES32.glUniform1i(blurSceneHandler, 0);
        GLES32.glUniform1f(blurIntensityHandler, motionBlurIntensity);

        GLES32.glEnableVertexAttribArray(blurPositionHandler);
        GLES32.glVertexAttribPointer(blurPositionHandler, 2, GLES32.GL_FLOAT, false, 0, blurQuadBuffer);
        GLES32.glDrawArrays(GLES32.GL_TRIANGLE_STRIP, 0, 4);
        GLES32.glDisableVertexAttribArray(blurPositionHandler);

        GLES32.glEnable(GLES32.GL_DEPTH_TEST);
        GLES32.glEnable(GLES32.GL_BLEND);
    }

    // Draw the offscreen scene to the screen blurred, the focused planet is drawn sharp on top afterward
    private void drawGaussianPass() {
        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, 0);
        GLES32.glClear(GLES32.GL_COLOR_BUFFER_BIT | GLES32.GL_DEPTH_BUFFER_BIT);
        GLES32.glDisable(GLES32.GL_DEPTH_TEST);
        GLES32.glDisable(GLES32.GL_BLEND);

        GLES32.glUseProgram(gaussProgram);
        GLES32.glActiveTexture(GLES32.GL_TEXTURE0);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, blurColorTexture);
        GLES32.glUniform1i(gaussSceneHandler, 0);
        float radius = focusBlurRadiusDp * density * Math.max(focusBlurAmount, zoomBlurAmount);
        GLES32.glUniform2f(gaussRadiusHandler, radius / surfaceWidth, radius / surfaceHeight);

        GLES32.glEnableVertexAttribArray(0);
        GLES32.glVertexAttribPointer(0, 2, GLES32.GL_FLOAT, false, 0, blurQuadBuffer);
        GLES32.glDrawArrays(GLES32.GL_TRIANGLE_STRIP, 0, 4);
        GLES32.glDisableVertexAttribArray(0);

        GLES32.glEnable(GLES32.GL_DEPTH_TEST);
        GLES32.glEnable(GLES32.GL_BLEND);
    }

    // Clamp elevation angle to valid range to prevent camera from going too high or low
    private float clampElevation(float value) {
        if (value < minElevation) {
            return minElevation;
        } else if (value > maxElevation) {
            return maxElevation;
        }
        return value;
    }

    // Normalize azimuth angle to range [-PI, PI] for consistent camera rotation
    private float normalizeAzimuth(float value) {
        value = value % fullTurn;
        if (value > Math.PI) {
            value -= fullTurn;
        } else if (value < -Math.PI) {
            value += fullTurn;
        }
        return value;
    }
}
