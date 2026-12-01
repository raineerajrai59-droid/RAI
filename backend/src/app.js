import express from "express";
import cors from "cors";
import { createAnalyzeRouter } from "./routes/analyzeRoutes.js";
import { GeminiService } from "./services/geminiService.js";
import { LinkExtractorService } from "./services/linkExtractorService.js";

export function createApp({
  geminiService = new GeminiService(),
  linkExtractorService = new LinkExtractorService()
} = {}) {
  const app = express();

  app.use(cors());
  app.use(express.json({ limit: "1mb" }));

  app.use((_req, res, next) => {
    res.setHeader("X-Content-Type-Options", "nosniff");
    next();
  });

  app.use("/api", createAnalyzeRouter({ geminiService, linkExtractorService }));

  return app;
}
