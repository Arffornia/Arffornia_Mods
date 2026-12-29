#version 150

// A puff is four vectors drawn once from a seed; everything it does afterwards is a function of its age.
in vec3 Position;
in vec3 Normal;
in vec4 Birth;
in vec4 Speed;
in vec4 Size;
in vec4 Misc;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 GlowColor;
uniform float Seconds;
uniform float Loop;
uniform float Vent;
uniform float Teal;
uniform vec3 Sun;
uniform vec3 Ambient;
uniform vec3 SunDirection;
uniform vec4 Lights[6];
uniform float FlameReach;
uniform float FlameSoftness;
uniform vec3 SiteLight;
uniform vec2 SmokeRise;

out vec3 tint;
out vec2 face;
out float solid;
flat out float seed;
out float viewDistance;
out float haze;

float h(float n) {
    return fract(sin(n * 91.345) * 47453.5453);
}

vec2 turn(vec2 v, float c, float s) {
    return vec2(c * v.x - s * v.y, s * v.x + c * v.y);
}

void main() {
    tint = vec3(0.0);
    face = vec2(0.0);
    solid = 1.0;
    seed = 0.0;
    viewDistance = 0.0;
    haze = 1.0;
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    float age = Seconds - Birth.w;
    if (Loop > 0.0) {
        age = mod(age, Loop);
    }
    float u = age / Speed.w;
    float r = Misc.x;
    if (age < 0.0 || u >= 1.0 || (Loop > 0.0 && fract(r * 7.31) > Vent)) {
        return;
    }
    int kind = int(Misc.y + 0.5);
    bool soft = kind < 2 || kind > 5;
    vec3 p = Birth.xyz + Speed.xyz * (1.0 - exp(-Size.z * age)) / Size.z;
    p.y -= 0.5 * Size.w * age * age / (1.0 + age * abs(Size.w) * 0.06);
    float size = mix(Size.x, Size.y, sqrt(u)) * (0.7 + 0.6 * h(r + 3.0));
    if (soft) {
        size *= 1.0 - pow(smoothstep(0.45, 1.0, u), 1.6);
    } else if (kind == 3) {
        size *= 1.0 - smoothstep(0.8, 1.0, u);
    } else if (kind > 3) {
        size *= 1.0 - u * 0.5;
    }
    float ground = Misc.z + size * (0.28 + 0.4 * h(r + 9.0));
    float hit = 1.0 - smoothstep(ground, ground + 2.5, p.y);
    if (Misc.w > 0.0) {
        p.xz += normalize(Speed.xz + vec2(h(r) - 0.5, h(r + 1.0) - 0.5) * 9.0 + 0.0001) * Misc.w * age * hit * 1.1;
    }
    p.y = max(p.y, ground);
    if (kind == 6) {
        p.x += 0.22 * age + sin(age * 0.25 + Birth.y * 0.05) * 0.5 * u;
        p.z += 0.09 * age;
    }
    vec3 q = Position;
    vec3 n = Normal;
    if (kind == 3) {
        float angle = (h(r + 5.0) - 0.5) * age * 9.0;
        float c = cos(angle);
        float s = sin(angle);
        q.y *= 0.28;
        q.yz = turn(q.yz, c, s);
        n.yz = turn(n.yz, c, s);
        q.xz = turn(q.xz, c, s);
        n.xz = turn(n.xz, c, s);
    } else if (kind == 2) {
        q.y *= 2.6;
    }
    vec4 view = ModelViewMat * vec4(p + q * size, 1.0);
    viewDistance = -view.z;
    // A cube against the lens would fill the picture and cost the most of all. Judged from its middle, so that it goes whole.
    if (-(ModelViewMat * vec4(p, 1.0)).z < size * 2.0 + 0.5) {
        return;
    }
    gl_Position = ProjMat * view;

    vec3 base = vec3(0.93, 0.915, 0.89);
    if (kind == 0) {
        base = mix(vec3(0.95, 0.93, 0.9), vec3(0.66, 0.645, 0.63), smoothstep(0.0, 0.8, u));
    } else if (kind == 1) {
        base = vec3(0.95, 0.975, 1.0);
    } else if (kind == 2) {
        base = vec3(0.62, 0.84, 0.95);
    } else if (kind == 3) {
        base = vec3(0.9, 0.97, 1.0);
    } else if (kind == 6) {
        base = mix(vec3(0.97, 0.95, 0.92), vec3(0.8, 0.79, 0.79), u);
    } else if (kind == 7) {
        base = vec3(0.72, 0.67, 0.58);
    }
    base *= 0.86 + 0.1 * h(r + 2.0) + 0.07 * sin(p.x * 0.55 + p.y * 0.8) * sin(p.z * 0.6 - p.y * 0.5);
    // Neighbouring cubes lean the same way, so the cloud reads as rolls and not as a heap of boxes.
    vec3 b = p * 0.42 + r * 0.8;
    n = normalize(n + 1.1 * vec3(sin(b.y * 1.3 + b.z), 0.15 + 0.6 * sin(b.x + b.z * 1.2), sin(b.x * 1.1 - b.y)));
    vec3 light = Ambient * mix(0.36, 0.78, clamp(n.y * 0.5 + 0.5, 0.0, 1.0)) + Sun * (0.6 * max(0.0, dot(n, SunDirection)) + 0.14);
    float flame = 0.0;
    for (int i = 0; i < 6; i++) {
        if (Lights[i].w > 0.0) {
            vec3 ray = Lights[i].xyz - p;
            float far = dot(ray, ray);
            flame += Lights[i].w * (0.66 + 0.34 * dot(n, ray / sqrt(far + 0.01))) / (1.0 + far / FlameReach);
        }
    }
    light += GlowColor * flame / (1.0 + FlameSoftness * flame);
    vec3 site = p - vec3(0.0, 16.0, 0.0);
    light += SiteLight * (0.7 - 0.3 * n.y) / (1.0 + dot(site, site) / 400.0);
    tint = base * light;
    if (kind == 4) {
        tint = u < 0.3 ? mix(vec3(1.7, 1.5, 1.05), vec3(1.6, 0.82, 0.2), u / 0.3) : mix(vec3(1.6, 0.82, 0.2), vec3(0.5, 0.13, 0.05), (u - 0.3) / 0.7);
        tint = mix(tint, vec3(tint.b * 1.1 + 0.12, tint.r * 0.92, tint.r * 0.84), Teal);
        haze = 0.0;
    } else if (kind == 5) {
        tint = mix(vec3(1.8, 1.35, 0.7), vec3(1.2, 0.35, 0.08), u);
        haze = 0.0;
    }
    solid = soft ? 1.0 - 0.38 * smoothstep(0.55, 1.0, u) : 1.0;
    solid *= smoothstep(SmokeRise.x, SmokeRise.y, p.y);
    seed = floor(r * 100.0) + floor(Normal.x * 3.0) + floor(Normal.y * 5.0);
    face = abs(Normal.x) > 0.5 ? Position.yz + 0.5 : abs(Normal.y) > 0.5 ? Position.xz + 0.5 : Position.xy + 0.5;
}
