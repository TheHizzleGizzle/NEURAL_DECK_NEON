import type { DeckTuningConfig } from "../types/deck";

/**
 * Redact sensitive API keys and authorization headers from error messages and text.
 */
export function redactSecrets(input: string): string {
  if (!input) return "";
  return input
    .replace(/AIza[A-Za-z0-9_-]{8,}/g, "[REDACTED]")
    .replace(/sk-or-[A-Za-z0-9_-]{8,}/g, "[REDACTED]")
    .replace(/(Bearer\s+)\S+/gi, "$1[REDACTED]");
}

export interface DiagnosticsInput {
  appVersion: string;
  buildSha: string;
  isNative: boolean;
  isStandalone: boolean;
  inAppBrowser: string | null;
  isOnline: boolean;
  provider: DeckTuningConfig["provider"];
  activeModel: string;
  hasGeminiKey: boolean;
  hasOpenRouterKey: boolean;
  sessionCount: number;
  storageApproxKb: number;
  storageFull: boolean;
  lastError: string | null;
}

/**
 * Builds a plain-text key-redacted diagnostic report suitable for copying to clipboard or bug reports.
 * Keys are NEVER echoed; only boolean presence is reported.
 */
export function buildDiagnosticsReport(input: DiagnosticsInput): string {
  let platform = "web-browser";
  if (input.isNative) {
    platform = "android-native";
  } else if (input.isStandalone) {
    platform = "web-pwa-standalone";
  }

  const lines = [
    `version: ${input.appVersion} (${input.buildSha})`,
    `platform: ${platform}`,
    `inAppBrowser: ${input.inAppBrowser ?? "none"}`,
    `online: ${input.isOnline}`,
    `provider: ${input.provider}`,
    `activeModel: ${input.activeModel}`,
    `geminiKeySaved: ${input.hasGeminiKey}`,
    `openRouterKeySaved: ${input.hasOpenRouterKey}`,
    `sessions: ${input.sessionCount}`,
    `storageApproxKb: ${input.storageApproxKb}`,
    `storageFull: ${input.storageFull}`,
    `lastError: ${input.lastError ? redactSecrets(input.lastError) : "none"}`,
  ];

  return lines.join("\n");
}
