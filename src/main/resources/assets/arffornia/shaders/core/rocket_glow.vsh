#version 150

// Halos (type 2) and flames (sheath 0, core 1), all in one additive draw.
in vec3 Position;
in ivec2 UV1;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float Clock;
uniform vec4 Flames[15];
uniform vec4 Halos[48];

out vec3 color;
out vec2 across;
flat out int type;
out float along;
out float around;
out float edge;
flat out float size;
flat out float power;

void main() {
    int i = UV1.x;
    type = UV1.y;
    color = vec3(1.0);
    across = vec2(0.0);
    along = around = edge = size = power = 0.0;
    gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    if (type == 2) {
        vec4 halo = Halos[i * 2];
        if (halo.w > 0.0) {
            vec4 view = ModelViewMat * vec4(halo.xyz, 1.0);
            view.xy += Position.xy * halo.w * 0.5;
            // Drawn a little in front of the lamp it belongs to.
            view.xyz *= 1.0 - min(0.5, 0.6 / length(view.xyz));
            gl_Position = ProjMat * view;
            color = Halos[i * 2 + 1].rgb;
            across = Position.xy;
        }
        return;
    }
    vec4 from = Flames[i * 3];
    vec4 axis = Flames[i * 3 + 1];
    float radius = Flames[i * 3 + 2].x;
    float wide = Flames[i * 3 + 2].y;
    if (axis.w <= 0.01) {
        return;
    }
    bool core = type == 1;
    float len = max(0.6, from.w * (core ? 0.72 : 1.0));
    float v = Position.y;
    float wobble = 1.0 + 0.07 * sin(v * 26.0 - Clock * 38.0) + 0.05 * sin(v * 11.0 - Clock * 61.0);
    float shape = core ? (0.78 - 0.5 * v + 0.16 * cos(v * len * 1.9)) * (1.0 - v * 0.35) * 0.8
            : (1.0 + (0.55 + wide * 2.2) * smoothstep(0.0, 0.5, v) - 0.55 * smoothstep(0.4, 1.0, v)) * 1.15;
    vec3 side = normalize(cross(axis.xyz, vec3(0.0, 0.0, 1.0)));
    vec3 other = cross(axis.xyz, side);
    vec3 out1 = side * Position.x + other * Position.z;
    vec4 view = ModelViewMat * vec4(from.xyz + axis.xyz * v * len + out1 * radius * shape * wobble, 1.0);
    gl_Position = ProjMat * view;
    edge = abs(dot(normalize(mat3(ModelViewMat) * out1), normalize(-view.xyz)));
    along = v;
    around = atan(Position.x, Position.z) * radius;
    size = len;
    power = min(1.0, axis.w * (core ? 1.15 : 0.95));
}
