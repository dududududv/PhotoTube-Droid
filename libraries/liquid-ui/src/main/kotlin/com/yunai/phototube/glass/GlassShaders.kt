package com.yunai.phototube.glass

internal const val CRYSTAL_SDF_FUNCTIONS = """
float radiusAt(float2 c, float4 radii) {
    if (c.x >= 0.0) {
        return (c.y <= 0.0) ? radii.y : radii.z;
    } else {
        return (c.y <= 0.0) ? radii.x : radii.w;
    }
}

float sdRoundedRect(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    float outside = length(max(q, 0.0)) - radius;
    float inside = min(max(q.x, q.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - float2(radius));
    if (q.x >= 0.0 || q.y >= 0.0) {
        float2 m = max(q, 0.0);
        float len = max(length(m), 0.0001);
        return sign(p) * (m / len);
    } else {
        float gx = step(q.y, q.x);
        return sign(p) * float2(gx, 1.0 - gx);
    }
}
"""

/** Single-pass spherical dome refraction + spectral prism dispersion + vibrancy/contrast. */
internal const val CRYSTAL_LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthStrength;
uniform float dispersion;
uniform float saturation;
uniform float contrast;
uniform float lightAngle;

$CRYSTAL_SDF_FUNCTIONS

float domeProfile(float x) {
    float c = clamp(x, 0.0, 1.0);
    return 1.0 - sqrt(max(1.0 - c * c, 0.0));
}

half4 applyColorTuning(half4 col) {
    float luma = dot(col.rgb, half3(0.2126, 0.7152, 0.0722));
    half3 sat = mix(half3(luma), col.rgb, saturation);
    half3 tuned = (sat - 0.5) * contrast + 0.5;
    return half4(clamp(tuned, 0.0, 1.0), col.a);
}

half4 main(float2 coord) {
    float2 local = coord + offset;
    float2 halfSize = size * 0.5;
    float2 centered = local - halfSize;
    float radius = radiusAt(centered, cornerRadii);
    float sd = sdRoundedRect(centered, halfSize, radius);

    if (refractionHeight <= 0.001 || refractionAmount <= 0.001 || -sd >= refractionHeight) {
        return applyColorTuning(content.eval(coord));
    }

    float clampedSd = min(sd, 0.0);
    float edgeT = clamp(1.0 - (-clampedSd / refractionHeight), 0.0, 1.0);
    float bend = domeProfile(edgeT) * refractionAmount;

    float gradRadius = min(radius * 1.45, min(halfSize.x, halfSize.y));
    float2 radialDir = centered / max(length(centered), 0.0001);
    float2 grad = normalize(gradSdRoundedRect(centered, halfSize, gradRadius) + depthStrength * radialDir);

    float2 minBound = float2(0.5);
    float2 maxBound = size - 2.0 * offset - float2(0.5);
    float2 baseUv = clamp(coord - bend * grad, minBound, maxBound);

    half4 sampled;
    float2 lightDir = float2(cos(lightAngle), sin(lightAngle));
    float oblique = (centered.x * centered.y) / max(halfSize.x * halfSize.y, 1.0);
    float lightMask = 0.55 + 0.45 * abs(dot(grad, lightDir));
    float prismBand = dispersion * pow(edgeT, 0.72) * lightMask * (0.45 + 0.55 * abs(oblique));

    if (prismBand > 0.004) {
        float2 shift = bend * grad * prismBand * 0.68;
        half4 cR = content.eval(clamp(baseUv + shift, minBound, maxBound));
        half4 cG = content.eval(baseUv);
        half4 cB = content.eval(clamp(baseUv - shift, minBound, maxBound));
        sampled = half4(
            cR.r * 0.84 + cG.r * 0.16,
            cR.g * 0.15 + cG.g * 0.70 + cB.g * 0.15,
            cG.b * 0.16 + cB.b * 0.84,
            (cR.a + cG.a + cB.a) / 3.0
        );
    } else {
        sampled = content.eval(baseUv);
    }

    return applyColorTuning(sampled);
}
"""

/** Dual-frequency specular bevel shader supporting both OLED dark and bright light surfaces. */
internal const val SPECULAR_BEVEL_SHADER = """
uniform float2 size;
uniform float4 cornerRadii;
uniform float angle;
uniform float keyBoost;
uniform float isDark;

$CRYSTAL_SDF_FUNCTIONS

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centered = coord - halfSize;
    float radius = radiusAt(centered, cornerRadii);
    float gradRadius = min(radius * 1.45, min(halfSize.x, halfSize.y));
    float2 grad = gradSdRoundedRect(centered, halfSize, gradRadius);
    float2 lightDir = float2(-cos(angle), -sin(angle));

    float d = dot(grad, lightDir);
    float keySpec = pow(max(d, 0.0), 1.65) * 0.74 * keyBoost;
    float bounceSpec = pow(max(-d, 0.0), 1.85) * 0.48 * keyBoost;
    float specular = clamp(keySpec + bounceSpec + 0.16, 0.0, 1.0);

    if (isDark > 0.5) {
        half3 tint = mix(half3(0.95, 0.97, 1.0), half3(1.0, 0.97, 0.92), clamp(keySpec, 0.0, 1.0));
        return half4(tint * specular, specular);
    } else {
        float darkAnchor = pow(max(-d, 0.0), 1.6) * 0.20;
        half3 whiteRim = half3(1.0, 0.996, 0.99) * specular;
        half3 darkRim = half3(0.11, 0.14, 0.20) * darkAnchor;
        float outAlpha = clamp(specular * 0.86 + darkAnchor, 0.0, 1.0);
        half3 outRgb = mix(darkRim, whiteRim, clamp(specular / max(outAlpha, 0.001), 0.0, 1.0));
        return half4(outRgb, outAlpha);
    }
}
"""

/** Interactive finger caustic sheen shader for dark and light crystal controls. */
internal const val CAUSTIC_SHEEN_SHADER = """
uniform float2 size;
uniform float2 position;
uniform float progress;
uniform float isDark;

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 delta = coord - position;
    float radius = max(min(size.x, size.y) * 1.45, 42.0);
    float core = smoothstep(radius, 0.0, length(delta));
    float2 outside = max(abs(position - halfSize) - halfSize, float2(0.0));
    float outFade = 1.0 / (1.0 + (length(outside) / max(min(size.x, size.y) * 0.9, 24.0)));
    float sheen = core * core * progress * outFade;
    if (isDark > 0.5) {
        half3 col = mix(half3(0.92, 0.95, 1.0), half3(1.0, 0.92, 0.82), core * 0.45);
        return half4(col * (0.22 * sheen), 0.22 * sheen);
    } else {
        half3 col = half3(1.0, 0.985, 0.96);
        return half4(col * (0.26 * sheen), 0.26 * sheen);
    }
}
"""

/** Active tab droplet lens: distortion-free 1.08x center zoom + dispersive outer rim. */
internal const val DROPLET_MAGNIFIER_SHADER = """
uniform shader content;
uniform float2 size;
uniform float2 offset;
uniform float progress;
uniform float rimWidth;
uniform float rimRefraction;
uniform float dispersion;

$CRYSTAL_SDF_FUNCTIONS

half4 main(float2 coord) {
    if (progress <= 0.01) return content.eval(coord);
    float2 local = coord + offset;
    float2 halfSize = size * 0.5;
    float2 centered = local - halfSize;
    float radius = min(halfSize.x, halfSize.y);
    float sd = sdRoundedRect(centered, halfSize, radius);

    float zoom = 1.0 + 0.08 * progress;
    float2 sampleCoord = (halfSize + centered / zoom) - offset;
    float2 minBound = float2(0.5);
    float2 maxBound = size - 2.0 * offset - float2(0.5);

    if (-sd < rimWidth && rimWidth > 0.001) {
        float edgeT = clamp(1.0 - (-min(sd, 0.0) / rimWidth), 0.0, 1.0);
        float bend = (1.0 - sqrt(max(1.0 - edgeT * edgeT, 0.0))) * rimRefraction * progress;
        float2 grad = gradSdRoundedRect(centered, halfSize, radius);
        float2 uv = clamp(sampleCoord - bend * grad, minBound, maxBound);
        float disp = dispersion * pow(edgeT, 0.78) * progress;
        if (disp > 0.006) {
            float2 sh = bend * grad * disp;
            half4 cR = content.eval(clamp(uv + sh, minBound, maxBound));
            half4 cG = content.eval(uv);
            half4 cB = content.eval(clamp(uv - sh, minBound, maxBound));
            return half4(cR.r, cG.g, cB.b, cG.a);
        }
        return content.eval(uv);
    }
    return content.eval(clamp(sampleCoord, minBound, maxBound));
}
"""
