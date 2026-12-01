import dotenv from "dotenv";

dotenv.config();

export function getConfig() {
  const apiKey = (process.env.GEMINI_API_KEY || process.env.GOOGLE_API_KEY || "").trim();
  const model = (process.env.GEMINI_MODEL || "gemini-3.5-flash").trim();
  const fallbackModels = (process.env.GEMINI_FALLBACK_MODELS || "gemini-3-flash-preview,gemini-3.8-flash")
    .split(",")
    .map((m) => m.trim())
    .filter((m) => m && m !== model);

  const port = Number.parseInt(process.env.PORT || "8787", 10);
  const maxVideoMb = Number.parseInt(process.env.MAX_VIDEO_MB || "100", 10);
  const maxMediaMb = Number.parseInt(process.env.MAX_MEDIA_MB || "25", 10);
  const cacheTtlMs = Number.parseInt(process.env.CACHE_TTL_MS || String(15 * 60 * 1000), 10);
  const geminiTimeoutMs = Number.parseInt(process.env.GEMINI_TIMEOUT_MS || "90000", 10);
  const uploadTimeoutMs = Number.parseInt(process.env.GEMINI_UPLOAD_TIMEOUT_MS || "60000", 10);
  const processingTimeoutMs = Number.parseInt(process.env.GEMINI_PROCESSING_TIMEOUT_MS || "120000", 10);
  const generationTimeoutMs = Number.parseInt(process.env.GEMINI_GENERATION_TIMEOUT_MS || String(geminiTimeoutMs), 10);

  return {
    apiKey,
    isConfigured: apiKey.length > 0,
    model,
    fallbackModels,
    port: Number.isFinite(port) ? port : 8787,
    maxVideoBytes: (Number.isFinite(maxVideoMb) ? maxVideoMb : 100) * 1024 * 1024,
    maxMediaBytes: (Number.isFinite(maxMediaMb) ? maxMediaMb : 25) * 1024 * 1024,
    cacheTtlMs: Number.isFinite(cacheTtlMs) ? cacheTtlMs : 15 * 60 * 1000,
    geminiTimeoutMs: Number.isFinite(geminiTimeoutMs) ? geminiTimeoutMs : 90000,
    uploadTimeoutMs: Number.isFinite(uploadTimeoutMs) ? uploadTimeoutMs : 60000,
    processingTimeoutMs: Number.isFinite(processingTimeoutMs) ? processingTimeoutMs : 120000,
    generationTimeoutMs: Number.isFinite(generationTimeoutMs) ? generationTimeoutMs : 90000
  };
}
