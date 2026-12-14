package com.app.nfusion.globe3d.render;

import android.opengl.GLES32;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

// Draws the eclipse as seen from the ground: a sky that darkens with the coverage, the Sun disc, the Moon's black disc and the corona
public class EclipseGround {

    // Static constants
    private static final String TAG = "Globe3D.EclipseGround"; // Log tag
    private static final float SUN_RADIUS = 0.07f; // Radius of the Sun disc as a fraction of the screen height
    private static final float HORIZON = -0.62f; // Height of the horizon in normalized screen coordinates (-1 bottom, 1 top)
    private static final float MAX_ALTITUDE_DEGREES = 50.0f; // Altitude that maps to the top of the sky area

    // Private instance variables
    private int program; // Shader program of the ground view
    private int aspectHandler; // Shader uniform location for the screen aspect ratio
    private int sunCenterHandler; // Shader uniform location for the Sun center
    private int moonOffsetHandler; // Shader uniform location for the offset of the Moon from the Sun center
    private int radiiHandler; // Shader uniform location for the Sun and Moon radii
    private int coverageHandler; // Shader uniform location for the coverage and the totality amount
    private FloatBuffer quadBuffer; // Fullscreen quad vertices

    // Compile the ground view shader and create the fullscreen quad
    public void init() {
        String vertexCode =
                "attribute vec2 aPosition;" +
                        "varying vec2 vPosition;" +
                        "void main() {" +
                        "  vPosition = aPosition;" +
                        "  gl_Position = vec4(aPosition, 0.0, 1.0);" +
                        "}";
        String fragmentCode =
                "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n" +
                        "uniform float uAspect;" +
                        "uniform vec2 uSunCenter;" +        // Sun center in screen units where the screen height is 2
                        "uniform vec2 uMoonOffset;" +       // Moon center relative to the Sun center
                        "uniform vec2 uRadii;" +            // x: Sun radius, y: Moon radius
                        "uniform vec2 uCoverage;" +         // x: how much of the Sun is covered (0 to 1), y: totality amount (0 to 1)
                        "varying vec2 vPosition;" +
                        "float hill(float x) {" +           // Silhouette of the land at the horizon
                        "  return " + HORIZON + " + 0.035 * sin(x * 2.3 + 1.0) + 0.018 * sin(x * 6.1) + 0.008 * sin(x * 17.0 + 2.0);" +
                        "}" +
                        "void main() {" +
                        "  vec2 p = vec2(vPosition.x * uAspect, vPosition.y);" +
                        // Sky: warm at the horizon, blue above, darker as the Sun is covered
                        "  float height = clamp((vPosition.y - " + HORIZON + ") / (1.0 - " + HORIZON + "), 0.0, 1.0);" +
                        "  vec3 horizonColor = vec3(1.0, 0.62, 0.34);" +
                        "  vec3 zenithColor = vec3(0.18, 0.40, 0.80);" +
                        "  vec3 sky = mix(horizonColor, zenithColor, pow(height, 0.55));" +
                        "  float daylight = mix(1.0, 0.035, smoothstep(0.55, 0.995, uCoverage.x));" +
                        "  sky *= daylight;" +
                        // During totality the sky turns deep blue with a twilight glow all around the horizon
                        "  vec3 night = mix(vec3(0.02, 0.03, 0.08), vec3(0.55, 0.22, 0.10), pow(1.0 - height, 4.0));" +
                        "  sky = mix(sky, night, uCoverage.y);" +
                        // Corona: soft glow with streamers around the Sun while it is totally covered
                        "  vec2 fromSun = p - uSunCenter;" +
                        "  float r = length(fromSun);" +
                        "  float angle = atan(fromSun.y, fromSun.x);" +
                        "  float streamers = 0.65 + 0.35 * sin(angle * 5.0 + 1.3) * sin(angle * 3.0 - 0.7);" +
                        "  float corona = exp(-(r - uRadii.x) / (uRadii.x * 0.9)) * streamers;" +
                        "  sky += vec3(0.95, 0.93, 1.0) * corona * uCoverage.y * step(uRadii.x, r) * 0.9;" +
                        // Sun disc, then the black Moon disc in front of it
                        "  float sunMask = 1.0 - smoothstep(uRadii.x - 0.004, uRadii.x + 0.002, r);" +
                        "  vec3 color = mix(sky, vec3(1.0, 0.97, 0.85), sunMask);" +
                        "  float moonDistance = length(p - uSunCenter - uMoonOffset);" +
                        "  float moonMask = 1.0 - smoothstep(uRadii.y - 0.003, uRadii.y + 0.002, moonDistance);" +
                        "  color = mix(color, vec3(0.005, 0.005, 0.01), moonMask);" +
                        // Land below the horizon
                        "  float land = 1.0 - smoothstep(0.0, 0.004, vPosition.y - hill(p.x));" +
                        "  vec3 landColor = vec3(0.025, 0.022, 0.025) + vec3(0.10, 0.04, 0.02) * (1.0 - uCoverage.y) * daylight;" +
                        "  color = mix(color, landColor, land);" +
                        "  gl_FragColor = vec4(color, 1.0);" +
                        "}";

        int vertexShader = loadShader(GLES32.GL_VERTEX_SHADER, vertexCode);
        int fragmentShader = loadShader(GLES32.GL_FRAGMENT_SHADER, fragmentCode);
        program = GLES32.glCreateProgram();
        GLES32.glAttachShader(program, vertexShader);
        GLES32.glAttachShader(program, fragmentShader);
        GLES32.glBindAttribLocation(program, 0, "aPosition");
        GLES32.glLinkProgram(program);
        int[] status = new int[1];
        GLES32.glGetProgramiv(program, GLES32.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            Log.e(TAG, "Program failed to link: " + GLES32.glGetProgramInfoLog(program));
        }
        aspectHandler = GLES32.glGetUniformLocation(program, "uAspect");
        sunCenterHandler = GLES32.glGetUniformLocation(program, "uSunCenter");
        moonOffsetHandler = GLES32.glGetUniformLocation(program, "uMoonOffset");
        radiiHandler = GLES32.glGetUniformLocation(program, "uRadii");
        coverageHandler = GLES32.glGetUniformLocation(program, "uCoverage");

        float[] quad = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
        quadBuffer = ByteBuffer.allocateDirect(quad.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        quadBuffer.put(quad).position(0);
    }

    // Draw the ground view: the altitude of the Sun in degrees, the Moon offset in Sun radii (screen x to the right, y up),
    // the Moon radius in Sun radii, how much of the Sun is covered and how total the eclipse is
    public void draw(float aspect, float altitudeDegrees, float moonX, float moonY, float moonRadius, float coverage, float totality) {
        float sunHeight = HORIZON + 0.25f + (altitudeDegrees / MAX_ALTITUDE_DEGREES) * (1.0f - HORIZON - 0.35f);
        GLES32.glDisable(GLES32.GL_DEPTH_TEST);
        GLES32.glDisable(GLES32.GL_BLEND);
        GLES32.glUseProgram(program);
        GLES32.glUniform1f(aspectHandler, aspect);
        GLES32.glUniform2f(sunCenterHandler, 0.0f, sunHeight);
        GLES32.glUniform2f(moonOffsetHandler, moonX * SUN_RADIUS, moonY * SUN_RADIUS);
        GLES32.glUniform2f(radiiHandler, SUN_RADIUS, SUN_RADIUS * moonRadius);
        GLES32.glUniform2f(coverageHandler, coverage, totality);

        GLES32.glEnableVertexAttribArray(0);
        GLES32.glVertexAttribPointer(0, 2, GLES32.GL_FLOAT, false, 0, quadBuffer);
        GLES32.glDrawArrays(GLES32.GL_TRIANGLE_STRIP, 0, 4);
        GLES32.glDisableVertexAttribArray(0);
        GLES32.glEnable(GLES32.GL_DEPTH_TEST);
        GLES32.glEnable(GLES32.GL_BLEND);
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
