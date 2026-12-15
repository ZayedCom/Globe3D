package com.app.nfusion.globe3d.render;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

import android.opengl.GLES32;
import android.util.Log;

public class Sphere {

    // Static constants
    private static final String TAG = "Globe3D.Sphere"; // Log tag
    public static final int ATTR_POSITION = 0; // Attribute location for vertex positions in every shader program
    public static final int ATTR_TEXCOORD = 1; // Attribute location for texture coordinates in every shader program
    public static final int ATTR_NORMAL = 2; // Attribute location for vertex normals in every shader program
    private static final int LATITUDE_BANDS = 120; // Number of horizontal divisions for sphere geometry
    private static final int LONGITUDE_BANDS = 120; // Number of vertical divisions for sphere geometry
    public static final int TRIANGLES_PER_SPHERE = LATITUDE_BANDS * LONGITUDE_BANDS * 2; // Triangles in one sphere
    public static final int RING_TRIANGLES = 120 * 2; // Triangles in the ring disc

    // Static constants - Defaults
    private static final float[] WHITE = {1.0f, 1.0f, 1.0f}; // Neutral tint and no-op rim color

    // Private instance variables - Buffers
    private FloatBuffer vertexBuffer; // Buffer containing sphere vertex positions
    private FloatBuffer texBuffer; // Buffer containing texture coordinates for vertices
    private FloatBuffer normalBuffer; // Buffer containing vertex normal vectors
    private ShortBuffer indexBuffer; // Buffer containing triangle indices for rendering
    private int numIndices; // Total number of triangle indices for rendering

    // Private instance variables - Buffer objects
    private int vertexVbo; // GPU buffer containing sphere vertex positions
    private int texVbo; // GPU buffer containing sphere texture coordinates
    private int normalVbo; // GPU buffer containing sphere vertex normals
    private int indexIbo; // GPU buffer containing sphere triangle indices
    private int ringVertexVbo; // GPU buffer containing ring vertex positions
    private int ringTexVbo; // GPU buffer containing ring texture coordinates
    private int ringIndexIbo; // GPU buffer containing ring triangle indices

    // Final instance fields
    private final float[] ringMvp = new float[16]; // Reusable ring model-view-projection matrix

    // Private instance variables - Ring buffers
    private FloatBuffer ringVertexBuffer; // Buffer containing ring vertex positions
    private FloatBuffer ringTexBuffer; // Buffer containing ring texture coordinates
    private ShortBuffer ringIndexBuffer; // Buffer containing ring triangle indices
    private int ringNumIndices; // Total number of ring triangle indices

    // Private instance variables - Shader programs
    private int programEarth; // OpenGL shader program ID for rendering Earth
    private int programPlanet; // OpenGL shader program ID for rendering planets with realistic lighting
    private int programBackground; // OpenGL shader program ID for rendering background
    private int programSun; // OpenGL shader program ID for rendering Sun
    private int programRings; // OpenGL shader program ID for rendering rings
    private int programShell; // OpenGL shader program ID for rendering additive atmosphere shells

    // Private instance variables - Shader uniforms - Earth
    private int earthTextureUniformHandler; // Shader uniform location for Earth texture
    private int earthNightTextureUniformHandler; // Shader uniform location for Earth night texture
    private int earthCloudTextureUniformHandler; // Shader uniform location for Earth cloud texture
    private int earthCloudRotationUniformHandler; // Shader uniform location for cloud rotation angle
    private int earthCloudAlphaUniformHandler; // Shader uniform location for cloud transparency
    private int earthSpecularTextureUniformHandler; // Shader uniform location for Earth specular map
    private int earthNormalTextureUniformHandler; // Shader uniform location for Earth normal map
    private int earthModelMatrixUniformHandler; // Shader uniform location for Earth model matrix
    private int earthAtmosphereUniformHandler; // Shader uniform location for the Earth rim glow strength
    private int earthNightLightsUniformHandler; // Shader uniform location for the city lights strength
    private int earthShadowOnHandler; // Shader uniform location for the shadow switch
    private int earthShadowPointHandler; // Shader uniform location for the shadow axis point
    private int earthShadowDirHandler; // Shader uniform location for the shadow axis direction
    private int earthShadowParamsHandler; // Shader uniform location for the shadow cone parameters
    private int earthCenterHandler; // Shader uniform location for Earth's center
    private int earthRadiusHandler; // Shader uniform location for Earth's radius
    private float[] shadowPoint; // Point where the Moon's shadow axis crosses the fundamental plane, or null when there is no shadow
    private float[] shadowDirection; // Direction of the shadow axis towards the Sun
    private float[] shadowParams; // Penumbra radius, umbra radius, tan f1 and tan f2
    private float[] shadowCenter; // Earth's center relative to the camera
    private float shadowRadius; // Earth's radius in render units

    // Private instance variables - Shader uniforms - Sun
    private int sunTextureUniformHandler; // Shader uniform location for Sun texture
    private int sunGlowIntensityUniformHandler; // Shader uniform location for Sun glow intensity
    private int sunTimeUniformHandler; // Shader uniform location for the animation time of the Sun surface
    private int sunCameraUniformHandler; // Shader uniform location for the camera position in the Sun's own frame
    private int programSunGlow; // OpenGL shader program ID for the glow around the Sun
    private int sunGlowViewProjHandler; // Shader uniform location for the glow view-projection matrix
    private int sunGlowCenterHandler; // Shader uniform location for the glow center
    private int sunGlowRightHandler; // Shader uniform location for the glow quad right half-extent
    private int sunGlowUpHandler; // Shader uniform location for the glow quad up half-extent
    private int sunGlowFractionHandler; // Shader uniform location for the Sun disc size relative to the glow quad
    private int sunGlowTimeHandler; // Shader uniform location for the glow animation time
    private int sunGlowStrengthHandler; // Shader uniform location for the glow strength
    private int sunLightDirectionUniformHandler; // Shader uniform location for light direction vector
    private int sunLightColorUniformHandler; // Shader uniform location for light color

    // Private instance variables - Shader uniforms - Planet
    private int planetTextureUniformHandler; // Shader uniform location for planet texture
    private int planetLightDirectionUniformHandler; // Shader uniform location for planet light direction
    private int planetLightColorUniformHandler; // Shader uniform location for planet light color
    private int planetModelMatrixUniformHandler; // Shader uniform location for planet model matrix
    private int planetTintUniformHandler; // Shader uniform location for the color the texture is tinted with
    private int planetRimColorUniformHandler; // Shader uniform location for the rim glow color
    private int planetRimStrengthUniformHandler; // Shader uniform location for the rim glow strength

    // Private instance variables - Shader uniforms - Atmosphere shell
    private int shellMatrixHandler; // Shader uniform location for shell MVP matrix
    private int shellModelMatrixHandler; // Shader uniform location for shell model matrix
    private int shellLightDirectionHandler; // Shader uniform location for shell light direction
    private int shellColorHandler; // Shader uniform location for shell color
    private int shellStrengthHandler; // Shader uniform location for shell strength

    // Private instance variables - Lumpy geometry for small irregular moons
    private int lumpyVertexVbo; // GPU buffer containing lumpy sphere vertex positions
    private int lumpyTexVbo; // GPU buffer containing lumpy sphere texture coordinates
    private int lumpyNormalVbo; // GPU buffer containing lumpy sphere vertex normals
    private int lumpyIndexIbo; // GPU buffer containing lumpy sphere triangle indices
    private int lumpyNumIndices; // Total number of lumpy sphere triangle indices
    private FloatBuffer lumpyVertexBuffer; // Buffer containing lumpy sphere vertex positions
    private FloatBuffer lumpyTexBuffer; // Buffer containing lumpy sphere texture coordinates
    private FloatBuffer lumpyNormalBuffer; // Buffer containing lumpy sphere vertex normals
    private ShortBuffer lumpyIndexBuffer; // Buffer containing lumpy sphere triangle indices

    // Private instance variables - Shader uniforms - Background
    private int backgroundTextureUniformHandler; // Shader uniform location for background texture

    // Private instance variables - Shader uniforms - Rings
    private int ringTextureUniformHandler; // Shader uniform location for ring texture

    // Private instance variables - Shader uniforms - Matrices
    private int matrixHandler; // Shader uniform location for MVP transformation matrix
    private int matrixHandlerBackground; // Shader uniform location for background MVP matrix
    private int matrixHandlerSun; // Shader uniform location for Sun MVP matrix
    private int matrixHandlerPlanet; // Shader uniform location for planet MVP matrix
    private int ringMatrixHandler; // Shader uniform location for ring MVP matrix

    // Initialize the sphere geometry, shaders, and OpenGL programs
    public void init() {
        generateSphere();
        generateRings();
        generateLumpySphere();
        createBuffers();

        // Vertex shader code for rendering the sphere (basic version)
        String vertexShaderCode =
                "uniform mat4 uMVPMatrix;" +                                                            // Uniform matrix for model-view-projection transformation
                        "attribute vec4 aPosition;" +                                                   // Attribute for vertex positions
                        "attribute vec2 aTexCoord;" +                                                   // Attribute for texture coordinates
                        "varying vec2 vTexCoord;" +                                                     // Varying variable to pass texture coordinates to fragment shader
                        "void main() {" +
                        "  gl_Position = uMVPMatrix * aPosition;" +                                     // Calculate final position based on MVP matrix
                        "  vTexCoord = aTexCoord;" +                                                    // Pass texture coordinates to the fragment shader
                        "}";

        // Vertex shader code for Earth with lighting support
        String earthVertexShaderCode =
                "uniform mat4 uMVPMatrix;" +                                                            // Uniform matrix for model-view-projection transformation
                        "uniform mat4 uModelMatrix;" +                                                   // Model matrix for normal transformation
                        "attribute vec4 aPosition;" +                                                   // Attribute for vertex positions
                        "attribute vec2 aTexCoord;" +                                                   // Attribute for texture coordinates
                        "attribute vec3 aNormal;" +                                                     // Attribute for vertex normals
                        "varying vec2 vTexCoord;" +                                                     // Varying variable to pass texture coordinates to fragment shader
                        "varying vec3 vNormal;" +                                                       // Varying variable to pass normals to fragment shader
                        "varying vec3 vEast;" +                                                        // Direction of increasing longitude in world space, zero at the poles, for the normal map
                        "varying vec3 vPosition;" +                                                     // Varying variable to pass position to fragment shader
                        "void main() {" +
                        "  gl_Position = uMVPMatrix * aPosition;" +                                     // Calculate final position based on MVP matrix
                        "  vTexCoord = aTexCoord;" +                                                    // Pass texture coordinates to the fragment shader
                        "  vNormal = normalize(mat3(uModelMatrix) * aNormal);" +                        // Transform and normalize normal vector
                        "  vec3 eastLocal = cross(vec3(0.0, 1.0, 0.0), aNormal);" +                    // The poles are on the local y-axis, so east is perpendicular to it and to the normal
                        "  float eastLength = length(eastLocal);" +                                    // Zero at the poles where east is undefined
                        "  vEast = eastLength > 0.0001 ? normalize(mat3(uModelMatrix) * eastLocal) : vec3(0.0);" + // World-space east, or zero at the poles
                        "  vPosition = vec3(uModelMatrix * aPosition);" +                               // Transform position to world space
                        "}";

        // Fragment shader code for rendering the sphere (basic version for background)
        // The background only needs a single texture sample (the old version also sampled an unbound cloud sampler)
        String sphereFragmentShaderCode =
                "precision mediump float;" +
                        "uniform sampler2D uEarthTexture;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  gl_FragColor = vec4(texture2D(uEarthTexture, vTexCoord).rgb, 1.0);" +
                        "}";

        // Fragment shader code for Earth with specular and normal maps
        String earthFragmentShaderCode =
                "precision mediump float;" +                                                            // Set floating-point precision
                        "uniform sampler2D uEarthTexture;" +                                            // Uniform sampler for earth texture
                        "uniform sampler2D uEarthNightTexture;" +                                       // Uniform sampler for earth night texture
                        "uniform sampler2D uCloudTexture;" +                                            // Uniform sampler for cloud texture
                        "uniform sampler2D uSpecularTexture;" +                                         // Uniform sampler for specular map
                        "uniform sampler2D uNormalTexture;" +
                        "uniform float uAtmosphere;" +
                        "uniform float uNightLights;" +
                        "uniform float uShadowOn;" +                                                  // 1 while the Moon's shadow is drawn
                        "uniform vec3 uShadowPoint;" +                                                 // Point where the shadow axis crosses the fundamental plane, relative to Earth's center
                        "uniform vec3 uShadowDir;" +                                                   // Direction of the shadow axis towards the Sun
                        "uniform vec4 uShadowParams;" +                                                // Penumbra radius, umbra radius, tan f1, tan f2 (Earth radii)
                        "uniform vec3 uEarthCenter;" +                                                 // Earth's center relative to the camera
                        "uniform float uEarthRadius;" +                                                // Earth's radius in render units
                                           // Uniform sampler for normal map
                        "uniform float uCloudRotation;" +                                               // Uniform for cloud rotation (degrees)
                        "uniform float uCloudAlpha;" +                                                  // Uniform for cloud transparency
                        "uniform vec3 uLightDirection;" +                                              // Uniform for light direction (from Sun)
                        "uniform vec3 uLightColor;" +                                                   // Uniform for light color
                        "varying vec2 vTexCoord;" +                                                     // Varying variable to receive texture coordinates from vertex shader
                        "varying vec3 vNormal;" +                                                       // Varying variable to receive normals from vertex shader
                        "varying vec3 vEast;" +                                                         // Varying variable to receive the direction of east from vertex shader
                        "varying vec3 vPosition;" +                                                     // Varying variable to receive position from vertex shader
                        "void main() {" +
                        "  float rotationOffset = uCloudRotation / 360.0;" +                            // Convert rotation degrees to texture offset
                        "  float rotatedU = mod(vTexCoord.x + rotationOffset, 1.0);" +                  // Wrap horizontally for seamless clouds
                        "  vec2 rotatedCoord = vec2(rotatedU, vTexCoord.y);" +                          // Use rotated horizontal coordinate
                        "  vec4 earthColor = texture2D(uEarthTexture, vTexCoord);" +                     // Sample earth texture
                        "  vec4 earthNightColor = texture2D(uEarthNightTexture, vTexCoord);" +          // Sample earth night texture
                        "  vec4 cloudSample = texture2D(uCloudTexture, rotatedCoord);" +                 // Sample cloud texture
                        "  vec4 specularSample = texture2D(uSpecularTexture, vTexCoord);" +             // Sample specular map
                        "  vec4 normalSample = texture2D(uNormalTexture, vTexCoord);" +                  // Sample normal map
                        "  vec3 normal = normalize(vNormal);" +                                         // Base normal from geometry
                        "  vec3 normalMap = normalize(normalSample.rgb * 2.0 - 1.0);" +                 // Unpack the tangent-space normal map from [0,1] to [-1,1]
                        "  float bumpFade = clamp(length(vEast), 0.0, 1.0);" +                          // The tangent frame fades out at the poles where east is undefined
                        "  vec3 east = vEast - normal * dot(vEast, normal);" +                          // East made perpendicular to the geometry normal
                        "  east = length(east) > 0.0001 ? normalize(east) : vec3(1.0, 0.0, 0.0);" +    // Any direction at the poles, the fade hides it
                        "  vec3 north = cross(normal, east);" +                                         // North completes the tangent frame
                        "  vec3 bumped = normalize(east * normalMap.x + north * normalMap.y + normal * normalMap.z);" + // Rotate the map from the surface frame to world space
                        "  normal = normalize(mix(normal, bumped, bumpFade));" +                        // Apply the surface detail to the geometry normal
                        "  vec3 lightDir = normalize(-uLightDirection);" +                               // Normalize light direction
                        "  float NdotL = dot(normal, lightDir);" +                                      // Calculate dot product (can be negative for shadow)
                        "  float dayNightBlend = smoothstep(-0.3, 0.2, NdotL);" +                       // Smooth transition between day and night (shadow area uses night texture)
                        "  vec3 dayColor = earthColor.rgb;" +                                           // Day texture color
                        "  vec3 nightColor = earthNightColor.rgb * 2.5 * uNightLights;" +                              // Night texture color - boosted for visibility
                        "  vec3 baseColor = mix(nightColor, dayColor, dayNightBlend);" +                // Blend day/night textures based on light
                        "  float litNdotL = max(NdotL, 0.0);" +                                         // Clamped for lighting calculations
                        "  float nightFactor = 1.0 - dayNightBlend;" +                                 // How much we're in night (0 = day, 1 = night)
                        "  float ambient = mix(0.15, 0.4, nightFactor);" +                              // Higher ambient on night side for visibility
                        "  vec3 viewDir = normalize(-vPosition);" +                                     // View direction (simplified)
                        "  vec3 reflectDir = reflect(-lightDir, normal);" +                             // Reflection direction
                        "  float specular = pow(max(dot(viewDir, reflectDir), 0.0), 32.0);" +            // Specular highlight
                        "  float specularMask = specularSample.r;" +                                    // Use specular map to mask reflections
                        "  specular *= specularMask * dayNightBlend;" +                                 // Apply specular mask and only on day side
                        "  float cloudMask = cloudSample.r;" +                                          // Use red channel as intensity
                        "  float blendFactor = cloudMask * uCloudAlpha;" +                              // Compute blend factor with alpha
                        "  vec3 cloudColor = vec3(cloudMask);" +                                        // Convert to grayscale color
                        "  vec3 litColor = baseColor * (ambient + litNdotL * uLightColor);" +           // Apply ambient + diffuse lighting
                        "  litColor += specular * uLightColor * 0.5;" +
                        "  float rim = pow(1.0 - max(dot(normalize(vNormal), viewDir), 0.0), 3.0);" +
                        "  litColor += vec3(0.35, 0.62, 1.0) * rim * uAtmosphere * (0.15 + litNdotL);" +
                        "  if (uShadowOn > 0.5) {" +
                        "    vec3 rel = vPosition - uEarthCenter;" +
                        "    float zeta = dot(rel, uShadowDir) / uEarthRadius;" +                        // Height above the fundamental plane towards the Sun
                        "    vec3 fromPoint = rel - uShadowPoint;" +
                        "    vec3 perp = fromPoint - dot(fromPoint, uShadowDir) * uShadowDir;" +
                        "    float dist = length(perp) / uEarthRadius;" +                               // Distance to the shadow axis in Earth radii
                        "    float penumbra = uShadowParams.x - zeta * uShadowParams.z;" +
                        "    float umbra = max(abs(uShadowParams.y - zeta * uShadowParams.w), 0.012);" +
                        "    float darkening = 0.55 * pow(clamp(1.0 - dist / penumbra, 0.0, 1.0), 0.9) + 0.4 * (1.0 - smoothstep(umbra * 0.7, umbra * 1.3, dist));" +
                        "    litColor *= 1.0 - clamp(darkening, 0.0, 0.95) * step(0.0, zeta);" +
                        "  }" +                                 // Add specular highlights
                        "  vec3 finalColor = mix(litColor, cloudColor, clamp(blendFactor, 0.0, 1.0));" + // Blend with clouds
                        "  gl_FragColor = vec4(finalColor, earthColor.a);" +                            // Output final color
                        "}";

        // Vertex shader code for planets with lighting support
        String planetVertexShaderCode =
                "uniform mat4 uMVPMatrix;" +                                                            // Uniform matrix for model-view-projection transformation
                        "uniform mat4 uModelMatrix;" +                                                   // Model matrix for normal transformation
                        "attribute vec4 aPosition;" +                                                   // Attribute for vertex positions
                        "attribute vec2 aTexCoord;" +                                                   // Attribute for texture coordinates
                        "attribute vec3 aNormal;" +                                                     // Attribute for vertex normals
                        "varying vec2 vTexCoord;" +                                                     // Varying variable to pass texture coordinates to fragment shader
                        "varying vec3 vNormal;" +                                                       // Varying variable to pass normals to fragment shader
                        "varying vec3 vPosition;" +                                                     // Varying variable to pass position to fragment shader
                        "void main() {" +
                        "  gl_Position = uMVPMatrix * aPosition;" +                                     // Calculate final position based on MVP matrix
                        "  vTexCoord = aTexCoord;" +                                                    // Pass texture coordinates to the fragment shader
                        "  vNormal = normalize(mat3(uModelMatrix) * aNormal);" +                        // Transform and normalize normal vector
                        "  vPosition = vec3(uModelMatrix * aPosition);" +                               // Transform position to world space
                        "}";

        // Fragment shader code for planets with realistic lighting
        String planetFragmentShaderCode =
                "precision mediump float;" +                                                            // Set floating-point precision
                        "uniform sampler2D uPlanetTexture;" +
                        "uniform vec3 uTint;" +
                        "uniform vec3 uRimColor;" +
                        "uniform float uRimStrength;" +                                           // Uniform sampler for planet texture
                        "uniform vec3 uLightDirection;" +                                              // Uniform for light direction (from Sun)
                        "uniform vec3 uLightColor;" +                                                   // Uniform for light color
                        "varying vec2 vTexCoord;" +                                                     // Varying variable to receive texture coordinates from vertex shader
                        "varying vec3 vNormal;" +                                                       // Varying variable to receive normals from vertex shader
                        "varying vec3 vPosition;" +                                                     // Varying variable to receive position from vertex shader
                        "void main() {" +
                        "  vec4 planetColor = texture2D(uPlanetTexture, vTexCoord);" +                  // Sample planet texture
                        "  vec3 normal = normalize(vNormal);" +                                         // Normalize the interpolated normal
                        "  vec3 lightDir = normalize(-uLightDirection);" +                              // Normalize light direction (negate to point from Sun)
                        "  float NdotL = dot(normal, lightDir);" +                                      // Calculate dot product (can be negative for shadow)
                        "  float litNdotL = max(NdotL, 0.0);" +                                         // Clamped for lighting calculations (day side)
                        "  float ambient = 0.15;" +                                                     // Base ambient lighting for visibility in shadows
                        "  float dayNightBlend = smoothstep(-0.1, 0.1, NdotL);" +                      // Smooth transition at terminator
                        "  vec3 diffuse = planetColor.rgb * (ambient + litNdotL * uLightColor);" +     // Apply ambient + diffuse lighting
                        "  vec3 viewDir = normalize(-vPosition);" +                                     // View direction (simplified)
                        "  vec3 reflectDir = reflect(-lightDir, normal);" +                             // Reflection direction for specular
                        "  float specular = pow(max(dot(viewDir, reflectDir), 0.0), 16.0);" +          // Specular highlight (lower shininess than Earth)
                        "  specular *= dayNightBlend * 0.1;" +                                          // Subtle specular, only on day side
                        "  vec3 finalColor = diffuse * uTint + specular * uLightColor;" +
                        "  float rim = pow(1.0 - max(dot(normal, viewDir), 0.0), 3.0);" +
                        "  finalColor += uRimColor * rim * uRimStrength * (0.25 + litNdotL);" +                       // Combine diffuse and specular
                        "  gl_FragColor = vec4(finalColor, planetColor.a);" +                          // Output final color
                        "}";

        // Vertex shader code for the Sun: it passes the position on the sphere and the direction to the camera in the Sun's own frame
        String sunVertexShaderCode =
                "uniform mat4 uMVPMatrix;" +
                        "uniform vec3 uCameraLocal;" +                                                   // Camera position in the Sun's own frame, in sphere radii
                        "attribute vec4 aPosition;" +
                        "attribute vec2 aTexCoord;" +
                        "varying vec2 vTexCoord;" +
                        "varying vec3 vLocal;" +                                                         // Point on the unit sphere, it is also the surface normal
                        "varying vec3 vView;" +                                                          // Direction from the point to the camera
                        "void main() {" +
                        "  gl_Position = uMVPMatrix * aPosition;" +
                        "  vTexCoord = aTexCoord;" +
                        "  vLocal = aPosition.xyz;" +
                        "  vView = uCameraLocal - aPosition.xyz;" +
                        "}";

        // Fragment shader code for the animated Sun: drifting plasma, boiling granulation, flares, pulsing and limb darkening
        String sunFragmentShaderCode =
                "precision mediump float;" +                                                            // Set floating-point precision
                        "uniform sampler2D uSunTexture;" +                                              // Uniform sampler for sun texture
                        "uniform float uGlowIntensity;" +                                               // Slow pulse of the overall brightness
                        "uniform float uTime;" +                                                        // Animation time in seconds
                        "varying vec2 vTexCoord;" +
                        "varying vec3 vLocal;" +
                        "varying vec3 vView;" +
                        "float hash(vec3 p) {" +                                                         // Pseudo random value of a lattice point
                        "  p = fract(p * 0.3183099 + 0.1);" +
                        "  p *= 17.0;" +
                        "  return fract(p.x * p.y * p.z * (p.x + p.y + p.z));" +
                        "}" +
                        "float noise(vec3 x) {" +                                                        // Smooth value noise in 3D, so the surface has no seam or pole pinch
                        "  vec3 i = floor(x);" +
                        "  vec3 f = fract(x);" +
                        "  f = f * f * (3.0 - 2.0 * f);" +
                        "  return mix(mix(mix(hash(i), hash(i + vec3(1.0, 0.0, 0.0)), f.x)," +
                        "                 mix(hash(i + vec3(0.0, 1.0, 0.0)), hash(i + vec3(1.0, 1.0, 0.0)), f.x), f.y)," +
                        "             mix(mix(hash(i + vec3(0.0, 0.0, 1.0)), hash(i + vec3(1.0, 0.0, 1.0)), f.x)," +
                        "                 mix(hash(i + vec3(0.0, 1.0, 1.0)), hash(i + vec3(1.0, 1.0, 1.0)), f.x), f.y), f.z);" +
                        "}" +
                        "float fbm(vec3 p) {" +                                                          // Four octaves of noise
                        "  float v = 0.0;" +
                        "  float a = 0.5;" +
                        "  for (int i = 0; i < 4; i++) {" +
                        "    v += a * noise(p);" +
                        "    p = p * 2.03 + vec3(1.7, 9.2, 3.1);" +
                        "    a *= 0.5;" +
                        "  }" +
                        "  return v;" +
                        "}" +
                        "void main() {" +
                        "  vec3 n = normalize(vLocal);" +
                        "  float mu = clamp(dot(n, normalize(vView)), 0.0, 1.0);" +                      // 1 at the middle of the disc, 0 at the limb
                        "  float t = uTime;" +
                        "  vec3 flow = vec3(fbm(n * 5.0 + vec3(0.0, t * 0.02, 0.0))," +                   // Slow drift of the plasma bends the texture a little
                        "                   fbm(n * 5.0 + vec3(7.3, t * 0.02, 2.1)), 0.0);" +
                        "  vec3 base = texture2D(uSunTexture, vTexCoord + (flow.xy - 0.5) * 0.012).rgb;" +
                        "  float cells = smoothstep(0.30, 0.75, fbm(n * 38.0 + vec3(t * 0.06, -t * 0.045, t * 0.05)));" + // Granules rise, brighten and fade
                        "  float fine = noise(n * 90.0 + vec3(0.0, t * 0.12, t * 0.07));" +
                        "  vec3 color = base * (0.78 + 0.55 * cells + 0.12 * (fine - 0.5));" +
                        "  color *= 0.9 + 0.22 * fbm(n * 3.0 + vec3(t * 0.015, 0.0, -t * 0.012));" +    // Large hot and cool areas that slowly change
                        "  float flare = smoothstep(0.62, 0.80, fbm(n * 9.0 + vec3(t * 0.03, 0.0, t * 0.02)));" + // Bright active regions that flicker
                        "  color += vec3(1.0, 0.55, 0.2) * flare * (0.22 + 0.12 * sin(t * 0.9 + n.x * 7.0));" +
                        "  vec3 limb = vec3(1.0) - vec3(0.42, 0.60, 0.82) * (1.0 - mu);" +             // The edge is cooler and redder than the middle
                        "  color *= limb;" +
                        "  color *= 1.2 + (uGlowIntensity - 0.5) * 0.3;" +
                        "  gl_FragColor = vec4(color, 1.0);" +
                        "}";

        // Vertex shader code of the glow: one quad facing the camera, built from the vertex index
        String sunGlowVertexShaderCode =
                "#version 300 es\n" +
                        "uniform mat4 uViewProj;" +
                        "uniform vec3 uCenter;" +
                        "uniform vec3 uRight;" +                                                         // Half width of the quad as a vector in space
                        "uniform vec3 uUp;" +                                                            // Half height of the quad as a vector in space
                        "out vec2 vUv;" +
                        "void main() {" +
                        "  vec2 c = vec2(float(gl_VertexID & 1), float((gl_VertexID >> 1) & 1)) * 2.0 - 1.0;" +
                        "  vUv = c;" +
                        "  gl_Position = uViewProj * vec4(uCenter + uRight * c.x + uUp * c.y, 1.0);" +
                        "}";

        // Fragment shader code of the glow: a bright halo and a corona with faint moving streamers, fading to nothing at the quad edge
        String sunGlowFragmentShaderCode =
                "#version 300 es\n" +
                        "precision highp float;" +
                        "in vec2 vUv;" +
                        "uniform float uSunFraction;" +                                                  // Radius of the Sun disc as a fraction of the quad half size
                        "uniform float uTime;" +
                        "uniform float uStrength;" +
                        "out vec4 fragColor;" +
                        "void main() {" +
                        "  float r = length(vUv);" +
                        "  if (r >= 1.0) discard;" +
                        "  float rs = clamp(uSunFraction, 0.0005, 0.5);" +
                        "  float d = max(r - rs, 0.0) / (1.0 - rs);" +                                 // 0 at the edge of the Sun, 1 at the edge of the quad
                        "  float a = atan(vUv.y, vUv.x);" +
                        "  float streak = 1.0 + 0.10 * sin(a * 5.0 + uTime * 0.20) + 0.07 * sin(a * 9.0 - uTime * 0.13) + 0.05 * sin(a * 17.0 + uTime * 0.31);" +
                        "  float core = exp(-d * 14.0);" +
                        "  float mid = exp(-d * 4.5) * streak;" +
                        "  float outer = exp(-d * 1.6) * streak;" +
                        "  float g = (0.85 * core + 0.45 * mid + 0.18 * outer) * (1.0 - d) * (1.0 - d);" +
                        "  g *= 0.94 + 0.06 * sin(uTime * 0.8);" +
                        "  vec3 color = mix(vec3(1.0, 0.45, 0.12), vec3(1.0, 0.88, 0.62), clamp(core * 0.8 + mid * 0.3, 0.0, 1.0));" +
                        "  fragColor = vec4(color, clamp(g * uStrength, 0.0, 1.0));" +
                        "}";

        int vertexShader = loadShader(GLES32.GL_VERTEX_SHADER, vertexShaderCode);
        int earthVertexShader = loadShader(GLES32.GL_VERTEX_SHADER, earthVertexShaderCode);
        int planetVertexShader = loadShader(GLES32.GL_VERTEX_SHADER, planetVertexShaderCode);
        int sphereFragmentShader = loadShader(GLES32.GL_FRAGMENT_SHADER, sphereFragmentShaderCode);
        int earthFragmentShader = loadShader(GLES32.GL_FRAGMENT_SHADER, earthFragmentShaderCode);
        int planetFragmentShader = loadShader(GLES32.GL_FRAGMENT_SHADER, planetFragmentShaderCode);
        int sunFragmentShader = loadShader(GLES32.GL_FRAGMENT_SHADER, sunFragmentShaderCode);
        int sunVertexShader = loadShader(GLES32.GL_VERTEX_SHADER, sunVertexShaderCode);
        int sunGlowVertexShader = loadShader(GLES32.GL_VERTEX_SHADER, sunGlowVertexShaderCode);
        int sunGlowFragmentShader = loadShader(GLES32.GL_FRAGMENT_SHADER, sunGlowFragmentShaderCode);

        // Fragment shader code for rings with alpha transparency
        String ringFragmentShaderCode =
                "precision mediump float;" +
                        "uniform sampler2D uRingTexture;" +
                        "varying vec2 vTexCoord;" +
                        "void main() {" +
                        "  vec4 ringColor = texture2D(uRingTexture, vTexCoord);" +
                        "  if (ringColor.a < 0.01) {" +
                        "    discard;" +
                        "  }" +
                        "  gl_FragColor = ringColor;" +
                        "}";

        int ringFragmentShader = loadShader(GLES32.GL_FRAGMENT_SHADER, ringFragmentShaderCode);

        // Fragment shader code for a back-face atmosphere shell that glows between the planet limb and the shell edge
        String shellFragmentShaderCode =
                "precision mediump float;" +
                        "uniform vec3 uLightDirection;" +
                        "uniform vec3 uShellColor;" +
                        "uniform float uShellStrength;" +
                        "varying vec3 vNormal;" +
                        "varying vec3 vPosition;" +
                        "void main() {" +
                        "  vec3 normal = normalize(vNormal);" +
                        "  vec3 viewDir = normalize(-vPosition);" +
                        "  float edge = pow(smoothstep(0.0, 0.42, -dot(normal, viewDir)), 2.2);" + // Scattering strength from the edge of the shell towards the planet
                        "  float day = clamp(dot(normal, normalize(-uLightDirection)) + 0.35, 0.0, 1.0);" + // Only the sunlit side scatters
                        "  gl_FragColor = vec4(uShellColor * edge * day * uShellStrength, 1.0);" +
                        "}";
        int shellFragmentShader = loadShader(GLES32.GL_FRAGMENT_SHADER, shellFragmentShaderCode);

        // Link every program with the same fixed attribute locations so shared handles are valid on all devices
        programEarth = createProgram("earth", earthVertexShader, earthFragmentShader);
        programPlanet = createProgram("planet", planetVertexShader, planetFragmentShader);
        programSun = createProgram("sun", sunVertexShader, sunFragmentShader);
        programSunGlow = createProgram("sunGlow", sunGlowVertexShader, sunGlowFragmentShader);
        programBackground = createProgram("background", vertexShader, sphereFragmentShader);
        programRings = createProgram("rings", vertexShader, ringFragmentShader);
        programShell = createProgram("shell", earthVertexShader, shellFragmentShader);

        earthModelMatrixUniformHandler = GLES32.glGetUniformLocation(programEarth, "uModelMatrix");
        earthAtmosphereUniformHandler = GLES32.glGetUniformLocation(programEarth, "uAtmosphere");
        earthNightLightsUniformHandler = GLES32.glGetUniformLocation(programEarth, "uNightLights");
        earthShadowOnHandler = GLES32.glGetUniformLocation(programEarth, "uShadowOn");
        earthShadowPointHandler = GLES32.glGetUniformLocation(programEarth, "uShadowPoint");
        earthShadowDirHandler = GLES32.glGetUniformLocation(programEarth, "uShadowDir");
        earthShadowParamsHandler = GLES32.glGetUniformLocation(programEarth, "uShadowParams");
        earthCenterHandler = GLES32.glGetUniformLocation(programEarth, "uEarthCenter");
        earthRadiusHandler = GLES32.glGetUniformLocation(programEarth, "uEarthRadius");
        earthTextureUniformHandler = GLES32.glGetUniformLocation(programEarth, "uEarthTexture");
        earthNightTextureUniformHandler = GLES32.glGetUniformLocation(programEarth, "uEarthNightTexture");
        earthCloudTextureUniformHandler = GLES32.glGetUniformLocation(programEarth, "uCloudTexture");
        earthCloudRotationUniformHandler = GLES32.glGetUniformLocation(programEarth, "uCloudRotation");
        earthCloudAlphaUniformHandler = GLES32.glGetUniformLocation(programEarth, "uCloudAlpha");
        earthSpecularTextureUniformHandler = GLES32.glGetUniformLocation(programEarth, "uSpecularTexture");
        earthNormalTextureUniformHandler = GLES32.glGetUniformLocation(programEarth, "uNormalTexture");
        sunTextureUniformHandler = GLES32.glGetUniformLocation(programSun, "uSunTexture");
        sunGlowIntensityUniformHandler = GLES32.glGetUniformLocation(programSun, "uGlowIntensity");
        sunTimeUniformHandler = GLES32.glGetUniformLocation(programSun, "uTime");
        sunCameraUniformHandler = GLES32.glGetUniformLocation(programSun, "uCameraLocal");
        sunGlowViewProjHandler = GLES32.glGetUniformLocation(programSunGlow, "uViewProj");
        sunGlowCenterHandler = GLES32.glGetUniformLocation(programSunGlow, "uCenter");
        sunGlowRightHandler = GLES32.glGetUniformLocation(programSunGlow, "uRight");
        sunGlowUpHandler = GLES32.glGetUniformLocation(programSunGlow, "uUp");
        sunGlowFractionHandler = GLES32.glGetUniformLocation(programSunGlow, "uSunFraction");
        sunGlowTimeHandler = GLES32.glGetUniformLocation(programSunGlow, "uTime");
        sunGlowStrengthHandler = GLES32.glGetUniformLocation(programSunGlow, "uStrength");
        sunLightDirectionUniformHandler = GLES32.glGetUniformLocation(programEarth, "uLightDirection");
        sunLightColorUniformHandler = GLES32.glGetUniformLocation(programEarth, "uLightColor");
        backgroundTextureUniformHandler = GLES32.glGetUniformLocation(programBackground, "uEarthTexture");
        matrixHandler = GLES32.glGetUniformLocation(programEarth, "uMVPMatrix");
        matrixHandlerBackground = GLES32.glGetUniformLocation(programBackground, "uMVPMatrix");
        matrixHandlerSun = GLES32.glGetUniformLocation(programSun, "uMVPMatrix");
        matrixHandlerPlanet = GLES32.glGetUniformLocation(programPlanet, "uMVPMatrix");
        planetTextureUniformHandler = GLES32.glGetUniformLocation(programPlanet, "uPlanetTexture");
        planetLightDirectionUniformHandler = GLES32.glGetUniformLocation(programPlanet, "uLightDirection");
        planetLightColorUniformHandler = GLES32.glGetUniformLocation(programPlanet, "uLightColor");
        planetModelMatrixUniformHandler = GLES32.glGetUniformLocation(programPlanet, "uModelMatrix");
        planetTintUniformHandler = GLES32.glGetUniformLocation(programPlanet, "uTint");
        planetRimColorUniformHandler = GLES32.glGetUniformLocation(programPlanet, "uRimColor");
        planetRimStrengthUniformHandler = GLES32.glGetUniformLocation(programPlanet, "uRimStrength");
        shellMatrixHandler = GLES32.glGetUniformLocation(programShell, "uMVPMatrix");
        shellModelMatrixHandler = GLES32.glGetUniformLocation(programShell, "uModelMatrix");
        shellLightDirectionHandler = GLES32.glGetUniformLocation(programShell, "uLightDirection");
        shellColorHandler = GLES32.glGetUniformLocation(programShell, "uShellColor");
        shellStrengthHandler = GLES32.glGetUniformLocation(programShell, "uShellStrength");
        ringTextureUniformHandler = GLES32.glGetUniformLocation(programRings, "uRingTexture");
        ringMatrixHandler = GLES32.glGetUniformLocation(programRings, "uMVPMatrix");
    }

    // Create a program with fixed attribute locations and log any link failure
    private int createProgram(String name, int vertexShader, int fragmentShader) {
        int program = GLES32.glCreateProgram();
        GLES32.glAttachShader(program, vertexShader);
        GLES32.glAttachShader(program, fragmentShader);
        GLES32.glBindAttribLocation(program, ATTR_POSITION, "aPosition");
        GLES32.glBindAttribLocation(program, ATTR_TEXCOORD, "aTexCoord");
        GLES32.glBindAttribLocation(program, ATTR_NORMAL, "aNormal");
        GLES32.glLinkProgram(program);

        int[] status = new int[1];
        GLES32.glGetProgramiv(program, GLES32.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            Log.e(TAG, "Program '" + name + "' failed to link: " + GLES32.glGetProgramInfoLog(program));
        } else {
            Log.d(TAG, "Program '" + name + "' linked: aPosition=" + GLES32.glGetAttribLocation(program, "aPosition")
                    + " aTexCoord=" + GLES32.glGetAttribLocation(program, "aTexCoord")
                    + " aNormal=" + GLES32.glGetAttribLocation(program, "aNormal"));
        }
        return program;
    }

    // Load a shader of the specified type with the given code and log any compile failure
    @SuppressWarnings({"AssignmentToMethodParameter"})
    private int loadShader(int type, String shaderCode) {
        int shader = GLES32.glCreateShader(type);
        if (type == GLES32.GL_FRAGMENT_SHADER) {
            // Use highp where the GPU supports it so texture coordinates stay precise on large textures
            shaderCode = shaderCode.replace("precision mediump float;",
                    "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n");
        }
        GLES32.glShaderSource(shader, shaderCode);
        GLES32.glCompileShader(shader);

        int[] status = new int[1];
        GLES32.glGetShaderiv(shader, GLES32.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            Log.e(TAG, "Shader compile failed: " + GLES32.glGetShaderInfoLog(shader));
        }
        return shader;
    }

    // Generate sphere geometry with vertices, texture coordinates, and indices
    private void generateSphere() {
        int numVertices = (LATITUDE_BANDS + 1) * (LONGITUDE_BANDS + 1);
        int numIndices = 6 * LATITUDE_BANDS * LONGITUDE_BANDS;

        float[] vertices = new float[3 * numVertices];
        float[] texCords = new float[2 * numVertices];
        short[] indices = new short[numIndices];

        int vertexIndex = 0;
        int textureCoordinateIndex = 0;
        for (int lat = 0; lat <= LATITUDE_BANDS; lat++) {
            float theta = lat * (float) Math.PI / LATITUDE_BANDS;
            float sinTheta = (float) Math.sin(theta);
            float cosTheta = (float) Math.cos(theta);

            for (int lon = 0; lon <= LONGITUDE_BANDS; lon++) {
                float phi = lon * 2 * (float) Math.PI / LONGITUDE_BANDS;
                float sinPhi = (float) Math.sin(phi);
                float cosPhi = (float) Math.cos(phi);

                float x = cosPhi * sinTheta;
                float z = sinPhi * sinTheta;
                float u = 1.0f - (lon / (float) LONGITUDE_BANDS);
                float v = lat / (float) LATITUDE_BANDS;

                vertices[vertexIndex++] = x;
                vertices[vertexIndex++] = cosTheta;
                vertices[vertexIndex++] = z;

                texCords[textureCoordinateIndex++] = u;
                texCords[textureCoordinateIndex++] = v;
            }
        }

        int index = 0;
        for (int lat = 0; lat < LATITUDE_BANDS; lat++) {
            for (int lon = 0; lon < LONGITUDE_BANDS; lon++) {
                int first = (lat * (LONGITUDE_BANDS + 1)) + lon;
                int second = first + LONGITUDE_BANDS + 1;

                indices[index++] = (short) first;
                indices[index++] = (short) second;
                indices[index++] = (short) (first + 1);

                indices[index++] = (short) second;
                indices[index++] = (short) (second + 1);
                indices[index++] = (short) (first + 1);
            }
        }

        this.numIndices = numIndices;

        vertexBuffer = ByteBuffer.allocateDirect(vertices.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        vertexBuffer.put(vertices).position(0);

        texBuffer = ByteBuffer.allocateDirect(texCords.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        texBuffer.put(texCords).position(0);

        // Generate normals (for a sphere, normals are the same as vertex positions)
        float[] normals = new float[3 * numVertices];
        System.arraycopy(vertices, 0, normals, 0, vertices.length);
        normalBuffer = ByteBuffer.allocateDirect(normals.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        normalBuffer.put(normals).position(0);

        indexBuffer = ByteBuffer.allocateDirect(indices.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
        indexBuffer.put(indices).position(0);
    }

    // Get the displaced position of the lumpy sphere for a latitude angle and a longitude angle
    private static void lumpyPoint(float theta, float phi, float[] out) {
        float sinTheta = (float) Math.sin(theta);
        float radius = 1.0f
                + 0.14f * (float) Math.sin(3.0f * phi + 1.3f) * sinTheta
                + 0.10f * (float) Math.cos(2.0f * theta + 0.7f)
                + 0.08f * (float) Math.sin(5.0f * phi - 2.0f * theta) * sinTheta;
        // Stretched like a potato so it is clearly not a sphere
        out[0] = radius * sinTheta * (float) Math.cos(phi) * 1.25f;
        out[1] = radius * (float) Math.cos(theta) * 0.85f;
        out[2] = radius * sinTheta * (float) Math.sin(phi) * 0.95f;
    }

    // Generate a low-poly displaced sphere used for the small irregular moons Phobos and Deimos
    private void generateLumpySphere() {
        int latBands = 14;
        int lonBands = 20;
        int numVertices = (latBands + 1) * (lonBands + 1);
        float[] vertices = new float[3 * numVertices];
        float[] normals = new float[3 * numVertices];
        float[] texCords = new float[2 * numVertices];
        short[] indices = new short[6 * latBands * lonBands];
        float[] point = new float[3];
        float[] along = new float[3];
        float[] across = new float[3];
        float step = 0.01f;

        int vertexIndex = 0;
        int texIndex = 0;
        for (int lat = 0; lat <= latBands; lat++) {
            float theta = lat * (float) Math.PI / latBands;
            for (int lon = 0; lon <= lonBands; lon++) {
                float phi = lon * 2.0f * (float) Math.PI / lonBands;
                lumpyPoint(theta, phi, point);

                // The normal is the cross product of the two surface directions (poles use the position instead)
                float safeTheta = Math.clamp(theta, 0.05f, (float) Math.PI - 0.05f);
                lumpyPoint(safeTheta, phi + step, along);
                lumpyPoint(safeTheta + step, phi, across);
                lumpyPoint(safeTheta, phi, point);
                float ax = along[0] - point[0];
                float ay = along[1] - point[1];
                float az = along[2] - point[2];
                float bx = across[0] - point[0];
                float by = across[1] - point[1];
                float bz = across[2] - point[2];
                float nx = ay * bz - az * by;
                float ny = az * bx - ax * bz;
                float nz = ax * by - ay * bx;
                float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                lumpyPoint(theta, phi, point);
                // Point the normal away from the center
                if (nx * point[0] + ny * point[1] + nz * point[2] < 0.0f) {
                    length = -length;
                }

                vertices[vertexIndex] = point[0];
                vertices[vertexIndex + 1] = point[1];
                vertices[vertexIndex + 2] = point[2];
                normals[vertexIndex] = nx / length;
                normals[vertexIndex + 1] = ny / length;
                normals[vertexIndex + 2] = nz / length;
                vertexIndex += 3;
                texCords[texIndex++] = 1.0f - lon / (float) lonBands;
                texCords[texIndex++] = lat / (float) latBands;
            }
        }

        int index = 0;
        for (int lat = 0; lat < latBands; lat++) {
            for (int lon = 0; lon < lonBands; lon++) {
                int first = lat * (lonBands + 1) + lon;
                int second = first + lonBands + 1;
                indices[index++] = (short) first;
                indices[index++] = (short) second;
                indices[index++] = (short) (first + 1);
                indices[index++] = (short) second;
                indices[index++] = (short) (second + 1);
                indices[index++] = (short) (first + 1);
            }
        }
        lumpyNumIndices = index;

        lumpyVertexBuffer = ByteBuffer.allocateDirect(vertices.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        lumpyVertexBuffer.put(vertices).position(0);
        lumpyNormalBuffer = ByteBuffer.allocateDirect(normals.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        lumpyNormalBuffer.put(normals).position(0);
        lumpyTexBuffer = ByteBuffer.allocateDirect(texCords.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        lumpyTexBuffer.put(texCords).position(0);
        lumpyIndexBuffer = ByteBuffer.allocateDirect(indices.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
        lumpyIndexBuffer.put(indices).position(0);
    }

    // Generate ring geometry (flat disc)
    private void generateRings() {
        int segments = 120; // Number of radial segments
        int rings = 2; // Inner and outer ring

        int numVertices = (segments + 1) * rings;
        int numIndices = segments * (rings - 1) * 6;

        float[] vertices = new float[3 * numVertices];
        float[] textureCoordinates = new float[2 * numVertices];
        short[] indices = new short[numIndices];

        float innerRadius = 1.2f; // Slightly larger than planet
        float outerRadius = 2.0f; // Ring outer edge

        int vertexIndex = 0;
        int texIndex = 0;

        for (int ring = 0; ring < rings; ring++) {
            float radius = ring == 0 ? innerRadius : outerRadius;
            for (int seg = 0; seg <= segments; seg++) {
                float angle = seg * 2.0f * (float) Math.PI / segments;
                float x = (float) (radius * Math.cos(angle));
                float z = (float) (radius * Math.sin(angle));

                vertices[vertexIndex++] = x;
                vertices[vertexIndex++] = 0.0f;
                vertices[vertexIndex++] = z;

                // Texture coordinates
                float u = seg / (float) segments;
                float v = ring / (float) (rings - 1);
                textureCoordinates[texIndex++] = u;
                textureCoordinates[texIndex++] = v;
            }
        }

        int index = 0;
        for (int ring = 0; ring < rings - 1; ring++) {
            for (int first = 0; first < segments; first++) {
                int second = first + segments + 1;

                indices[index++] = (short) first;
                indices[index++] = (short) second;
                indices[index++] = (short) (first + 1);

                indices[index++] = (short) second;
                indices[index++] = (short) (second + 1);
                indices[index++] = (short) (first + 1);
            }
        }

        ringNumIndices = index;

        ringVertexBuffer = ByteBuffer.allocateDirect(vertices.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        ringVertexBuffer.put(vertices).position(0);

        ringTexBuffer = ByteBuffer.allocateDirect(textureCoordinates.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        ringTexBuffer.put(textureCoordinates).position(0);

        ringIndexBuffer = ByteBuffer.allocateDirect(indices.length * 2).order(ByteOrder.nativeOrder()).asShortBuffer();
        ringIndexBuffer.put(indices).position(0);
    }

    // Upload a client-side buffer to a new GPU buffer object and return its id
    private int uploadBuffer(int target, java.nio.Buffer data, int sizeInBytes) {
        int[] id = new int[1];
        GLES32.glGenBuffers(1, id, 0);
        GLES32.glBindBuffer(target, id[0]);
        data.position(0);
        GLES32.glBufferData(target, sizeInBytes, data, GLES32.GL_STATIC_DRAW);
        GLES32.glBindBuffer(target, 0);
        return id[0];
    }

    // Upload the sphere and ring geometry to GPU buffers once
    private void createBuffers() {
        vertexVbo = uploadBuffer(GLES32.GL_ARRAY_BUFFER, vertexBuffer, vertexBuffer.capacity() * 4);
        texVbo = uploadBuffer(GLES32.GL_ARRAY_BUFFER, texBuffer, texBuffer.capacity() * 4);
        normalVbo = uploadBuffer(GLES32.GL_ARRAY_BUFFER, normalBuffer, normalBuffer.capacity() * 4);
        indexIbo = uploadBuffer(GLES32.GL_ELEMENT_ARRAY_BUFFER, indexBuffer, indexBuffer.capacity() * 2);
        ringVertexVbo = uploadBuffer(GLES32.GL_ARRAY_BUFFER, ringVertexBuffer, ringVertexBuffer.capacity() * 4);
        ringTexVbo = uploadBuffer(GLES32.GL_ARRAY_BUFFER, ringTexBuffer, ringTexBuffer.capacity() * 4);
        ringIndexIbo = uploadBuffer(GLES32.GL_ELEMENT_ARRAY_BUFFER, ringIndexBuffer, ringIndexBuffer.capacity() * 2);
        lumpyVertexVbo = uploadBuffer(GLES32.GL_ARRAY_BUFFER, lumpyVertexBuffer, lumpyVertexBuffer.capacity() * 4);
        lumpyTexVbo = uploadBuffer(GLES32.GL_ARRAY_BUFFER, lumpyTexBuffer, lumpyTexBuffer.capacity() * 4);
        lumpyNormalVbo = uploadBuffer(GLES32.GL_ARRAY_BUFFER, lumpyNormalBuffer, lumpyNormalBuffer.capacity() * 4);
        lumpyIndexIbo = uploadBuffer(GLES32.GL_ELEMENT_ARRAY_BUFFER, lumpyIndexBuffer, lumpyIndexBuffer.capacity() * 2);
    }

    // Bind the sphere geometry and enable its attributes
    private void bindSphere(boolean withNormals) {
        GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, vertexVbo);
        GLES32.glVertexAttribPointer(ATTR_POSITION, 3, GLES32.GL_FLOAT, false, 0, 0);
        GLES32.glEnableVertexAttribArray(ATTR_POSITION);

        GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, texVbo);
        GLES32.glVertexAttribPointer(ATTR_TEXCOORD, 2, GLES32.GL_FLOAT, false, 0, 0);
        GLES32.glEnableVertexAttribArray(ATTR_TEXCOORD);

        if (withNormals) {
            GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, normalVbo);
            GLES32.glVertexAttribPointer(ATTR_NORMAL, 3, GLES32.GL_FLOAT, false, 0, 0);
            GLES32.glEnableVertexAttribArray(ATTR_NORMAL);
        }
        GLES32.glBindBuffer(GLES32.GL_ELEMENT_ARRAY_BUFFER, indexIbo);
    }

    // Draw the bound sphere, then disable its attributes and unbind the buffers
    private void drawSphereElements(boolean withNormals) {
        GLES32.glDrawElements(GLES32.GL_TRIANGLES, numIndices, GLES32.GL_UNSIGNED_SHORT, 0);
        GLES32.glDisableVertexAttribArray(ATTR_POSITION);
        GLES32.glDisableVertexAttribArray(ATTR_TEXCOORD);
        if (withNormals) {
            GLES32.glDisableVertexAttribArray(ATTR_NORMAL);
        }
        GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, 0);
        GLES32.glBindBuffer(GLES32.GL_ELEMENT_ARRAY_BUFFER, 0);
    }

    // Set the Moon's shadow drawn on Earth: the axis point and direction, the cone parameters, Earth's center and radius (render units), or null for no shadow
    public void setEarthShadow(float[] point, float[] direction, float[] params, float[] center, float radius) {
        shadowPoint = point;
        shadowDirection = direction;
        shadowParams = params;
        shadowCenter = center;
        shadowRadius = radius;
    }

    // Draw the Earth using the specified Earth and cloud textures and MVP matrix
    public void drawEarth(int earthTexture, int earthNightTexture, int cloudTexture, int specularTexture, int normalTexture, float cloudRotation, float cloudAlpha, float[] mvpMatrix, float[] modelMatrix, float[] lightDirection, float[] lightColor, float atmosphere, float nightLights) {
        GLES32.glUseProgram(programEarth);
        bindSphere(true);

        GLES32.glActiveTexture(GLES32.GL_TEXTURE0);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, earthTexture);
        GLES32.glUniform1i(earthTextureUniformHandler, 0);

        GLES32.glActiveTexture(GLES32.GL_TEXTURE1);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, cloudTexture);
        GLES32.glUniform1i(earthCloudTextureUniformHandler, 1);

        GLES32.glActiveTexture(GLES32.GL_TEXTURE2);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, earthNightTexture);
        GLES32.glUniform1i(earthNightTextureUniformHandler, 2);

        GLES32.glActiveTexture(GLES32.GL_TEXTURE3);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, specularTexture);
        GLES32.glUniform1i(earthSpecularTextureUniformHandler, 3);

        GLES32.glActiveTexture(GLES32.GL_TEXTURE4);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, normalTexture);
        GLES32.glUniform1i(earthNormalTextureUniformHandler, 4);

        GLES32.glUniform1f(earthCloudRotationUniformHandler, cloudRotation);
        GLES32.glUniform1f(earthCloudAlphaUniformHandler, cloudAlpha);
        GLES32.glUniform1f(earthAtmosphereUniformHandler, atmosphere);
        GLES32.glUniform1f(earthNightLightsUniformHandler, nightLights);
        GLES32.glUniform1f(earthShadowOnHandler, shadowPoint != null ? 1.0f : 0.0f);
        if (shadowPoint != null) {
            GLES32.glUniform3fv(earthShadowPointHandler, 1, shadowPoint, 0);
            GLES32.glUniform3fv(earthShadowDirHandler, 1, shadowDirection, 0);
            GLES32.glUniform4fv(earthShadowParamsHandler, 1, shadowParams, 0);
            GLES32.glUniform3fv(earthCenterHandler, 1, shadowCenter, 0);
            GLES32.glUniform1f(earthRadiusHandler, shadowRadius);
        }
        GLES32.glUniform3fv(sunLightDirectionUniformHandler, 1, lightDirection, 0);
        GLES32.glUniform3fv(sunLightColorUniformHandler, 1, lightColor, 0);
        GLES32.glUniformMatrix4fv(matrixHandler, 1, false, mvpMatrix, 0);
        GLES32.glUniformMatrix4fv(earthModelMatrixUniformHandler, 1, false, modelMatrix, 0);

        drawSphereElements(true);
    }

    // Draw a planet with realistic lighting using the specified planet texture, MVP matrix, model matrix, light direction, and light color
    public void drawPlanet(int planetTexture, float[] mvpMatrix, float[] modelMatrix, float[] lightDirection, float[] lightColor) {
        drawPlanet(planetTexture, mvpMatrix, modelMatrix, lightDirection, lightColor, WHITE, WHITE, 0.0f, false);
    }

    // Draw a planet or moon that is tinted and optionally has a rim glow, as a smooth sphere or as the lumpy sphere of small moons
    public void drawPlanet(int planetTexture, float[] mvpMatrix, float[] modelMatrix, float[] lightDirection, float[] lightColor,
                           float[] tint, float[] rimColor, float rimStrength, boolean lumpy) {
        GLES32.glUseProgram(programPlanet);
        if (lumpy) {
            bindLumpy();
        } else {
            bindSphere(true);
        }

        GLES32.glActiveTexture(GLES32.GL_TEXTURE0);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, planetTexture);
        GLES32.glUniform1i(planetTextureUniformHandler, 0);

        GLES32.glUniform3fv(planetLightDirectionUniformHandler, 1, lightDirection, 0);
        GLES32.glUniform3fv(planetLightColorUniformHandler, 1, lightColor, 0);
        GLES32.glUniform3fv(planetTintUniformHandler, 1, tint, 0);
        GLES32.glUniform3fv(planetRimColorUniformHandler, 1, rimColor, 0);
        GLES32.glUniform1f(planetRimStrengthUniformHandler, rimStrength);
        GLES32.glUniformMatrix4fv(matrixHandlerPlanet, 1, false, mvpMatrix, 0);
        GLES32.glUniformMatrix4fv(planetModelMatrixUniformHandler, 1, false, modelMatrix, 0);

        if (lumpy) {
            GLES32.glDrawElements(GLES32.GL_TRIANGLES, lumpyNumIndices, GLES32.GL_UNSIGNED_SHORT, 0);
            GLES32.glDisableVertexAttribArray(ATTR_POSITION);
            GLES32.glDisableVertexAttribArray(ATTR_TEXCOORD);
            GLES32.glDisableVertexAttribArray(ATTR_NORMAL);
            GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, 0);
            GLES32.glBindBuffer(GLES32.GL_ELEMENT_ARRAY_BUFFER, 0);
        } else {
            drawSphereElements(true);
        }
    }

    // Bind the lumpy sphere geometry and enable its attributes
    private void bindLumpy() {
        GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, lumpyVertexVbo);
        GLES32.glVertexAttribPointer(ATTR_POSITION, 3, GLES32.GL_FLOAT, false, 0, 0);
        GLES32.glEnableVertexAttribArray(ATTR_POSITION);

        GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, lumpyTexVbo);
        GLES32.glVertexAttribPointer(ATTR_TEXCOORD, 2, GLES32.GL_FLOAT, false, 0, 0);
        GLES32.glEnableVertexAttribArray(ATTR_TEXCOORD);

        GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, lumpyNormalVbo);
        GLES32.glVertexAttribPointer(ATTR_NORMAL, 3, GLES32.GL_FLOAT, false, 0, 0);
        GLES32.glEnableVertexAttribArray(ATTR_NORMAL);
        GLES32.glBindBuffer(GLES32.GL_ELEMENT_ARRAY_BUFFER, lumpyIndexIbo);
    }

    // Draw an additive atmosphere shell seen from the inside, so it glows between the planet limb and the shell edge
    public void drawShell(float[] mvpMatrix, float[] modelMatrix, float[] lightDirection, float[] color, float strength) {
        GLES32.glUseProgram(programShell);
        bindSphere(true);
        GLES32.glEnable(GLES32.GL_CULL_FACE);
        GLES32.glCullFace(GLES32.GL_BACK); // The sphere triangles are wound clockwise from outside, so this keeps only the far side of the shell
        GLES32.glBlendFunc(GLES32.GL_ONE, GLES32.GL_ONE); // Add the light on top of the scene
        GLES32.glDepthMask(false);

        GLES32.glUniform3fv(shellLightDirectionHandler, 1, lightDirection, 0);
        GLES32.glUniform3fv(shellColorHandler, 1, color, 0);
        GLES32.glUniform1f(shellStrengthHandler, strength);
        GLES32.glUniformMatrix4fv(shellMatrixHandler, 1, false, mvpMatrix, 0);
        GLES32.glUniformMatrix4fv(shellModelMatrixHandler, 1, false, modelMatrix, 0);
        drawSphereElements(true);

        GLES32.glDepthMask(true);
        GLES32.glBlendFunc(GLES32.GL_SRC_ALPHA, GLES32.GL_ONE_MINUS_SRC_ALPHA);
        GLES32.glDisable(GLES32.GL_CULL_FACE);
    }

    // Draw the background space texture as a large sphere with depth testing disabled
    public void drawBackground(int backgroundTexture, float[] mvpMatrix) {
        GLES32.glUseProgram(programBackground);
        GLES32.glDisable(GLES32.GL_DEPTH_TEST);
        bindSphere(false);

        GLES32.glActiveTexture(GLES32.GL_TEXTURE0);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, backgroundTexture);
        GLES32.glUniform1i(backgroundTextureUniformHandler, 0);

        GLES32.glUniformMatrix4fv(matrixHandlerBackground, 1, false, mvpMatrix, 0);

        drawSphereElements(false);
        GLES32.glEnable(GLES32.GL_DEPTH_TEST);
    }

    // Draw the animated Sun surface, cameraLocal is the camera position in the Sun's own frame and time is in seconds
    public void drawSun(int sunTexture, float[] mvpMatrix, float glowIntensity, float[] cameraLocal, float time) {
        GLES32.glUseProgram(programSun);
        bindSphere(false);

        GLES32.glActiveTexture(GLES32.GL_TEXTURE0);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, sunTexture);
        GLES32.glUniform1i(sunTextureUniformHandler, 0);

        GLES32.glUniform1f(sunGlowIntensityUniformHandler, glowIntensity);
        GLES32.glUniform1f(sunTimeUniformHandler, time);
        GLES32.glUniform3fv(sunCameraUniformHandler, 1, cameraLocal, 0);
        GLES32.glUniformMatrix4fv(matrixHandlerSun, 1, false, mvpMatrix, 0);

        drawSphereElements(false);
    }

    // Draw the glow around the Sun as a quad facing the camera, added on top of the scene without writing depth.
    // center is relative to the camera, right and up are the unit directions of the screen, halfSize and sunRadius are in render units
    public void drawSunGlow(float[] viewProjMatrix, float[] center, float[] right, float[] up, float halfSize, float sunRadius, float time, float strength) {
        GLES32.glUseProgram(programSunGlow);
        GLES32.glBlendFunc(GLES32.GL_SRC_ALPHA, GLES32.GL_ONE);
        GLES32.glDepthMask(false);

        GLES32.glUniformMatrix4fv(sunGlowViewProjHandler, 1, false, viewProjMatrix, 0);
        GLES32.glUniform3fv(sunGlowCenterHandler, 1, center, 0);
        GLES32.glUniform3f(sunGlowRightHandler, right[0] * halfSize, right[1] * halfSize, right[2] * halfSize);
        GLES32.glUniform3f(sunGlowUpHandler, up[0] * halfSize, up[1] * halfSize, up[2] * halfSize);
        GLES32.glUniform1f(sunGlowFractionHandler, sunRadius / halfSize);
        GLES32.glUniform1f(sunGlowTimeHandler, time);
        GLES32.glUniform1f(sunGlowStrengthHandler, strength);
        GLES32.glDrawArrays(GLES32.GL_TRIANGLE_STRIP, 0, 4);

        GLES32.glDepthMask(true);
        GLES32.glBlendFunc(GLES32.GL_SRC_ALPHA, GLES32.GL_ONE_MINUS_SRC_ALPHA);
    }

    // Draw rings using the specified ring texture, view-projection matrix, and model matrix
    public void drawRings(int ringTexture, float[] viewProjMatrix, float[] modelMatrix) {
        GLES32.glUseProgram(programRings);
        GLES32.glEnable(GLES32.GL_BLEND);
        GLES32.glBlendFunc(GLES32.GL_SRC_ALPHA, GLES32.GL_ONE_MINUS_SRC_ALPHA);
        GLES32.glDepthMask(false); // Don't write depth so the ring never hides anything drawn after it

        // Calculate ring MVP
        android.opengl.Matrix.multiplyMM(ringMvp, 0, viewProjMatrix, 0, modelMatrix, 0);

        GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, ringVertexVbo);
        GLES32.glVertexAttribPointer(ATTR_POSITION, 3, GLES32.GL_FLOAT, false, 0, 0);
        GLES32.glEnableVertexAttribArray(ATTR_POSITION);

        GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, ringTexVbo);
        GLES32.glVertexAttribPointer(ATTR_TEXCOORD, 2, GLES32.GL_FLOAT, false, 0, 0);
        GLES32.glEnableVertexAttribArray(ATTR_TEXCOORD);
        GLES32.glBindBuffer(GLES32.GL_ELEMENT_ARRAY_BUFFER, ringIndexIbo);

        GLES32.glActiveTexture(GLES32.GL_TEXTURE0);
        GLES32.glBindTexture(GLES32.GL_TEXTURE_2D, ringTexture);
        GLES32.glUniform1i(ringTextureUniformHandler, 0);

        GLES32.glUniformMatrix4fv(ringMatrixHandler, 1, false, ringMvp, 0);

        GLES32.glDrawElements(GLES32.GL_TRIANGLES, ringNumIndices, GLES32.GL_UNSIGNED_SHORT, 0);

        GLES32.glDisableVertexAttribArray(ATTR_POSITION);
        GLES32.glDisableVertexAttribArray(ATTR_TEXCOORD);
        GLES32.glBindBuffer(GLES32.GL_ARRAY_BUFFER, 0);
        GLES32.glBindBuffer(GLES32.GL_ELEMENT_ARRAY_BUFFER, 0);
        GLES32.glDepthMask(true);
    }

}
