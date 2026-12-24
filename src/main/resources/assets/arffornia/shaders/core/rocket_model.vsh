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

out vec2 texCoord;
out vec3 light;
out float viewDistance;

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
    for (int i = 0; i < 6; i++) {
        if (Lights[i].w > 0.0) {
            vec3 ray = Lights[i].xyz - place;
            float far = dot(ray, ray);
            light += GlowColor * Lights[i].w * max(0.0, 0.25 + 0.75 * dot(normal, ray / sqrt(far + 0.01))) / (1.0 + far / 34.0);
        }
    }
}
