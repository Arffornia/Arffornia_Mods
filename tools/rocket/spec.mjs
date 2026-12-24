#!/usr/bin/env node
// Prints what the concept's own scripts know and the .bbmodel does not: stands, levels, and each level's resting pose.
// node tools/rocket/spec.mjs <dir of c5_spec.mjs>
import fs from 'node:fs';
import path from 'node:path';
const dir = path.resolve(process.argv[2]), at = (f) => path.join(dir, f);
const spec = await import(at('c5_spec.mjs'));
const { idlePose } = await import(at(fs.existsSync(at('c6_motion.mjs')) ? 'c6_motion.mjs' : 'c5_motion.mjs'));
// The game keeps the two docks in front at every level.
spec.LEVELS.forEach((l) => { l.stands = [0, 3]; });
const poses = spec.LEVELS.map((l) => idlePose(0, 0, 0, l.i).bones);
process.stdout.write(JSON.stringify({ stands: spec.STANDS, yaw: spec.STAND_YAW ?? spec.STANDS.map(() => 0), levels: spec.LEVELS, poses }));
