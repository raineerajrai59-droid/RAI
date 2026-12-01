import crypto from "node:crypto";
import fs from "node:fs";

export class AnalysisCacheService {
  constructor({ ttlMs = 15 * 60 * 1000, maxEntries = 200 } = {}) {
    this.ttlMs = ttlMs;
    this.maxEntries = maxEntries;
    this.store = new Map();
  }

  hashText(namespace, text) {
    return crypto
      .createHash("sha256")
      .update(`${namespace}:${text}`)
      .digest("hex");
  }

  async hashFile(namespace, filePath) {
    return new Promise((resolve, reject) => {
      const hash = crypto.createHash("sha256").update(`${namespace}:`);
      const stream = fs.createReadStream(filePath);
      stream.on("data", (chunk) => hash.update(chunk));
      stream.on("end", () => resolve(hash.digest("hex")));
      stream.on("error", reject);
    });
  }

  get(key) {
    const entry = this.store.get(key);
    if (!entry) return null;
    if (Date.now() > entry.expiresAt) {
      this.store.delete(key);
      return null;
    }
    return entry.value;
  }

  set(key, value) {
    if (this.store.size >= this.maxEntries) {
      const oldestKey = this.store.keys().next().value;
      if (oldestKey !== undefined) this.store.delete(oldestKey);
    }
    this.store.set(key, {
      value,
      expiresAt: Date.now() + this.ttlMs
    });
  }
}
