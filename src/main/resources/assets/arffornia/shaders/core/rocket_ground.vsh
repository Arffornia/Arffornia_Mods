#version 150

in vec3 Position;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec3 GlowColor;
uniform float Night;
uniform vec4 Lights[6];

out vec3 light;

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    // A little in front of the face it lies on.
    view.xyz *= 0.9985;
    gl_Position = ProjMat * view;
    float flame = 0.0;
    for (int i = 0; i < 6; i++) {
        if (Lights[i].w > 0.0) {
            vec3 ray = Lights[i].xyz - Position;
            float far = dot(ray, ray);
            flame += Lights[i].w * max(0.0, ray.y) / sqrt(far + 0.01) / (1.0 + far / 220.0);
        }
    }
    light = GlowColor * Night * (1.0 - smoothstep(12.0, 35.0, length(Position.xz))) * flame / (0.35 + flame);
}
