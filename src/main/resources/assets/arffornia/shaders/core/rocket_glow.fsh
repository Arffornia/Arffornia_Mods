#version 150

uniform float Clock;
uniform float Teal;

in vec3 color;
in vec2 across;
flat in int type;
in float along;
in float around;
in float edge;
flat in float size;
flat in float power;

out vec4 fragColor;

float h(vec2 p) {
    return fract(sin(dot(p, vec2(12.98, 78.23))) * 43758.5453);
}

void main() {
    if (type == 2) {
        fragColor = vec4(color * pow(max(0.0, 1.0 - length(across)), 2.6), 1.0);
        return;
    }
    float noise = h(vec2(floor(around * 8.0 + 40.0), floor((along * size * 4.0 + Clock * 46.0) / 3.0)));
    float v = floor(along * size * 8.0) / (size * 8.0);
    vec3 flame;
    float alpha;
    if (type == 1) {
        float diamond = pow(0.5 + 0.5 * cos(v * size * 1.9), 5.0) * (1.0 - v);
        flame = mix(vec3(0.62, 1.0, 0.95), vec3(1.0, 0.86, 0.55), smoothstep(0.0, 0.55, v));
        flame = mix(flame, mix(vec3(0.9, 1.0, 0.98), vec3(0.35, 1.0, 0.9), smoothstep(0.1, 0.7, v)), Teal) + vec3(1.0, 0.98, 0.9) * diamond * 1.5;
        alpha = (0.95 - smoothstep(0.45, 1.0, v + noise * 0.22)) * pow(edge, 1.2);
    } else {
        flame = mix(vec3(1.0, 0.66, 0.26), vec3(1.0, 0.3, 0.06), smoothstep(0.05, 0.8, v + noise * 0.15));
        flame = mix(flame, mix(vec3(0.35, 1.0, 0.9), vec3(0.02, 0.62, 0.68), smoothstep(0.05, 0.8, v + noise * 0.15)), Teal);
        alpha = 0.62 * (1.0 - smoothstep(0.25, 1.0, v + noise * 0.3)) * pow(edge, 1.7) * (0.75 + 0.25 * noise);
    }
    fragColor = vec4(flame * max(0.0, alpha) * power, 1.0);
}
