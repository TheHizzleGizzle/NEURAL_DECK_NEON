import type {
  BrainstormSession,
  CreativeSkill,
  DeckTuningConfig,
  ProviderKeys,
  UiPreferences,
} from "../types/deck";
import {
  CUSTOM_SKILLS_KEY,
  PROVIDER_KEYS_KEY,
  SESSIONS_KEY,
  TUNING_KEY,
  UI_PREFS_KEY,
  sanitizeTuningConfig,
  sanitizeUiPreferences,
} from "./storage";
import { mergeBackupData, validateAndParseBackup } from "./backupUtils";

export interface StorageSyncPatch {
  sessions?: BrainstormSession[];
  customSkills?: CreativeSkill[];
  providerKeys?: ProviderKeys;
  tuning?: DeckTuningConfig;
  uiPrefs?: UiPreferences;
}

/**
 * Reconciles storage events received across browser tabs/windows.
 * Returns a StorageSyncPatch with updated state or null if event is invalid or unrelated.
 *
 * Requirements & edge cases:
 * - Return null when key is unrecognized, newValue is null, or newValue is invalid JSON.
 * - SESSIONS_KEY: wrap in { sessions: parsed }, validate through validateAndParseBackup,
 *   and merge using mergeBackupData(currentSessions, currentCustomSkills, incoming, "merge").
 * - CUSTOM_SKILLS_KEY: parse array; if empty ([]), return { customSkills: [] } so deleting
 *   the last skill reflects cleanly; otherwise validate via validateAndParseBackup and return incoming skills.
 * - PROVIDER_KEYS_KEY: parse object, trim string fields -> return { providerKeys }.
 * - TUNING_KEY and UI_PREFS_KEY: require plain non-null non-array object; sanitize using
 *   sanitizeTuningConfig and sanitizeUiPreferences.
 */
export function reconcileStorageEvent(
  key: string | null,
  newValue: string | null,
  currentSessions: BrainstormSession[],
  currentCustomSkills: CreativeSkill[]
): StorageSyncPatch | null {
  if (!key || newValue === null) return null;

  let parsed: unknown;
  try {
    parsed = JSON.parse(newValue);
  } catch {
    return null;
  }

  switch (key) {
    case SESSIONS_KEY: {
      if (!Array.isArray(parsed)) return null;
      try {
        const payload = validateAndParseBackup(JSON.stringify({ sessions: parsed }));
        const merged = mergeBackupData(currentSessions, currentCustomSkills, payload, "merge");
        return { sessions: merged.sessions };
      } catch {
        return null;
      }
    }

    case CUSTOM_SKILLS_KEY: {
      if (!Array.isArray(parsed)) return null;
      if (parsed.length === 0) {
        return { customSkills: [] };
      }
      try {
        const payload = validateAndParseBackup(JSON.stringify({ customSkills: parsed }));
        return { customSkills: payload.customSkills };
      } catch {
        return null;
      }
    }

    case PROVIDER_KEYS_KEY: {
      if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) {
        return null;
      }
      const raw = parsed as Record<string, unknown>;
      const hasGemini = "geminiApiKey" in raw && raw.geminiApiKey !== undefined;
      const hasOpenRouter =
        "openRouterApiKey" in raw && raw.openRouterApiKey !== undefined;
      if (hasGemini && typeof raw.geminiApiKey !== "string") {
        return null;
      }
      if (hasOpenRouter && typeof raw.openRouterApiKey !== "string") {
        return null;
      }
      if (!hasGemini && !hasOpenRouter) {
        return null;
      }
      return {
        providerKeys: {
          geminiApiKey:
            typeof raw.geminiApiKey === "string" ? raw.geminiApiKey.trim() : "",
          openRouterApiKey:
            typeof raw.openRouterApiKey === "string"
              ? raw.openRouterApiKey.trim()
              : "",
        },
      };
    }

    case TUNING_KEY: {
      if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) {
        return null;
      }
      return { tuning: sanitizeTuningConfig(parsed) };
    }

    case UI_PREFS_KEY: {
      if (typeof parsed !== "object" || parsed === null || Array.isArray(parsed)) {
        return null;
      }
      return { uiPrefs: sanitizeUiPreferences(parsed) };
    }

    default:
      return null;
  }
}
