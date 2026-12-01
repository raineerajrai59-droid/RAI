import { createApp } from "./app.js";
import { getConfig } from "./config/env.js";

const config = getConfig();
const app = createApp();

const server = app.listen(config.port, () => {
  console.log(
    `RAI backend listening on http://localhost:${config.port} (model=${config.model}, fallbacks=[${config.fallbackModels.join(",")}], geminiConfigured=${config.isConfigured}, timeouts={upload:${config.uploadTimeoutMs}ms,processing:${config.processingTimeoutMs}ms,gen:${config.generationTimeoutMs}ms})`
  );
});

server.requestTimeout = 300_000;
server.headersTimeout = 65_000;
server.keepAliveTimeout = 62_000;
