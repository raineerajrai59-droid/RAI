import multer from "multer";
import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import { getConfig } from "../config/env.js";

const UPLOAD_DIR = path.resolve(process.cwd(), "tmp_uploads");

const VIDEO_MIMES = new Set(["video/mp4", "video/quicktime", "video/webm", "video/x-m4v", "video/3gpp"]);
const VIDEO_EXTS = new Set([".mp4", ".mov", ".webm", ".m4v", ".3gp"]);

const AUDIO_MIMES = new Set([
  "audio/mpeg",
  "audio/mp3",
  "audio/wav",
  "audio/x-wav",
  "audio/mp4",
  "audio/m4a",
  "audio/aac",
  "audio/ogg",
  "audio/webm"
]);
const AUDIO_EXTS = new Set([".mp3", ".wav", ".m4a", ".aac", ".ogg", ".opus"]);

const IMAGE_MIMES = new Set(["image/jpeg", "image/jpg", "image/png", "image/webp"]);
const IMAGE_EXTS = new Set([".jpg", ".jpeg", ".png", ".webp"]);

function ensureUploadDir() {
  fs.mkdirSync(UPLOAD_DIR, { recursive: true });
}

const storage = multer.diskStorage({
  destination: (_req, _file, cb) => {
    ensureUploadDir();
    cb(null, UPLOAD_DIR);
  },
  filename: (_req, file, cb) => {
    const ext = path.extname(file.originalname || "").toLowerCase().replace(/[^a-z0-9.]/g, "");
    cb(null, `${crypto.randomUUID()}${ext || ".bin"}`);
  }
});

export function createVideoUploadMiddleware() {
  const cfg = getConfig();
  return multer({
    storage,
    limits: { fileSize: cfg.maxVideoBytes, files: 1 },
    fileFilter: (_req, file, cb) => {
      const mime = (file.mimetype || "").toLowerCase();
      const ext = path.extname(file.originalname || "").toLowerCase();
      if (VIDEO_MIMES.has(mime) || VIDEO_EXTS.has(ext)) {
        cb(null, true);
      } else {
        cb(new multer.MulterError("LIMIT_UNEXPECTED_FILE", `Unsupported video format (${mime || ext || "unknown"}). Supported: MP4, MOV, WEBM.`));
      }
    }
  }).single("file");
}

export function createMediaUploadMiddleware() {
  const cfg = getConfig();
  return multer({
    storage,
    limits: { fileSize: cfg.maxMediaBytes, files: 1 },
    fileFilter: (_req, file, cb) => {
      const mime = (file.mimetype || "").toLowerCase();
      const ext = path.extname(file.originalname || "").toLowerCase();
      const ok =
        AUDIO_MIMES.has(mime) || AUDIO_EXTS.has(ext) ||
        IMAGE_MIMES.has(mime) || IMAGE_EXTS.has(ext);
      if (ok) {
        cb(null, true);
      } else {
        cb(new multer.MulterError("LIMIT_UNEXPECTED_FILE", `Unsupported media format (${mime || ext || "unknown"}). Supported: MP3, WAV, M4A, AAC, OGG, JPG, PNG, WEBP.`));
      }
    }
  }).single("file");
}

export function inferMediaKind(mimeType, originalName) {
  const mime = (mimeType || "").toLowerCase();
  const ext = path.extname(originalName || "").toLowerCase();
  if (mime.startsWith("video/") || VIDEO_EXTS.has(ext)) return "video";
  if (mime.startsWith("audio/") || AUDIO_EXTS.has(ext)) return "audio";
  return "image";
}

export function normalizeMimeType(mimeType, originalName, mediaKind) {
  const mime = (mimeType || "").toLowerCase();
  if (mime && mime !== "application/octet-stream") return mime;
  const ext = path.extname(originalName || "").toLowerCase();
  const map = {
    ".mp4": "video/mp4",
    ".mov": "video/quicktime",
    ".webm": "video/webm",
    ".mp3": "audio/mpeg",
    ".wav": "audio/wav",
    ".m4a": "audio/mp4",
    ".aac": "audio/aac",
    ".ogg": "audio/ogg",
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".png": "image/png",
    ".webp": "image/webp"
  };
  return map[ext] || (mediaKind === "video" ? "video/mp4" : mediaKind === "audio" ? "audio/mp4" : "image/jpeg");
}
