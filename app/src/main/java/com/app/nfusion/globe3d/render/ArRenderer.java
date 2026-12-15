package com.app.nfusion.globe3d.render;

import com.app.nfusion.globe3d.R;
import com.app.nfusion.globe3d.data.SolarSystemData;

import android.content.Context;
import android.opengl.GLES11Ext;
import android.opengl.GLES32;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.google.ar.core.Anchor;
import com.google.ar.core.Camera;
import com.google.ar.core.Coordinates2d;
import com.google.ar.core.Frame;
import com.google.ar.core.HitResult;
import com.google.ar.core.Plane;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.Trackable;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.List;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

// Renders the camera image from ARCore and a miniature solar system placed on a detected horizontal surface
public class ArRenderer implements GLSurfaceView.Renderer {

    // Static constants - States of the placement flow
    public static final int STATE_SCANNING = 0; // Looking for a surface
    public static final int STATE_FOUND = 1; // A surface is under the reticle, waiting for a tap
    public static final int STATE_PLACED = 2; // The solar system is placed

    // Static constants - Miniature solar system (sizes and distances are compressed in AR only)
    private static final int[] PLANETS = {SolarSystemData.MERCURY, SolarSystemData.VENUS, SolarSystemData.EARTH, SolarSystemData.MARS,
            SolarSystemData.JUPITER, SolarSystemData.SATURN, SolarSystemData.URANUS, SolarSystemData.NEPTUNE}; // Bodies drawn around the Sun
    private static final float[] PLANET_RADIUS = {0.008f, 0.012f, 0.013f, 0.009f, 0.030f, 0.025f, 0.018f, 0.017f}; // Radius of each planet in meters
    private static final float SUN_RADIUS = 0.045f; // Radius of the Sun in meters
    private static final float FIRST_ORBIT = 0.10f; // Orbit radius of Mercury in meters
    private static final float ORBIT_STEP = 0.045f; // Growth of the orbit radius from planet to planet in meters
    private static final float LIFT = 0.07f; // Height of the Sun above the surface in meters
    private static final float MIN_SCALE = 0.3f; // Smallest size of the solar system
    private static final float MAX_SCALE = 3.0f; // Largest size of the solar system
    private static final float YEAR_SECONDS = 30.0f; // Seconds one Earth year takes in the default speed
    private static final int ORBIT_SEGMENTS = 96; // Segments of an orbit ring
    private static final int RETICLE_SEGMENTS = 32; // Segments of the reticle ring
    private static final float RETICLE_RADIUS = 0.06f; // Radius of the reticle in meters
    private static final float DOT_SPACING = 0.12f; // Distance between the dots on a detected surface in meters
    private static final int MAX_DOTS = 1500; // Most dots drawn on the detected surfaces
    private static final float SATURN_RING_SCALE = 1.135f; // Ring disc scale so the outer edge sits at 2.27 Saturn radii
    private static final float SATURN_RING_TILT = 26.73f; // Saturn's axial tilt applied to the rings in degrees
    private static final String TAG = "Globe3D.ArRenderer"; // Log tag

    // Interface for updates of the placement state and of the label positions
    public interface Listener {
        void onStateChanged(int state);
    }

    // Private instance variables - Core
    private final Context context; // Android context for loading resources
    private final Handler mainHandler = new Handler(Looper.getMainLooper()); // Delivers listener calls on the main thread
    private Listener listener; // Receives placement state changes
    private Session session; // ARCore session (set from the main thread, used on the GL thread)
    private Sphere sphere; // Sphere geometry and shaders for the planets
    private int viewportWidth = 1; // Width of the view in pixels
    private int viewportHeight = 1; // Height of the view in pixels
    private int displayRotation = 0; // Rotation of the display in Surface.ROTATION units
    private boolean viewportChanged = false; // Whether the display geometry must be given to ARCore again

    // Private instance variables - Camera background
    private int backgroundProgram; // Shader program that draws the camera image
    private int backgroundTextureId; // External texture ARCore writes the camera image to
    private int backgroundPositionHandler; // Shader attribute location for the quad
    private int backgroundTexCoordHandler; // Shader attribute location for the texture coordinates
    private final FloatBuffer quadCoords = floatBuffer(new float[]{-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f}); // Fullscreen quad in normalized device coordinates
    private final FloatBuffer quadTexCoords = floatBuffer(new float[8]); // Texture coordinates of the quad, set by ARCore

    // Private instance variables - Simple shapes (lines and points)
    private int shapeProgram; // Shader program for orbit rings, the reticle and the dots
    private int shapePositionHandler; // Shader attribute location for vertex positions
    private int shapeMatrixHandler; // Shader uniform location for the matrix
    private int shapeColorHandler; // Shader uniform location for the color
    private int shapePointSizeHandler; // Shader uniform location for the point size
    private final FloatBuffer circleBuffer = floatBuffer(new float[ORBIT_SEGMENTS * 3]); // Unit circle in the horizontal plane
    private final FloatBuffer reticleBuffer = floatBuffer(new float[RETICLE_SEGMENTS * 3]); // Reticle ring
    private final FloatBuffer dotBuffer = floatBuffer(new float[MAX_DOTS * 3]); // Dots over the detected surfaces

    // Private instance variables - Textures
    private final int[] planetTextures = new int[PLANETS.length]; // Surface texture of each planet
    private int sunTexture; // Sun surface texture
    private int saturnRingTexture; // Saturn ring texture

    // Private instance variables - Placement and interaction
    private Anchor anchor; // Anchor of the placed solar system
    private final float[] reticlePose = new float[16]; // Reticle position on the surface under the screen center
    private boolean reticleValid = false; // Whether a surface is under the reticle
    private int state = STATE_SCANNING; // Last reported placement state
    private float scale = 1.0f; // Size of the solar system (guarded by this)
    private volatile boolean tapPending = false; // Whether a tap waits to be handled
    private volatile boolean dragPending = false; // Whether a drag waits to be handled
    private volatile boolean resetPending = false; // Whether a reset waits to be handled
    private volatile float touchX; // X position of the pending tap or drag in pixels
    private volatile float touchY; // Y position of the pending tap or drag in pixels
    private volatile boolean showOrbits = true; // Whether the orbit rings are drawn
    private final PanelBlur panelBlur = new PanelBlur(); // Blurs the camera image behind the panels and buttons
    private volatile float[] panelRects = new float[0]; // Rectangles to blur behind (see setPanelRects)
    private volatile boolean showLabels = false; // Whether the planet names are drawn
    private volatile boolean realSpeed = false; // Whether the planets move in real time instead of one year in a few seconds
    private long realSpeedStartNanos = System.nanoTime(); // Moment the current speed mode started
    private double baseJulianDate = SolarSystemData.julianDateFromMillis(System.currentTimeMillis()); // Date the animation starts from
    private final float[][] labelBuffers = new float[2][PLANETS.length * 3]; // Label positions being written and the last published ones
    private volatile float[] labelSnapshot = labelBuffers[0]; // Screen x, y and visibility of every planet label
    private int labelWriteIndex = 1; // Index of the label buffer being written

    // Private instance variables - Matrices and scratch
    private final float[] viewMatrix = new float[16]; // Camera view matrix
    private final float[] projectionMatrix = new float[16]; // Camera projection matrix
    private final float[] viewProjMatrix = new float[16]; // View and projection combined
    private final float[] anchorMatrix = new float[16]; // Pose of the anchor
    private final float[] baseMatrix = new float[16]; // Anchor pose with the lift and the size applied
    private final float[] modelMatrix = new float[16]; // Model matrix of the shape being drawn
    private final float[] modelViewMatrix = new float[16]; // Model view matrix of the shape being drawn
    private final float[] mvpMatrix = new float[16]; // Model view projection matrix of the shape being drawn
    private final float[] vector = new float[4]; // Reusable vector
    private final float[] sunInverseMatrix = new float[16]; // Inverse of the Sun's model view matrix
    private final float[] sunCameraLocal = new float[3]; // Camera position in the Sun's own frame, in Sun radii
    private final float[] vectorResult = new float[4]; // Reusable result vector
    private final float[] lightDirection = new float[3]; // Direction of sunlight in view space
    private final float[] lightColor = new float[]{1.2f, 1.1f, 0.9f}; // Color of sunlight (warm white)
    private final double[] position = new double[3]; // Reusable heliocentric position of a planet
    private final float[] planetLocal = new float[3]; // Position of the planet being drawn in the model space
    private final float[] hitMatrix = new float[16]; // Pose of a hit test result
    private final float[] dotLocal = new float[3]; // Reusable position of a dot on a surface in the surface space
    private final float[] dotWorld = new float[3]; // Reusable position of a dot on a surface in the world space

    // Create the renderer
    public ArRenderer(Context context) {
        this.context = context;
    }

    // Set the listener of the placement state
    public void setListener(Listener listener) {
        this.listener = listener;
    }

    // Set the ARCore session (null before it exists)
    public synchronized void setSession(Session session) {
        this.session = session;
        viewportChanged = true;
    }

    // Queue a tap that places the solar system on the surface under the reticle
    public void onTap(float x, float y) {
        touchX = x;
        touchY = y;
        tapPending = true;
    }

    // Queue a drag that moves the placed solar system along the surface
    public void onDrag(float x, float y) {
        touchX = x;
        touchY = y;
        dragPending = true;
    }

    // Change the size of the solar system by a pinch factor
    public synchronized void onScale(float factor) {
        scale = Math.clamp(scale * factor, MIN_SCALE, MAX_SCALE);
    }

    // Get the size of the solar system
    private synchronized float getScale() {
        return scale;
    }

    // Remove the solar system so it can be placed again
    public void reset() {
        resetPending = true;
    }

    // Set whether the orbit rings are drawn
    public void setShowOrbits(boolean visible) {
        showOrbits = visible;
    }

    // Set the panels and buttons to blur behind, six numbers each: left, top, right, bottom, corner radius and opacity (pixels)
    public void setPanelRects(float[] rects) {
        panelRects = rects;
    }

    // Set whether the planet names are drawn
    public void setShowLabels(boolean visible) {
        showLabels = visible;
    }

    // Set whether the planets move in real time
    public void setRealSpeed(boolean real) {
        // Continue from the current date so the planets do not jump
        baseJulianDate = currentJulianDate();
        realSpeedStartNanos = System.nanoTime();
        realSpeed = real;
    }

    // Get where the planet names are on the screen: x, y and visibility for every planet
    public float[] getLabels() {
        return labelSnapshot;
    }

    // Create a direct float buffer with the values
    private static FloatBuffer floatBuffer(float[] values) {
        FloatBuffer buffer = ByteBuffer.allocateDirect(values.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        buffer.put(values).position(0);
        return buffer;
    }

    // Get the date the planets are shown at: real time, or a year every few seconds
    private double currentJulianDate() {
        double seconds = (System.nanoTime() - realSpeedStartNanos) / 1_000_000_000.0;
        double daysPerSecond = realSpeed ? 1.0 / SolarSystemData.SECONDS_PER_DAY : 365.256 / YEAR_SECONDS;
        return baseJulianDate + seconds * daysPerSecond;
    }

    // Create the textures, shaders and shapes when the surface is created
    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES32.glClearColor(0.1f, 0.1f, 0.1f, 1.0f);
        panelBlur.init();
        GLES32.glEnable(GLES32.GL_BLEND);
        GLES32.glBlendFunc(GLES32.GL_SRC_ALPHA, GLES32.GL_ONE_MINUS_SRC_ALPHA);

        // External texture that ARCore writes the camera image to
        int[] textures = new int[1];
        GLES32.glGenTextures(1, textures, 0);
        backgroundTextureId = textures[0];
        GLES32.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, backgroundTextureId);
        GLES32.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES32.GL_TEXTURE_WRAP_S, GLES32.GL_CLAMP_TO_EDGE);
        GLES32.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES32.GL_TEXTURE_WRAP_T, GLES32.GL_CLAMP_TO_EDGE);
        GLES32.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES32.GL_TEXTURE_MIN_FILTER, GLES32.GL_LINEAR);
        GLES32.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES32.GL_TEXTURE_MAG_FILTER, GLES32.GL_LINEAR);

        String backgroundVertex =
                "attribute vec4 aPosition;" +
                        "attribute vec2 aTexCoord;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  gl_Position = aPosition;" +
                        "  vTexCoord = aTexCoord;" +
                        "}";
        String backgroundFragment =
                "#extension GL_OES_EGL_image_external : require\n" +
                        "precision mediump float;" +
                        "uniform samplerExternalOES uTexture;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  gl_FragColor = texture2D(uTexture, vTexCoord);" +
                        "}";
        backgroundProgram = createProgram(backgroundVertex, backgroundFragment);
        backgroundPositionHandler = GLES32.glGetAttribLocation(backgroundProgram, "aPosition");
        backgroundTexCoordHandler = GLES32.glGetAttribLocation(backgroundProgram, "aTexCoord");

        String shapeVertex =
                "uniform mat4 uMatrix;" +
                        "uniform float uPointSize;" +
                        "attribute vec3 aPosition;" +
                        "void main() {" +
                        "  gl_Position = uMatrix * vec4(aPosition, 1.0);" +
                        "  gl_PointSize = uPointSize;" +
                        "}";
        String shapeFragment =
                "precision mediump float;" +
                        "uniform vec4 uColor;" +
                        "void main() {" +
                        "  gl_FragColor = uColor;" +
                        "}";
        shapeProgram = createProgram(shapeVertex, shapeFragment);
        shapePositionHandler = GLES32.glGetAttribLocation(shapeProgram, "aPosition");
        shapeMatrixHandler = GLES32.glGetUniformLocation(shapeProgram, "uMatrix");
        shapeColorHandler = GLES32.glGetUniformLocation(shapeProgram, "uColor");
        shapePointSizeHandler = GLES32.glGetUniformLocation(shapeProgram, "uPointSize");

        // Unit circle and reticle ring in the horizontal plane
        for (int i = 0; i < ORBIT_SEGMENTS; i++) {
            double angle = i * 2.0 * Math.PI / ORBIT_SEGMENTS;
            circleBuffer.put(i * 3, (float) Math.cos(angle));
            circleBuffer.put(i * 3 + 1, 0.0f);
            circleBuffer.put(i * 3 + 2, (float) Math.sin(angle));
        }
        for (int i = 0; i < RETICLE_SEGMENTS; i++) {
            double angle = i * 2.0 * Math.PI / RETICLE_SEGMENTS;
            reticleBuffer.put(i * 3, (float) (RETICLE_RADIUS * Math.cos(angle)));
            reticleBuffer.put(i * 3 + 1, 0.0f);
            reticleBuffer.put(i * 3 + 2, (float) (RETICLE_RADIUS * Math.sin(angle)));
        }

        // The planets reuse the sphere geometry and shaders of the main view
        sphere = new Sphere();
        sphere.init();
        sunTexture = TextureHelper.loadTexture(context, R.drawable.tex_sun);
        planetTextures[0] = TextureHelper.loadTexture(context, R.drawable.tex_mercury);
        planetTextures[1] = TextureHelper.loadTexture(context, R.drawable.tex_venus_surface);
        planetTextures[2] = TextureHelper.loadTexture(context, R.drawable.tex_earth);
        planetTextures[3] = TextureHelper.loadTexture(context, R.drawable.tex_mars);
        planetTextures[4] = TextureHelper.loadTexture(context, R.drawable.tex_jupiter);
        planetTextures[5] = TextureHelper.loadTexture(context, R.drawable.tex_saturn);
        planetTextures[6] = TextureHelper.loadTexture(context, R.drawable.tex_uranus);
        planetTextures[7] = TextureHelper.loadTexture(context, R.drawable.tex_neptune);
        saturnRingTexture = TextureHelper.loadTexture(context, R.drawable.tex_saturn_ring_alpha);

        // The session writes the camera image to this texture
        synchronized (this) {
            if (session != null) {
                session.setCameraTextureName(backgroundTextureId);
            }
            viewportChanged = true;
        }
    }

    // Remember the size of the view so ARCore can map the camera image to it
    @Override
    public void onSurfaceChanged(GL10 gl, int width, int height) {
        GLES32.glViewport(0, 0, width, height);
        panelBlur.resize(width, height);
        viewportWidth = width;
        viewportHeight = height;
        viewportChanged = true;
    }

    // Set the display rotation (called from the main thread when the display changes)
    public void setDisplayRotation(int rotation) {
        displayRotation = rotation;
        viewportChanged = true;
    }

    // Draw one frame, then blur the camera image and the scene behind the panels and buttons
    @Override
    public void onDrawFrame(GL10 gl) {
        drawScene();
        panelBlur.draw(panelRects);
    }

    // Draw the camera image, then the surface dots and reticle or the placed solar system
    private void drawScene() {
        GLES32.glClear(GLES32.GL_COLOR_BUFFER_BIT | GLES32.GL_DEPTH_BUFFER_BIT);
        Session currentSession;
        synchronized (this) {
            currentSession = session;
            if (currentSession != null && viewportChanged) {
                currentSession.setDisplayGeometry(displayRotation, viewportWidth, viewportHeight);
                currentSession.setCameraTextureName(backgroundTextureId);
                viewportChanged = false;
            }
        }
        if (currentSession == null) return;

        Frame frame;
        try {
            frame = currentSession.update();
        } catch (CameraNotAvailableException e) {
            Log.w(TAG, "Camera not available", e);
            return;
        }
        drawBackground(frame);

        Camera camera = frame.getCamera();
        if (camera.getTrackingState() != TrackingState.TRACKING) {
            reportState(anchor != null ? STATE_PLACED : STATE_SCANNING);
            return;
        }
        camera.getViewMatrix(viewMatrix, 0);
        camera.getProjectionMatrix(projectionMatrix, 0, 0.05f, 50.0f);
        Matrix.multiplyMM(viewProjMatrix, 0, projectionMatrix, 0, viewMatrix, 0);

        handleCommands(frame);

        if (anchor == null) {
            findReticle(frame);
            reportState(reticleValid ? STATE_FOUND : STATE_SCANNING);
            drawSurfaceDots(currentSession);
            drawReticle();
        } else if (anchor.getTrackingState() == TrackingState.TRACKING) {
            reportState(STATE_PLACED);
            drawSolarSystem();
        }
    }

    // Draw the camera image behind everything
    private void drawBackground(Frame frame) {
        if (frame.hasDisplayGeometryChanged()) {
            frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quadCoords,
                    Coordinates2d.TEXTURE_NORMALIZED, quadTexCoords);
        }
        if (frame.getTimestamp() == 0) return;

        GLES32.glDisable(GLES32.GL_DEPTH_TEST);
        GLES32.glDepthMask(false);
        GLES32.glUseProgram(backgroundProgram);
        GLES32.glActiveTexture(GLES32.GL_TEXTURE0);
        GLES32.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, backgroundTextureId);
        GLES32.glEnableVertexAttribArray(backgroundPositionHandler);
        GLES32.glVertexAttribPointer(backgroundPositionHandler, 2, GLES32.GL_FLOAT, false, 0, quadCoords);
        GLES32.glEnableVertexAttribArray(backgroundTexCoordHandler);
        GLES32.glVertexAttribPointer(backgroundTexCoordHandler, 2, GLES32.GL_FLOAT, false, 0, quadTexCoords);
        GLES32.glDrawArrays(GLES32.GL_TRIANGLE_STRIP, 0, 4);
        GLES32.glDisableVertexAttribArray(backgroundPositionHandler);
        GLES32.glDisableVertexAttribArray(backgroundTexCoordHandler);
        GLES32.glDepthMask(true);
        GLES32.glEnable(GLES32.GL_DEPTH_TEST);
    }

    // Handle the queued tap, drag and reset
    private void handleCommands(Frame frame) {
        if (resetPending) {
            resetPending = false;
            if (anchor != null) {
                anchor.detach();
                anchor = null;
            }
        }
        if (tapPending) {
            tapPending = false;
            // A tap places the solar system where the reticle is
            if (anchor == null && reticleValid) {
                HitResult hit = hitSurface(frame, viewportWidth / 2.0f, viewportHeight / 2.0f);
                if (hit != null) {
                    anchor = hit.createAnchor();
                }
            }
        }
        if (dragPending) {
            dragPending = false;
            // A drag moves the solar system to the surface under the finger
            if (anchor != null) {
                HitResult hit = hitSurface(frame, touchX, touchY);
                if (hit != null) {
                    anchor.detach();
                    anchor = hit.createAnchor();
                }
            }
        }
    }

    // Find the first hit on an upward facing horizontal surface at a screen position
    private HitResult hitSurface(Frame frame, float x, float y) {
        List<HitResult> hits = frame.hitTest(x, y);
        for (HitResult hit : hits) {
            Trackable trackable = hit.getTrackable();
            if (trackable instanceof Plane plane && plane.isPoseInPolygon(hit.getHitPose())
                    && plane.getType() == Plane.Type.HORIZONTAL_UPWARD_FACING) {
                return hit;
            }
        }
        return null;
    }

    // Find the surface under the center of the screen for the reticle
    private void findReticle(Frame frame) {
        HitResult hit = hitSurface(frame, viewportWidth / 2.0f, viewportHeight / 2.0f);
        reticleValid = hit != null;
        if (hit != null) {
            Pose pose = hit.getHitPose();
            pose.toMatrix(hitMatrix, 0);
            System.arraycopy(hitMatrix, 0, reticlePose, 0, 16);
        }
    }

    // Tell the listener about a change of the placement state
    private void reportState(int newState) {
        if (newState == state) return;
        state = newState;
        Listener current = listener;
        if (current != null) {
            mainHandler.post(() -> current.onStateChanged(newState));
        }
    }

    // Draw dots over the detected horizontal surfaces
    private void drawSurfaceDots(Session currentSession) {
        int count = 0;
        for (Plane plane : currentSession.getAllTrackables(Plane.class)) {
            if (plane.getTrackingState() != TrackingState.TRACKING || plane.getSubsumedBy() != null
                    || plane.getType() != Plane.Type.HORIZONTAL_UPWARD_FACING) continue;
            Pose pose = plane.getCenterPose();
            float halfX = plane.getExtentX() / 2.0f;
            float halfZ = plane.getExtentZ() / 2.0f;
            for (float x = -halfX; x <= halfX && count < MAX_DOTS; x += DOT_SPACING) {
                for (float z = -halfZ; z <= halfZ && count < MAX_DOTS; z += DOT_SPACING) {
                    dotLocal[0] = x;
                    dotLocal[2] = z;
                    pose.transformPoint(dotLocal, 0, dotWorld, 0);
                    dotBuffer.put(count * 3, dotWorld[0]);
                    dotBuffer.put(count * 3 + 1, dotWorld[1]);
                    dotBuffer.put(count * 3 + 2, dotWorld[2]);
                    count++;
                }
            }
        }
        if (count == 0) return;
        drawShape(dotBuffer, GLES32.GL_POINTS, count, viewProjMatrix, 0.75f, 9.0f);
    }

    // Draw the reticle ring on the surface under the center of the screen
    private void drawReticle() {
        if (!reticleValid) return;
        Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, reticlePose, 0);
        drawShape(reticleBuffer, GLES32.GL_LINE_LOOP, RETICLE_SEGMENTS, mvpMatrix, 1.0f, 1.0f);
    }

    // Draw a white shape of vertices with the shape shader
    private void drawShape(FloatBuffer vertices, int mode, int count, float[] matrix, float alpha, float pointSize) {
        GLES32.glUseProgram(shapeProgram);
        GLES32.glUniformMatrix4fv(shapeMatrixHandler, 1, false, matrix, 0);
        GLES32.glUniform4f(shapeColorHandler, 1.0f, 1.0f, 1.0f, alpha);
        GLES32.glUniform1f(shapePointSizeHandler, pointSize);
        vertices.position(0);
        GLES32.glEnableVertexAttribArray(shapePositionHandler);
        GLES32.glVertexAttribPointer(shapePositionHandler, 3, GLES32.GL_FLOAT, false, 0, vertices);
        GLES32.glDrawArrays(mode, 0, count);
        GLES32.glDisableVertexAttribArray(shapePositionHandler);
    }

    // Draw the placed solar system: the Sun, the planets and their orbit rings
    private void drawSolarSystem() {
        anchor.getPose().toMatrix(anchorMatrix, 0);
        float size = getScale();
        System.arraycopy(anchorMatrix, 0, baseMatrix, 0, 16);
        Matrix.translateM(baseMatrix, 0, 0.0f, LIFT * size, 0.0f);
        Matrix.scaleM(baseMatrix, 0, size, size, size);

        // Orbit rings
        if (showOrbits) {
            for (int i = 0; i < PLANETS.length; i++) {
                float radius = FIRST_ORBIT + ORBIT_STEP * i;
                System.arraycopy(baseMatrix, 0, modelMatrix, 0, 16);
                Matrix.scaleM(modelMatrix, 0, radius, 1.0f, radius);
                Matrix.multiplyMM(mvpMatrix, 0, viewProjMatrix, 0, modelMatrix, 0);
                drawShape(circleBuffer, GLES32.GL_LINE_LOOP, ORBIT_SEGMENTS, mvpMatrix, 0.3f, 1.0f);
            }
        }

        // The Sun
        placeModel(0.0f, 0.0f, 0.0f, SUN_RADIUS);
        float glow = 0.5f + (float) (Math.sin(System.nanoTime() / 1_000_000_000.0) * 0.2);
        Matrix.invertM(sunInverseMatrix, 0, modelViewMatrix, 0); // The camera sits at the origin of view space
        sunCameraLocal[0] = sunInverseMatrix[12];
        sunCameraLocal[1] = sunInverseMatrix[13];
        sunCameraLocal[2] = sunInverseMatrix[14];
        sphere.drawSun(sunTexture, mvpMatrix, glow, sunCameraLocal, (float) ((System.nanoTime() / 1.0e9) % 4096.0));

        // The planets at their real longitude, with distances compressed
        double julianDate = currentJulianDate();
        float[] labels = labelBuffers[labelWriteIndex];
        java.util.Arrays.fill(labels, 0.0f);
        for (int i = 0; i < PLANETS.length; i++) {
            SolarSystemData.position(PLANETS[i], julianDate, position);
            double longitude = Math.atan2(-position[2], position[0]);
            float radius = FIRST_ORBIT + ORBIT_STEP * i;
            planetLocal[0] = radius * (float) Math.cos(longitude);
            planetLocal[1] = 0.0f;
            planetLocal[2] = -radius * (float) Math.sin(longitude);
            placeModel(planetLocal[0], planetLocal[1], planetLocal[2], PLANET_RADIUS[i]);

            // Sunlight comes from the Sun in the middle, turned into view space
            vector[0] = planetLocal[0];
            vector[1] = 0.0f;
            vector[2] = planetLocal[2];
            vector[3] = 0.0f;
            Matrix.multiplyMV(vectorResult, 0, baseMatrix, 0, vector, 0);
            Matrix.multiplyMV(vector, 0, viewMatrix, 0, vectorResult, 0);
            float length = (float) Math.sqrt(vector[0] * vector[0] + vector[1] * vector[1] + vector[2] * vector[2]);
            lightDirection[0] = vector[0] / length;
            lightDirection[1] = vector[1] / length;
            lightDirection[2] = vector[2] / length;
            sphere.drawPlanet(planetTextures[i], mvpMatrix, modelViewMatrix, lightDirection, lightColor);

            if (PLANETS[i] == SolarSystemData.SATURN) {
                drawSaturnRings(planetLocal, PLANET_RADIUS[i]);
            }
            projectLabel(labels, i, planetLocal, PLANET_RADIUS[i]);
        }
        if (!showLabels) {
            java.util.Arrays.fill(labels, 0.0f);
        }
        labelSnapshot = labels;
        labelWriteIndex = 1 - labelWriteIndex;
    }

    // Build the model, model view and model view projection matrices of a sphere in the model space of the solar system
    private void placeModel(float x, float y, float z, float radius) {
        System.arraycopy(baseMatrix, 0, modelMatrix, 0, 16);
        Matrix.translateM(modelMatrix, 0, x, y, z);
        Matrix.scaleM(modelMatrix, 0, radius, radius, radius);
        Matrix.multiplyMM(modelViewMatrix, 0, viewMatrix, 0, modelMatrix, 0);
        Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, modelViewMatrix, 0);
    }

    // Draw Saturn's rings around the planet with its axial tilt
    private void drawSaturnRings(float[] center, float saturnRadius) {
        System.arraycopy(baseMatrix, 0, modelMatrix, 0, 16);
        Matrix.translateM(modelMatrix, 0, center[0], center[1], center[2]);
        Matrix.rotateM(modelMatrix, 0, SATURN_RING_TILT, 0.0f, 0.0f, 1.0f);
        float ringRadius = saturnRadius * SATURN_RING_SCALE;
        Matrix.scaleM(modelMatrix, 0, ringRadius, ringRadius * 0.01f, ringRadius);
        sphere.drawRings(saturnRingTexture, viewProjMatrix, modelMatrix);
    }

    // Work out where a planet's name goes on the screen, just below the planet
    private void projectLabel(float[] labels, int index, float[] center, float planetRadius) {
        vector[0] = center[0];
        vector[1] = center[1] - planetRadius * 1.6f;
        vector[2] = center[2];
        vector[3] = 1.0f;
        Matrix.multiplyMV(vectorResult, 0, baseMatrix, 0, vector, 0);
        vectorResult[3] = 1.0f;
        Matrix.multiplyMV(vector, 0, viewProjMatrix, 0, vectorResult, 0);
        if (vector[3] <= 0.0f) return;
        labels[index * 3] = (vector[0] / vector[3] * 0.5f + 0.5f) * viewportWidth;
        labels[index * 3 + 1] = (0.5f - vector[1] / vector[3] * 0.5f) * viewportHeight;
        labels[index * 3 + 2] = 1.0f;
    }

    // Compile and link a program
    private int createProgram(String vertexCode, String fragmentCode) {
        int program = GLES32.glCreateProgram();
        GLES32.glAttachShader(program, loadShader(GLES32.GL_VERTEX_SHADER, vertexCode));
        GLES32.glAttachShader(program, loadShader(GLES32.GL_FRAGMENT_SHADER, fragmentCode));
        GLES32.glLinkProgram(program);
        int[] status = new int[1];
        GLES32.glGetProgramiv(program, GLES32.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            Log.e(TAG, "Program failed to link: " + GLES32.glGetProgramInfoLog(program));
        }
        return program;
    }

    // Compile a shader and log any failure
    private int loadShader(int type, String code) {
        int shader = GLES32.glCreateShader(type);
        GLES32.glShaderSource(shader, code);
        GLES32.glCompileShader(shader);
        int[] status = new int[1];
        GLES32.glGetShaderiv(shader, GLES32.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile failed: " + GLES32.glGetShaderInfoLog(shader));
        }
        return shader;
    }
}
