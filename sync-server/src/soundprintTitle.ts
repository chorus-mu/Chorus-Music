const ALLOWED_TIME_WORDS = new Set(["Morning", "Afternoon", "Evening", "Night"]);
const MAX_BODY_BYTES = 8_192;
const MAX_TRACKS = 25;
const GROQ_ENDPOINT = "https://api.groq.com/openai/v1/chat/completions";
const GROQ_MODEL = "openai/gpt-oss-20b";

export interface SoundprintTitleEnv {
  GROQ_API_KEY?: string;
}

function jsonResponse(body: Record<string, unknown>, status: number): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Cache-Control": "no-store",
    },
  });
}

function sanitizeTitle(raw: string, timeWord: string): string | null {
  const cleaned = raw
    .replace(/[\r\n]+/g, " ")
    .replace(/^["'`]+|["'`]+$/g, "")
    .replace(/[.!?;:,]+$/g, "")
    .replace(/\s+/g, " ")
    .trim();
  if (cleaned.length < 3 || cleaned.length > 56) return null;
  if (/[×]/.test(cleaned)) return null;
  if (/\b(mix|playlist|vocals|soundprint)\b/i.test(cleaned)) return null;

  const lower = cleaned.toLowerCase();
  const timeLower = timeWord.toLowerCase();
  const finalTitle = lower.startsWith(timeLower) ? cleaned : `${timeWord} ${cleaned}`;
  const words = finalTitle.split(/\s+/);
  if (words.length < 2 || words.length > 6) return null;
  return finalTitle;
}

export async function handleSoundprintTitle(
  request: Request,
  env: SoundprintTitleEnv,
): Promise<Response> {
  if (!env.GROQ_API_KEY) {
    return jsonResponse({ error: "GROQ_API_KEY not configured" }, 503);
  }

  const contentLen = Number(request.headers.get("Content-Length") ?? "0");
  if (contentLen > MAX_BODY_BYTES) {
    return jsonResponse({ error: "Payload too large" }, 413);
  }

  let body: { timeWord?: unknown; tracks?: unknown; previousTitle?: unknown };
  try {
    const text = await request.text();
    if (text.length > MAX_BODY_BYTES) {
      return jsonResponse({ error: "Payload too large" }, 413);
    }
    body = JSON.parse(text);
  } catch {
    return jsonResponse({ error: "Invalid JSON" }, 400);
  }

  const rawTimeWord = typeof body.timeWord === "string" ? body.timeWord.trim() : "Evening";
  const timeWord = ALLOWED_TIME_WORDS.has(rawTimeWord) ? rawTimeWord : "Evening";

  const tracks = Array.isArray(body.tracks)
    ? body.tracks
        .filter((t): t is string => typeof t === "string" && t.trim().length > 0)
        .map((t) => t.trim().slice(0, 120))
        .slice(0, MAX_TRACKS)
    : [];
  if (tracks.length === 0) {
    return jsonResponse({ error: "Missing tracks" }, 400);
  }

  const previousTitle =
    typeof body.previousTitle === "string" ? body.previousTitle.trim().slice(0, 60) : "";

  const systemPrompt = [
    "You name music playlists like a thoughtful human editor.",
    "Given a playlist's songs and time of day, output ONLY one cohesive, natural, evocative title of 2 to 4 words total.",
    `It MUST start with "${timeWord}".`,
    "Blend all moods present in the list (even contrasting ones like pop, sad, upbeat, or multilingual songs) into ONE smooth phrase.",
    "Forbidden: quotes, punctuation, 'x' or '×' or '&' separators, copying a single song title verbatim, or generic words like 'Mix', 'Playlist', 'Vocals', 'Vibes', 'Soundprint', or 'Songs'.",
    previousTitle ? `Do NOT repeat or closely paraphrase: "${previousTitle}".` : "",
  ]
    .filter(Boolean)
    .join(" ");

  const userPrompt = `Time of day: ${timeWord}\nTracks:\n${tracks.map((t, i) => `${i + 1}. ${t}`).join("\n")}`;

  try {
    const res = await fetch(GROQ_ENDPOINT, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${env.GROQ_API_KEY}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: GROQ_MODEL,
        temperature: 0.85,
        max_tokens: 256,
        reasoning_effort: "low",
        messages: [
          { role: "system", content: systemPrompt },
          { role: "user", content: userPrompt },
        ],
      }),
    });
    if (!res.ok) {
      return jsonResponse({ error: "Upstream error", status: res.status }, 502);
    }
    const data = (await res.json()) as {
      choices?: Array<{ message?: { content?: string } }>;
    };
    const rawTitle = data.choices?.[0]?.message?.content ?? "";
    const title = sanitizeTitle(rawTitle, timeWord);
    if (!title) {
      return jsonResponse({ error: "Invalid generated title" }, 502);
    }
    return jsonResponse({ title }, 200);
  } catch {
    return jsonResponse({ error: "Upstream request failed" }, 502);
  }
}
