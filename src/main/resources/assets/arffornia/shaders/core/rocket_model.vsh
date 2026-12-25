#version 150

#moj_import <light.glsl>

// One draw for every part: each vertex names its bone (three rows of a matrix) and its lamp class.
in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler2;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform vec3 GlowColor;
uniform vec4 Bones[384];
uniform float Lamps[40];
uniform vec4 Lights[6];
uniform float FlameReach;
uniform float FlameSoftness;
uniform float FloodCount;
uniform vec3 FloodColor;
uniform vec3 TeamColor;
uniform vec3 InkColor;
// Two each: where it stands and its power, which way it shines and how far.
uniform vec4 Floods[24];

// The deck the rocket stands on, in blocks: it keeps the floodlights of the ground off whatever is right above it.
const vec3 DECK = vec3(8.6, 21.5, 5.6);

out vec2 texCoord;
out vec3 light;
out float viewDistance;

float deckShadow(vec3 lamp, vec3 place) {
    if (lamp.y >= DECK.y - 1.0 || place.y <= DECK.y) {
        return 1.0;
    }
    vec2 through = abs(mix(lamp.xz, place.xz, (DECK.y - lamp.y) / (place.y - lamp.y)));
    return max(smoothstep(DECK.x - 1.0, DECK.x + 1.0, through.x), smoothstep(DECK.z - 1.0, DECK.z + 1.0, through.y));
}

void main() {
    int bone = UV1.x * 3;
    vec4 at = vec4(Position, 1.0);
    vec3 place = vec3(dot(Bones[bone], at), dot(Bones[bone + 1], at), dot(Bones[bone + 2], at));
    vec4 view = ModelViewMat * vec4(place, 1.0);
    gl_Position = ProjMat * view;
    viewDistance = length(view.xyz);
    texCoord = UV0;
    if (UV1.y > 0) {
        float lamp = Lamps[UV1.y];
        light = vec3(lamp);
        if (lamp <= 0.0) {
            gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        }
        return;
    }
    vec3 normal = normalize(vec3(dot(Bones[bone].xyz, Normal), dot(Bones[bone + 1].xyz, Normal), dot(Bones[bone + 2].xyz, Normal)) + vec3(0.0, 1e-5, 0.0));
    light = minecraft_mix_light(Light0_Direction, Light1_Direction, normal, vec4(1.0)).rgb * minecraft_sample_lightmap(Sampler2, UV2).rgb;
    float flame = 0.0;
    for (int i = 0; i < 6; i++) {
        if (Lights[i].w > 0.0) {
            vec3 ray = Lights[i].xyz - place;
            float far = dot(ray, ray);
            flame += Lights[i].w * max(0.0, 0.25 + 0.75 * dot(normal, ray / sqrt(far + 0.01))) / (1.0 + far / FlameReach);
        }
    }
    // At night a flame lights far; close to it the colours must not burn out.
    light += GlowColor * flame / (1.0 + FlameSoftness * flame);
    int floods = int(FloodCount);
    float flood = 0.0;
    for (int i = 0; i < floods; i++) {
        vec4 lamp = Floods[i * 2];
        vec4 beam = Floods[i * 2 + 1];
        vec3 ray = lamp.xyz - place;
        float far = dot(ray, ray);
        ray /= sqrt(far + 0.01);
        flood += lamp.w * max(0.0, 0.16 + 0.84 * dot(normal, ray)) * smoothstep(0.0, 0.7, -dot(ray, beam.xyz)) * deckShadow(lamp.xyz, place) / (1.0 + far / (beam.w * beam.w));
    }
    // Several lamps on one face must not wash its texture out.
    light += FloodColor * flood / (1.0 + 0.8 * flood);
    // White is the texture as it is, red a face of the team's colour, green one of its ink.
    if (Color.b < 0.5) {
        light *= Color.r > 0.5 ? TeamColor : InkColor;
    }
}
