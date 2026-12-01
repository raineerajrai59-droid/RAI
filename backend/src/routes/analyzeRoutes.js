import express from "express";
import fs from "node:fs/promises";
import multer from "multer";
import {
  createMediaUploadMiddleware,
  createVideoUploadMiddleware,
  inferMediaKind,
  normalizeMimeType
} from "../middleware/uploadValidation.js";
import { GeminiServiceError } from "../services/geminiService.js";
import { VideoJobService } from "../services/videoJobService.js";

export function createAnalyzeRouter({
  geminiService,
  linkExtractorService,
  videoJobService = new VideoJobService({ geminiService })
}) {
  const router = express.Router();

  router.get("/health", (_req, res) => {
    const status = geminiService.getStatus();
    res.json({
      status: "ok",
      geminiConfigured: status.configured,
      model: status.model,
      sdk: status.sdk
    });
  });

  router.post("/analyze/text", async (req, res, next) => {
    try {
      const { text, platform, contentType, additionalContext } = req.body || {};
      const result = await geminiService.analyzeText({
        text,
        platform: platform || "Direct Input",
        contentType: contentType || "Text",
        additionalContext: additionalContext || ""
      });
      res.json({
        success: true,
        provider: "Google Gemini (Backend)",
        model: result.model,
        cached: result.cached,
        report: result.report
      });
    } catch (err) {
      next(err);
    }
  });

  router.post("/analyze/notification", async (req, res, next) => {
    try {
      const { appPackage, title, text } = req.body || {};
      const result = await geminiService.analyzeNotification({ appPackage, title, text });
      res.json({
        success: true,
        provider: "Google Gemini (Backend)",
        model: result.model,
        cached: result.cached,
        analysis: result.analysis
      });
    } catch (err) {
      next(err);
    }
  });

  router.post("/analyze/link", async (req, res, next) => {
    try {
      const { url, userNotes } = req.body || {};
      const extraction = await linkExtractorService.retrieveAccessibleContent(url);

      if (!extraction.valid) {
        return res.status(400).json({
          success: false,
          code: "INVALID_URL",
          accessible: false,
          error: extraction.error
        });
      }

      if (!extraction.accessible) {
        return res.json({
          success: true,
          accessible: false,
          accessMode: extraction.accessMode || "inaccessible",
          fullVideoAnalyzed: false,
          url: extraction.url,
          platform: extraction.platform,
          contentType: extraction.contentType,
          reason: extraction.reason,
          alternatives: extraction.alternatives || []
        });
      }

      if (extraction.mediaTempPath) {
        try {
          const aiMediaResult = await geminiService.analyzeUploadedMedia({
            filePath: extraction.mediaTempPath,
            mimeType: extraction.mimeType,
            originalName: extraction.originalName,
            mediaKind: extraction.mediaKind || "video",
            userNotes: [extraction.extractedContextText, userNotes].filter(Boolean).join("\n\n")
          });
          return res.json({
            success: true,
            accessible: true,
            accessMode: extraction.accessMode || "full_video",
            fullVideoAnalyzed: Boolean(extraction.fullVideoAnalyzed),
            url: extraction.url,
            platform: extraction.platform,
            contentType: extraction.contentType,
            limitationNote: extraction.limitationNote,
            provider: "Google Gemini Multimodal (Backend)",
            model: aiMediaResult.model,
            cached: aiMediaResult.cached,
            report: aiMediaResult.report
          });
        } finally {
          await fs.unlink(extraction.mediaTempPath).catch(() => {});
        }
      }

      const aiResult = await geminiService.analyzeText({
        text: extraction.extractedText,
        platform: extraction.platform,
        contentType: extraction.contentType,
        additionalContext: [extraction.limitationNote, userNotes].filter(Boolean).join(" ")
      });

      res.json({
        success: true,
        accessible: true,
        accessMode: extraction.accessMode || "metadata_only",
        fullVideoAnalyzed: false,
        url: extraction.url,
        platform: extraction.platform,
        contentType: extraction.contentType,
        limitationNote: extraction.limitationNote,
        provider: "Google Gemini (Backend)",
        model: aiResult.model,
        cached: aiResult.cached,
        report: aiResult.report
      });
    } catch (err) {
      next(err);
    }
  });

  // Async video analysis job endpoints (prevents long HTTP blocking & provides live progress)
  router.post("/analyze/video/jobs", runMulter(createVideoUploadMiddleware), async (req, res, next) => {
    const file = req.file;
    if (!file) {
      return res.status(400).json({
        success: false,
        code: "MISSING_FILE",
        error: "No video file was uploaded."
      });
    }

    try {
      const mimeType = normalizeMimeType(file.mimetype, file.originalname, "video");
      const { job, deduplicated } = await videoJobService.createVideoJob({
        filePath: file.path,
        mimeType,
        originalName: file.originalname,
        mediaKind: "video",
        userNotes: req.body?.userNotes || ""
      });

      return res.status(202).json({
        ...job,
        deduplicated
      });
    } catch (err) {
      await fs.unlink(file.path).catch(() => {});
      return next(err);
    }
  });

  router.get("/analyze/jobs/:jobId", (req, res) => {
    const status = videoJobService.getJob(req.params.jobId);
    if (!status) {
      return res.status(404).json({
        success: false,
        code: "JOB_NOT_FOUND",
        error: "Video analysis job was not found or expired."
      });
    }
    return res.json(status);
  });

  router.post("/analyze/video", runMulter(createVideoUploadMiddleware), async (req, res, next) => {
    const file = req.file;
    if (!file) {
      return res.status(400).json({
        success: false,
        code: "MISSING_FILE",
        error: "No video file was uploaded."
      });
    }

    try {
      const mimeType = normalizeMimeType(file.mimetype, file.originalname, "video");
      const result = await geminiService.analyzeUploadedMedia({
        filePath: file.path,
        mimeType,
        originalName: file.originalname,
        mediaKind: "video",
        userNotes: req.body?.userNotes || ""
      });

      res.json({
        success: true,
        provider: "Google Gemini Multimodal (Backend)",
        model: result.model,
        cached: result.cached,
        report: result.report
      });
    } catch (err) {
      next(err);
    } finally {
      await fs.unlink(file.path).catch(() => {});
    }
  });

  router.post("/analyze/media", runMulter(createMediaUploadMiddleware), async (req, res, next) => {
    const file = req.file;
    if (!file) {
      return res.status(400).json({
        success: false,
        code: "MISSING_FILE",
        error: "No media file was uploaded."
      });
    }

    try {
      const mediaKind = inferMediaKind(file.mimetype, file.originalname);
      const mimeType = normalizeMimeType(file.mimetype, file.originalname, mediaKind);
      const result = await geminiService.analyzeUploadedMedia({
        filePath: file.path,
        mimeType,
        originalName: file.originalname,
        mediaKind,
        userNotes: req.body?.userNotes || ""
      });

      res.json({
        success: true,
        provider: "Google Gemini Multimodal (Backend)",
        model: result.model,
        cached: result.cached,
        report: result.report
      });
    } catch (err) {
      next(err);
    } finally {
      await fs.unlink(file.path).catch(() => {});
    }
  });

  // Error handler for upload & Gemini errors (never logs raw user payload or API keys)
  router.use((err, _req, res, _next) => {
    if (err instanceof multer.MulterError) {
      if (err.code === "LIMIT_FILE_SIZE") {
        return res.status(413).json({
          success: false,
          code: "FILE_TOO_LARGE",
          error: "Uploaded file exceeds maximum allowed size."
        });
      }
      return res.status(400).json({
        success: false,
        code: "UNSUPPORTED_MEDIA",
        error: err.field || err.message || "Unsupported file format."
      });
    }

    if (err instanceof GeminiServiceError) {
      if (err.retryAfterSeconds) {
        res.set("Retry-After", String(err.retryAfterSeconds));
      }
      return res.status(err.statusCode).json({
        success: false,
        code: err.code,
        error: err.message,
        retryAfterSeconds: err.retryAfterSeconds
      });
    }

    return res.status(500).json({
      success: false,
      code: "INTERNAL_ERROR",
      error: err?.message || "Unexpected backend error."
    });
  });

  return router;
}

function runMulter(middlewareFactory) {
  return (req, res, next) => {
    const middleware = middlewareFactory();
    middleware(req, res, (err) => {
      if (err) return next(err);
      return next();
    });
  };
}
