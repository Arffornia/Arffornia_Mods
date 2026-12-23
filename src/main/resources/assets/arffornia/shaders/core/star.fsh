#version 150

// The Arffornia star, ray traced into a small square texture (see StarRenderer). Output is premultiplied alpha.
uniform float StarTime;
uniform float StarPieces;
uniform float StarFlash;
uniform float StarTeams;
uniform float StarSize;

in vec2 texCoord0;
out vec4 fragColor;

const float FIELD = 3.55;
const float TOTAL = 60.0;
const vec3 RINGS = vec3(16.0, 20.0, 24.0);
const vec3 RADII = vec3(1.62, 2.16, 2.76);
const float TAU = 6.2831853;

float hash(vec3 p) {
    p = fract(p * vec3(.1031, .1030, .0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
            mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    return noise(p) * .53 + noise(p * 2.1 + 7.3) * .28 + noise(p * 4.3 + 3.1) * .19;
}

mat3 rotX(float a) { float s = sin(a), c = cos(a); return mat3(1, 0, 0, 0, c, s, 0, -s, c); }
mat3 rotY(float a) { float s = sin(a), c = cos(a); return mat3(c, 0, -s, 0, 1, 0, s, 0, c); }
mat3 rotZ(float a) { float s = sin(a), c = cos(a); return mat3(c, s, 0, -s, c, 0, 0, 0, 1); }

float built;
float starRadius;
mat3 frames[3];
vec3 counts;

float bayer(vec2 p) {
    ivec2 i = ivec2(p) & 3;
    int m = i.x ^ i.y;
    int v = ((m & 1) << 3) | ((i.y & 1) << 2) | ((m & 2) << 0) | ((i.y & 2) >> 1);
    return (float(v) + .5) / 16.0 - .5;
}

vec3 fire(float x) {
    vec3 c = mix(vec3(.18, .03, .05), vec3(.72, .17, .05), smoothstep(0.0, .28, x));
    c = mix(c, vec3(1.0, .40, .02), smoothstep(.24, .5, x));
    c = mix(c, vec3(1.0, .71, .24), smoothstep(.48, .74, x));
    return mix(c, vec3(1.0, .95, .78), smoothstep(.72, 1.0, x));
}

float box(vec3 p, vec3 b) {
    vec3 d = abs(p) - b;
    return length(max(d, 0.0)) + min(max(d.x, max(d.y, d.z)), 0.0);
}

// Local frame of the nearest built spot of ring i: x radial, y height, z along the arc past its nearest end.
vec3 ringLocal(vec3 q, int i, out float along) {
    float arc = TAU * counts[i] / RINGS[i];
    float a = atan(q.z, q.x);
    a = a < 0.0 ? a + TAU : a;
    float over = 0.0;
    if (a > arc) {
        over = a - arc < TAU - a ? a - arc : a - TAU;
    }
    float base = a - over;
    along = base;
    float r = length(q.xz);
    return vec3(r * cos(over) - RADII[i], q.y, r * sin(over));
}

float ringDistance(vec3 q, int i) {
    float along;
    vec3 l = ringLocal(q, i, along);
    float width = .115 + .03 * float(i);
    float d = box(l, vec3(.022, width, .004));
    float cell = TAU / RINGS[i];
    float c = (fract(along / cell + .5) - .5) * cell * RADII[i];
    vec3 rib = vec3(l.x, l.y, length(vec2(c, l.z)));
    d = min(d, box(rib, vec3(.06, width + .035, .032)));
    vec3 rail = vec3(l.x + .02, abs(l.y) - width - .005, l.z);
    return min(d, box(rail, vec3(.045, .018, .004)));
}

float structures(vec3 p, out int id) {
    float best = 1e3;
    id = -1;
    for (int i = 0; i < 3; i++) {
        if (counts[i] < .5) continue;
        vec3 q = p * frames[i];
        // A ring lies in a thin shell and a thin slab: far from them that bound is enough, and skips the arc maths.
        float d = max(abs(length(p) - RADII[i]) - .09, abs(q.y) - .16 - .03 * float(i));
        if (d < .04) d = ringDistance(q, i);
        if (d < best) { best = d; id = i; }
    }
    return best;
}

float pieceIndexBase(int id) { return id == 0 ? 0.0 : id == 1 ? RINGS.x : RINGS.x + RINGS.y; }

vec3 stationPosition(int k) {
    float orbit = 3.12 + .1 * sin(float(k) * 2.4);
    float a = float(k) * 2.39996 + StarTime * .011;
    vec3 p = vec3(cos(a), 0.0, sin(a)) * orbit;
    return rotZ(.38 + .22 * sin(float(k) * 1.7)) * rotX(.30) * p;
}

vec3 shadeRing(vec3 p, vec3 rd, int id) {
    int unused;
    vec2 e = vec2(.006, 0.0);
    vec3 n = normalize(vec3(structures(p + e.xyy, unused) - structures(p - e.xyy, unused),
            structures(p + e.yxy, unused) - structures(p - e.yxy, unused),
            structures(p + e.yyx, unused) - structures(p - e.yyx, unused)));
    vec3 q = p * frames[id];
    float along;
    vec3 l = ringLocal(q, id, along);
    float cell = TAU / RINGS[id];
    float width = .115 + .03 * float(id);
    float unit = along / cell;
    float piece = floor(unit);
    vec3 toStar = normalize(-p);

    float shadow = 1.0;
    float distance0 = length(p);
    for (float s = .1; s < distance0 - starRadius; s += .09) {
        if (structures(p + toStar * s, unused) < .015) { shadow = .25; break; }
    }
    float power = mix(.25, 1.0, built) * clamp(starRadius * 2.2 / distance0, 0.0, 1.0);
    float light = max(dot(n, toStar), 0.0) * shadow;
    float grazing = pow(1.0 - abs(dot(n, rd)), 3.0);

    float panel = step(.08, fract(unit * 4.0)) * step(.1, fract((l.y / width * .5 + .5) * 3.0));
    float tone = .75 + .25 * hash(vec3(floor(unit * 4.0), floor((l.y / width * .5 + .5) * 3.0), float(id)));
    vec3 hull = mix(vec3(.10, .08, .13), vec3(.36, .31, .43), panel * tone);
    vec3 col = hull * (vec3(.24, .25, .36) + .34 * max(dot(n, normalize(vec3(-.5, .8, .6))), 0.0));
    float heat = clamp(light * power * 1.25, 0.0, 1.0);
    vec3 warm = fire(.16 + heat * (.40 + .22 * built)) * (.55 + .45 * panel * tone);
    col = mix(col, warm, smoothstep(.02, .30, heat));
    col += fire(.55) * grazing * power * .35 * shadow;

    float outer = step(0.0, dot(n, normalize(p)) - .5);
    float lamp = step(.42, fract(unit * 4.0)) * step(fract(unit * 4.0), .66) * step(abs(l.y), .025);
    float lit = step(.3, hash(vec3(floor(unit * 4.0), float(id), 4.0)));
    col = mix(col, vec3(.18, .82, .76) * 1.15, outer * lamp * lit);
    float rail = step(width - .012, abs(l.y)) * step(.5, fract(unit * 8.0 - StarTime * .25));
    col = mix(col, vec3(.18, .82, .76), rail * .45 * step(piece + 1.0, counts[id]));

    float newest = step(StarPieces - .5, pieceIndexBase(id) + piece + 1.0);
    col = mix(col, vec3(.65, 1.0, .94), newest * StarFlash * (.45 + .4 * step(.5, fract(unit * 4.0 + StarTime * 1.5))));
    return col;
}

vec3 surface(vec3 n, float facing) {
    mat3 spin = rotY(StarTime * .035 * (1.0 - .25 * n.y * n.y)) * rotZ(.25);
    vec3 s = n * spin;
    vec3 warp = vec3(fbm(s * 2.2 + StarTime * .02), fbm(s * 2.2 + 5.2), fbm(s * 2.2 - StarTime * .017 + 9.1)) - .5;
    float cells = fbm(s * 5.5 + warp * 3.2 + vec3(0, StarTime * .03, 0));
    float filaments = 1.0 - abs(2.0 * fbm(s * 3.1 + warp * 4.0 - StarTime * .012) - 1.0);
    float spots = smoothstep(.60, .74, fbm(s * 2.4 + 21.0));
    float heat = .30 + .30 * built;
    float x = heat + (cells - .5) * 1.05 + pow(filaments, 7.0) * .30 - spots * .5;
    x *= mix(.52, 1.12, pow(facing, .55));
    x += pow(1.0 - facing, 5.0) * .22;
    return fire(clamp(x, 0.0, 1.0));
}

vec4 trace(vec2 uv) {
    vec3 ro = vec3(uv * .84, 15.0);
    vec3 rd = normalize(vec3(uv, 0.0) - ro + vec3(0, 0, -.0));
    float tEnd = 30.0;
    vec4 solid = vec4(0);

    float b = dot(ro, rd);
    float h = b * b - dot(ro, ro) + starRadius * starRadius;
    if (h > 0.0) {
        tEnd = -b - sqrt(h);
        vec3 n = normalize(ro + rd * tEnd);
        solid = vec4(surface(n, max(dot(n, -rd), 0.0)), 1.0);
    }

    float bound = b * b - dot(ro, ro) + 3.15 * 3.15;
    float solidT = tEnd;
    if (bound > 0.0) {
        float t = -b - sqrt(bound);
        float stop = min(tEnd, -b + sqrt(bound));
        for (int i = 0; i < 72 && t < stop; i++) {
            int id;
            vec3 p = ro + rd * t;
            float d = structures(p, id);
            if (d < .006) {
                solid = vec4(shadeRing(p, rd, id), 1.0);
                solidT = t;
                break;
            }
            t += d * .85;
        }
    }

    for (int k = 0; k < min(int(StarTeams), 8); k++) {
        vec3 c = stationPosition(k);
        float t = dot(c - ro, rd);
        vec3 d = ro + rd * t - c;
        if (t < solidT) {
            float body = step(max(abs(d.x), abs(d.y) * 1.6), .045);
            float wings = step(abs(d.y), .016) * step(abs(d.x), .125) * step(.055, abs(d.x));
            float lamp = step(max(abs(d.x), abs(d.y)), .02);
            vec3 col = mix(vec3(.62, .57, .70), vec3(.16, .52, .56), wings);
            col = mix(col, k == 0 ? vec3(1.0, .55, .12) : vec3(.35, .95, .88), lamp);
            if (body + wings > 0.0) { solid = vec4(col, 1.0); solidT = t; }
        }
    }

    // Everything thin and bright lies over or behind the solid parts, back to front.
    vec4 behind = vec4(0);
    float r = length(uv);
    float edge = r - starRadius;
    float ang = atan(uv.y, uv.x);
    vec2 dir = uv / max(r, 1e-3);
    float rays = fbm(vec3(dir * 2.6, StarTime * .015)) * .6 + fbm(vec3(dir * 8.0, 4.0 - StarTime * .02)) * .4;
    float reach = starRadius * mix(.55, 1.25, built) * smoothstep(.28, .72, rays) + .04;
    float corona = edge > 0.0 ? exp(-edge / reach * 2.1) : 0.0;
    corona *= .62 + .5 * noise(vec3(dir * 13.0, r * 3.0 - StarTime * .12));
    corona *= smoothstep(FIELD, FIELD * .72, r);
    vec3 coronaColor = mix(vec3(.62, .13, .16), fire(.72), smoothstep(.12, .85, corona));
    behind.rgb += coronaColor * corona * 1.05;
    behind.a = corona * .55;

    // The finished star lights two jets along its axis, with knots running outward.
    float ignition = smoothstep(.97, 1.0, built);
    if (ignition > 0.0) {
        vec2 axis = normalize(vec2(-.30, 1.0));
        float along = abs(dot(uv, axis)), side = abs(dot(uv, vec2(axis.y, -axis.x)));
        float s = sign(dot(uv, axis));
        side += .035 * (noise(vec3(along * 3.0 - StarTime * .5, s, 0.0)) - .5) * along;
        float halfWidth = .035 + .035 * along;
        float knots = .55 + .45 * noise(vec3(along * 5.5 - StarTime * .8, s * 3.0, 1.0));
        float fade = smoothstep(3.5, 1.3, along) * step(starRadius * .8, along);
        float core = smoothstep(halfWidth * .55, 0.0, side) * fade;
        float sheath = smoothstep(halfWidth * 2.6, 0.0, side) * fade * knots;
        vec4 jet = vec4(vec3(.16, .80, .75) * sheath + vec3(.70, .30, .30) * core * knots, sheath * .55 + core * .4);
        behind = jet * ignition + behind * (1.0 - jet.a * ignition);
    }

    // A thin cloud the star was drawn from, always there, so the first evening already has a place in the sky.
    float cloudEdge = smoothstep(FIELD * .98, FIELD * .30, length(uv * vec2(.92, 1.25) + .25 * vec2(noise(vec3(uv, 2.0)) - .5)));
    vec2 np = mat2(.93, .37, -.37, .93) * uv;
    float veil = fbm(vec3(np * vec2(.75, 1.5) + 1.7 * vec2(fbm(vec3(np * .9, 3.0)), fbm(vec3(np * .9, 8.0))), 6.0 + StarTime * .004));
    veil = smoothstep(.47, .80, veil) * cloudEdge;
    vec3 veilColor = mix(vec3(.05, .24, .29), vec3(.32, .12, .24), smoothstep(-1.2, 1.4, np.x + 1.5 * (veil - .3)));
    veilColor = mix(veilColor, vec3(.62, .25, .10), exp(-r * 1.1) * .8);
    behind += vec4(veilColor, .30) * veil * .55 * (1.0 - behind.a);

    vec4 loops = vec4(0);
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        if (built < .12 + fi * .16) break;
        float a = fi * 2.17 + .4 + StarTime * .006;
        vec2 foot = vec2(cos(a), sin(a)) * starRadius * .985;
        float size = starRadius * (.16 + .09 * fract(fi * .618 + .2)) * (.9 + .1 * sin(StarTime * .07 + fi));
        vec2 lp = uv - foot;
        vec2 ax = vec2(cos(a), sin(a));
        lp = vec2(dot(lp, vec2(-ax.y, ax.x)) * 1.45, dot(lp, ax) * .9);
        float w = abs(length(lp) - size + .02 * noise(vec3(lp * 14.0, StarTime * .2)));
        float body = smoothstep(.045 * starRadius + .006, .0, w) * step(starRadius * .97, r);
        loops = max(loops, vec4(fire(.62 + .3 * noise(vec3(lp * 9.0 + StarTime * .15, fi))), .95) * body);
    }
    behind = loops + behind * (1.0 - loops.a);

    vec4 col = solid + behind * (1.0 - solid.a);

    // Raw matter around the young star; the rings eat it as they grow.
    float dust = smoothstep(.0, .06, built) * (1.0 - smoothstep(.45, .85, built));
    if (dust > 0.0) {
        mat3 disc = rotZ(-.30) * rotX(.34);
        vec3 dro = ro * disc, drd = rd * disc;
        for (int i = 1; i >= -1; i--) {
            float t = (float(i) * .05 - dro.y) / drd.y;
            vec3 p = dro + drd * t;
            float pr = length(p.xz);
            float inner = starRadius * 1.35 + .1, outer = mix(1.5, 3.1, smoothstep(.02, .25, built));
            if (t > solidT || pr < inner || pr > outer) continue;
            float a = atan(p.z, p.x) + StarTime * .10 / pow(max(pr, .4), 1.5) + 2.6 * log(pr);
            float cloud = fbm(vec3(cos(a) * 2.6, sin(a) * 2.6, pr * 3.2 + float(i)));
            float lanes = .55 + .45 * sin(pr * 19.0 + cloud * 7.0);
            float dens = smoothstep(.36, .72, cloud) * lanes * smoothstep(inner, inner + .25, pr) * smoothstep(outer, outer * .62, pr);
            float lit = clamp(1.15 - (pr - inner) / 2.0, 0.0, 1.0);
            vec3 dc = mix(vec3(.10, .27, .34), fire(.30 + .5 * lit), smoothstep(.35, .85, lit + (cloud - .5) * .6));
            float da = dens * dust * .62;
            col = vec4(dc * da + col.rgb * (1.0 - da), da + col.a * (1.0 - da));
        }
    }
    return col;
}

void main() {
    built = clamp(StarPieces / TOTAL, 0.0, 1.0);
    starRadius = mix(.085, 1.0, pow(built, .72)) * (1.0 + .006 * sin(StarTime * .5));
    counts = vec3(clamp(StarPieces, 0.0, RINGS.x), clamp(StarPieces - RINGS.x, 0.0, RINGS.y), clamp(StarPieces - RINGS.x - RINGS.y, 0.0, RINGS.z));
    float s = StarTime * .012;
    frames[0] = rotZ(-.50) * rotX(.36) * rotY(1.9 + s * 1.7);
    frames[1] = rotZ(.62) * rotX(.52 + .05 * sin(s)) * rotY(2.6 - s * 1.2);
    frames[2] = rotZ(-.16) * rotX(.27) * rotY(.6 + s * .8);

    vec2 cell = floor(texCoord0 * StarSize);
    vec4 sum = vec4(0);
    for (int y = 0; y < 2; y++) {
        for (int x = 0; x < 2; x++) {
            sum += trace(((cell + vec2(.25) + .5 * vec2(x, y)) / StarSize * 2.0 - 1.0) * FIELD);
        }
    }
    vec4 col = sum * .25;
    float d = bayer(cell);
    col.a = clamp(floor(col.a * 12.0 + d * .9 + .5) / 12.0, 0.0, 1.0);
    col.rgb = clamp(floor(col.rgb * 18.0 + d * .9 + .5) / 18.0, 0.0, 1.0);
    // The sky quad's shader drops pixels of alpha 0, even lit ones.
    fragColor = vec4(col.rgb, max(col.a, step(.01, max(col.r, max(col.g, col.b))) / 255.0));
}
