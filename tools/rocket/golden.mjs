#!/usr/bin/env node
// Samples the poses of the concept page, the reference RocketMotionTest compares the Java port with.
// node tools/rocket/golden.mjs <dir of c5_motion.mjs> > src/test/resources/rocket/motion.txt
import path from 'node:path';
const { launchPose, idlePose, timing } = await import(path.resolve(process.argv[2], 'c5_motion.mjs'));
const out = [], num = (v) => +v.toFixed(3);
const line = (grade, t, fill, o) => { for (const [bone, b] of Object.entries(o.bones)) out.push([grade, num(t), fill, bone, ...(b.p || [0, 0, 0]).map(num), ...(b.r || [0, 0, 0]).map(num), b.s && b.s[0] < 0.001 ? 0 : 1, num(b.s?.[1] ?? 1)].join(' ')); };
for (const g of [0, 1, 2]) for (let t = 0.37; t < timing(g).end; t += t < 60 ? 3.1 : 11.3) line(g, t, 0.3, launchPose(g, t, 0.3));
for (let t = -35.1; t < -0.5; t += 2.7) line(1, t, 0.3, idlePose(1, 0, 1 + t / 36));
process.stdout.write(out.join('\n') + '\n');
