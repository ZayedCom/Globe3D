package com.app.nfusion.globe3d;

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
    private static final float fieldOfView = 45.0f; // Vertical field of view in degrees
    private static final float minElevation = -1.4f; // Minimum camera vertical angle
    private static final float maxElevation = 1.4f; // Maximum camera vertical angle
    private static final float fullTurn = (float) (Math.PI * 2.0f); // Full rotation in radians
    private static final float minScale = 0.1f; // Minimum allowed zoom level
    private static final float solarSystemMinScale = 0.05f; // Minimum zoom level of the Solar System view, so Neptune's orbit fits
    private static final float solarSystemMinDistanceRadii = 0.28f; // Closest the Solar System view can zoom in (about 0.3 au)
    private static final float solarSystemElevation = (float) Math.toRadians(70.0); // Camera tilt of the Solar System view
    private static final float zoomOutPullLimit = 0.75f; // Accumulated pinch-out at Neptune's farthest zoom that opens the Solar System view
    private static final float maxScale = 5.0f; // Maximum allowed zoom level

    // Static constants - Picking
    public static final int NO_BODY = -1; // Result of a pick that did not hit any body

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

    // Static constants - Orbit lines
    private static final int ORBIT_SEGMENTS = 180; // Number of segments for smooth orbit lines
    private static final float SELECTED_ORBIT_ALPHA = 0.7f; // Opacity of the orbit line of the focused body
    private static final float SYSTEM_ORBIT_ALPHA = 0.22f; // Opacity of the orbit lines in the Solar System view

    // Final instance fields
    private final Context context; // Android context for loading resources
    private final float[] mvpMatrix = new float[16]; // Model-view-projection transformation matrix
    private final float[] earthViewMatrix = new float[16]; // Camera view transformation matrix (the camera sits at the origin)
    private final float[] earthProjectionMatrix = new float[16]; // Perspective projection matrix
    private final float[] viewProjMatrix = new float[16]; // Combined projection and view matrix of the frame
    private final float[] modelMatrix = new float[16]; // Position and scale matrix of the body being drawn
    private final float[] rotationMatrix = new float[16]; // Spin matrix of the body being drawn
    private final float[] tiltMatrix = new float[16]; // Axis tilt matrix of Earth

    // Private instance variables - Core components
    private Sphere sphere; // Sphere geometry and shader manager

    // Private instance variables - Textures
    private final int[] bodyTextures = new int[SolarSystemData.BODY_COUNT]; // Surface texture ID of every body
    private int backgroundTexture; // Space background texture ID
    private int cloudTexture; // Earth cloud layer texture ID
    private int earthSpecularTexture; // Earth specular reflection map ID
    private int earthNormalTexture; // Earth normal map for surface detail ID
    private int earthNightTexture; // Earth night lights texture ID
    private int saturnRingTexture; // Saturn ring texture ID

    // Private instance variables - Simulation clock
    private double julianDate = SolarSystemData.julianDateFromMillis(System.currentTimeMillis()); // Simulated date as a Julian date (guarded by this)
    private volatile double timeRate = 1.0; // Simulated seconds per real second

    // Private instance variables - Positions (double precision, heliocentric, in render units)
    private final double[][] bodyPositions = new double[SolarSystemData.TARGET_COUNT][3]; // Position of every body at the simulated date (the Solar System view stays at the Sun)
    private final double[] cameraTargetPosition = new double[3]; // Position the camera looks at (interpolated during transitions)
    private final double[] cameraEyePosition = new double[3]; // Position of the camera
    private final double[] scratchPosition = new double[3]; // Reusable position for orbit points
    private final double[] scratchOffset = new double[3]; // Reusable offset for the Moon

    // Private instance variables - Camera
    private volatile float cameraAzimuth = (float) Math.PI; // Camera horizontal rotation angle
    private volatile float cameraElevation = 0.0f; // Camera vertical tilt angle
    private volatile int cameraTarget = SolarSystemData.EARTH; // Current camera focus: 0=Sun, 1=Mercury, 2=Venus, 3=Earth, 4=Moon, 5=Mars, 6=Jupiter, 7=Saturn, 8=Uranus, 9=Neptune, 10=Solar System
    private float zoomScale = 1.0f; // Current zoom level multiplier
    private float zoomOutPull = 1.0f; // Accumulated pinch-out past the farthest zoom of Neptune
    private float nearPlane = 0.1f; // Near clipping plane distance of the current frame
    private float farPlane = 1000.0f; // Far clipping plane distance of the current frame
    private int surfaceWidth = 1; // Width of the surface in pixels
    private int surfaceHeight = 1; // Height of the surface in pixels
    private float targetScreenX; // Screen x of the focused body in pixels
    private float targetScreenY; // Screen y of the focused body in pixels
    private float targetScreenRadius; // Apparent radius of the focused body in pixels

    // Private instance variables - State
    private volatile boolean isPaused = false; // Whether the simulation clock is paused
    private LoadingCallback loadingCallback; // Callback to notify when assets are loaded
    private boolean assetsLoaded = false; // Whether all textures have been uploaded
    private boolean loadingCallbackDelivered = false; // Whether the loading callback has already fired

    // Final instance fields - Scratch arrays
    private final float[] scratchMatrix = new float[16]; // Reusable matrix to avoid per-frame allocations
    private final float[] ringModelScratch = new float[16]; // Reusable model matrix for Saturn's rings
    private final float[] lightDirection = new float[3]; // Direction of sunlight (from Sun to the body being drawn)
    private final float[] lightColor = new float[]{1.2f, 1.1f, 0.9f}; // Color of sunlight (warm white)
    private final float[] relativePosition = new float[4]; // Reusable position of a body relative to the camera
    private final float[] clipPosition = new float[4]; // Reusable clip space position of a body

    // Private instance variables - FPS tracking
    private long lastFrameNanos = 0; // Timestamp of the previous frame (0 = no frame rendered yet)
    private int frameCount = 0; // Number of frames rendered since last FPS calculation
    private long lastFpsTime = System.currentTimeMillis(); // Time of last FPS calculation
    private float currentFps = 60.0f; // Current frames per second

    // Interface for loading callback
    @FunctionalInterface
    public interface LoadingCallback {
        void onAssetsLoaded();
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

    // Get the name of a body
    public String getBodyName(int body) {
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

    // Whether the camera is currently flying between targets
    public boolean isTransitioning() {
        return isTransitioning;
    }

    // Find the body under a screen position, using at least the given touch radius in pixels (call on the GL thread)
    public int pickBody(float x, float y, float minRadiusPx) {
        float[] markers = markerSnapshot;
        int best = NO_BODY;
        float bestDistance = Float.MAX_VALUE;
        for (int body = 0; body < SolarSystemData.BODY_COUNT; body++) {
            float bodyX;
            float bodyY;
            float bodyRadius;
            if (body == cameraTarget) {
                bodyX = targetScreenX;
                bodyY = targetScreenY;
                bodyRadius = targetScreenRadius;
            } else if (markers[body * 4 + 3] != 0.0f) {
                bodyX = markers[body * 4];
                bodyY = markers[body * 4 + 1];
                bodyRadius = markers[body * 4 + 2];
            } else {
                continue;
            }
            float distance = (float) Math.hypot(x - bodyX, y - bodyY);
            if (distance <= Math.max(minRadiusPx, bodyRadius) && distance < bestDistance) {
                best = body;
                bestDistance = distance;
            }
        }
        return best;
    }

    // Fly the camera to a body with the same transition and blur as swiping
    public synchronized void flyTo(int target) {
        if (isTransitioning || target == cameraTarget) return;
        zoomScale = 1.0f;
        startTransition(target);
    }

    // Get the camera vertical tilt angle
    public float getCameraElevation() {
        return cameraElevation;
    }

    public float getFps() {
        return currentFps;
    }

    // Get the simulated date as a Julian date
    public synchronized double getJulianDate() {
        return julianDate;
    }

    // Set the simulated date as a Julian date
    public synchronized void setJulianDate(double julianDate) {
        this.julianDate = julianDate;
    }

    // Get the simulated seconds that pass per real second
    public double getTimeRate() {
        return timeRate;
    }

    // Set the simulated seconds that pass per real second (negative runs time backwards)
    public void setTimeRate(double timeRate) {
        this.timeRate = timeRate;
    }

    // Get the marker data of the latest frame: x, y, apparent radius in pixels and visibility for every body
    public float[] getMarkers() {
        return markerSnapshot;
    }

    // Static constants - Transitions
    private static final float TRANSITION_SPEED = 0.015f; // Speed of camera transition per frame (slower for better blur visibility)

    // Final instance fields - Transitions and markers
    private final double[] transitionStartPos = new double[3]; // Camera target position at start of transition
    private double transitionStartRadius; // Radius of the camera target at start of transition
    private final float[][] markerBuffers = new float[2][SolarSystemData.BODY_COUNT * 4]; // Marker data being written and the last published one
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

    // Private instance variables - Orbit rendering
    private int orbitProgram; // Shader program for drawing orbit paths
    private int orbitPositionHandler; // Shader attribute location for orbit vertex positions
    private int orbitMatrixHandler; // Shader uniform location for orbit transformation matrix
    private int orbitAlphaHandler; // Shader uniform location for orbit line opacity
    private FloatBuffer orbitBuffer; // Buffer containing orbit path vertex data

    // Initialize the renderer with context and set up identity matrices
    public Renderer(Context context) {
        this.context = context;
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

    // Get the camera horizontal rotation angle
    public float getCameraAzimuth() {
        return cameraAzimuth;
    }

    // Render a single frame: advance the simulation, handle transitions, and draw all objects
    @Override
    public void onDrawFrame(GL10 gl) {
        // Measure the real time since the previous frame so animation speed does not depend on the frame rate
        long nowNanos = System.nanoTime();
        float deltaSeconds = lastFrameNanos == 0 ? (1.0f / 60.0f) : (nowNanos - lastFrameNanos) / 1_000_000_000.0f;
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

        // During a transition, render the whole scene offscreen so the blur can be applied to the full frame
        boolean applyBlur = isTransitioning && motionBlurIntensity > 0.01f && blurFramebuffer != 0;
        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, applyBlur ? blurFramebuffer : 0);
        GLES32.glClear(GLES32.GL_COLOR_BUFFER_BIT | GLES32.GL_DEPTH_BUFFER_BIT);

        // Place the camera, then build the view and projection matrices for this frame
        updateCamera();

        drawBackground();

        // Draw orbit path for the selected object
        drawOrbitPaths();

        // Draw the Sun and all planets in order from the Sun, the Moon right after Earth
        for (int body = 0; body < SolarSystemData.BODY_COUNT; body++) {
            drawBody(body);
        }

        updateMarkers();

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
        earthNormalTexture = TextureHelper.loadTexture(context, R.drawable.map_earth_normal);
        earthNightTexture = TextureHelper.loadTexture(context, R.drawable.tex_earth_night);
        saturnRingTexture = TextureHelper.loadTexture(context, R.drawable.tex_saturn_ring_alpha);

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

    // Initialize orbit path rendering
    private void initOrbitRendering() {
        // Simple vertex shader for orbit lines
        String orbitVertexShaderCode =
                "uniform mat4 uMVPMatrix;" +
                        "attribute vec4 aPosition;" +
                        "void main() {" +
                        "  gl_Position = uMVPMatrix * aPosition;" +
                        "}";

        // Simple fragment shader for white orbit lines with adjustable opacity
        @SuppressWarnings("SpellCheckingInspection")
        String orbitFragmentShaderCode =
                "precision mediump float;" +
                        "uniform float uAlpha;" +
                        "void main() {" +
                        "  gl_FragColor = vec4(1.0, 1.0, 1.0, uAlpha);" + // White color with the requested opacity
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
        for (int i = 0; i < ORBIT_SEGMENTS; i++) {
            double angle = i * 2.0 * Math.PI / ORBIT_SEGMENTS;
            if (body == SolarSystemData.MOON) {
                // The Moon's orbit is a circle around Earth
                SolarSystemData.moonOrbitPoint(julianDate, angle, scratchPosition);
                for (int axis = 0; axis < 3; axis++) {
                    scratchPosition[axis] += bodyPositions[SolarSystemData.EARTH][axis];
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
        if (cameraTarget == SolarSystemData.SUN) return;

        GLES32.glUseProgram(orbitProgram);
        GLES32.glDisable(GLES32.GL_DEPTH_TEST); // Draw orbits on top
        GLES32.glEnableVertexAttribArray(orbitPositionHandler);
        GLES32.glUniformMatrix4fv(orbitMatrixHandler, 1, false, viewProjMatrix, 0);

        if (cameraTarget == SolarSystemData.SOLAR_SYSTEM) {
            // Thin faint orbit lines for every planet
            GLES32.glLineWidth(1.0f);
            GLES32.glUniform1f(orbitAlphaHandler, SYSTEM_ORBIT_ALPHA);
            for (int body = SolarSystemData.MERCURY; body <= SolarSystemData.NEPTUNE; body++) {
                if (body != SolarSystemData.MOON) {
                    drawOrbit(body);
                }
            }
        } else {
            // The Moon shows its orbit around Earth, planets show their orbit around the Sun
            GLES32.glLineWidth(2.0f);
            GLES32.glUniform1f(orbitAlphaHandler, SELECTED_ORBIT_ALPHA);
            drawOrbit(cameraTarget);
        }

        GLES32.glDisableVertexAttribArray(orbitPositionHandler);
        GLES32.glEnable(GLES32.GL_DEPTH_TEST);
    }

    // Draw the orbit line of one body
    private void drawOrbit(int body) {
        fillOrbitBuffer(body);
        GLES32.glVertexAttribPointer(orbitPositionHandler, 3, GLES32.GL_FLOAT, false, 0, orbitBuffer);
        GLES32.glDrawArrays(GLES32.GL_LINE_LOOP, 0, ORBIT_SEGMENTS);
    }

    // Update viewport size when surface size changes (the projection is rebuilt every frame)
    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES32.glViewport(0, 0, width, height);
        createBlurFramebuffer(width, height);
        surfaceWidth = width;
        surfaceHeight = height;
    }

    // Toggle pause state - freezes the simulation clock when paused
    public synchronized void togglePause() {
        isPaused = !isPaused;
    }

    // Advance the simulation clock by the elapsed real time and place every body at the simulated date
    private void updateSimulation(float deltaSeconds) {
        synchronized (this) {
            if (!isPaused) {
                julianDate += deltaSeconds * timeRate / SolarSystemData.SECONDS_PER_DAY;
            }
        }
        updatePositions();
    }

    // Place every body at the simulated date
    private void updatePositions() {
        for (int body = 0; body < SolarSystemData.BODY_COUNT; body++) {
            SolarSystemData.position(body, julianDate, bodyPositions[body]);
        }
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

    // Place the camera at the origin and build the view and projection matrices for this frame
    private void updateCamera() {
        // Calculate camera target based on current focus, interpolating during transitions
        double focusRadius = SolarSystemData.radiusUnits(cameraTarget);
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
        double cameraDistance = baseCameraDistance * focusRadius / zoomScale;
        if (cameraDistance < minDistance) {
            cameraDistance = minDistance;
            float maxZoomForDistance = baseCameraDistance / getMinDistanceRadii(cameraTarget);
            if (zoomScale > maxZoomForDistance) {
                zoomScale = maxZoomForDistance;
            }
        }

        double offsetX = cameraDistance * Math.cos(cameraElevation) * Math.sin(cameraAzimuth);
        double offsetY = cameraDistance * Math.sin(cameraElevation);
        double offsetZ = cameraDistance * Math.cos(cameraElevation) * Math.cos(cameraAzimuth);
        cameraEyePosition[0] = cameraTargetPosition[0] + offsetX;
        cameraEyePosition[1] = cameraTargetPosition[1] + offsetY;
        cameraEyePosition[2] = cameraTargetPosition[2] + offsetZ;

        // Everything is drawn relative to the camera, so the camera sits at the origin and looks back at the target
        Matrix.setLookAtM(earthViewMatrix, 0,
                0.0f, 0.0f, 0.0f,
                (float) -offsetX, (float) -offsetY, (float) -offsetZ,
                0.0f, 1.0f, 0.0f);

        // Pick the depth range of this frame: just in front of the target surface to just beyond the farthest body
        double surfaceGap = Math.max(cameraDistance - focusRadius, focusRadius * 0.05);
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
        Matrix.perspectiveM(earthProjectionMatrix, 0, fieldOfView, ratio, nearPlane, farPlane);
        Matrix.multiplyMM(viewProjMatrix, 0, earthProjectionMatrix, 0, earthViewMatrix, 0);
    }

    // Get the position of a body relative to the camera as a float vector
    private void setRelativePosition(int body) {
        relativePosition[0] = (float) (bodyPositions[body][0] - cameraEyePosition[0]);
        relativePosition[1] = (float) (bodyPositions[body][1] - cameraEyePosition[1]);
        relativePosition[2] = (float) (bodyPositions[body][2] - cameraEyePosition[2]);
        relativePosition[3] = 1.0f;
    }

    // Calculate the light direction from the Sun to a body into the shared light direction
    private void updateLightDirection(int body) {
        double x = bodyPositions[body][0];
        double y = bodyPositions[body][1];
        double z = bodyPositions[body][2];
        double length = Math.sqrt(x * x + y * y + z * z);
        if (length > 0.001) {
            lightDirection[0] = (float) (x / length);
            lightDirection[1] = (float) (y / length);
            lightDirection[2] = (float) (z / length);
        }
    }

    // Build the spin matrix of a body at the simulated date
    private void updateRotation(int body) {
        if (body == SolarSystemData.EARTH) {
            // Earth spins by sidereal time around an axis tilted by the obliquity of the ecliptic
            Matrix.setRotateM(scratchMatrix, 0, SolarSystemData.spinDegrees(body, julianDate), 0.0f, 1.0f, 0.0f);
            Matrix.setRotateM(tiltMatrix, 0, (float) -SolarSystemData.OBLIQUITY_DEGREES, 1.0f, 0.0f, 0.0f);
            Matrix.multiplyMM(rotationMatrix, 0, tiltMatrix, 0, scratchMatrix, 0);
        } else if (body == SolarSystemData.MOON) {
            // The Moon is locked to its orbit, so its center face always points at Earth
            double towardEarthX = bodyPositions[SolarSystemData.EARTH][0] - bodyPositions[body][0];
            double towardEarthZ = bodyPositions[SolarSystemData.EARTH][2] - bodyPositions[body][2];
            float lockDegrees = (float) Math.toDegrees(Math.atan2(towardEarthZ, -towardEarthX));
            Matrix.setRotateM(rotationMatrix, 0, lockDegrees, 0.0f, 1.0f, 0.0f);
        } else {
            Matrix.setRotateM(rotationMatrix, 0, SolarSystemData.spinDegrees(body, julianDate), 0.0f, 1.0f, 0.0f);
        }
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
            // Draw Sun with glow effect
            float glowIntensity = 0.5f + (float) (Math.sin(System.currentTimeMillis() / 1000.0) * 0.2);
            sphere.drawSun(bodyTextures[body], mvpMatrix, glowIntensity);
        } else if (body == SolarSystemData.EARTH) {
            // Draw the Earth with specular, normal maps, and lighting
            float cloudRotationDegrees = (float) (((julianDate - SolarSystemData.J2000) * cloudDriftDegreesPerDay) % 360.0);
            sphere.drawEarth(bodyTextures[body], earthNightTexture, cloudTexture, earthSpecularTexture, earthNormalTexture,
                    cloudRotationDegrees, cloudAlpha, mvpMatrix, tempMatrix,
                    lightDirection, lightColor);
        } else {
            sphere.drawPlanet(bodyTextures[body], mvpMatrix, tempMatrix, lightDirection, lightColor);
        }

        if (body == SolarSystemData.SATURN) {
            drawSaturnRings(radius);
        }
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

    // Publish where every other body appears on screen so the marker overlay can draw rings and names
    private void updateMarkers() {
        float[] markers = markerBuffers[markerWriteIndex];
        float projectionScale = (surfaceHeight / 2.0f) / (float) Math.tan(Math.toRadians(fieldOfView / 2.0));

        // Find where the focused body is so markers hidden behind it can be skipped (the Solar System view has no body to hide behind)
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

        for (int body = 0; body < SolarSystemData.BODY_COUNT; body++) {
            int base = body * 4;
            markers[base + 3] = 0.0f;
            if (body == cameraTarget) continue;
            // The Moon sits on top of Earth in the Solar System view, so only its planet is marked
            if (body == SolarSystemData.MOON && cameraTarget == SolarSystemData.SOLAR_SYSTEM) continue;

            setRelativePosition(body);
            Matrix.multiplyMV(clipPosition, 0, viewProjMatrix, 0, relativePosition, 0);
            if (clipPosition[3] <= 0.0f) continue;

            float ndcX = clipPosition[0] / clipPosition[3];
            float ndcY = clipPosition[1] / clipPosition[3];
            markers[base] = (ndcX * 0.5f + 0.5f) * surfaceWidth;
            markers[base + 1] = (0.5f - ndcY * 0.5f) * surfaceHeight;

            // A body behind the focused body is hidden by it
            if (clipPosition[3] > targetDepth && Math.hypot(markers[base] - targetX, markers[base + 1] - targetY) < targetRadius) continue;
            markers[base + 2] = (float) SolarSystemData.radiusUnits(body) * projectionScale / clipPosition[3];
            markers[base + 3] = 1.0f;
        }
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
        if (!isTransitioning) {
            if (swipeLeft) {
                // Swipe left: forward through all planets
                startTransition((cameraTarget + 1) % SolarSystemData.TARGET_COUNT);
            } else {
                // Swipe right: backward through all planets
                startTransition((cameraTarget + SolarSystemData.TARGET_COUNT - 1) % SolarSystemData.TARGET_COUNT);
            }
        }
    }

    // Start flying the camera from the current target to a new one
    private void startTransition(int newTarget) {
        // Store the current camera target position as the start of transition
        System.arraycopy(bodyPositions[cameraTarget], 0, transitionStartPos, 0, 3);
        transitionStartRadius = SolarSystemData.radiusUnits(cameraTarget);

        isTransitioning = true;
        int previousTarget = cameraTarget;
        cameraTarget = newTarget;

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
        @SuppressWarnings("SpellCheckingInspection")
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

        float[] quad = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
        ByteBuffer bb = ByteBuffer.allocateDirect(quad.length * 4);
        bb.order(ByteOrder.nativeOrder());
        blurQuadBuffer = bb.asFloatBuffer();
        blurQuadBuffer.put(quad);
        blurQuadBuffer.position(0);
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
