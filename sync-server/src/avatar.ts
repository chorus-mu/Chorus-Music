import { DurableObject } from "cloudflare:workers";

const MAX_AVATAR_BYTES = 65_536;
const ALLOWED_TYPES = new Set([
  "image/jpeg",
  "image/jpg",
  "image/png",
  "image/webp",
  "image/gif",
]);

interface StoredAvatar {
  contentType: string;
  bytes: ArrayBuffer;
  updatedAt: number;
}

function parseDataUrl(raw: string): { contentType: string; bytes: Uint8Array } | null {
  const m = raw.trim().match(/^data:(image\/(?:jpeg|jpg|png|webp|gif));base64,([A-Za-z0-9+/=]+)$/i);
  if (!m) return null;
  const contentType = m[1].toLowerCase() === "image/jpg" ? "image/jpeg" : m[1].toLowerCase();
  if (!ALLOWED_TYPES.has(contentType)) return null;
  const b64 = m[2];
  if (b64.length > Math.ceil((MAX_AVATAR_BYTES * 4) / 3) + 16) return null;
  const bin = atob(b64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  if (bytes.byteLength === 0 || bytes.byteLength > MAX_AVATAR_BYTES) return null;
  return { contentType, bytes };
}

function hasValidImageMagic(bytes: Uint8Array, contentType: string): boolean {
  if (bytes.byteLength < 12) return false;
  if (contentType === "image/jpeg") {
    return bytes[0] === 0xff && bytes[1] === 0xd8 && bytes[2] === 0xff;
  }
  if (contentType === "image/png") {
    return bytes[0] === 0x89 && bytes[1] === 0x50 && bytes[2] === 0x4e && bytes[3] === 0x47;
  }
  if (contentType === "image/gif") {
    return bytes[0] === 0x47 && bytes[1] === 0x49 && bytes[2] === 0x46 && bytes[3] === 0x38;
  }
  if (contentType === "image/webp") {
    return (
      bytes[0] === 0x52 && bytes[1] === 0x49 && bytes[2] === 0x46 && bytes[3] === 0x46 &&
      bytes[8] === 0x57 && bytes[9] === 0x45 && bytes[10] === 0x42 && bytes[11] === 0x50
    );
  }
  return false;
}

export class AvatarDO extends DurableObject {
  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const userId = url.searchParams.get("userId") ?? "";

    if (request.method === "GET") {
      const stored = await this.ctx.storage.get<StoredAvatar>("avatar");
      if (!stored || !stored.bytes) {
        return new Response("not found", { status: 404 });
      }
      return new Response(stored.bytes, {
        status: 200,
        headers: {
          "Content-Type": stored.contentType || "image/jpeg",
          "X-Content-Type-Options": "nosniff",
          "Cache-Control": "public, max-age=86400",
        },
      });
    }

    if (request.method === "DELETE") {
      await this.ctx.storage.delete("avatar");
      return Response.json({ ok: true });
    }

    if (request.method === "POST") {
      const ctype = (request.headers.get("Content-Type") ?? "").toLowerCase();
      let contentType = "image/jpeg";
      let bytes: Uint8Array | null = null;

      if (ctype.includes("application/json")) {
        const body = (await request.json().catch(() => null)) as { dataUrl?: string } | null;
        const parsed = typeof body?.dataUrl === "string" ? parseDataUrl(body.dataUrl) : null;
        if (!parsed) {
          return Response.json({ error: "invalid_avatar" }, { status: 400 });
        }
        contentType = parsed.contentType;
        bytes = parsed.bytes;
      } else {
        const baseMime = ctype.split(";")[0].trim();
        if (!ALLOWED_TYPES.has(baseMime)) {
          return Response.json({ error: "unsupported_media_type" }, { status: 415 });
        }
        const buf = new Uint8Array(await request.arrayBuffer());
        if (buf.byteLength === 0 || buf.byteLength > MAX_AVATAR_BYTES) {
          return Response.json({ error: "avatar_too_large" }, { status: 413 });
        }
        contentType = baseMime === "image/jpg" ? "image/jpeg" : baseMime;
        bytes = buf;
      }

      if (!bytes || !hasValidImageMagic(bytes, contentType)) {
        return Response.json({ error: "invalid_image_signature" }, { status: 400 });
      }

      const updatedAt = Date.now();
      await this.ctx.storage.put<StoredAvatar>("avatar", {
        contentType,
        bytes: bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer,
        updatedAt,
      });

      return Response.json({
        ok: true,
        avatarUrl: `/avatar/${encodeURIComponent(userId)}?v=${updatedAt}`,
        updatedAt,
      });
    }

    return new Response("method not allowed", { status: 405 });
  }
}
