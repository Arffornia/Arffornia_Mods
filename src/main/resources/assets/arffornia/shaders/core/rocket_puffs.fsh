#version 150

uniform float HazeStart;
uniform float HazeEnd;
uniform float HazeMost;
uniform vec4 FogColor;

in vec3 tint;
in vec2 face;
in float solid;
flat in float seed;
in float viewDistance;
in float haze;

out vec4 fragColor;

float h(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

void main() {
    vec2 texel = floor(face * 6.0);
    // Old puffs lose texels instead of fading: nothing to sort, nothing to blend.
    if (h(texel + seed) > solid) {
        discard;
    }
    vec3 color = min(tint, vec3(1.0)) * (0.94 + 0.1 * h(texel + 7.0 + seed));
    fragColor = vec4(mix(color, FogColor.rgb, haze * HazeMost * smoothstep(HazeStart, HazeEnd, viewDistance)), 1.0);
}
