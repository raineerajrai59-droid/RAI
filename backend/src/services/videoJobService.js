import crypto from "node:crypto";
import fs from "node:fs/promises";

export class VideoJobService {
  constructor({ geminiService, ttlMs = 30 * 60 * 1000 } = {}) {
    this.geminiService = geminiService;
    this.ttlMs = ttlMs;
    this.jobs = new Map();
    this.activeHashes = new Map();
  }

  async createVideoJob({ filePath, mimeType, originalName, mediaKind = "video", userNotes = "" }) {
    this.pruneExpired();

    const fileHash = await this.computeSha256(filePath);
    const dedupeKey = `${mediaKind}:${fileHash}:${String(userNotes || "").trim()}`;
    const existingJobId = this.activeHashes.get(dedupeKey);
    if (existingJobId) {
      const existing = this.jobs.get(existingJobId);
      if (existing && (existing.status === "QUEUED" || existing.status === "RUNNING")) {
        // Duplicate active job request: clean up redundant multer upload and return existing job
        await fs.unlink(filePath).catch(() => {});
        console.info(`[RAI][job:${existingJobId}] Deduplicated concurrent upload`, { mediaKind, originalName });
        return { job: this.toPublicStatus(existing), deduplicated: true };
      }
    }

    const jobId = crypto.randomUUID();
    const now = Date.now();
    const job = {
      jobId,
      dedupeKey,
      status: "QUEUED",
      stage: "UPLOADING",
      progressPercent: 10,
      stageMessage: "Video received by RAI backend. Preparing Gemini File API upload...",
      createdAt: now,
      updatedAt: now,
      elapsedMs: 0,
      result: null,
      error: null,
      code: null,
      statusCode: null,
      retryAfterSeconds: null
    };

    this.jobs.set(jobId, job);
    this.activeHashes.set(dedupeKey, jobId);

    // Run processing asynchronously so the HTTP POST completes cleanly after upload
    this.runJobInBackground(job, { filePath, mimeType, originalName, mediaKind, userNotes });

    return { job: this.toPublicStatus(job), deduplicated: false };
  }

  getJob(jobId) {
    this.pruneExpired();
    const job = this.jobs.get(jobId);
    if (!job) return null;
    return this.toPublicStatus(job);
  }

  runJobInBackground(job, { filePath, mimeType, originalName, mediaKind, userNotes }) {
    Promise.resolve()
      .then(async () => {
        job.status = "RUNNING";
        this.updateProgress(job, {
          stage: "UPLOADING_TO_GEMINI",
          progressPercent: 25,
          stageMessage: "Uploading media stream to Google Gemini File API..."
        });

        const analysisResult = await this.geminiService.analyzeUploadedMedia({
          filePath,
          mimeType,
          originalName,
          mediaKind,
          userNotes,
          jobId: job.jobId,
          onStageChange: ({ stage, progressPercent, message }) => {
            this.updateProgress(job, { stage, progressPercent, stageMessage: message });
          }
        });

        job.status = "COMPLETED";
        job.stage = "COMPLETED";
        job.progressPercent = 100;
        job.stageMessage = "Analysis report ready.";
        job.updatedAt = Date.now();
        job.elapsedMs = job.updatedAt - job.createdAt;
        job.result = {
          success: true,
          provider: "Google Gemini Multimodal (Backend)",
          model: analysisResult.model,
          cached: analysisResult.cached,
          report: analysisResult.report
        };

        console.info(`[RAI][job:${job.jobId}] Completed`, {
          elapsedMs: job.elapsedMs,
          model: analysisResult.model,
          cached: analysisResult.cached
        });
      })
      .catch((err) => {
        job.status = "FAILED";
        job.stage = "FAILED";
        job.updatedAt = Date.now();
        job.elapsedMs = job.updatedAt - job.createdAt;
        job.error = err?.message || "Video analysis failed on the RAI backend.";
        job.code = err?.code || "GEMINI_ERROR";
        job.statusCode = err?.statusCode || 502;
        job.retryAfterSeconds = err?.retryAfterSeconds ?? null;
        job.stageMessage = job.error;

        console.warn(`[RAI][job:${job.jobId}] Failed`, {
          elapsedMs: job.elapsedMs,
          code: job.code,
          statusCode: job.statusCode
        });
      })
      .finally(async () => {
        if (this.activeHashes.get(job.dedupeKey) === job.jobId) {
          this.activeHashes.delete(job.dedupeKey);
        }
        await fs.unlink(filePath).catch(() => {});
      });
  }

  updateProgress(job, { stage, progressPercent, stageMessage }) {
    job.stage = stage;
    job.progressPercent = progressPercent;
    job.stageMessage = stageMessage;
    job.updatedAt = Date.now();
    job.elapsedMs = job.updatedAt - job.createdAt;
  }

  toPublicStatus(job) {
    return {
      success: true,
      jobId: job.jobId,
      status: job.status,
      stage: job.stage,
      progressPercent: job.progressPercent,
      stageMessage: job.stageMessage,
      elapsedMs: Date.now() - job.createdAt,
      updatedAt: job.updatedAt,
      result: job.status === "COMPLETED" ? job.result : null,
      error: job.status === "FAILED" ? job.error : null,
      code: job.status === "FAILED" ? job.code : null,
      statusCode: job.status === "FAILED" ? job.statusCode : null,
      retryAfterSeconds: job.status === "FAILED" ? job.retryAfterSeconds : null
    };
  }

  async computeSha256(filePath) {
    const hash = crypto.createHash("sha256");
    const data = await fs.readFile(filePath);
    hash.update(data);
    return hash.digest("hex");
  }

  pruneExpired() {
    const now = Date.now();
    for (const [id, job] of this.jobs.entries()) {
      if ((job.status === "COMPLETED" || job.status === "FAILED") && now - job.updatedAt > this.ttlMs) {
        this.jobs.delete(id);
      }
    }
  }
}
