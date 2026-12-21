import type { LyricLine, LyricWord } from './api';

// ============================================================================
// 1. LyricClock
// ============================================================================

const OUTLIER_MS = 250.0;
const RATE_SLACK = 0.2;
const UNSETTLED_RATE_SLACK = 0.75;
const MAX_REJECTIONS = 2;
const HISTORY = 16;
const MIN_RATE_SPAN_MS = 900.0;
const RATE_WINDOW_MS = 4_000.0;
const MIN_PAIR_SPAN_MS = 300.0;
const PAIR_LEARNING = 0.5;
const MIN_RATE = 0.25;
const MAX_RATE = 4.0;
const CORRECTION_MS = 600.0;
const MAX_SLEW = 0.25;
const MAX_SLOW = 0.5;
const GLIDE_FROM_MS = 300.0;
const GLIDE_MS = 260.0;
const GLIDE_MAX_MS = 2_000.0;
const LOST_MS = 3_000.0;

function smoothstep(t: number): number {
	const x = Math.min(1, Math.max(0, t));
	return x * x * (3 - 2 * x);
}

export class LyricClock {
	private positionMs = 0;
	private targetPosMs = 0;
	private targetAtMs = 0;
	private rate = 1.0;
	private rateSettled = false;
	private playing = false;
	private lastTickMs = 0;
	private lastDiscontinuity = -1;
	private rejections = 0;
	private suspectPosMs = 0;
	private suspectAtMs = 0;
	private hasSuspect = false;
	private glideFromMs = 0;
	private glideStartAtMs = 0;
	private gliding = false;
	private history: { pos: number; at: number }[] = [];

	reset(): void {
		this.positionMs = 0;
		this.targetPosMs = 0;
		this.targetAtMs = 0;
		this.rate = 1.0;
		this.rateSettled = false;
		this.playing = false;
		this.lastTickMs = 0;
		this.lastDiscontinuity = -1;
		this.rejections = 0;
		this.hasSuspect = false;
		this.gliding = false;
		this.history = [];
	}

	private targetAt(nowMs: number): number {
		if (!this.playing || this.targetAtMs <= 0) return this.targetPosMs;
		return this.targetPosMs + Math.max(0, nowMs - this.targetAtMs) * this.rate;
	}

	private tolerance(elapsedMs: number): number {
		const slack = this.rateSettled ? RATE_SLACK : UNSETTLED_RATE_SLACK;
		return OUTLIER_MS + Math.abs(elapsedMs) * slack;
	}

	private recordHistory(pos: number, at: number): void {
		this.history.push({ pos, at });
		if (this.history.length > HISTORY) this.history.shift();
		const newest = this.history[this.history.length - 1];
		let best: { pos: number; at: number } | null = null;
		for (let i = 0; i < this.history.length - 1; i++) {
			const h = this.history[i];
			const span = newest.at - h.at;
			if (span >= MIN_RATE_SPAN_MS && span <= RATE_WINDOW_MS) {
				best = h;
				break;
			}
		}
		if (best) {
			const span = newest.at - best.at;
			const measured = (newest.pos - best.pos) / span;
			if (measured >= MIN_RATE && measured <= MAX_RATE) {
				this.rate = measured;
				this.rateSettled = true;
			}
		} else if (!this.rateSettled && this.history.length >= 2) {
			const prev = this.history[this.history.length - 2];
			const span = newest.at - prev.at;
			if (span >= MIN_PAIR_SPAN_MS) {
				const measured = (newest.pos - prev.pos) / span;
				if (measured >= MIN_RATE && measured <= MAX_RATE) {
					this.rate += (measured - this.rate) * PAIR_LEARNING;
				}
			}
		}
	}

	sample(
		rawPosMs: number,
		nowMs: number,
		isPlaying: boolean,
		speed = 1.0,
		discontinuity = 0
	): void {
		const clampedSpeed = Math.min(MAX_RATE, Math.max(MIN_RATE, speed));
		if (this.lastDiscontinuity !== discontinuity) {
			const first = this.lastDiscontinuity === -1;
			this.lastDiscontinuity = discontinuity;
			this.rejections = 0;
			this.hasSuspect = false;
			this.history = [{ pos: rawPosMs, at: nowMs }];
			this.targetPosMs = rawPosMs;
			this.targetAtMs = nowMs;
			this.rate = clampedSpeed;
			this.rateSettled = false;
			this.playing = isPlaying;
			const diff = Math.abs(rawPosMs - this.positionMs);
			if (first || diff > GLIDE_MAX_MS || !isPlaying) {
				this.positionMs = rawPosMs;
				this.gliding = false;
			} else if (diff >= GLIDE_FROM_MS) {
				this.glideFromMs = this.positionMs;
				this.glideStartAtMs = nowMs;
				this.gliding = true;
			} else {
				this.gliding = false;
			}
			this.lastTickMs = nowMs;
			return;
		}

		this.playing = isPlaying;
		if (!isPlaying) {
			this.targetPosMs = rawPosMs;
			this.targetAtMs = nowMs;
			this.positionMs = rawPosMs;
			this.gliding = false;
			this.lastTickMs = nowMs;
			return;
		}

		const predicted = this.targetAt(nowMs);
		const elapsed = nowMs - this.targetAtMs;
		const err = Math.abs(rawPosMs - predicted);

		if (this.targetAtMs > 0 && err > this.tolerance(elapsed)) {
			if (this.hasSuspect) {
				const suspectPred = this.suspectPosMs + (nowMs - this.suspectAtMs) * this.rate;
				if (Math.abs(rawPosMs - suspectPred) <= this.tolerance(nowMs - this.suspectAtMs)) {
					// Confirmed new anchor
					this.hasSuspect = false;
					this.rejections = 0;
					this.targetPosMs = rawPosMs;
					this.targetAtMs = nowMs;
					this.history = [
						{ pos: this.suspectPosMs, at: this.suspectAtMs },
						{ pos: rawPosMs, at: nowMs }
					];
					if (Math.abs(rawPosMs - this.positionMs) >= LOST_MS) {
						this.positionMs = rawPosMs;
						this.gliding = false;
					}
					return;
				}
			}
			this.rejections++;
			if (this.rejections <= MAX_REJECTIONS) {
				this.suspectPosMs = rawPosMs;
				this.suspectAtMs = nowMs;
				this.hasSuspect = true;
				return;
			}
		}

		this.hasSuspect = false;
		this.rejections = 0;
		this.targetPosMs = rawPosMs;
		this.targetAtMs = nowMs;
		this.recordHistory(rawPosMs, nowMs);
	}

	advance(nowMs: number): number {
		if (!this.playing) return this.positionMs;
		const dt = this.lastTickMs > 0 ? Math.min(100, Math.max(0, nowMs - this.lastTickMs)) : 0;
		this.lastTickMs = nowMs;
		const target = this.targetAt(nowMs);

		if (this.gliding) {
			const t = (nowMs - this.glideStartAtMs) / GLIDE_MS;
			if (t >= 1) {
				this.gliding = false;
				this.positionMs = target;
			} else {
				const u = smoothstep(t);
				this.positionMs = this.glideFromMs + (target - this.glideFromMs) * u;
			}
			return this.positionMs;
		}

		const error = target - this.positionMs;
		if (Math.abs(error) >= LOST_MS) {
			this.positionMs = target;
			return this.positionMs;
		}
		if (Math.abs(error) >= GLIDE_FROM_MS && dt > 0) {
			this.glideFromMs = this.positionMs;
			this.glideStartAtMs = nowMs;
			this.gliding = true;
			return this.positionMs;
		}

		const step = dt * this.rate;
		const closing = error * (dt / (dt + CORRECTION_MS));
		const clamped = Math.min(MAX_SLEW * step, Math.max(-MAX_SLOW * step, closing));
		this.positionMs += step + clamped;
		return this.positionMs;
	}
}

// ============================================================================
// 2. Weighting, PlainTextToTtmlConverter & LrcToTtmlConverter
// ============================================================================

const CJK_RE = /[\u3040-\u30ff\u4e00-\u9fff\uac00-\ud7af]/g;
const VOWEL_CLUSTERS_RE = /[aeiouy\u00c0-\u024f]+/gi;
const SUSTAINED_RE = /[aeiou]{2,}|[ãƒ¼ï½ž~]/i;
const SECTION_RE = /^\s*\[(.+?)\]\s*$/;
const FOOTER_RE =
	/^(\d*\s*contributors?(\s*embed)?|embed|you might also like|see .* live|get tickets as low as.*)$/i;
const SPEAKER_PREFIX_RE = /^([A-Za-z0-9][A-Za-z0-9 .,'&-]{0,28}):\s+(.+)$/;
const TRAILING_BG_RE = /\s*\(([^()]+)\)\s*$/;

function countLatinSyllables(token: string): number {
	const alpha = token.replace(/[^a-zA-Z\u00c0-\u024f]/g, '');
	if (!alpha) return 0;
	let count = (alpha.match(VOWEL_CLUSTERS_RE) ?? []).length;
	const lower = alpha.toLowerCase();
	if (count > 1 && lower.endsWith('e') && !lower.endsWith('le')) {
		count -= 1;
	}
	return Math.max(1, count);
}

function estimateLineWeight(text: string): number {
	const tokens = text.trim().split(/\s+/).filter(Boolean);
	if (!tokens.length) return 1;
	let sum = 0;
	for (const tok of tokens) {
		const cjk = (tok.match(CJK_RE) ?? []).length;
		if (cjk > 0) {
			sum += cjk * 2.0;
		} else {
			const syl = countLatinSyllables(tok);
			sum += syl * 1.35 + 0.3;
		}
	}
	return Math.max(1.2, sum);
}

interface ParsedPlainLine {
	text: string;
	agent: string | null;
	stanzaBreakBefore: boolean;
	syllableWeight: number;
}

function extractSingableLines(rawLines: LyricLine[]): ParsedPlainLine[] {
	const agentIds = new Map<string, string>();
	let nextAgentNum = 1;
	const assignAgent = (raw: string): string => {
		const norm = raw.trim().toLowerCase();
		if (
			norm === 'both' ||
			norm === 'all' ||
			norm === 'together' ||
			/[&+/]|\band\b/.test(norm)
		) {
			return 'v1000';
		}
		const existing = agentIds.get(norm);
		if (existing) return existing;
		const id = `v${nextAgentNum++}`;
		agentIds.set(norm, id);
		return id;
	};

	let currentAgent: string | null = null;
	let sawBlankSinceLast = false;
	const out: ParsedPlainLine[] = [];

	for (const row of rawLines) {
		const line = row.text.trim();
		if (!line) {
			if (out.length > 0) sawBlankSinceLast = true;
			continue;
		}
		if (FOOTER_RE.test(line)) continue;

		const sec = line.match(SECTION_RE);
		if (sec) {
			const inside = sec[1];
			const colon = inside.indexOf(':');
			currentAgent = colon >= 0 ? assignAgent(inside.slice(colon + 1)) : null;
			if (out.length > 0) sawBlankSinceLast = true;
			continue;
		}

		let lineText = line;
		let lineAgent = currentAgent;
		const spk = line.match(SPEAKER_PREFIX_RE);
		if (spk) {
			const speaker = spk[1].trim();
			const spoken = spk[2].trim();
			if (speaker.split(/\s+/).length <= 3 && spoken) {
				lineAgent = assignAgent(speaker);
				lineText = spoken;
			}
		}

		out.push({
			text: lineText,
			agent: lineAgent,
			stanzaBreakBefore: sawBlankSinceLast,
			syllableWeight: estimateLineWeight(lineText)
		});
		sawBlankSinceLast = false;
	}

	const distinct = new Set(out.map((l) => l.agent).filter(Boolean));
	if (distinct.size <= 1 && !distinct.has('v1000')) {
		for (const l of out) l.agent = null;
	}
	return out;
}

function splitTrailingBg(text: string): { lead: string; bg: string | null } {
	const m = text.match(TRAILING_BG_RE);
	if (!m) return { lead: text, bg: null };
	const lead = text.slice(0, m.index).trim();
	const bg = m[1].trim();
	if (!lead || !bg) return { lead: text, bg: null };
	return { lead, bg };
}

function measureLineWeights(text: string): {
	tokens: string[];
	wordWeights: number[];
	totalWeight: number;
} {
	const tokens = text.trim().split(/\s+/).filter(Boolean);
	if (!tokens.length) return { tokens: [], wordWeights: [], totalWeight: 0 };
	const wordWeights: number[] = [];
	let totalWeight = 0;

	for (let i = 0; i < tokens.length; i++) {
		const tok = tokens[i];
		const cjk = (tok.match(CJK_RE) ?? []).length;
		const elong = (tok.match(/[ãƒ¼~ï½ž]/g) ?? []).length;
		const latin = (tok.match(/[a-zA-Z\u00c0-\u024f]/g) ?? []).length;
		const cjkWeight = cjk * 2.2 + elong * 1.6;

		let base = 0;
		if (latin > 0 && cjkWeight === 0) {
			base = countLatinSyllables(tok) * 1.35 + latin * 0.14;
		} else {
			base = cjkWeight + Math.max(0, tok.length - cjk - elong);
		}

		let phraseFactor = 1.0;
		if (i === tokens.length - 1) phraseFactor = 1.25;
		else if (SUSTAINED_RE.test(tok)) phraseFactor = 1.15;
		else if (latin >= 1 && latin <= 2 && tokens.length > 2) phraseFactor = 0.85;

		const w = Math.max(0.85, base * phraseFactor);
		let pause = 0;
		if (i < tokens.length - 1) {
			if (/[,;:]$/.test(tok)) pause = 0.45;
			else if (/[.!?â€”â€¦ã€ã€‚]$/.test(tok)) pause = 0.85;
		}
		wordWeights.push(w + pause);
		totalWeight += w + pause;
	}
	return { tokens, wordWeights, totalWeight };
}

function buildWordTimings(
	text: string,
	startMs: number,
	availableMs: number,
	msPerWeight: number,
	isBg: boolean,
	fillPhrase: boolean,
	minEstimatedMs = 480
): LyricWord[] {
	const { tokens, wordWeights, totalWeight } = measureLineWeights(text);
	if (!tokens.length || totalWeight <= 0) return [];

	const estimatedMs = Math.min(7_200, Math.max(minEstimatedMs, totalWeight * msPerWeight));
	const phraseFloor = fillPhrase
		? Math.min(availableMs * 0.72, estimatedMs * 1.15)
		: 300;
	const baseWindowMs = Math.max(300, Math.min(availableMs, Math.max(estimatedMs, phraseFloor)));
	const spareMs = Math.max(0, availableMs - baseWindowMs);
	const finalHoldBonus = spareMs >= 500 && spareMs <= 2_400 ? Math.min(650, spareMs * 0.35) : 0;

	let cursor = 0;
	return tokens.map((tok, i) => {
		const wStart = startMs + baseWindowMs * (cursor / totalWeight);
		cursor += wordWeights[i];
		const bonus = i === tokens.length - 1 ? finalHoldBonus : 0;
		const wEnd = Math.min(
			startMs + availableMs,
			Math.max(wStart + 85, startMs + baseWindowMs * (cursor / totalWeight) + bonus)
		);
		return {
			text: i < tokens.length - 1 ? `${tok} ` : tok,
			start_ms: Math.round(wStart),
			end_ms: Math.round(Math.max(wStart + 1, wEnd)),
			bg: isBg
		};
	});
}

function median(nums: number[]): number {
	if (!nums.length) return 155;
	const sorted = [...nums].sort((a, b) => a - b);
	const mid = Math.floor(sorted.length / 2);
	return sorted.length % 2 === 0 ? (sorted[mid - 1] + sorted[mid]) / 2 : sorted[mid];
}

export function convertLrcToWordLines(
	lines: LyricLine[],
	neuralAlign = false
): LyricLine[] {
	if (!lines.some((l) => (l.time_ms ?? 0) > 0)) return lines;

	const measured = lines.map((l) => {
		const { lead, bg } = splitTrailingBg(l.text);
		return {
			line: l,
			lead,
			bg,
			leadM: measureLineWeights(lead),
			bgM: bg ? measureLineWeights(bg) : null
		};
	});

	const availablePerLine: number[] = [];
	const rawEndPerLine: (number | null)[] = [];
	const paceSamples: (number | null)[] = [];

	for (let i = 0; i < measured.length; i++) {
		const l = measured[i].line;
		const start = l.time_ms;
		if (start === undefined || !l.text.trim()) {
			availablePerLine.push(-1);
			rawEndPerLine.push(null);
			paceSamples.push(null);
			continue;
		}
		let nextDistinct: number | null = null;
		for (let j = i + 1; j < measured.length; j++) {
			const nt = measured[j].line.time_ms;
			if (nt !== undefined && measured[j].line.text.trim() && nt > start + 250) {
				nextDistinct = nt;
				break;
			}
		}
		const sungUntil = l.end_time_ms;
		const rawEnd =
			sungUntil !== undefined && nextDistinct !== null
				? Math.max(sungUntil, nextDistinct)
				: (sungUntil ?? nextDistinct);
		rawEndPerLine.push(rawEnd);
		const avail = rawEnd !== null ? Math.max(320, rawEnd - start - 80) : -1;
		availablePerLine.push(avail);

		const m = measured[i].leadM;
		const isSparse = m.tokens.length <= 3 && avail > 3_200;
		if (!l.words?.length && !isSparse && avail >= 550 && avail <= 6_800 && m.totalWeight > 0) {
			paceSamples.push(Math.min(340, Math.max(85, avail / m.totalWeight)));
		} else {
			paceSamples.push(null);
		}
	}

	const validAll = paceSamples.filter((p): p is number => p !== null);
	const globalPace = validAll.length ? median(validAll) : 155;

	return measured.map((item, i) => {
		const l = item.line;
		if (!l.text.trim() || l.time_ms === undefined) return l;
		if (l.words && l.words.length > 0) return l;

		const winStart = Math.max(0, i - 2);
		const winEnd = Math.min(measured.length - 1, i + 2);
		const localSamples = paceSamples
			.slice(winStart, winEnd + 1)
			.filter((p): p is number => p !== null);
		const localPace = localSamples.length ? median(localSamples) : globalPace;

		const leadW = item.leadM.totalWeight;
		const bgW = item.bgM?.totalWeight ?? 0;
		const rawAvail = availablePerLine[i];
		const avail =
			rawAvail > 0
				? rawAvail
				: Math.min(6_500, Math.max(900, (leadW + bgW) * localPace));
		const leadOffset = neuralAlign ? Math.min(80, avail * 0.04) : 0;
		const effectiveAvail = Math.max(300, avail - leadOffset);
		const startMs = l.time_ms + leadOffset;

		if (item.bg && item.bgM) {
			const share = Math.min(0.72, Math.max(0.38, leadW / Math.max(0.1, leadW + bgW)));
			const leadAvail = Math.max(350, effectiveAvail * share);
			const leadWords = buildWordTimings(
				item.lead,
				startMs,
				leadAvail,
				localPace,
				false,
				false
			);
			const leadEnd = leadWords[leadWords.length - 1]?.end_ms ?? startMs + leadAvail;
			const bgStart = Math.max(startMs + 140, leadEnd - 40);
			const rawEnd = rawEndPerLine[i] ?? startMs + effectiveAvail;
			const bgAvail = Math.max(700, rawEnd - bgStart);
			const bgWords = buildWordTimings(
				item.bg,
				bgStart,
				bgAvail,
				localPace,
				true,
				rawEndPerLine[i] !== null && bgAvail <= 5_500,
				650
			);
			const words = [...leadWords, ...bgWords];
			return {
				...l,
				words,
				end_time_ms: words[words.length - 1]?.end_ms ?? l.end_time_ms
			};
		}

		const fillPhrase = rawEndPerLine[i] !== null && effectiveAvail <= 5_500;
		const words = buildWordTimings(
			item.lead,
			startMs,
			effectiveAvail,
			localPace,
			false,
			fillPhrase
		);
		return {
			...l,
			words,
			end_time_ms: words[words.length - 1]?.end_ms ?? l.end_time_ms
		};
	});
}

export function convertPlainTextToLines(
	rawLines: LyricLine[],
	trackDurationMs: number,
	wordByWord: boolean,
	neuralAlign = false
): LyricLine[] {
	const parsed = extractSingableLines(rawLines);
	if (!parsed.length) return [];

	const durationMs =
		trackDurationMs > 15_000
			? trackDurationMs
			: Math.min(420_000, Math.max(30_000, parsed.length * 3_400));
	const introMs = Math.max(1_200, Math.min(12_000, Math.round(durationMs * 0.08)));
	const outroMs = Math.max(1_000, Math.min(10_000, Math.round(durationMs * 0.06)));
	const activeSpanMs = Math.max(parsed.length * 1_200, durationMs - introMs - outroMs);

	const STANZA_PAUSE_WEIGHT = 0.85;
	let totalWeight = 0;
	for (const l of parsed) {
		if (l.stanzaBreakBefore) totalWeight += STANZA_PAUSE_WEIGHT;
		totalWeight += l.syllableWeight;
	}
	totalWeight = Math.max(1, totalWeight);

	let cursor = 0;
	const timed: LyricLine[] = parsed.map((l, idx) => {
		if (l.stanzaBreakBefore && idx > 0) cursor += STANZA_PAUSE_WEIGHT;
		const startMs = Math.max(1, Math.round(introMs + (cursor / totalWeight) * activeSpanMs));
		cursor += l.syllableWeight;
		const rawEnd = Math.round(introMs + (cursor / totalWeight) * activeSpanMs);
		const endMs = Math.min(durationMs - 200, Math.max(startMs + 650, rawEnd));
		return {
			text: l.text,
			time_ms: startMs,
			end_time_ms: endMs,
			agent: l.agent ?? undefined
		};
	});

	return wordByWord ? convertLrcToWordLines(timed, neuralAlign) : timed;
}

export function withInstrumentalGaps(lines: LyricLine[]): LyricLine[] {
	const nonGap = lines.filter((l) => l.text.trim().length > 0);
	if (!nonGap.length) return lines;
	const out: LyricLine[] = [];
	const firstStart = nonGap[0].time_ms ?? 0;
	if (firstStart >= 1) {
		out.push({ text: '', time_ms: 0, end_time_ms: firstStart });
	}
	for (let i = 0; i < nonGap.length; i++) {
		const cur = nonGap[i];
		out.push(cur);
		const next = nonGap[i + 1];
		if (!next || cur.time_ms === undefined || next.time_ms === undefined) continue;
		const curEnd =
			cur.end_time_ms ??
			(cur.words?.length ? cur.words[cur.words.length - 1].end_ms : undefined);
		if (curEnd !== undefined && curEnd > cur.time_ms && next.time_ms - curEnd >= 4_000) {
			out.push({ text: '', time_ms: curEnd, end_time_ms: next.time_ms });
		}
	}
	return out;
}

export function projectSubLineWords(words: LyricWord[], subText: string): LyricWord[] {
	const trimmed = subText.trim();
	if (!words.length || !trimmed) return [];
	const tokens = trimmed.split(/\s+/).filter(Boolean);
	if (!tokens.length) return [];
	const spanStart = words[0].start_ms;
	const spanEnd = words[words.length - 1].end_ms;
	const span = Math.max(1, spanEnd - spanStart);
	const totalChars = Math.max(1, trimmed.length);
	let charCursor = 0;
	return tokens.map((tok, i) => {
		const startRatio = charCursor / totalChars;
		charCursor += tok.length + (i < tokens.length - 1 ? 1 : 0);
		const endRatio = Math.min(1, charCursor / totalChars);
		return {
			text: i < tokens.length - 1 ? `${tok} ` : tok,
			start_ms: Math.round(spanStart + span * startRatio),
			end_ms: Math.round(spanStart + span * endRatio)
		};
	});
}

const RISE_MS = 700;
const RISE_MIN_MS = 250;
const LIFT_QUICK_MS = 150;
const LIFT_HELD_MS = 900;
const LIFT_FLOOR = 0.25;

const GROW_MAX_CHARS = 7;
const GROW_MIN_SOLO_MS = 1100;
const GROW_MIN_SHORT_MS = 1360;
const GROW_SHORT_STEP_MS = 140;
const GROW_MIN_FOUR_MS = 1050;
const GROW_MIN_LONG_MS = 900;
const GROW_MS_PER_CHAR = 200;

const GROW_DECAY_LONG_CHARS = 5;
const GROW_DECAY_QUICK_MS = 1200;
const GROW_DECAY_QUICK_FLOOR_MS = 800;
const GROW_DECAY_LONG = 0.4;
const GROW_DECAY_QUICK = 0.3;
const GROW_DECAY_QUICK_TINY = 0.1;
const GROW_DECAY_MAX = 0.7;

const GROW_STAGGER = 0.09;
const GROW_SPAN = 1.5;
const GROW_IN = 0.25;
const GROW_HOLD = 0.30;
const GROW_OUT = 0.75;
const GROW_REST = 1.0;

const GROW_RAMP_MIN_MS = 400;
const GROW_RAMP_MAX_MS = 3000;

const GROW_BASE_SHORT = 0.05;
const GROW_BASE_LONG = 0.04;
const GROW_SCALE_RANGE = 0.08;
const GROW_SCALE_CEILING = 0.1;
const GROW_SCALE_TRIM = 0.98;
const GROW_SHIFT_EM = 25 / 34;

const GROW_BLOOM_FLOOR = 0.35;
const GROW_BLOOM_RANGE = 0.45;
const GROW_BLOOM_PACE_MS = 1500;
const GROW_BLOOM_PACE_MAX = 1.1;
const GROW_BLOOM_SHORT = 0.85;
const GROW_BLOOM_LONG = 1.1;

const GROW_LIFT_PACE_MS = 2000;
const GROW_LIFT_FLOOR = 0.3;

const BLOCK_OR_JOINED_RE = /[\u4e00-\u9fff\u3040-\u309f\u30a0-\u30ff\uac00-\ud7af\u0590-\u08ff]/;

export interface CharGrowth {
	scale: number;
	shiftEm: number;
	rise: number;
	bloom: number;
}

function liftHeight(word: LyricWord): number {
	const held = word.end_ms - word.start_ms;
	const through = Math.min(1, Math.max(0, (held - LIFT_QUICK_MS) / (LIFT_HELD_MS - LIFT_QUICK_MS)));
	return LIFT_FLOOR + (1 - LIFT_FLOOR) * smoothstep(through);
}

/** Exact Android LyricLine.wordLift(index, positionMs) */
export function wordLift(word: LyricWord, positionMs: number): number {
	const riseMs = Math.min(RISE_MS, Math.max(RISE_MIN_MS, word.end_ms - word.start_ms));
	const rising = Math.min(1, Math.max(0, (positionMs - word.start_ms) / riseMs));
	const falling = Math.min(1, Math.max(0, 1 - (positionMs - word.end_ms) / RISE_MS));
	return liftHeight(word) * smoothstep(Math.min(rising, falling));
}

/** Exact Android LyricLine.wordFall(index, positionMs) */
export function wordFall(word: LyricWord, positionMs: number): number {
	const falling = Math.min(1, Math.max(0, 1 - (positionMs - word.end_ms) / RISE_MS));
	return liftHeight(word) * smoothstep(falling);
}

function decayRate(length: number, heldMs: number): number {
	const isLong = length > GROW_DECAY_LONG_CHARS;
	const isQuick = heldMs < GROW_DECAY_QUICK_MS;
	if (!isLong && !isQuick) return 0;
	let strength = 0;
	if (isLong) {
		strength += Math.min((length - GROW_DECAY_LONG_CHARS) / 5, 1) * GROW_DECAY_LONG;
	}
	if (isQuick) {
		const short = Math.max(0, 1 - (heldMs - GROW_DECAY_QUICK_FLOOR_MS) / 400);
		strength += short * (length > 3 ? GROW_DECAY_QUICK : GROW_DECAY_QUICK_TINY);
	}
	return Math.min(strength, GROW_DECAY_MAX);
}

/** Exact Android LyricWord.canGrow() */
export function canWordGrow(word: LyricWord): boolean {
	const text = word.text.trimEnd();
	const length = text.length;
	if (length === 0 || length > GROW_MAX_CHARS) return false;
	if (text.includes('-') || BLOCK_OR_JOINED_RE.test(text)) return false;
	const held = word.end_ms - word.start_ms;
	if (length === 1) return held >= GROW_MIN_SOLO_MS;
	if (length <= 3) return held >= GROW_MIN_SHORT_MS + (length - 2) * GROW_SHORT_STEP_MS;
	if (length === 4) return held >= GROW_MIN_FOUR_MS;
	return held >= GROW_MIN_LONG_MS && held >= length * GROW_MS_PER_CHAR;
}

/** Exact Android GrowingWord per-character wave for held vocals. */
export class GrowingWord {
	readonly startMs: number;
	readonly endMs: number;
	readonly chars: number;
	readonly restsAtMs: number;
	readonly text: string;
	private readonly scalePeak: number[];
	private readonly shiftPeak: number[];
	private readonly risePeak: number[];
	private readonly bloomPeak: number[];

	constructor(word: LyricWord) {
		this.text = word.text.trimEnd();
		this.startMs = word.start_ms;
		this.endMs = word.end_ms;
		this.chars = this.text.length;

		const held = Math.max(1, this.endMs - this.startMs);
		const earnedRaw = Math.min(1, Math.max(0, (held - GROW_RAMP_MIN_MS) / (GROW_RAMP_MAX_MS - GROW_RAMP_MIN_MS)));
		const earned = earnedRaw * earnedRaw * earnedRaw;
		const decay = decayRate(this.chars, held);

		const bloomPace = Math.min(GROW_BLOOM_PACE_MAX, held / GROW_BLOOM_PACE_MS);
		const bloomSpread = this.chars <= 3 ? GROW_BLOOM_SHORT : this.chars >= 6 ? GROW_BLOOM_LONG : 1;
		const base = this.chars <= 3 ? GROW_BASE_SHORT : GROW_BASE_LONG;
		const liftPace = Math.min(1, Math.max(GROW_LIFT_FLOOR, held / GROW_LIFT_PACE_MS));

		this.scalePeak = new Array(this.chars);
		this.shiftPeak = new Array(this.chars);
		this.risePeak = new Array(this.chars);
		this.bloomPeak = new Array(this.chars);

		for (let i = 0; i < this.chars; i++) {
			const place = this.chars > 1 ? i / (this.chars - 1) : 0;
			const reach = earned * (1 - place * decay);
			const scale = 1 + base + reach * GROW_SCALE_RANGE;
			this.scalePeak[i] = scale * GROW_SCALE_TRIM;
			this.bloomPeak[i] = (GROW_BLOOM_FLOOR + reach * GROW_BLOOM_RANGE) * bloomPace * bloomSpread;
			this.risePeak[i] = ((scale - 1) / GROW_SCALE_CEILING) * liftPace;
			const centre = (i + 0.5) / this.chars;
			this.shiftPeak[i] = (centre - 0.5) * 2 * (scale - 1) * GROW_SHIFT_EM * GROW_SCALE_TRIM;
		}

		const last = Math.max(0, this.chars - 1) * GROW_STAGGER + GROW_SPAN;
		this.restsAtMs = this.startMs + held * last;
	}

	sample(charIndex: number, positionMs: number): CharGrowth {
		const span = Math.max(1, this.endMs - this.startMs);
		const elapsed = positionMs - this.startMs - charIndex * span * GROW_STAGGER;
		const phase = Math.min(1, Math.max(0, elapsed / (span * GROW_SPAN)));
		const peakScale = this.scalePeak[charIndex];
		if (phase < GROW_IN) {
			const t = smoothstep(phase / GROW_IN);
			return {
				scale: 1 + (peakScale - 1) * t,
				shiftEm: this.shiftPeak[charIndex] * t,
				rise: this.risePeak[charIndex] * t,
				bloom: this.bloomPeak[charIndex] * t
			};
		}
		if (phase < GROW_HOLD) {
			return {
				scale: peakScale,
				shiftEm: this.shiftPeak[charIndex],
				rise: this.risePeak[charIndex],
				bloom: this.bloomPeak[charIndex]
			};
		}
		if (phase < GROW_OUT) {
			const t = smoothstep((phase - GROW_HOLD) / (GROW_OUT - GROW_HOLD));
			return {
				scale: peakScale + (1 - peakScale) * t,
				shiftEm: this.shiftPeak[charIndex] * (1 - t),
				rise: this.risePeak[charIndex] + (GROW_REST - this.risePeak[charIndex]) * t,
				bloom: this.bloomPeak[charIndex] * (1 - t)
			};
		}
		return { scale: 1, shiftEm: 0, rise: GROW_REST, bloom: 0 };
	}
}
