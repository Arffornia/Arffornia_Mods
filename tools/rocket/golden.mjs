#!/usr/bin/env node
// Samples the poses of the concept page, the reference RocketMotionTest compares the Java port with.
// node tools/rocket/golden.mjs <dir of c5_motion.mjs> > src/test/resources/rocket/motion.txt
import fs from "node:fs";
import path from 'node:path';
const { launchPose, idlePose, timing } = await import(path.resolve(process.argv[2], 'c5_motion.mjs'));
const known = new Set(/enum RocketBone \{(.*?);/s.exec(fs.readFileSync(new URL("../../src/main/java/fr/thegostsniperfr/arffornia/rocket/RocketBone.java", import.meta.url), "utf8"))[1].toLowerCase().match(/[a-z]\w+/g));
const out = [], num = (v) => +v.toFixed(3);
const line = (level, grade, t, fill, o) => { for (const [bone, b] of Object.entries(o.bones)) if (known.has(bone)) out.push([level, grade, num(t), fill, bone, ...(b.p || [0, 0, 0]).map(num), ...(b.r || [0, 0, 0]).map(num), b.s && b.s[0] < 0.001 ? 0 : 1, num(b.s?.[1] ?? 1)].join(' ')); };
for (const level of [0, 1, 2, 3]) {
  for (const g of [0, 1, 2]) for (let t = 0.37; t < timing(g, level).end; t += t < 60 ? 7.3 : 31.3) line(level, g, t, 0.3, launchPose(g, t, 0.3, level));
  for (let t = -35.1; t < -0.5; t += 5.9) line(level, 1, t, 0.3, idlePose(1, 0, 1 + t / 36, level));
}
process.stdout.write(out.join('\n') + '\n');
