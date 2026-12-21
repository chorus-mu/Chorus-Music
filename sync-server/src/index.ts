import { PairDO, RoomDO, randomCode, type Env } from "./room";

export { PairDO, RoomDO };

async function sha256Hex(input: string): Promise<string> {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(input));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function sendJson(ws: WebSocket, payload: unknown): void {
  try {
    ws.send(JSON.stringify(payload));
  } catch {
    // Socket already closed.
  }
}

function bridgeWebSocket(client: WebSocket, upstream: WebSocket, firstRaw?: string): void {
  upstream.accept();
  if (firstRaw) {
    try {
      upstream.send(firstRaw);
    } catch {
      client.close(1011, "upstream error");
      return;
    }
  }

  client.addEventListener("message", (evt) => {
    try {
      upstream.send(evt.data);
    } catch {
      // ignore
    }
  });
  upstream.addEventListener("message", (evt) => {
    try {
      client.send(evt.data);
    } catch {
      // ignore
    }
  });

  const closeBoth = (code?: number, reason?: string) => {
    try {
      client.close(code ?? 1000, reason);
    } catch {
      // ignore
    }
    try {
      upstream.close(code ?? 1000, reason);
    } catch {
      // ignore
    }
  };
  client.addEventListener("close", (e) => closeBoth(e.code, e.reason));
  upstream.addEventListener("close", (e) => closeBoth(e.code, e.reason));
  client.addEventListener("error", () => closeBoth(1011, "client error"));
  upstream.addEventListener("error", () => closeBoth(1011, "upstream error"));
}

async function openRoomSocket(env: Env, key: string, roomCodeHint = ""): Promise<WebSocket | null> {
  const id = env.ROOM_DO.idFromName(key);
  const stub = env.ROOM_DO.get(id);
  const url = roomCodeHint
    ? `https://room/ws?room=${encodeURIComponent(roomCodeHint)}`
    : "https://room/ws";
  const res = await stub.fetch(url, { headers: { Upgrade: "websocket" } });
  return res.webSocket ?? null;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);

    if (url.pathname === "/health" || url.pathname === "/") {
      return Response.json({
        ok: true,
        service: "chorus-sync",
        ws: "/ws",
      });
    }

    if (url.pathname !== "/ws") {
      return new Response("not found", { status: 404 });
    }
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("expected websocket", { status: 426 });
    }

    // Fast path: direct DO routing when client passes ?room= or ?link=.
    const directRoom = url.searchParams.get("room");
    if (directRoom) {
      const code = directRoom.toUpperCase();
      const id = env.ROOM_DO.idFromName(`lt:${code}`);
      return env.ROOM_DO.get(id).fetch(request);
    }
    const directLink = url.searchParams.get("link");
    if (directLink) {
      const id = env.ROOM_DO.idFromName(`link:${directLink}`);
      return env.ROOM_DO.get(id).fetch(request);
    }

    // Standard single-URL /ws mode (exact listen-protocol compatibility).
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    server.accept();

    let attached = false;
    const onFirstMessage = async (evt: MessageEvent) => {
      if (typeof evt.data !== "string") return;
      let msg: Record<string, unknown>;
      try {
        msg = JSON.parse(evt.data) as Record<string, unknown>;
      } catch {
        sendJson(server, { type: "error", code: "bad_json", message: "Invalid JSON" });
        return;
      }

      if (msg.type === "ping") {
        sendJson(server, { type: "pong" });
        return;
      }

      if (msg.type === "pair_claim") {
        const code = typeof msg.code === "string" ? msg.code.trim().toUpperCase() : "";
        if (!code) {
          sendJson(server, { type: "error", code: "invalid_code", message: "Pairing code required" });
          return;
        }
        const id = env.PAIR_DO.idFromName(code);
        const res = await env.PAIR_DO.get(id).fetch("https://pair/claim", { method: "POST" });
        if (!res.ok) {
          sendJson(server, { type: "error", code: "invalid_code", message: "Pairing code expired or invalid" });
          return;
        }
        const body = (await res.json()) as { secret: string };
        sendJson(server, { type: "paired", secret: body.secret });
        return;
      }

      if (attached) return;

      let roomKey = "";
      let roomCodeHint = "";
      if (msg.type === "create_room") {
        roomCodeHint = randomCode(6);
        roomKey = `lt:${roomCodeHint}`;
      } else if (msg.type === "join_room") {
        const code = typeof msg.room_code === "string" ? msg.room_code.trim().toUpperCase() : "";
        if (!code) {
          sendJson(server, { type: "join_rejected", reason: "Room code required" });
          return;
        }
        roomKey = `lt:${code}`;
      } else if (msg.type === "reconnect") {
        const token = typeof msg.session_token === "string" ? msg.session_token : "";
        const dot = token.indexOf(".");
        if (dot <= 0) {
          sendJson(server, { type: "error", code: "invalid_session", message: "Invalid session token" });
          return;
        }
        roomKey = `lt:${token.slice(0, dot).toUpperCase()}`;
      } else if (msg.type === "join_link") {
        const secret = typeof msg.secret === "string" ? msg.secret : "";
        if (secret.length < 16) {
          sendJson(server, { type: "error", code: "invalid_secret", message: "Invalid link secret" });
          return;
        }
        roomKey = `link:${await sha256Hex(secret)}`;
      } else {
        sendJson(server, { type: "error", code: "not_joined", message: "Expected room or link handshake" });
        return;
      }

      attached = true;
      server.removeEventListener("message", onFirstMessage);
      const upstream = await openRoomSocket(env, roomKey, roomCodeHint);
      if (!upstream) {
        sendJson(server, { type: "error", code: "internal", message: "Unable to open room" });
        server.close(1011, "room unavailable");
        return;
      }
      bridgeWebSocket(server, upstream, evt.data);
    };

    server.addEventListener("message", onFirstMessage);
    return new Response(null, { status: 101, webSocket: client });
  },
};
