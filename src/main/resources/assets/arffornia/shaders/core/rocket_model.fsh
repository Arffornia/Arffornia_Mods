#version 150

uniform sampler2D Sampler0;
uniform float HazeStart;
uniform float HazeEnd;
uniform float HazeMost;
uniform vec4 FogColor;
uniform float Ghost;
uniform vec3 GhostTint;

in vec2 texCoord;
in vec3 light;
in float viewDistance;

out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord);
    if (color.a < 0.4) {
        discard;
    }
    if (Ghost > 0.0) {
        ivec2 dot = ivec2(gl_FragCoord.xy) / 2;
        if (((dot.x + dot.y) & 1) == 0) {
            discard;
        }
        fragColor = vec4(mix(color.rgb, GhostTint, 0.5), 1.0);
        return;
    }
    fragColor = vec4(mix(color.rgb * light, FogColor.rgb, HazeMost * smoothstep(HazeStart, HazeEnd, viewDistance)), 1.0);
}
