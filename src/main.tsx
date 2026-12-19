import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
// Self-hosted fonts: no Google Fonts request, so the app renders correctly offline / on first launch.
import "@fontsource/ibm-plex-mono/latin-400.css";
import "@fontsource/ibm-plex-mono/latin-500.css";
import "@fontsource/ibm-plex-mono/latin-600.css";
import "@fontsource/ibm-plex-mono/latin-700.css";
import "@fontsource/plus-jakarta-sans/latin-400.css";
import "@fontsource/plus-jakarta-sans/latin-500.css";
import "@fontsource/plus-jakarta-sans/latin-600.css";
import "@fontsource/plus-jakarta-sans/latin-700.css";
import "./index.css";
import App from "./App";
import { IS_NATIVE } from "./platform/native";

if (!IS_NATIVE) {
  navigator.serviceWorker
    ?.getRegistrations()
    .then((regs) => {
      for (const reg of regs) {
        void reg.unregister();
      }
    })
    .catch(() => {});

  window.addEventListener("vite:preloadError", () => {
    try {
      if (!sessionStorage.getItem("neural_deck_preload_reload_v1")) {
        sessionStorage.setItem("neural_deck_preload_reload_v1", "1");
        window.location.reload();
      }
    } catch {
      // Ignore SecurityError / unavailable sessionStorage without looping reloads
    }
  });

  if (window.matchMedia("(display-mode: standalone)").matches) {
    void navigator.storage?.persist?.();
  }
}

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <App />
  </StrictMode>
);
