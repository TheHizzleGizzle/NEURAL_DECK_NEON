/**
 * Browser environment and PWA runtime detection.
 */

/**
 * Detects known in-app webviews (Discord, WhatsApp, Instagram, Facebook, Messenger, Line, Snapchat, TikTok, etc.)
 * Returns a friendly name for the in-app browser or null if standard browser.
 */
export function detectInAppBrowser(userAgent: string): string | null {
  if (!userAgent) return null;

  if (/Discord/i.test(userAgent)) return "Discord";
  if (/WhatsApp/i.test(userAgent)) return "WhatsApp";
  if (/Instagram/i.test(userAgent)) return "Instagram";
  if (/FBAN|FBAV/i.test(userAgent)) return "Facebook";
  if (/Messenger/i.test(userAgent)) return "Messenger";
  if (/Line\//i.test(userAgent)) return "Line";
  if (/Snapchat/i.test(userAgent)) return "Snapchat";
  if (/BytedanceWebview|TikTok/i.test(userAgent)) return "TikTok";
  // Generic Android WebView token (e.g. "; wv)")
  if (/;\s*wv\)/i.test(userAgent) || /\bwv\b/i.test(userAgent)) return "an in-app browser";

  return null;
}

/**
 * Checks if the user agent is a mobile Chromium-based browser (e.g. Chrome, Brave, Edge on Android).
 */
export function isMobileChromium(userAgent: string): boolean {
  if (!userAgent) return false;
  return /android/i.test(userAgent) && /chrome|chromium|edga|brave/i.test(userAgent);
}

/**
 * Checks if the web app is running in standalone display mode (installed PWA).
 * Safe to call in SSR/Node environments where window is undefined.
 */
export function isStandaloneDisplayMode(): boolean {
  if (typeof window === "undefined") return false;

  try {
    if (typeof window.matchMedia === "function" && window.matchMedia("(display-mode: standalone)").matches) {
      return true;
    }
  } catch {
    // matchMedia not supported or throws
  }

  // iOS Safari standalone flag
  const nav = typeof navigator !== "undefined" ? (navigator as { standalone?: boolean }) : undefined;
  if (nav?.standalone === true) {
    return true;
  }

  return false;
}
