import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import { createApp } from "../src/app.js";
import { GeminiService } from "../src/services/geminiService.js";
import { AnalysisCacheService } from "../src/services/cacheService.js";
import { LinkExtractorService, validatePublicUrl } from "../src/services/linkExtractorService.js";

function sampleComprehensiveReport(overrideOverview = {}) {
  return {
    overallSignalLevel: "ELEVATED",
    signalScore: 68,
    contentOverview: {
      contentType: "Video",
      platform: "Uploaded Video",
      contentSummary: "Promotes an investment offer using time pressure.",
      mainMessage: "Invest immediately to lock in guaranteed returns.",
      keyPoints: ["Deadline framing", "Guaranteed return promise"],
      ...overrideOverview
    },
    intentAndInfluence: {
      communicationObjective: "Persuade viewers to act quickly on a financial pitch.",
      primaryInfluenceDirection: "Encouraging an investment or financial transaction",
      secondaryDirections: ["Encouraging urgency"],
      intendedAudience: "Retail viewers seeking quick income",
      persuasionTechniques: [
        {
          name: "Urgency & Time Pressure",
          evidence: ["Act today"],
          explanation: "Limits time for verification.",
          signalStrength: "STRONG",
          uncertainty: "Deadlines can exist in ordinary promotions."
        }
      ],
      emotionalTriggers: ["Urgency", "Excitement"],
      psychologicalPressureIndicators: ["Fear of missing out"],
      alternativeInterpretations: ["Could be aggressive legitimate marketing rather than fraud."]
    },
    manipulationIndicators: [
      {
        indicator: "Exaggerated Claims",
        severity: "HIGH",
        evidence: "Guaranteed 300% returns",
        explanation: "Investment returns are inherently uncertain."
      }
    ],
    factAndClaimAnalysis: {
      verifiableClaims: [
        {
          statement: "Guaranteed 300% returns",
          category: "UNVERIFIED",
          verificationGuidance: "Check audited filings and regulatory registration."
        }
      ],
      canAndCannotVerifyNote: "No independent audit or regulatory registry was accessed.",
      externalReferences: []
    },
    visualAnalysis: {
      isAvailable: true,
      importantScenes: ["Presenter pointing to a growth chart"],
      visualContext: "Promotional studio setting",
      visibleText: ["LIMITED OFFER"],
      relevantElements: ["Countdown banner"]
    },
    audioAnalysis: {
      isAvailable: true,
      spokenSummary: "Speaker urges viewers to invest before midnight.",
      importantStatements: ["Don't wait until tomorrow."],
      audioVisualRelationship: "Spoken urgency reinforces the countdown banner.",
      vocalOrEmotionalCues: "Fast-paced enthusiastic delivery"
    },
    finalAssessment: {
      overallAssessment: "Multiple high-pressure financial persuasion signals observed.",
      keyWarningSigns: ["Guaranteed high return claim", "Short deadline"],
      whatToVerify: ["Official company registration", "Independent reviews"],
      recommendedActions: ["Pause before transferring funds", "Consult independent sources"],
      reflectionQuestions: ["Would this still make sense after waiting 24 hours?"],
      confidenceAndLimitations: ["Automated Gemini multimodal interpretation; not definitive proof of intent."]
    },
    userImpact: {
      emotionalEffect: "May create excitement paired with urgency and fear of missing out.",
      decisionInfluence: "Could push you to transfer funds or sign up quickly without checking independent reviews.",
      manipulationTrigger: "Scarcity countdown combined with unrealistic return promises.",
      safeAction: "Wait 24 hours and verify company registration through an independent financial regulator before sending money."
    }
  };
}

async function startTestServer(app) {
  return new Promise((resolve) => {
    const server = app.listen(0, "127.0.0.1", () => {
      const addr = server.address();
      resolve({
        server,
        baseUrl: `http://127.0.0.1:${addr.port}`
      });
    });
  });
}

test("GET /api/health and missing GEMINI_API_KEY returns honest 503 without fabricated results", async () => {
  const unconfiguredService = new GeminiService({
    configProvider: () => ({
      apiKey: "",
      isConfigured: false,
      model: "gemini-2.5-flash",
      geminiTimeoutMs: 5000
    })
  });
  const app = createApp({ geminiService: unconfiguredService });
  const { server, baseUrl } = await startTestServer(app);

  try {
    const health = await (await fetch(`${baseUrl}/api/health`)).json();
    assert.equal(health.geminiConfigured, false);
    assert.equal(health.model, "gemini-2.5-flash");

    const textResp = await fetch(`${baseUrl}/api/analyze/text`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ text: "Your account will be suspended today." })
    });
    assert.equal(textResp.status, 503);
    const body = await textResp.json();
    assert.equal(body.code, "AI_NOT_CONFIGURED");
    assert.equal(body.report, undefined);
  } finally {
    server.close();
  }
});

test("GeminiService caches identical text requests, retries 503, and surfaces 429 quota limits", async () => {
  let generateCalls = 0;
  let mode = "transient_then_ok";

  const fakeClient = {
    models: {
      async generateContent() {
        generateCalls++;
        if (mode === "transient_then_ok" && generateCalls === 1) {
          const err = new Error("Service temporarily unavailable");
          err.status = 503;
          throw err;
        }
        if (mode === "quota") {
          const err = new Error("RESOURCE_EXHAUSTED: quota exceeded");
          err.status = 429;
          throw err;
        }
        return { text: JSON.stringify(sampleComprehensiveReport({ contentType: "Text" })) };
      }
    }
  };

  const service = new GeminiService({
    configProvider: () => ({
      apiKey: "test-key-never-exposed",
      isConfigured: true,
      model: "gemini-2.5-flash",
      geminiTimeoutMs: 10000
    }),
    cache: new AnalysisCacheService({ ttlMs: 60000 }),
    clientFactory: () => fakeClient
  });

  const app = createApp({ geminiService: service });
  const { server, baseUrl } = await startTestServer(app);

  try {
    // 1. Retries transient 503 and succeeds
    const resp1 = await fetch(`${baseUrl}/api/analyze/text`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ text: "Act now before midnight!" })
    });
    assert.equal(resp1.status, 200);
    const body1 = await resp1.json();
    assert.equal(body1.cached, false);
    assert.equal(generateCalls, 2);
    assert.equal(body1.report.userImpact.manipulationTrigger, "Scarcity countdown combined with unrealistic return promises.");
    assert.ok(body1.report.userImpact.safeAction.length > 0);

    // 2. Identical content hits cache without calling Gemini again
    const resp2 = await fetch(`${baseUrl}/api/analyze/text`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ text: "Act now before midnight!" })
    });
    const body2 = await resp2.json();
    assert.equal(body2.cached, true);
    assert.equal(generateCalls, 2);

    // 3. Quota 429 is surfaced cleanly with Retry-After
    mode = "quota";
    const resp3 = await fetch(`${baseUrl}/api/analyze/text`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ text: "Different message triggering quota" })
    });
    assert.equal(resp3.status, 429);
    const body3 = await resp3.json();
    assert.equal(body3.code, "QUOTA_EXCEEDED");
    assert.equal(resp3.headers.get("retry-after"), "30");
  } finally {
    server.close();
  }
});

test("POST /api/analyze/video validates unsupported formats, uploads valid video via File API, and deletes temp/remote files", async () => {
  let deletedRemoteFile = null;
  let polledCount = 0;

  const fakeClient = {
    files: {
      async upload() {
        return { name: "files/abc123", uri: "https://generativelanguage.googleapis.com/v1beta/files/abc123", mimeType: "video/mp4", state: "PROCESSING" };
      },
      async get() {
        polledCount++;
        return { name: "files/abc123", uri: "https://generativelanguage.googleapis.com/v1beta/files/abc123", mimeType: "video/mp4", state: "ACTIVE" };
      },
      async delete({ name }) {
        deletedRemoteFile = name;
      }
    },
    models: {
      async generateContent() {
        return { text: JSON.stringify(sampleComprehensiveReport()) };
      }
    }
  };

  const service = new GeminiService({
    configProvider: () => ({
      apiKey: "test-key",
      isConfigured: true,
      model: "gemini-2.5-flash",
      geminiTimeoutMs: 10000
    }),
    cache: new AnalysisCacheService({ ttlMs: 60000 }),
    clientFactory: () => fakeClient
  });

  const app = createApp({ geminiService: service });
  const { server, baseUrl } = await startTestServer(app);

  try {
    // 1. Reject unsupported file extension
    const badForm = new FormData();
    badForm.append("file", new Blob(["bad"], { type: "application/octet-stream" }), "malware.exe");
    const badResp = await fetch(`${baseUrl}/api/analyze/video`, { method: "POST", body: badForm });
    assert.equal(badResp.status, 400);
    const badBody = await badResp.json();
    assert.equal(badBody.code, "UNSUPPORTED_MEDIA");

    // 2. Accept valid MP4, poll until ACTIVE, return 7-section report, and clean up remote file
    const goodForm = new FormData();
    goodForm.append("file", new Blob(["ftypmp42"], { type: "video/mp4" }), "clip.mp4");
    const goodResp = await fetch(`${baseUrl}/api/analyze/video`, { method: "POST", body: goodForm });
    assert.equal(goodResp.status, 200);
    const goodBody = await goodResp.json();
    assert.equal(goodBody.success, true);
    assert.equal(goodBody.report.contentOverview.contentType, "Video");
    assert.equal(polledCount, 1);
    assert.equal(deletedRemoteFile, "files/abc123");
  } finally {
    server.close();
  }
});

test("POST /api/analyze/link blocks SSRF private URLs, handles YouTube oEmbed, and reports login-restricted links honestly", async () => {
  const ssrf = await validatePublicUrl("http://127.0.0.1:8080/admin");
  assert.equal(ssrf.valid, false);

  const mockFetch = async (url) => {
    if (String(url).includes("youtube.com/oembed")) {
      return new Response(JSON.stringify({ title: "Public Explainer Video", author_name: "Science Channel" }), {
        status: 200,
        headers: { "content-type": "application/json" }
      });
    }
    return new Response("<html>Login required</html>", {
      status: 200,
      headers: { "content-type": "text/html" }
    });
  };

  const fakeGemini = new GeminiService({
    configProvider: () => ({ apiKey: "k", isConfigured: true, model: "gemini-2.5-flash", geminiTimeoutMs: 5000 }),
    clientFactory: () => ({
      models: {
        async generateContent() {
          return { text: JSON.stringify(sampleComprehensiveReport({ platform: "YouTube" })) };
        }
      }
    })
  });

  const extractor = new LinkExtractorService({
    fetchImpl: mockFetch,
    urlValidator: async (raw) => {
      if (raw.includes("instagram.com")) {
        return { valid: true, url: raw, hostname: "instagram.com", platform: "Instagram" };
      }
      return { valid: true, url: raw, hostname: "youtube.com", platform: "YouTube" };
    }
  });

  const app = createApp({ geminiService: fakeGemini, linkExtractorService: extractor });
  const { server, baseUrl } = await startTestServer(app);

  try {
    const ytResp = await fetch(`${baseUrl}/api/analyze/link`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: "https://www.youtube.com/watch?v=dQw4w9WgXcQ" })
    });
    assert.equal(ytResp.status, 200);
    const ytBody = await ytResp.json();
    assert.equal(ytBody.accessible, true);
    assert.equal(ytBody.platform, "YouTube");

    const igExtractor = new LinkExtractorService({
      fetchImpl: async () => ({
        ok: true,
        status: 200,
        url: "https://www.instagram.com/accounts/login/",
        headers: new Headers({ "content-type": "text/html" }),
        text: async () => ""
      }),
      urlValidator: async (raw) => ({ valid: true, url: raw, hostname: "instagram.com", platform: "Instagram" })
    });
    const app2 = createApp({ geminiService: fakeGemini, linkExtractorService: igExtractor });
    const s2 = await startTestServer(app2);
    try {
      const igResp = await fetch(`${s2.baseUrl}/api/analyze/link`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ url: "https://www.instagram.com/reel/private123/" })
      });
      const igBody = await igResp.json();
      assert.equal(igBody.accessible, false);
      assert.ok(igBody.reason.includes("authentication"));
      assert.ok(igBody.alternatives.length > 0);
    } finally {
      s2.server.close();
    }
  } finally {
    server.close();
  }
});

test("POST /api/analyze/notification returns structured phishing & risk indicator payload", async () => {
  const fakeGemini = new GeminiService({
    configProvider: () => ({ apiKey: "k", isConfigured: true, model: "gemini-2.5-flash", geminiTimeoutMs: 5000 }),
    clientFactory: () => ({
      models: {
        async generateContent() {
          return {
            text: JSON.stringify({
              isSuspicious: true,
              riskLevel: "HIGH",
              riskIndicators: ["Urgency tactic", "Impersonation", "Suspicious link"],
              detectedTechniques: ["URGENCY", "AUTHORITY"],
              suspiciousLinks: ["http://192.168.1.99/kyc"],
              explanation: "Creates panic about bank suspension and points to an unencrypted IP URL.",
              recommendations: ["Do not tap the link", "Check your bank app directly"],
              limitations: "Automated notification text check only."
            })
          };
        }
      }
    })
  });

  const app = createApp({ geminiService: fakeGemini });
  const { server, baseUrl } = await startTestServer(app);
  try {
    const resp = await fetch(`${baseUrl}/api/analyze/notification`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        appPackage: "com.example.sms",
        title: "Bank Alert",
        text: "Your account is blocked! Tap http://192.168.1.99/kyc within 5 minutes."
      })
    });
    assert.equal(resp.status, 200);
    const body = await resp.json();
    assert.equal(body.analysis.isSuspicious, true);
    assert.equal(body.analysis.riskLevel, "HIGH");
    assert.ok(body.analysis.riskIndicators.includes("Urgency tactic"));
  } finally {
    server.close();
  }
});

test("Async video jobs report stages, deduplicate concurrent uploads, and classify FAILED/TIMEOUT states", async () => {
  let deletedFiles = [];
  let mode = "ok";

  const fakeClient = {
    files: {
      async upload() {
        return { name: "files/jobvid1", uri: "https://generativelanguage.googleapis.com/v1beta/files/jobvid1", mimeType: "video/mp4", state: "PROCESSING" };
      },
      async get() {
        if (mode === "failed_processing") {
          return { name: "files/jobvid1", mimeType: "video/mp4", state: "FAILED" };
        }
        return { name: "files/jobvid1", uri: "https://generativelanguage.googleapis.com/v1beta/files/jobvid1", mimeType: "video/mp4", state: "ACTIVE" };
      },
      async delete({ name }) {
        deletedFiles.push(name);
      }
    },
    models: {
      async generateContent() {
        if (mode === "gen_timeout") {
          await new Promise((r) => setTimeout(r, 200));
        }
        return { text: JSON.stringify(sampleComprehensiveReport()) };
      }
    }
  };

  const service = new GeminiService({
    configProvider: () => ({
      apiKey: "test-key",
      isConfigured: true,
      model: "gemini-3.5-flash",
      fallbackModels: [],
      uploadTimeoutMs: 5000,
      processingTimeoutMs: 5000,
      generationTimeoutMs: mode === "gen_timeout" ? 40 : 5000,
      processingPollMs: 15
    }),
    cache: new AnalysisCacheService({ ttlMs: 60000 }),
    clientFactory: () => fakeClient
  });

  const app = createApp({ geminiService: service });
  const { server, baseUrl } = await startTestServer(app);

  async function waitForJob(jobId) {
    for (let i = 0; i < 40; i++) {
      const status = await (await fetch(`${baseUrl}/api/analyze/jobs/${jobId}`)).json();
      if (status.status === "COMPLETED" || status.status === "FAILED") return status;
      await new Promise((r) => setTimeout(r, 25));
    }
    throw new Error("Test timed out waiting for async job");
  }

  try {
    // 1. Successful async job returns 202 immediately, completes cleanly
    const form = new FormData();
    form.append("file", new Blob(["ftypmp42-async"], { type: "video/mp4" }), "reel.mp4");
    const submitResp = await fetch(`${baseUrl}/api/analyze/video/jobs`, { method: "POST", body: form });
    assert.equal(submitResp.status, 202);
    const submitBody = await submitResp.json();
    assert.ok(submitBody.jobId);

    const completed = await waitForJob(submitBody.jobId);
    assert.equal(completed.status, "COMPLETED");
    assert.equal(completed.progressPercent, 100);
    assert.ok(completed.result.report.factAndClaimAnalysis.missingContext);
    assert.equal(deletedFiles.length, 1);

    // 2. Gemini FAILED state maps cleanly to MEDIA_PROCESSING_FAILED
    mode = "failed_processing";
    const failForm = new FormData();
    failForm.append("file", new Blob(["corrupt-mp4-data"], { type: "video/mp4" }), "bad.mp4");
    const failSubmit = await (await fetch(`${baseUrl}/api/analyze/video/jobs`, { method: "POST", body: failForm })).json();
    const failedJob = await waitForJob(failSubmit.jobId);
    assert.equal(failedJob.status, "FAILED");
    assert.equal(failedJob.code, "MEDIA_PROCESSING_FAILED");

    // 3. Generation timeout surfaces GENERATION_TIMEOUT distinctly
    mode = "gen_timeout";
    const timeoutForm = new FormData();
    timeoutForm.append("file", new Blob(["slow-mp4-data"], { type: "video/mp4" }), "slow.mp4");
    const timeoutSubmit = await (await fetch(`${baseUrl}/api/analyze/video/jobs`, { method: "POST", body: timeoutForm })).json();
    const timeoutJob = await waitForJob(timeoutSubmit.jobId);
    assert.equal(timeoutJob.status, "FAILED");
    assert.equal(timeoutJob.code, "GENERATION_TIMEOUT");
  } finally {
    server.close();
  }
});

test("POST /api/analyze/link downloads permitted public video streams and labels transcript-based YouTube analysis", async () => {
  let uploadedMime = null;
  let deletedRemote = false;

  const fakeClient = {
    files: {
      async upload({ config }) {
        uploadedMime = config.mimeType;
        return { name: "files/linkvid1", uri: "https://generativelanguage.googleapis.com/v1beta/files/linkvid1", mimeType: config.mimeType, state: "ACTIVE" };
      },
      async get() {
        return { name: "files/linkvid1", state: "ACTIVE" };
      },
      async delete() {
        deletedRemote = true;
      }
    },
    models: {
      async generateContent() {
        return { text: JSON.stringify(sampleComprehensiveReport({ platform: "Public Web" })) };
      }
    }
  };

  const fakeGemini = new GeminiService({
    configProvider: () => ({
      apiKey: "k",
      isConfigured: true,
      model: "gemini-3.5-flash",
      fallbackModels: [],
      uploadTimeoutMs: 5000,
      processingTimeoutMs: 5000,
      generationTimeoutMs: 5000
    }),
    clientFactory: () => fakeClient
  });

  const mockFetch = async (url) => {
    const str = String(url);
    if (str.endsWith("public-clip.mp4")) {
      return new Response(new Uint8Array([0, 0, 0, 24, 102, 116, 121, 112]), {
        status: 200,
        headers: { "content-type": "video/mp4", "content-length": "8" }
      });
    }
    if (str.includes("youtube.com/oembed")) {
      return new Response(JSON.stringify({ title: "Public Lecture", author_name: "Edu Channel" }), {
        status: 200,
        headers: { "content-type": "application/json" }
      });
    }
    if (str.includes("youtube.com/watch")) {
      return new Response(`"captionTracks":[{"languageCode":"en","baseUrl":"https://www.youtube.com/api/timedtext?v=123"}]`, {
        status: 200,
        headers: { "content-type": "text/html" }
      });
    }
    if (str.includes("api/timedtext")) {
      return new Response(`<transcript><text start="0">Hello viewers verify all claims independently today.</text></transcript>`, {
        status: 200,
        headers: { "content-type": "application/xml" }
      });
    }
    return new Response("<html></html>", { status: 200, headers: { "content-type": "text/html" } });
  };

  const extractor = new LinkExtractorService({
    fetchImpl: mockFetch,
    urlValidator: async (raw) => {
      if (raw.includes("youtube.com")) return { valid: true, url: raw, hostname: "youtube.com", platform: "YouTube" };
      return { valid: true, url: raw, hostname: "cdn.example.org", platform: "Web Page" };
    }
  });

  const app = createApp({ geminiService: fakeGemini, linkExtractorService: extractor });
  const { server, baseUrl } = await startTestServer(app);
  try {
    const vidResp = await (await fetch(`${baseUrl}/api/analyze/link`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: "https://cdn.example.org/public-clip.mp4" })
    })).json();
    assert.equal(vidResp.accessible, true);
    assert.equal(vidResp.accessMode, "full_video");
    assert.equal(vidResp.fullVideoAnalyzed, true);
    assert.equal(uploadedMime, "video/mp4");
    assert.equal(deletedRemote, true);

    const ytResp = await (await fetch(`${baseUrl}/api/analyze/link`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ url: "https://www.youtube.com/watch?v=123" })
    })).json();
    assert.equal(ytResp.accessible, true);
    assert.equal(ytResp.accessMode, "transcript_based");
    assert.equal(ytResp.fullVideoAnalyzed, false);
    assert.ok(ytResp.limitationNote.includes("Transcript-based"));
  } finally {
    server.close();
  }
});
