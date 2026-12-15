package com.app.nfusion.globe3d.render;

import android.opengl.GLES32;
import android.util.Log;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;

// Blurs the finished frame inside rounded rectangles, so the panels and buttons over a GL view look like frosted glass
// Used by both renderers: call init when the surface is created, resize when its size changes and draw at the end of every frame
public class PanelBlur {
    public static final int RECT_FIELDS = 6; // Numbers per rectangle: left, top, right, bottom, corner radius, opacity
    private static final String TAG = "Globe3D.PanelBlur";
    private static final int PASSES = 5; // How many times the frame is blurred sideways and up and down, more is smoother and wider
    private static final int DOWNSCALE = 4; // The frame is blurred at this fraction of its size
    private static final float SPACING = 1.5f; // Distance between the blur samples in downscaled pixels

    private int downProgram; // Shader program that shrinks the frame
    private int downTextureHandler; // Shader uniform location for the frame texture
    private int downTexelHandler; // Shader uniform location for the size of one frame pixel
    private int blurProgram; // Shader program for one direction of the blur
    private int blurTextureHandler; // Shader uniform location for the texture to blur
    private int blurStepHandler; // Shader uniform location for the distance between samples
    private int compositeProgram; // Shader program that draws the blurred frame inside a rounded rectangle
    private int compositeTextureHandler; // Shader uniform location for the blurred texture
    private int compositeBoxHandler; // Shader uniform location for the center and half size of the rectangle
    private int compositeRadiusHandler; // Shader uniform location for the corner radius
    private int compositeAlphaHandler; // Shader uniform location for the opacity
    private int compositeSurfaceHandler; // Shader uniform location for the surface size
    private int copyTexture; // Copy of the finished frame
    private final int[] smallTextures = new int[2]; // Shrunken frame and the half blurred one
    private final int[] smallFramebuffers = new int[2]; // Framebuffers that draw into the two textures above
    private int smallWidth = 1; // Width of the shrunken frame in pixels
    private int smallHeight = 1; // Height of the shrunken frame in pixels
    private int surfaceWidth = 1; // Width of the surface in pixels
    private int surfaceHeight = 1; // Height of the surface in pixels
    private FloatBuffer quadBuffer; // Fullscreen quad vertices

    // Create the shader programs, the old GL objects died with the previous context
    public void init() {
        copyTexture = 0;
        Arrays.fill(smallTextures, 0);
        Arrays.fill(smallFramebuffers, 0);

        float[] quad = {-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f};
        ByteBuffer bb = ByteBuffer.allocateDirect(quad.length * 4);
        bb.order(ByteOrder.nativeOrder());
        quadBuffer = bb.asFloatBuffer();
        quadBuffer.put(quad);
        quadBuffer.position(0);

        // Shrink the frame, every sample sits between four pixels so each one averages them
        downProgram = createProgram(
                "precision mediump float;" +
                        "uniform sampler2D uTex;" +
                        "uniform vec2 uTexel;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  vec3 sum = texture2D(uTex, vTexCoord + uTexel * vec2(-1.0, -1.0)).rgb" +
                        "           + texture2D(uTex, vTexCoord + uTexel * vec2(1.0, -1.0)).rgb" +
                        "           + texture2D(uTex, vTexCoord + uTexel * vec2(-1.0, 1.0)).rgb" +
                        "           + texture2D(uTex, vTexCoord + uTexel * vec2(1.0, 1.0)).rgb;" +
                        "  gl_FragColor = vec4(sum * 0.25, 1.0);" +
                        "}");
        if (downProgram != 0) {
            downTextureHandler = GLES32.glGetUniformLocation(downProgram, "uTex");
            downTexelHandler = GLES32.glGetUniformLocation(downProgram, "uTexel");
        }

        // One direction of a Gaussian blur, run horizontally and then vertically
        blurProgram = createProgram(
                "precision mediump float;" +
                        "uniform sampler2D uTex;" +
                        "uniform vec2 uStep;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  vec3 sum = texture2D(uTex, vTexCoord).rgb * 0.227027;" +
                        "  sum += (texture2D(uTex, vTexCoord + uStep).rgb + texture2D(uTex, vTexCoord - uStep).rgb) * 0.194595;" +
                        "  sum += (texture2D(uTex, vTexCoord + uStep * 2.0).rgb + texture2D(uTex, vTexCoord - uStep * 2.0).rgb) * 0.121622;" +
                        "  sum += (texture2D(uTex, vTexCoord + uStep * 3.0).rgb + texture2D(uTex, vTexCoord - uStep * 3.0).rgb) * 0.054054;" +
                        "  sum += (texture2D(uTex, vTexCoord + uStep * 4.0).rgb + texture2D(uTex, vTexCoord - uStep * 4.0).rgb) * 0.016216;" +
                        "  gl_FragColor = vec4(sum, 1.0);" +
                        "}");
        if (blurProgram != 0) {
            blurTextureHandler = GLES32.glGetUniformLocation(blurProgram, "uTex");
            blurStepHandler = GLES32.glGetUniformLocation(blurProgram, "uStep");
        }

        // Blurred frame inside a rounded rectangle with a soft edge, the pixel position tells where it is
        compositeProgram = createProgram(
                "precision highp float;" +
                        "uniform sampler2D uTex;" +
                        "uniform vec4 uBox;" +
                        "uniform float uRadius;" +
                        "uniform float uAlpha;" +
                        "uniform vec2 uSurface;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  vec2 q = abs(gl_FragCoord.xy - uBox.xy) - uBox.zw + vec2(uRadius);" +
                        "  float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uRadius;" +
                        "  float a = clamp(0.5 - d, 0.0, 1.0) * uAlpha;" +
                        "  float n = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);" +
                        "  gl_FragColor = vec4(texture2D(uTex, gl_FragCoord.xy / uSurface).rgb + (n - 0.5) / 255.0, a);" +
                        "}");
        if (compositeProgram != 0) {
            compositeTextureHandler = GLES32.glGetUniformLocation(compositeProgram, "uTex");
            compositeBoxHandler = GLES32.glGetUniformLocation(compositeProgram, "uBox");
            compositeRadiusHandler = GLES32.glGetUniformLocation(compositeProgram, "uRadius");
            compositeAlphaHandler = GLES32.glGetUniformLocation(compositeProgram, "uAlpha");
            compositeSurfaceHandler = GLES32.glGetUniformLocation(compositeProgram, "uSurface");
        }
    }

    // Compile one shader program with the fullscreen quad vertex shader, or 0 if it fails to link
    private int createProgram(String fragmentCode) {
        String vertexCode =
                "attribute vec2 aPosition;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  vTexCoord = aPosition * 0.5 + 0.5;" +
                        "  gl_Position = vec4(aPosition, 0.0, 1.0);" +
                        "}";
        int program = GLES32.glCreateProgram();
        GLES32.glAttachShader(program, loadShader(GLES32.GL_VERTEX_SHADER, vertexCode));
        GLES32.glAttachShader(program, loadShader(GLES32.GL_FRAGMENT_SHADER, fragmentCode));
        GLES32.glBindAttribLocation(program, 0, "aPosition");
        GLES32.glLinkProgram(program);
        int[] linkStatus = new int[1];
        GLES32.glGetProgramiv(program, GLES32.GL_LINK_STATUS, linkStatus, 0);
        if (linkStatus[0] == 0) {
            Log.e(TAG, "Program failed to link: " + GLES32.glGetProgramInfoLog(program));
            return 0;
        }
        return program;
    }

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

    // Create an empty texture that is sampled smoothly and never wraps
    private int createTexture(int format, int width, int height) {
        int[] ids = new int[1];
        GLES32.glGenTextures(1, ids, 0);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, ids[0]);
        GLES32.glTexImage2D(GLES32.GL_TEXTURE_2D, 0, format, width, height, 0, format, GLES32.GL_UNSIGNED_BYTE, null);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MIN_FILTER, GLES32.GL_LINEAR);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_MAG_FILTER, GLES32.GL_LINEAR);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_WRAP_S, GLES32.GL_CLAMP_TO_EDGE);
        GLES32.glTexParameteri(GLES32.GL_TEXTURE_2D, GLES32.GL_TEXTURE_WRAP_T, GLES32.GL_CLAMP_TO_EDGE);
        return ids[0];
    }

    // (Re)create the textures for the current surface size
    public void resize(int width, int height) {
        int[] ids = new int[1];
        if (copyTexture != 0) {
            ids[0] = copyTexture;
            GLES32.glDeleteTextures(1, ids, 0);
            copyTexture = 0;
        }
        for (int i = 0; i < 2; i++) {
            if (smallFramebuffers[i] != 0) {
                ids[0] = smallFramebuffers[i];
                GLES32.glDeleteFramebuffers(1, ids, 0);
                ids[0] = smallTextures[i];
                GLES32.glDeleteTextures(1, ids, 0);
                smallFramebuffers[i] = 0;
                smallTextures[i] = 0;
            }
        }

        surfaceWidth = width;
        surfaceHeight = height;
        // The frame has no alpha, so its copy is RGB too
        copyTexture = createTexture(GLES32.GL_RGB, width, height);
        smallWidth = Math.max(1, width / DOWNSCALE);
        smallHeight = Math.max(1, height / DOWNSCALE);
        for (int i = 0; i < 2; i++) {
            smallTextures[i] = createTexture(GLES32.GL_RGBA, smallWidth, smallHeight);
            GLES32.glGenFramebuffers(1, ids, 0);
            smallFramebuffers[i] = ids[0];
            GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, ids[0]);
            GLES32.glFramebufferTexture2D(GLES32.GL_FRAMEBUFFER, GLES32.GL_COLOR_ATTACHMENT0, GLES32.GL_TEXTURE_2D, smallTextures[i], 0);
            if (GLES32.glCheckFramebufferStatus(GLES32.GL_FRAMEBUFFER) != GLES32.GL_FRAMEBUFFER_COMPLETE) {
                Log.e(TAG, "Framebuffer incomplete; panel blur disabled");
                copyTexture = 0;
            }
        }
        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, 0);
    }

    // Draw the fullscreen quad with whatever program and texture are bound
    private void drawQuad() {
        GLES32.glEnableVertexAttribArray(0);
        GLES32.glVertexAttribPointer(0, 2, GLES32.GL_FLOAT, false, 0, quadBuffer);
        GLES32.glDrawArrays(GLES32.GL_TRIANGLE_STRIP, 0, 4);
        GLES32.glDisableVertexAttribArray(0);
    }

    // Blur the finished frame inside every rectangle (six numbers each, see RECT_FIELDS, pixels from the top left)
    public void draw(float[] rects) {
        if (rects == null || rects.length < RECT_FIELDS || copyTexture == 0 || downProgram == 0 || blurProgram == 0
                || compositeProgram == 0) {
            return;
        }

        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, 0);
        GLES32.glDisable(GLES32.GL_DEPTH_TEST);
        GLES32.glDisable(GLES32.GL_BLEND);
        GLES32.glActiveTexture(GLES32.GL_TEXTURE0);

        // Copy what has been drawn and shrink it
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, copyTexture);
        GLES32.glCopyTexSubImage2D(GLES32.GL_TEXTURE_2D, 0, 0, 0, 0, 0, surfaceWidth, surfaceHeight);
        GLES32.glViewport(0, 0, smallWidth, smallHeight);
        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, smallFramebuffers[0]);
        GLES32.glUseProgram(downProgram);
        GLES32.glUniform1i(downTextureHandler, 0);
        GLES32.glUniform2f(downTexelHandler, 1.0f / surfaceWidth, 1.0f / surfaceHeight);
        drawQuad();

        // Blur sideways, then up and down
        GLES32.glUseProgram(blurProgram);
        GLES32.glUniform1i(blurTextureHandler, 0);
        for (int pass = 0; pass < PASSES; pass++) {
            GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, smallFramebuffers[1]);
            GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, smallTextures[0]);
            GLES32.glUniform2f(blurStepHandler, SPACING / smallWidth, 0.0f);
            drawQuad();
            GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, smallFramebuffers[0]);
            GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, smallTextures[1]);
            GLES32.glUniform2f(blurStepHandler, 0.0f, SPACING / smallHeight);
            drawQuad();
        }

        // Draw the blurred frame over each rounded rectangle
        GLES32.glBindFramebuffer(GLES32.GL_FRAMEBUFFER, 0);
        GLES32.glViewport(0, 0, surfaceWidth, surfaceHeight);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, smallTextures[0]);
        GLES32.glEnable(GLES32.GL_BLEND);
        GLES32.glBlendFunc(GLES32.GL_SRC_ALPHA, GLES32.GL_ONE_MINUS_SRC_ALPHA);
        GLES32.glColorMask(true, true, true, true);
        GLES32.glEnable(GLES32.GL_SCISSOR_TEST);
        GLES32.glUseProgram(compositeProgram);
        GLES32.glUniform1i(compositeTextureHandler, 0);
        GLES32.glUniform2f(compositeSurfaceHandler, surfaceWidth, surfaceHeight);
        for (int i = 0; i + RECT_FIELDS <= rects.length; i += RECT_FIELDS) {
            // The rectangles count from the top, OpenGL counts from the bottom
            float left = Math.max(0.0f, rects[i]);
            float right = Math.min(surfaceWidth, rects[i + 2]);
            float bottom = Math.max(0.0f, surfaceHeight - rects[i + 3]);
            float top = Math.min(surfaceHeight, surfaceHeight - rects[i + 1]);
            if (right <= left || top <= bottom || rects[i + 5] <= 0.0f) {
                continue;
            }
            GLES32.glScissor((int) Math.floor(left) - 1, (int) Math.floor(bottom) - 1,
                    (int) Math.ceil(right - left) + 2, (int) Math.ceil(top - bottom) + 2);
            GLES32.glUniform4f(compositeBoxHandler, (left + right) / 2.0f, (bottom + top) / 2.0f,
                    (right - left) / 2.0f, (top - bottom) / 2.0f);
            GLES32.glUniform1f(compositeRadiusHandler, rects[i + 4]);
            GLES32.glUniform1f(compositeAlphaHandler, Math.min(1.0f, rects[i + 5]));
            drawQuad();
        }
        GLES32.glDisable(GLES32.GL_SCISSOR_TEST);
        GLES32.glEnable(GLES32.GL_DEPTH_TEST);
    }
}
