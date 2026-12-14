import assert from 'node:assert/strict';
import {
	LYRICS_ROW_SPRING,
	LYRICS_SCROLL_SPRING,
	RESPONSIVE_SPRING,
	isSpringSettled,
	lagSpring,
	lyricsFrameScale,
	stepSpring
} from './animations.ts';

// 1. Frame scale breakpoints
assert.equal(lyricsFrameScale(1152, 648), 1);
assert.equal(lyricsFrameScale(800, 600), 1);
assert.ok(Math.abs(lyricsFrameScale(1280, 720) - 1280 / 1152) < 1e-6);
assert.ok(Math.abs(lyricsFrameScale(1920, 1080) - 1920 / 1152) < 1e-6);
assert.equal(lyricsFrameScale(3840, 2160), 2);

// 2. lagSpring preserves damping ratio across viewport positions
const ratio = (c: { stiffness: number; damping: number; mass: number }) =>
	c.damping / (2 * Math.sqrt(c.stiffness * c.mass));
assert.ok(Math.abs(ratio(lagSpring(0)) - ratio(LYRICS_ROW_SPRING)) < 1e-6);
assert.ok(Math.abs(ratio(lagSpring(1)) - ratio(LYRICS_ROW_SPRING)) < 1e-6);

// 3. Critically damped RESPONSIVE_SPRING settles at target without overshooting
let resp = { position: 0, velocity: 0 };
for (let i = 0; i < 60; i++) {
	resp = stepSpring(resp, 1, RESPONSIVE_SPRING, 1 / 60);
	assert.ok(resp.position <= 1.001, `unexpected overshoot: ${resp.position}`);
}
assert.ok(isSpringSettled(resp, 1, 0.01));

// 4. Underdamped LYRICS_SCROLL_SPRING overshoots slightly before settling
let scroll = { position: 0, velocity: 0 };
let maxScroll = 0;
for (let i = 0; i < 120; i++) {
	scroll = stepSpring(scroll, 100, LYRICS_SCROLL_SPRING, 1 / 60);
	if (scroll.position > maxScroll) maxScroll = scroll.position;
}
assert.ok(maxScroll > 100, 'expected underdamped overshoot');
assert.ok(isSpringSettled(scroll, 100, 0.25));

console.log('ok');
