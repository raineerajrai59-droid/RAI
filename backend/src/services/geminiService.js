import { GoogleGenAI, Type } from "@google/genai";
import fs from "node:fs/promises";
import { getConfig } from "../config/env.js";
import { AnalysisCacheService } from "./cacheService.js";

export class GeminiServiceError extends Error {
  constructor(message, { statusCode = 502, code = "GEMINI_ERROR", retryAfterSeconds = null } = {}) {
    super(message);
    this.name = "GeminiServiceError";
    this.statusCode = statusCode;
    this.code = code;
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

export const COMPREHENSIVE_REPORT_SCHEMA = {
  type: Type.OBJECT,
  properties: {
    overallSignalLevel: {
      type: Type.STRING,
      enum: ["LOW", "MODERATE", "ELEVATED", "HIGH"]
    },
    signalScore: {
      type: Type.INTEGER,
      description: "0 to 100 linguistic/multimodal signal intensity score (not probability of fraud)"
    },
    contentOverview: {
      type: Type.OBJECT,
      properties: {
        contentType: { type: Type.STRING },
        platform: { type: Type.STRING },
        contentSummary: { type: Type.STRING },
        mainMessage: { type: Type.STRING },
        keyPoints: { type: Type.ARRAY, items: { type: Type.STRING } }
      },
      required: ["contentType", "contentSummary", "mainMessage", "keyPoints"]
    },
    intentAndInfluence: {
      type: Type.OBJECT,
      properties: {
        communicationObjective: { type: Type.STRING },
        primaryInfluenceDirection: { type: Type.STRING },
        secondaryDirections: { type: Type.ARRAY, items: { type: Type.STRING } },
        intendedAudience: { type: Type.STRING },
        persuasionTechniques: {
          type: Type.ARRAY,
          items: {
            type: Type.OBJECT,
            properties: {
              name: { type: Type.STRING },
              evidence: { type: Type.ARRAY, items: { type: Type.STRING } },
              explanation: { type: Type.STRING },
              signalStrength: { type: Type.STRING, enum: ["SUBTLE", "MODERATE", "STRONG"] },
              uncertainty: { type: Type.STRING }
            },
            required: ["name", "evidence", "explanation", "signalStrength", "uncertainty"]
          }
        },
        emotionalTriggers: { type: Type.ARRAY, items: { type: Type.STRING } },
        psychologicalPressureIndicators: { type: Type.ARRAY, items: { type: Type.STRING } },
        alternativeInterpretations: { type: Type.ARRAY, items: { type: Type.STRING } }
      },
      required: [
        "communicationObjective",
        "primaryInfluenceDirection",
        "intendedAudience",
        "persuasionTechniques",
        "emotionalTriggers",
        "psychologicalPressureIndicators",
        "alternativeInterpretations"
      ]
    },
    manipulationIndicators: {
      type: Type.ARRAY,
      items: {
        type: Type.OBJECT,
        properties: {
          indicator: { type: Type.STRING },
          severity: { type: Type.STRING, enum: ["LOW", "MODERATE", "HIGH"] },
          evidence: { type: Type.STRING },
          explanation: { type: Type.STRING }
        },
        required: ["indicator", "severity", "evidence", "explanation"]
      }
    },
    factAndClaimAnalysis: {
      type: Type.OBJECT,
      properties: {
        verifiableClaims: {
          type: Type.ARRAY,
          items: {
            type: Type.OBJECT,
            properties: {
              statement: { type: Type.STRING },
              category: {
                type: Type.STRING,
                enum: ["FACT_CLAIM", "OPINION", "ASSUMPTION", "PREDICTION", "UNVERIFIED"]
              },
              verificationGuidance: { type: Type.STRING }
            },
            required: ["statement", "category", "verificationGuidance"]
          }
        },
        missingContext: {
          type: Type.ARRAY,
          items: { type: Type.STRING },
          description: "Important omitted facts, context, or alternative framing viewers should know."
        },
        canAndCannotVerifyNote: { type: Type.STRING },
        externalReferences: { type: Type.ARRAY, items: { type: Type.STRING } }
      },
      required: ["verifiableClaims", "missingContext", "canAndCannotVerifyNote", "externalReferences"]
    },
    visualAnalysis: {
      type: Type.OBJECT,
      properties: {
        isAvailable: { type: Type.BOOLEAN },
        importantScenes: { type: Type.ARRAY, items: { type: Type.STRING } },
        visualContext: { type: Type.STRING },
        visibleText: { type: Type.ARRAY, items: { type: Type.STRING } },
        relevantElements: { type: Type.ARRAY, items: { type: Type.STRING } }
      },
      required: ["isAvailable", "importantScenes", "visualContext", "visibleText", "relevantElements"]
    },
    audioAnalysis: {
      type: Type.OBJECT,
      properties: {
        isAvailable: { type: Type.BOOLEAN },
        spokenSummary: { type: Type.STRING },
        importantStatements: { type: Type.ARRAY, items: { type: Type.STRING } },
        audioVisualRelationship: { type: Type.STRING },
        vocalOrEmotionalCues: { type: Type.STRING }
      },
      required: ["isAvailable", "spokenSummary", "importantStatements", "audioVisualRelationship", "vocalOrEmotionalCues"]
    },
    finalAssessment: {
      type: Type.OBJECT,
      properties: {
        overallAssessment: { type: Type.STRING },
        keyWarningSigns: { type: Type.ARRAY, items: { type: Type.STRING } },
        whatToVerify: { type: Type.ARRAY, items: { type: Type.STRING } },
        recommendedActions: { type: Type.ARRAY, items: { type: Type.STRING } },
        reflectionQuestions: { type: Type.ARRAY, items: { type: Type.STRING } },
        confidenceAndLimitations: { type: Type.ARRAY, items: { type: Type.STRING } }
      },
      required: [
        "overallAssessment",
        "keyWarningSigns",
        "whatToVerify",
        "recommendedActions",
        "reflectionQuestions",
        "confidenceAndLimitations"
      ]
    },
    userImpact: {
      type: Type.OBJECT,
      description: "Plain-language explanation of how the content may affect the user's emotions and decisions.",
      properties: {
        emotionalEffect: {
          type: Type.STRING,
          description: "How this content might make the user feel (e.g., urgency, fear, FOMO, anger, false hope, overconfidence), framed cautiously without asserting certainty."
        },
        decisionInfluence: {
          type: Type.STRING,
          description: "Specific real-world decisions this content could push the user to change or make impulsively (e.g., financial/investment choices, buying decisions, sharing unverified news, clicking risky links, health or opinion shifts)."
        },
        manipulationTrigger: {
          type: Type.STRING,
          description: "What psychological trigger or bias the content uses (if any), e.g., scarcity, authority bias, loss aversion, social proof, or 'None clearly observed'."
        },
        safeAction: {
          type: Type.STRING,
          description: "One clear, practical sentence telling the user how to pause or verify before acting."
        }
      },
      required: ["emotionalEffect", "decisionInfluence", "manipulationTrigger", "safeAction"]
    }
  },
  required: [
    "overallSignalLevel",
    "signalScore",
    "contentOverview",
    "intentAndInfluence",
    "manipulationIndicators",
    "factAndClaimAnalysis",
    "visualAnalysis",
    "audioAnalysis",
    "finalAssessment",
    "userImpact"
  ]
};

export const NOTIFICATION_ANALYSIS_SCHEMA = {
  type: Type.OBJECT,
  properties: {
    isSuspicious: { type: Type.BOOLEAN },
    riskLevel: { type: Type.STRING, enum: ["LOW", "MODERATE", "ELEVATED", "HIGH"] },
    riskIndicators: { type: Type.ARRAY, items: { type: Type.STRING } },
    detectedTechniques: { type: Type.ARRAY, items: { type: Type.STRING } },
    suspiciousLinks: { type: Type.ARRAY, items: { type: Type.STRING } },
    explanation: { type: Type.STRING },
    recommendations: { type: Type.ARRAY, items: { type: Type.STRING } },
    limitations: { type: Type.STRING }
  },
  required: [
    "isSuspicious",
    "riskLevel",
    "riskIndicators",
    "detectedTechniques",
    "suspiciousLinks",
    "explanation",
    "recommendations",
    "limitations"
  ]
};

const REPORT_SYSTEM_INSTRUCTION = `
You are RAI (Recognizing Artificial Influence), a privacy-conscious Digital Influence Awareness and Decision Protection System.
Your job is to help ordinary users understand what digital content says, how it may attempt to influence emotions, beliefs, or decisions, what evidence supports the analysis, what context may be missing, what alternative interpretations exist, and the practical "userImpact" (how it might affect how they feel, what real-world decision it pushes them toward, what bias/trigger it taps into, and one safe action before acting).
Strict rules:
- Distinguish clearly between what the content explicitly states and what you infer.
- Never present inferred intent as proven fact or make definitive accusations of fraud or psychological diagnosis.
- Never fabricate external references or verification URLs; leave externalReferences empty unless actually provided in the input context.
- For text-only or audio-only inputs where visual/audio modalities are absent, mark visualAnalysis.isAvailable=false or audioAnalysis.isAvailable=false honestly.
- Always use clear, plain, non-academic English.
`.trim();

const NOTIFICATION_SYSTEM_INSTRUCTION = `
You are RAI's Notification Safety & Influence Analyzer.
Evaluate notification text objectively for potential phishing, impersonation, urgency tactics, threats, fake rewards, suspicious links, or unusual requests for sensitive information (OTP, PIN, password, payment).
Do not make definitive fraud accusations; present risk indicators clearly, explain why the notification may be suspicious or benign, and offer practical precautions.
`.trim();

export class GeminiService {
  constructor({ configProvider = getConfig, cache = new AnalysisCacheService(), clientFactory = null } = {}) {
    this.configProvider = configProvider;
    this.cache = cache;
    this.clientFactory = clientFactory;
  }

  getStatus() {
    const cfg = this.configProvider();
    return {
      configured: cfg.isConfigured,
      model: cfg.model,
      sdk: "@google/genai"
    };
  }

  createClient() {
    const cfg = this.configProvider();
    if (!cfg.isConfigured) {
      throw new GeminiServiceError(
        "Gemini API key is not configured on the backend server. Set GEMINI_API_KEY in backend/.env.",
        { statusCode: 503, code: "AI_NOT_CONFIGURED" }
      );
    }
    if (this.clientFactory) {
      return this.clientFactory(cfg.apiKey);
    }
    return new GoogleGenAI({ apiKey: cfg.apiKey });
  }

  async analyzeText({ text, platform = "Direct Input", contentType = "Text", additionalContext = "" }) {
    const trimmed = String(text || "").trim();
    if (!trimmed) {
      throw new GeminiServiceError("Text content must not be empty.", {
        statusCode: 400,
        code: "INVALID_INPUT"
      });
    }

    const cfg = this.configProvider();
    const cacheKey = this.cache.hashText(`text:${cfg.model}:${platform}:${contentType}`, `${trimmed}\n${additionalContext}`);
    const cached = this.cache.get(cacheKey);
    if (cached) {
      return { report: cached, model: cfg.model, cached: true };
    }

    const prompt = [
      `Analyze the following ${contentType} (Platform context: ${platform}).`,
      additionalContext ? `Context: ${additionalContext}` : "",
      "Return the complete structured JSON report matching the schema, including the userImpact object (emotionalEffect, decisionInfluence, manipulationTrigger, safeAction).",
      "Content:",
      trimmed.slice(0, 24000)
    ].filter(Boolean).join("\n\n");

    const parsedResult = await this.generateStructuredWithRetry({
      model: cfg.model,
      fallbackModels: cfg.fallbackModels,
      contents: prompt,
      systemInstruction: REPORT_SYSTEM_INSTRUCTION,
      schema: COMPREHENSIVE_REPORT_SCHEMA,
      timeoutMs: cfg.generationTimeoutMs || cfg.geminiTimeoutMs || 90000
    });

    this.validateComprehensiveReport(parsedResult.data);
    this.cache.set(cacheKey, parsedResult.data);
    return { report: parsedResult.data, model: parsedResult.model, cached: false };
  }

  async analyzeNotification({ appPackage = "Unknown app", title = "", text = "" }) {
    const combined = `${title}\n${text}`.trim();
    if (!combined) {
      throw new GeminiServiceError("Notification text is empty.", {
        statusCode: 400,
        code: "INVALID_INPUT"
      });
    }

    const cfg = this.configProvider();
    const cacheKey = this.cache.hashText(`notif:${cfg.model}:${appPackage}`, combined);
    const cached = this.cache.get(cacheKey);
    if (cached) {
      return { analysis: cached, model: cfg.model, cached: true };
    }

    const prompt = [
      `Source App Package: ${appPackage}`,
      `Notification Title: ${title || "(none)"}`,
      `Notification Body: ${text || "(none)"}`,
      "Analyze this notification for urgency tactics, phishing, threats, fake rewards, impersonation, suspicious links, or requests for sensitive data."
    ].join("\n");

    const parsedResult = await this.generateStructuredWithRetry({
      model: cfg.model,
      fallbackModels: cfg.fallbackModels,
      contents: prompt,
      systemInstruction: NOTIFICATION_SYSTEM_INSTRUCTION,
      schema: NOTIFICATION_ANALYSIS_SCHEMA,
      timeoutMs: Math.min(cfg.generationTimeoutMs || cfg.geminiTimeoutMs || 30000, 30000)
    });

    this.cache.set(cacheKey, parsedResult.data);
    return { analysis: parsedResult.data, model: parsedResult.model, cached: false };
  }

  async analyzeUploadedMedia({
    filePath,
    mimeType,
    originalName,
    mediaKind = "video",
    userNotes = "",
    jobId = "sync",
    onStageChange = null
  }) {
    const cfg = this.configProvider();
    const uploadTimeoutMs = cfg.uploadTimeoutMs || cfg.geminiTimeoutMs || 60000;
    const processingTimeoutMs = cfg.processingTimeoutMs || cfg.geminiTimeoutMs || 120000;
    const generationTimeoutMs = cfg.generationTimeoutMs || cfg.geminiTimeoutMs || 90000;
    const pollIntervalMs = cfg.processingPollMs || 2000;

    const cacheKey = await this.cache.hashFile(`media:${cfg.model}:${mediaKind}:${mimeType}`, filePath);
    const cached = this.cache.get(cacheKey);
    if (cached) {
      onStageChange?.({
        stage: "COMPLETED",
        progressPercent: 100,
        message: "Loaded cached analysis report."
      });
      return { report: cached, model: cfg.model, cached: true };
    }

    const ai = this.createClient();
    let uploadedFile = null;

    try {
      const stats = await fs.stat(filePath);
      const useInlineImage = mediaKind === "image" && stats.size <= 8 * 1024 * 1024;
      let mediaPart;

      if (useInlineImage) {
        onStageChange?.({
          stage: "GEMINI_ANALYSIS",
          progressPercent: 55,
          message: "Analyzing image directly with Gemini..."
        });
        const bytes = await fs.readFile(filePath);
        mediaPart = {
          inlineData: {
            mimeType,
            data: bytes.toString("base64")
          }
        };
      } else {
        onStageChange?.({
          stage: "UPLOADING_TO_GEMINI",
          progressPercent: 30,
          message: "Uploading media file to Gemini File API..."
        });
        const uploadStart = Date.now();
        console.info(`[RAI][job:${jobId}] Starting Gemini File API upload`, {
          mediaKind,
          mimeType,
          sizeBytes: stats.size
        });

        uploadedFile = await this.withTimeout(
          ai.files.upload({
            file: filePath,
            config: {
              mimeType,
              displayName: originalName || `rai-${mediaKind}`
            }
          }),
          uploadTimeoutMs,
          {
            message: `Uploading ${mediaKind} to Gemini File API timed out after ${Math.round(uploadTimeoutMs / 1000)}s.`,
            code: "FILE_UPLOAD_TIMEOUT"
          }
        );

        console.info(`[RAI][job:${jobId}] Gemini File API upload finished`, {
          uploadMs: Date.now() - uploadStart,
          state: uploadedFile?.state || "UNKNOWN"
        });

        onStageChange?.({
          stage: "PROCESSING_VIDEO",
          progressPercent: 50,
          message: "Gemini is processing video frames & audio track..."
        });

        const procStart = Date.now();
        uploadedFile = await this.waitForFileActive(ai, uploadedFile, processingTimeoutMs, pollIntervalMs, jobId);
        console.info(`[RAI][job:${jobId}] Gemini file ACTIVE`, {
          processingMs: Date.now() - procStart,
          state: uploadedFile?.state
        });

        mediaPart = {
          fileData: {
            mimeType: uploadedFile.mimeType || mimeType,
            fileUri: uploadedFile.uri
          }
        };
      }

      onStageChange?.({
        stage: "GEMINI_ANALYSIS",
        progressPercent: 72,
        message: "Running Gemini multimodal influence analysis..."
      });

      const genStart = Date.now();
      const prompt = this.buildMediaPrompt(mediaKind, originalName, userNotes);
      const parsedResult = await this.generateStructuredWithRetry({
        model: cfg.model,
        fallbackModels: cfg.fallbackModels,
        contents: [mediaPart, { text: prompt }],
        systemInstruction: REPORT_SYSTEM_INSTRUCTION,
        schema: COMPREHENSIVE_REPORT_SCHEMA,
        timeoutMs: generationTimeoutMs,
        jobId
      });

      console.info(`[RAI][job:${jobId}] Gemini generateContent succeeded`, {
        generationMs: Date.now() - genStart,
        model: parsedResult.model
      });

      onStageChange?.({
        stage: "GENERATING_REPORT",
        progressPercent: 90,
        message: "Validating and structuring 10-section RAI report..."
      });

      this.validateComprehensiveReport(parsedResult.data);
      this.cache.set(cacheKey, parsedResult.data);
      return { report: parsedResult.data, model: parsedResult.model, cached: false };
    } finally {
      if (uploadedFile?.name) {
        await Promise.resolve(ai.files.delete({ name: uploadedFile.name })).catch((delErr) => {
          console.warn(`[RAI][job:${jobId}] Failed to delete remote Gemini file`, {
            error: delErr?.message
          });
        });
      }
    }
  }

  buildMediaPrompt(mediaKind, originalName, userNotes) {
    const contextLine = userNotes ? `User context/notes: ${userNotes}\n` : "";
    if (mediaKind === "video") {
      return `${contextLine}Analyze this uploaded video (${originalName || "video"}). Examine:\n` +
        "1. Overall video content and scenes/visual context.\n" +
        "2. Main message and central claims.\n" +
        "3. Relevant visible on-screen text, captions, or overlays.\n" +
        "4. Spoken dialogue and audio content (if audible) and how audio relates to visuals.\n" +
        "5. Emotional influence indicators, persuasion techniques, manipulation indicators, misleading framing, unsupported claims, and missing context.\n" +
        "6. Fact vs opinion vs assumption distinctions without inventing external sources.\n" +
        "7. Practical userImpact: emotionalEffect, specific real-world decisionInfluence, manipulationTrigger (if any), and one safeAction line.\n" +
        "Return the complete structured JSON report matching the schema.";
    }
    if (mediaKind === "audio") {
      return `${contextLine}Analyze this uploaded audio recording (${originalName || "audio"}). Summarize spoken content, important statements, vocal/emotional framing cues cautiously, persuasion techniques, manipulation indicators, fact/claim distinctions, missing context, and userImpact (emotionalEffect, decisionInfluence, manipulationTrigger, safeAction). Mark visualAnalysis.isAvailable=false.`;
    }
    return `${contextLine}Analyze this uploaded image (${originalName || "image"}). Read visible text, inspect visual elements and scene context, identify persuasion/manipulation indicators, fact vs opinion distinctions, missing context, and userImpact (emotionalEffect, decisionInfluence, manipulationTrigger, safeAction). Mark audioAnalysis.isAvailable=false.`;
  }

  async waitForFileActive(ai, initialFile, timeoutMs, pollIntervalMs = 2000, jobId = "sync") {
    let current = initialFile;
    const deadline = Date.now() + timeoutMs;

    while (current?.state === "PROCESSING") {
      if (Date.now() > deadline) {
        throw new GeminiServiceError(
          `Gemini media processing timed out after ${Math.round(timeoutMs / 1000)}s while transcoding the file.`,
          {
            statusCode: 504,
            code: "MEDIA_PROCESSING_TIMEOUT"
          }
        );
      }
      await new Promise((resolve) => setTimeout(resolve, pollIntervalMs));
      current = await this.withTimeout(
        ai.files.get({ name: current.name }),
        15000,
        {
          message: "Checking Gemini file processing status timed out.",
          code: "MEDIA_PROCESSING_TIMEOUT"
        }
      );
      console.info(`[RAI][job:${jobId}] Polled Gemini file state`, { state: current?.state });
    }

    if (current?.state === "FAILED") {
      throw new GeminiServiceError("Gemini failed to process the uploaded media file format.", {
        statusCode: 422,
        code: "MEDIA_PROCESSING_FAILED"
      });
    }

    return current;
  }

  async generateStructuredWithRetry({
    model,
    fallbackModels = [],
    contents,
    systemInstruction,
    schema,
    timeoutMs,
    jobId = "sync"
  }) {
    const ai = this.createClient();
    const candidateModels = [model, ...(fallbackModels || [])].filter((m, idx, arr) => m && arr.indexOf(m) === idx);
    let lastError = null;

    for (let mIdx = 0; mIdx < candidateModels.length; mIdx++) {
      const activeModel = candidateModels[mIdx];
      const maxAttemptsForModel = candidateModels.length > 1 ? 2 : 2;

      for (let attempt = 1; attempt <= maxAttemptsForModel; attempt++) {
        try {
          const response = await this.withTimeout(
            ai.models.generateContent({
              model: activeModel,
              contents,
              config: {
                systemInstruction,
                temperature: 0.2,
                responseMimeType: "application/json",
                responseSchema: schema
              }
            }),
            timeoutMs,
            {
              message: `Gemini model generation timed out after ${Math.round(timeoutMs / 1000)}s (model=${activeModel}).`,
              code: "GENERATION_TIMEOUT"
            }
          );

          const rawText = typeof response?.text === "function" ? response.text() : response?.text;
          if (!rawText || typeof rawText !== "string") {
            throw new GeminiServiceError("Gemini returned an empty response.", {
              statusCode: 502,
              code: "EMPTY_RESPONSE"
            });
          }

          try {
            return { data: JSON.parse(rawText), model: activeModel };
          } catch {
            throw new GeminiServiceError("Gemini returned invalid JSON that failed structured validation.", {
              statusCode: 502,
              code: "INVALID_JSON_RESPONSE"
            });
          }
        } catch (err) {
          const classified = this.classifyGeminiError(err);
          lastError = classified;
          console.warn(`[RAI][job:${jobId}] Model call failed`, {
            model: activeModel,
            attempt,
            code: classified.code,
            statusCode: classified.statusCode
          });

          // Fail over immediately if a model name is retired/not found (404)
          if (classified.code === "MODEL_UNAVAILABLE" && mIdx < candidateModels.length - 1) {
            break;
          }

          // Never retry client errors, timeouts, or quota exhaustion blindly
          const isTransientService = classified.code === "TRANSIENT_ERROR" || classified.statusCode === 503;
          if (!isTransientService) {
            throw classified;
          }

          if (attempt < maxAttemptsForModel) {
            const backoffMs = 800 * attempt;
            await new Promise((resolve) => setTimeout(resolve, backoffMs));
          }
        }
      }
    }

    throw lastError;
  }

  classifyGeminiError(err) {
    if (err instanceof GeminiServiceError) return err;

    const status = err?.status ?? err?.statusCode ?? err?.response?.status;
    const message = String(err?.message || "Unknown Gemini API error");
    const lower = message.toLowerCase();

    if (status === 429 || lower.includes("quota") || lower.includes("resource_exhausted") || lower.includes("rate limit")) {
      return new GeminiServiceError(
        "Gemini free-tier or API rate limit reached. Please wait a moment and retry.",
        { statusCode: 429, code: "QUOTA_EXCEEDED", retryAfterSeconds: 30 }
      );
    }

    if (status === 404 || lower.includes("not_found") || lower.includes("is not found for api version") || lower.includes("no longer available")) {
      return new GeminiServiceError(
        "Configured Gemini model is unavailable or retired on this API key.",
        { statusCode: 502, code: "MODEL_UNAVAILABLE" }
      );
    }

    if (status === 401 || status === 403 || lower.includes("api key not valid") || lower.includes("permission_denied")) {
      return new GeminiServiceError(
        "Gemini API authentication failed. Verify GEMINI_API_KEY on the backend server.",
        { statusCode: 502, code: "INVALID_API_KEY" }
      );
    }

    if (status === 400 || lower.includes("invalid argument") || lower.includes("unsupported")) {
      return new GeminiServiceError(
        `Gemini rejected the request payload: ${message}`,
        { statusCode: 400, code: "BAD_GEMINI_REQUEST" }
      );
    }

    if (status === 503 || status === 500 || lower.includes("unavailable") || lower.includes("econnreset") || lower.includes("fetch failed")) {
      return new GeminiServiceError(
        "Gemini service is temporarily experiencing high demand. Please retry shortly.",
        { statusCode: 503, code: "TRANSIENT_ERROR" }
      );
    }

    return new GeminiServiceError(`Gemini API request failed: ${message}`, {
      statusCode: 502,
      code: "GEMINI_API_ERROR"
    });
  }

  validateComprehensiveReport(report) {
    if (!report || typeof report !== "object") {
      throw new GeminiServiceError("Malformed report structure from Gemini.", {
        statusCode: 502,
        code: "SCHEMA_VALIDATION_FAILED"
      });
    }
    const requiredSections = [
      "contentOverview",
      "intentAndInfluence",
      "manipulationIndicators",
      "factAndClaimAnalysis",
      "visualAnalysis",
      "audioAnalysis",
      "finalAssessment"
    ];
    for (const key of requiredSections) {
      if (!(key in report) || report[key] == null) {
        throw new GeminiServiceError(`Incomplete analysis report: missing '${key}'.`, {
          statusCode: 502,
          code: "SCHEMA_VALIDATION_FAILED"
        });
      }
    }
    if (!Array.isArray(report.factAndClaimAnalysis.missingContext)) {
      report.factAndClaimAnalysis.missingContext = [];
    }
    if (report.userImpact && typeof report.userImpact === "object") {
      report.userImpact = {
        emotionalEffect: String(report.userImpact.emotionalEffect || "").trim(),
        decisionInfluence: String(report.userImpact.decisionInfluence || "").trim(),
        manipulationTrigger: String(report.userImpact.manipulationTrigger || "").trim(),
        safeAction: String(report.userImpact.safeAction || "").trim()
      };
    } else {
      report.userImpact = null;
    }
    if (typeof report.signalScore !== "number" || report.signalScore < 0 || report.signalScore > 100) {
      report.signalScore = Math.max(0, Math.min(100, Number(report.signalScore) || 0));
    }
  }

  withTimeout(promise, ms, timeoutOpts) {
    const message = typeof timeoutOpts === "string" ? timeoutOpts : timeoutOpts.message;
    const code = typeof timeoutOpts === "string" ? "TIMEOUT" : (timeoutOpts.code || "TIMEOUT");
    let timer;
    return Promise.race([
      promise,
      new Promise((_, reject) => {
        timer = setTimeout(() => {
          reject(new GeminiServiceError(message, { statusCode: 504, code }));
        }, ms);
      })
    ]).finally(() => clearTimeout(timer));
  }
}
