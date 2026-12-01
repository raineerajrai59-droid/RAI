import dns from "node:dns/promises";
import crypto from "node:crypto";
import fs from "node:fs/promises";
import net from "node:net";
import path from "node:path";
import { getConfig } from "../config/env.js";

const SOCIAL_PLATFORMS = [
  { domain: "youtube.com", platform: "YouTube" },
  { domain: "youtu.be", platform: "YouTube" },
  { domain: "instagram.com", platform: "Instagram" },
  { domain: "facebook.com", platform: "Facebook" },
  { domain: "fb.watch", platform: "Facebook" },
  { domain: "x.com", platform: "X (Twitter)" },
  { domain: "twitter.com", platform: "X (Twitter)" },
  { domain: "tiktok.com", platform: "TikTok" },
  { domain: "t.me", platform: "Telegram" },
  { domain: "reddit.com", platform: "Reddit" },
  { domain: "linkedin.com", platform: "LinkedIn" }
];

export function detectSocialPlatform(hostname) {
  const lower = hostname.toLowerCase();
  const hit = SOCIAL_PLATFORMS.find(
    ({ domain }) => lower === domain || lower.endsWith(`.${domain}`)
  );
  return hit ? hit.platform : null;
}

export function isPrivateOrReservedIp(ip) {
  if (!net.isIP(ip)) return false;
  if (ip === "::1" || ip === "::" || ip.startsWith("fe80:") || ip.startsWith("fc") || ip.startsWith("fd")) {
    return true;
  }
  const normalized = ip.startsWith("::ffff:") ? ip.slice(7) : ip;
  const parts = normalized.split(".").map((n) => Number.parseInt(n, 10));
  if (parts.length !== 4 || parts.some((p) => Number.isNaN(p))) return false;
  const [a, b] = parts;
  return (
    a === 10 ||
    a === 127 ||
    a === 0 ||
    (a === 169 && b === 254) ||
    (a === 172 && b >= 16 && b <= 31) ||
    (a === 192 && b === 168) ||
    (a === 100 && b >= 64 && b <= 127)
  );
}

export async function validatePublicUrl(rawUrl) {
  const trimmed = String(rawUrl || "").trim();
  if (!trimmed) {
    return { valid: false, error: "URL must not be empty." };
  }

  let parsed;
  try {
    parsed = new URL(trimmed.startsWith("http://") || trimmed.startsWith("https://") ? trimmed : `https://${trimmed}`);
  } catch {
    return { valid: false, error: "Malformed URL." };
  }

  if (parsed.protocol !== "http:" && parsed.protocol !== "https:") {
    return { valid: false, error: `Unsupported URL scheme '${parsed.protocol}'. Only http and https are allowed.` };
  }

  const host = parsed.hostname.toLowerCase();
  if (!host || host === "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
    return { valid: false, error: "Local and internal network hostnames are blocked." };
  }

  if (isPrivateOrReservedIp(host)) {
    return { valid: false, error: "Private or reserved IP addresses are blocked." };
  }

  try {
    const records = await dns.lookup(host, { all: true });
    if (records.some((r) => isPrivateOrReservedIp(r.address))) {
      return { valid: false, error: "Target hostname resolved to a private or reserved IP address." };
    }
  } catch {
    return { valid: false, error: "Could not resolve target hostname via DNS." };
  }

  return {
    valid: true,
    url: parsed.toString(),
    hostname: host,
    platform: detectSocialPlatform(host) || "Web Page"
  };
}

function extractMetaTags(html) {
  const getMeta = (attr, value) => {
    const regex = new RegExp(`<meta[^>]+${attr}=["']${value}["'][^>]+content=["']([^"']+)["']`, "i");
    const revRegex = new RegExp(`<meta[^>]+content=["']([^"']+)["'][^>]+${attr}=["']${value}["']`, "i");
    return regex.exec(html)?.[1] || revRegex.exec(html)?.[1] || "";
  };
  const title = /<title[^>]*>([^<]+)<\/title>/i.exec(html)?.[1] || "";
  const ogTitle = getMeta("property", "og:title");
  const ogDesc = getMeta("property", "og:description") || getMeta("name", "description");
  const ogType = getMeta("property", "og:type");
  const ogVideo = getMeta("property", "og:video:secure_url") || getMeta("property", "og:video") || getMeta("property", "og:video:url");
  const videoTagSrc = /<video[^>]+src=["']([^"']+)["']/i.exec(html)?.[1]
    || /<source[^>]+src=["']([^"']+)["'][^>]+type=["']video\//i.exec(html)?.[1]
    || "";

  return {
    title: decodeHtmlEntities(ogTitle || title).trim(),
    description: decodeHtmlEntities(ogDesc).trim(),
    ogType: ogType.trim(),
    videoCandidate: decodeHtmlEntities(ogVideo || videoTagSrc).trim()
  };
}

function decodeHtmlEntities(str) {
  return String(str || "")
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'");
}

function isLoginOrChallengeUrl(urlStr) {
  const lower = String(urlStr || "").toLowerCase();
  return (
    lower.includes("/accounts/login") ||
    lower.includes("/login") ||
    lower.includes("/challenge") ||
    lower.includes("consent.youtube")
  );
}

function inferMediaKindFromContentType(contentType) {
  const lower = String(contentType || "").toLowerCase().split(";")[0].trim();
  if (lower.startsWith("video/") && !lower.includes("mpegurl") && !lower.includes("dash")) {
    return { kind: "video", mimeType: lower };
  }
  if (lower.startsWith("audio/")) {
    return { kind: "audio", mimeType: lower };
  }
  if (lower.startsWith("image/") && !lower.includes("svg")) {
    return { kind: "image", mimeType: lower };
  }
  return null;
}

export class LinkExtractorService {
  constructor({
    fetchImpl = globalThis.fetch,
    urlValidator = validatePublicUrl,
    tempDir = path.resolve(process.cwd(), "tmp_uploads"),
    maxMediaBytes = getConfig().maxVideoBytes
  } = {}) {
    this.fetchImpl = fetchImpl;
    this.urlValidator = urlValidator;
    this.tempDir = tempDir;
    this.maxMediaBytes = maxMediaBytes;
  }

  async retrieveAccessibleContent(rawUrl) {
    const check = await this.urlValidator(rawUrl);
    if (!check.valid) {
      return {
        valid: false,
        accessible: false,
        accessMode: "invalid",
        fullVideoAnalyzed: false,
        error: check.error,
        platform: null,
        contentType: "Invalid URL"
      };
    }

    const { url, platform } = check;

    // 1. Permitted public YouTube handling: try oEmbed metadata + optional public captions (never bypass auth/DRM)
    if (platform === "YouTube") {
      const ytOutcome = await this.retrievePublicYouTubeContent(url);
      if (ytOutcome) return ytOutcome;
    }

    // 2. Fetch target URL safely (detecting direct permitted media streams or public HTML metadata/og:video)
    try {
      const resp = await this.fetchWithTimeout(url, 10000, {
        headers: {
          "User-Agent": "RAI-Awareness-Inspector/1.0 (+public-content-check)"
        }
      });

      const finalUrl = resp.url || url;
      if (finalUrl !== url) {
        const redirectCheck = await this.urlValidator(finalUrl);
        if (!redirectCheck.valid) {
          return {
            valid: false,
            accessible: false,
            accessMode: "blocked",
            fullVideoAnalyzed: false,
            error: redirectCheck.error,
            platform,
            contentType: "Blocked Redirect"
          };
        }
      }

      if (resp.status === 401 || resp.status === 403 || isLoginOrChallengeUrl(finalUrl)) {
        return this.buildInaccessibleResult({
          url,
          platform,
          contentType: `${platform} Link (Login / Access Restricted)`,
          reason: `${platform} requires authentication or restricts automated retrieval for this link. Actual video/audio content could not be downloaded without bypassing platform access controls.`
        });
      }

      if (!resp.ok) {
        return this.buildInaccessibleResult({
          url,
          platform,
          contentType: `${platform} Link (HTTP ${resp.status})`,
          reason: `Could not retrieve content from ${platform} (HTTP ${resp.status}). The item may be private, deleted, or rate-limited.`
        });
      }

      const contentTypeHeader = resp.headers.get("content-type") || "";
      const directMedia = inferMediaKindFromContentType(contentTypeHeader);

      // 2a. Direct public video / audio / image file URL
      if (directMedia) {
        const downloaded = await this.saveResponseToTempFile(resp, directMedia.mimeType, finalUrl);
        if (downloaded) {
          return {
            valid: true,
            accessible: true,
            accessMode: directMedia.kind === "video" ? "full_video" : `full_${directMedia.kind}`,
            fullVideoAnalyzed: directMedia.kind === "video",
            url,
            platform,
            contentType: `Direct Public ${directMedia.kind.toUpperCase()} (${directMedia.mimeType})`,
            mediaTempPath: downloaded.filePath,
            mediaKind: directMedia.kind,
            mimeType: directMedia.mimeType,
            originalName: downloaded.originalName,
            limitationNote: `Retrieved the actual public ${directMedia.kind} stream directly from the URL for full Gemini multimodal analysis.`
          };
        }
        return this.buildInaccessibleResult({
          url,
          platform,
          contentType: `${platform} Media Link`,
          reason: `The remote ${directMedia.kind} file could not be downloaded safely or exceeds the size limit (${Math.round(this.maxMediaBytes / (1024 * 1024))} MB).`
        });
      }

      const lowerCt = contentTypeHeader.toLowerCase();
      if (!lowerCt.includes("text/html") && !lowerCt.includes("text/plain")) {
        return this.buildInaccessibleResult({
          url,
          platform,
          contentType: `${platform} Link`,
          reason: `URL returned non-analyzable content (${contentTypeHeader || "binary"}).`
        });
      }

      const rawHtml = (await resp.text()).slice(0, 524288);
      const meta = extractMetaTags(rawHtml);

      // 2b. Check if public HTML exposes a direct non-DRM video stream via og:video / <video>
      if (meta.videoCandidate && !meta.videoCandidate.toLowerCase().includes(".m3u8")) {
        const downloadedVideo = await this.tryDownloadPublicVideoCandidate(meta.videoCandidate, url);
        if (downloadedVideo) {
          return {
            valid: true,
            accessible: true,
            accessMode: "full_video",
            fullVideoAnalyzed: true,
            url,
            platform,
            contentType: `${platform} Public Video`,
            mediaTempPath: downloadedVideo.filePath,
            mediaKind: "video",
            mimeType: downloadedVideo.mimeType,
            originalName: downloadedVideo.originalName,
            extractedContextText: [meta.title && `Title: ${meta.title}`, meta.description && `Caption: ${meta.description}`]
              .filter(Boolean)
              .join("\n"),
            limitationNote: `Retrieved the publicly exposed video stream from ${platform} for full Gemini visual & audio analysis.`
          };
        }
      }

      // 2c. For Instagram/TikTok/Facebook: if no actual media stream was exposed, be explicit that the reel/video itself is inaccessible
      const isShortVideoPlatform = ["Instagram", "TikTok", "Facebook"].includes(platform);
      if (isShortVideoPlatform || (!meta.title && !meta.description)) {
        const metadataHint = [meta.title && `Page Title: ${meta.title}`, meta.description && `Public Snippet: ${meta.description}`]
          .filter(Boolean)
          .join(" | ");
        return this.buildInaccessibleResult({
          url,
          platform,
          contentType: `${platform} Post / Video Link (Inaccessible Media)`,
          reason:
            `${platform} did not expose a publicly accessible video stream for automated retrieval (login wall or platform restriction).` +
            (metadataHint ? ` Only minimal page header text was visible, which is NOT enough to analyze the actual video.` : "")
        });
      }

      const combined = [
        meta.title ? `Title: ${meta.title}` : "",
        meta.description ? `Description: ${meta.description}` : "",
        `Source URL: ${url}`
      ].filter(Boolean).join("\n");

      return {
        valid: true,
        accessible: true,
        accessMode: "metadata_only",
        fullVideoAnalyzed: false,
        url,
        platform,
        contentType: `${platform} Public Webpage Metadata`,
        extractedText: combined,
        limitationNote: `Metadata-only analysis (${meta.ogType || "webpage"} title/description). No playable video/audio stream was accessible.`
      };
    } catch (err) {
      return this.buildInaccessibleResult({
        url,
        platform,
        contentType: `${platform} Link`,
        reason: `Unable to reach ${platform} (${err?.message || "network timeout"}).`
      });
    }
  }

  async retrievePublicYouTubeContent(url) {
    let oembedData = null;
    try {
      const oembedUrl = `https://www.youtube.com/oembed?url=${encodeURIComponent(url)}&format=json`;
      const resp = await this.fetchWithTimeout(oembedUrl, 8000);
      if (resp.ok) {
        oembedData = await resp.json();
      }
    } catch {
      oembedData = null;
    }

    // Attempt permitted public caption text retrieval only if publicly exposed in watch HTML
    const transcript = await this.tryFetchPublicYouTubeCaptions(url);
    if (!oembedData && !transcript) return null;

    const lines = [];
    if (oembedData?.title) lines.push(`YouTube Video Title: ${oembedData.title}`);
    if (oembedData?.author_name) lines.push(`Channel / Author: ${oembedData.author_name}`);
    lines.push(`URL: ${url}`);

    if (transcript) {
      lines.push(`\nPublic Spoken Transcript / Captions:\n${transcript}`);
      return {
        valid: true,
        accessible: true,
        accessMode: "transcript_based",
        fullVideoAnalyzed: false,
        url,
        platform: "YouTube",
        contentType: "YouTube Transcript + Metadata",
        extractedText: lines.join("\n"),
        limitationNote: "Transcript-based analysis using publicly available YouTube captions and oEmbed metadata. Visual video scenes and tone of voice were NOT analyzed; upload the video file for full multimodal analysis."
      };
    }

    return {
      valid: true,
      accessible: true,
      accessMode: "metadata_only",
      fullVideoAnalyzed: false,
      url,
      platform: "YouTube",
      contentType: "Public Video Metadata (YouTube oEmbed)",
      extractedText: lines.join("\n"),
      limitationNote: "Metadata-only analysis (YouTube title and channel from public oEmbed). Neither the video stream nor a public transcript could be retrieved; upload the video directly for full visual & spoken analysis."
    };
  }

  async tryFetchPublicYouTubeCaptions(url) {
    try {
      const watchResp = await this.fetchWithTimeout(url, 8000, {
        headers: { "User-Agent": "RAI-Awareness-Inspector/1.0 (+public-captions)" }
      });
      if (!watchResp.ok) return null;
      const html = (await watchResp.text()).slice(0, 600000);
      const match = /"captionTracks":(\[[^\]]+\])/.exec(html);
      if (!match?.[1]) return null;
      const tracks = JSON.parse(match[1]);
      if (!Array.isArray(tracks) || tracks.length === 0) return null;

      const preferred = tracks.find((t) => String(t.languageCode || "").startsWith("en")) || tracks[0];
      if (!preferred?.baseUrl) return null;

      const captionCheck = await this.urlValidator(preferred.baseUrl);
      if (!captionCheck.valid) return null;

      const capResp = await this.fetchWithTimeout(preferred.baseUrl, 6000);
      if (!capResp.ok) return null;
      const xml = await capResp.text();
      const snippets = [...xml.matchAll(/<text[^>]*>([\s\S]*?)<\/text>/g)]
        .map((m) => decodeHtmlEntities(m[1]).replace(/\s+/g, " ").trim())
        .filter(Boolean);
      const joined = snippets.join(" ").trim();
      return joined.length >= 20 ? joined.slice(0, 15000) : null;
    } catch {
      return null;
    }
  }

  async tryDownloadPublicVideoCandidate(candidateRawUrl, pageUrl) {
    try {
      const resolved = new URL(candidateRawUrl, pageUrl).toString();
      const check = await this.urlValidator(resolved);
      if (!check.valid) return null;

      const resp = await this.fetchWithTimeout(resolved, 20000, {
        headers: { "User-Agent": "RAI-Awareness-Inspector/1.0 (+public-media)" }
      });
      if (!resp.ok) return null;

      const media = inferMediaKindFromContentType(resp.headers.get("content-type"));
      if (!media || media.kind !== "video") return null;

      return await this.saveResponseToTempFile(resp, media.mimeType, resolved);
    } catch {
      return null;
    }
  }

  async saveResponseToTempFile(resp, mimeType, sourceUrl) {
    try {
      const lenHeader = Number.parseInt(resp.headers.get("content-length") || "0", 10);
      if (lenHeader > this.maxMediaBytes) return null;

      await fs.mkdir(this.tempDir, { recursive: true });
      const urlPath = (() => {
        try {
          return new URL(sourceUrl).pathname;
        } catch {
          return "";
        }
      })();
      const rawBase = path.basename(urlPath || "public-media") || "public-media";
      const extFromMime = mimeType.split("/")[1]?.split("+")[0]?.replace(/[^a-z0-9]/gi, "") || "mp4";
      const fileName = rawBase.includes(".") ? rawBase : `${rawBase}.${extFromMime}`;
      const outPath = path.join(this.tempDir, `link_${crypto.randomUUID()}_${fileName.replace(/[^a-zA-Z0-9._-]/g, "_")}`);

      const buf = Buffer.from(await resp.arrayBuffer());
      if (buf.length === 0 || buf.length > this.maxMediaBytes) {
        return null;
      }
      await fs.writeFile(outPath, buf);
      return { filePath: outPath, originalName: fileName, mimeType, sizeBytes: buf.length };
    } catch {
      return null;
    }
  }

  buildInaccessibleResult({ url, platform, contentType, reason }) {
    return {
      valid: true,
      accessible: false,
      accessMode: "inaccessible",
      fullVideoAnalyzed: false,
      url,
      platform,
      contentType,
      reason,
      alternatives: [
        "Download or save the video to your device and analyze it with 'Upload Video for Analysis'.",
        "Share the actual video file directly from your gallery or downloads into RAI.",
        "Copy and paste the post caption, comments, or spoken transcript manually into RAI."
      ]
    };
  }

  async fetchWithTimeout(url, timeoutMs, options = {}) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      return await this.fetchImpl(url, { ...options, signal: controller.signal, redirect: "follow" });
    } finally {
      clearTimeout(timer);
    }
  }
}
