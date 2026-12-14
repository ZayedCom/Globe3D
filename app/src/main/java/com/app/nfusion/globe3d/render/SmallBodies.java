package com.app.nfusion.globe3d.render;

import com.app.nfusion.globe3d.data.SolarSystemData;

import android.opengl.GLES32;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Random;

// Draws the asteroid belt and Halley's Comet with its two particle tails
public class SmallBodies {

    // Static constants
    private static final String TAG = "Globe3D.SmallBodies"; // Log tag
    private static final int BELT_COUNT = 9000; // Number of asteroids in the belt
    private static final float BELT_INNER_AU = 2.1f; // Inner edge of the belt
    private static final float BELT_OUTER_AU = 3.3f; // Outer edge of the belt
    private static final float BELT_SPREAD_AU = 0.12f; // Vertical spread of the belt
    private static final int TAIL_PARTICLES = 900; // Number of particles in each tail
    private static final int TRAIL_SAMPLES = 40; // Number of samples along the past orbit that the dust tail follows
    private static final double TAIL_ACTIVE_AU = 5.0; // Distance from the Sun inside which the tails start to grow
    private static final double ION_TAIL_AU = 1.2; // Length of the ion tail at full strength
    private static final double DUST_TAIL_DAYS = 70.0; // How far back along the orbit the dust tail reaches at full strength
    private static final float[] ION_COLOR = {0.353f, 0.659f, 1.0f}; // Ion tail color #5AA8FF
    private static final float[] DUST_COLOR = {1.0f, 0.886f, 0.690f}; // Dust tail color #FFE2B0

    // Private instance variables - Belt
    private int beltProgram; // Shader program that moves the asteroids along their Keplerian orbits
    private int beltViewProjHandler; // Shader uniform location for the view-projection matrix
    private int beltEyeHandler; // Shader uniform location for the camera position
    private int beltDaysHandler; // Shader uniform location for the days since J2000
    private int beltPointSizeHandler; // Shader uniform location for the point size
    private FloatBuffer beltBuffer; // Per-asteroid data: semi-major axis, starting angle, height, random seed

    // Private instance variables - Comet particles
    private int cometProgram; // Shader program that draws soft round particles
    private int cometViewProjHandler; // Shader uniform location for the view-projection matrix
    private int cometPointSizeHandler; // Shader uniform location for the point size
    private FloatBuffer cometBuffer; // Per-particle data: position relative to the camera and color with opacity
    private final float[] ionSeeds = new float[TAIL_PARTICLES * 4]; // Fixed random numbers that shape the ion tail
    private final float[] dustSeeds = new float[TAIL_PARTICLES * 4]; // Fixed random numbers that shape the dust tail
    private final double[][] trail = new double[TRAIL_SAMPLES][3]; // Past positions of the comet
    private final double[] cometPosition = new double[3]; // Current position of the comet
    private final float[] headBuffer = new float[7]; // Position and color of the comet head
    private int cometParticleCount; // Number of particles written to the buffer this frame
    private final FloatBuffer headFloatBuffer = ByteBuffer.allocateDirect(7 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); // Buffer holding the comet head

    // Create the GPU data for the belt and the comet particles
    public void init() {
        // Belt: asteroids are spread over the ring with a slight vertical spread
        Random random = new Random(7);
        float[] belt = new float[BELT_COUNT * 4];
        for (int i = 0; i < BELT_COUNT; i++) {
            belt[i * 4] = BELT_INNER_AU + (BELT_OUTER_AU - BELT_INNER_AU) * (float) Math.pow(random.nextFloat(), 0.9);
            belt[i * 4 + 1] = random.nextFloat() * (float) (2.0 * Math.PI);
            belt[i * 4 + 2] = (float) random.nextGaussian() * BELT_SPREAD_AU;
            belt[i * 4 + 3] = random.nextFloat();
        }
        beltBuffer = ByteBuffer.allocateDirect(belt.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        beltBuffer.put(belt).position(0);

        String beltVertexCode =
                "uniform mat4 uViewProj;" +
                        "uniform vec3 uEye;" +
                        "uniform float uDays;" +
                        "uniform float uPointSize;" +
                        "attribute vec4 aBelt;" +
                        "varying vec4 vColor;" +
                        "void main() {" +
                        "  float a = aBelt.x;" +
                        "  float angle = aBelt.y + 6.2831853 / (365.256 * a * sqrt(a)) * uDays;" + // Kepler's third law: period in days from the semi-major axis in au
                        "  vec3 position = vec3(a * cos(angle), aBelt.z, -a * sin(angle)) * 149597.8707;" +
                        "  gl_Position = uViewProj * vec4(position - uEye, 1.0);" +
                        "  gl_PointSize = uPointSize * (0.6 + 0.8 * aBelt.w);" +
                        "  vec3 warm = mix(vec3(0.62, 0.57, 0.52), vec3(0.88, 0.80, 0.68), aBelt.w);" + // Warm grays
                        "  vColor = vec4(warm, 0.35 + 0.5 * aBelt.w);" +
                        "}";
        String pointFragmentCode =
                "precision mediump float;" +
                        "varying vec4 vColor;" +
                        "void main() {" +
                        "  float d = length(gl_PointCoord - vec2(0.5));" +
                        "  if (d > 0.5) discard;" +
                        "  gl_FragColor = vec4(vColor.rgb, vColor.a * (1.0 - d * 2.0));" +
                        "}";
        beltProgram = createProgram(beltVertexCode, pointFragmentCode, "aBelt");
        beltViewProjHandler = GLES32.glGetUniformLocation(beltProgram, "uViewProj");
        beltEyeHandler = GLES32.glGetUniformLocation(beltProgram, "uEye");
        beltDaysHandler = GLES32.glGetUniformLocation(beltProgram, "uDays");
        beltPointSizeHandler = GLES32.glGetUniformLocation(beltProgram, "uPointSize");

        // Comet: particle positions are computed on the CPU relative to the camera
        Random tailRandom = new Random(11);
        for (int i = 0; i < ionSeeds.length; i++) {
            ionSeeds[i] = tailRandom.nextFloat();
            dustSeeds[i] = tailRandom.nextFloat();
        }
        cometBuffer = ByteBuffer.allocateDirect((TAIL_PARTICLES * 2 + 1) * 7 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        String cometVertexCode =
                "uniform mat4 uViewProj;" +
                        "uniform float uPointSize;" +
                        "attribute vec3 aPosition;" +
                        "attribute vec4 aColor;" +
                        "varying vec4 vColor;" +
                        "void main() {" +
                        "  gl_Position = uViewProj * vec4(aPosition, 1.0);" +
                        "  gl_PointSize = uPointSize;" +
                        "  vColor = aColor;" +
                        "}";
        cometProgram = createProgram(cometVertexCode, pointFragmentCode, "aPosition");
        cometViewProjHandler = GLES32.glGetUniformLocation(cometProgram, "uViewProj");
        cometPointSizeHandler = GLES32.glGetUniformLocation(cometProgram, "uPointSize");
    }

    // Draw the asteroid belt for the given camera position (render units) and days since J2000
    public void drawBelt(float[] viewProjMatrix, float[] eye, float days, float density) {
        GLES32.glUseProgram(beltProgram);
        GLES32.glDepthMask(false);
        GLES32.glUniformMatrix4fv(beltViewProjHandler, 1, false, viewProjMatrix, 0);
        GLES32.glUniform3fv(beltEyeHandler, 1, eye, 0);
        GLES32.glUniform1f(beltDaysHandler, days);
        GLES32.glUniform1f(beltPointSizeHandler, 2.2f * density);

        int location = GLES32.glGetAttribLocation(beltProgram, "aBelt");
        GLES32.glEnableVertexAttribArray(location);
        GLES32.glVertexAttribPointer(location, 4, GLES32.GL_FLOAT, false, 0, beltBuffer);
        GLES32.glDrawArrays(GLES32.GL_POINTS, 0, BELT_COUNT);
        GLES32.glDisableVertexAttribArray(location);
        GLES32.glDepthMask(true);
    }

    // Get the position of the comet at a Julian date (render units, heliocentric) and how strongly its tails are shown (0 to 1)
    public float updateComet(double julianDate, double[] position) {
        SolarSystemData.cometPosition(julianDate, cometPosition);
        System.arraycopy(cometPosition, 0, position, 0, 3);
        double distanceAu = Math.sqrt(cometPosition[0] * cometPosition[0] + cometPosition[1] * cometPosition[1]
                + cometPosition[2] * cometPosition[2]) / SolarSystemData.UNITS_PER_AU;
        // The tails grow as the comet nears the Sun and are gone beyond a few au
        return (float) Math.clamp((TAIL_ACTIVE_AU - distanceAu) / (TAIL_ACTIVE_AU - 0.6), 0.0, 1.0);
    }

    // Draw the comet head and, when it is near the Sun, its ion and dust tails
    public void drawComet(float[] viewProjMatrix, double[] eye, double julianDate, float strength, float density) {
        GLES32.glUseProgram(cometProgram);
        GLES32.glDepthMask(false);
        GLES32.glUniformMatrix4fv(cometViewProjHandler, 1, false, viewProjMatrix, 0);
        int positionLocation = GLES32.glGetAttribLocation(cometProgram, "aPosition");
        int colorLocation = GLES32.glGetAttribLocation(cometProgram, "aColor");
        GLES32.glEnableVertexAttribArray(positionLocation);
        GLES32.glEnableVertexAttribArray(colorLocation);

        if (strength > 0.01f) {
            fillTails(julianDate, eye, strength);
            cometBuffer.position(0);
            GLES32.glVertexAttribPointer(positionLocation, 3, GLES32.GL_FLOAT, false, 7 * 4, cometBuffer);
            cometBuffer.position(3);
            GLES32.glVertexAttribPointer(colorLocation, 4, GLES32.GL_FLOAT, false, 7 * 4, cometBuffer);
            GLES32.glUniform1f(cometPointSizeHandler, 2.2f * density);
            GLES32.glDrawArrays(GLES32.GL_POINTS, 0, cometParticleCount);
        }

        // Soft glowing head
        headBuffer[0] = (float) (cometPosition[0] - eye[0]);
        headBuffer[1] = (float) (cometPosition[1] - eye[1]);
        headBuffer[2] = (float) (cometPosition[2] - eye[2]);
        headBuffer[3] = 0.85f;
        headBuffer[4] = 0.93f;
        headBuffer[5] = 1.0f;
        headBuffer[6] = 1.0f;
        headFloatBuffer.position(0);
        headFloatBuffer.put(headBuffer);
        FloatBuffer head = headFloatBuffer;
        head.position(0);
        GLES32.glVertexAttribPointer(positionLocation, 3, GLES32.GL_FLOAT, false, 7 * 4, head);
        head.position(3);
        GLES32.glVertexAttribPointer(colorLocation, 4, GLES32.GL_FLOAT, false, 7 * 4, head);
        GLES32.glUniform1f(cometPointSizeHandler, (6.0f + 8.0f * strength) * density);
        GLES32.glDrawArrays(GLES32.GL_POINTS, 0, 1);

        GLES32.glDisableVertexAttribArray(positionLocation);
        GLES32.glDisableVertexAttribArray(colorLocation);
        GLES32.glDepthMask(true);
    }

    // Write the tail particles relative to the camera: a straight ion tail away from the Sun and a dust tail curved along the past orbit
    private void fillTails(double julianDate, double[] eye, float strength) {
        cometBuffer.position(0);
        cometParticleCount = 0;

        // Straight ion tail pointing directly away from the Sun
        double distance = Math.sqrt(cometPosition[0] * cometPosition[0] + cometPosition[1] * cometPosition[1]
                + cometPosition[2] * cometPosition[2]);
        double[] away = {cometPosition[0] / distance, cometPosition[1] / distance, cometPosition[2] / distance};
        double ionLength = ION_TAIL_AU * SolarSystemData.UNITS_PER_AU * strength;
        double[] sideA = perpendicular(away, 0);
        double[] sideB = perpendicular(away, 1);
        for (int i = 0; i < TAIL_PARTICLES; i++) {
            double along = Math.pow(ionSeeds[i * 4], 1.3);
            double spread = ionLength * 0.012 * (0.3 + along);
            double x = cometPosition[0] + away[0] * along * ionLength + (sideA[0] * (ionSeeds[i * 4 + 1] - 0.5) + sideB[0] * (ionSeeds[i * 4 + 2] - 0.5)) * spread;
            double y = cometPosition[1] + away[1] * along * ionLength + (sideA[1] * (ionSeeds[i * 4 + 1] - 0.5) + sideB[1] * (ionSeeds[i * 4 + 2] - 0.5)) * spread;
            double z = cometPosition[2] + away[2] * along * ionLength + (sideA[2] * (ionSeeds[i * 4 + 1] - 0.5) + sideB[2] * (ionSeeds[i * 4 + 2] - 0.5)) * spread;
            putParticle(x, y, z, eye, ION_COLOR, (float) ((1.0 - along) * 0.9 * strength));
        }

        // Curved dust tail along the part of the orbit the comet has just traveled
        double days = DUST_TAIL_DAYS * strength;
        for (int i = 0; i < TRAIL_SAMPLES; i++) {
            SolarSystemData.cometPosition(julianDate - days * i / (TRAIL_SAMPLES - 1.0), trail[i]);
        }
        for (int i = 0; i < TAIL_PARTICLES; i++) {
            double along = Math.pow(dustSeeds[i * 4], 1.2);
            double sample = along * (TRAIL_SAMPLES - 1);
            int index = Math.min((int) sample, TRAIL_SAMPLES - 2);
            double blend = sample - index;
            double spread = ionLength * 0.03 * (0.2 + along);
            double x = trail[index][0] + (trail[index + 1][0] - trail[index][0]) * blend + away[0] * along * ionLength * 0.15 + (dustSeeds[i * 4 + 1] - 0.5) * spread;
            double y = trail[index][1] + (trail[index + 1][1] - trail[index][1]) * blend + away[1] * along * ionLength * 0.15 + (dustSeeds[i * 4 + 2] - 0.5) * spread;
            double z = trail[index][2] + (trail[index + 1][2] - trail[index][2]) * blend + away[2] * along * ionLength * 0.15 + (dustSeeds[i * 4 + 3] - 0.5) * spread;
            putParticle(x, y, z, eye, DUST_COLOR, (float) ((1.0 - along) * 0.8 * strength));
        }
    }

    // Append one particle (position relative to the camera, color and opacity) to the comet buffer
    private void putParticle(double x, double y, double z, double[] eye, float[] color, float alpha) {
        cometBuffer.put((float) (x - eye[0]));
        cometBuffer.put((float) (y - eye[1]));
        cometBuffer.put((float) (z - eye[2]));
        cometBuffer.put(color[0]);
        cometBuffer.put(color[1]);
        cometBuffer.put(color[2]);
        cometBuffer.put(alpha);
        cometParticleCount++;
    }

    // Get a unit vector perpendicular to a unit vector, the second one is perpendicular to the first one as well
    private static double[] perpendicular(double[] direction, int which) {
        double[] helper = Math.abs(direction[1]) < 0.9 ? new double[]{0.0, 1.0, 0.0} : new double[]{1.0, 0.0, 0.0};
        double[] first = {direction[1] * helper[2] - direction[2] * helper[1],
                direction[2] * helper[0] - direction[0] * helper[2],
                direction[0] * helper[1] - direction[1] * helper[0]};
        double length = Math.sqrt(first[0] * first[0] + first[1] * first[1] + first[2] * first[2]);
        first[0] /= length;
        first[1] /= length;
        first[2] /= length;
        if (which == 0) return first;
        return new double[]{direction[1] * first[2] - direction[2] * first[1],
                direction[2] * first[0] - direction[0] * first[2],
                direction[0] * first[1] - direction[1] * first[0]};
    }

    // Compile and link a program whose first attribute is bound to location 0
    private int createProgram(String vertexCode, String fragmentCode, String firstAttribute) {
        int program = GLES32.glCreateProgram();
        GLES32.glAttachShader(program, loadShader(GLES32.GL_VERTEX_SHADER, vertexCode));
        GLES32.glAttachShader(program, loadShader(GLES32.GL_FRAGMENT_SHADER, fragmentCode));
        GLES32.glBindAttribLocation(program, 0, firstAttribute);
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
