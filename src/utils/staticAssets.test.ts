import test from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync } from "node:fs";
import { resolve } from "node:path";

const root = process.cwd();

test("static PWA manifest is valid JSON and all icon paths exist in public/", () => {
  const manifestPath = resolve(root, "public/manifest.webmanifest");
  assert.equal(existsSync(manifestPath), true);
  const manifest = JSON.parse(readFileSync(manifestPath, "utf8")) as {
    id: string;
    name: string;
    short_name: string;
    display: string;
    start_url: string;
    scope: string;
    icons: Array<{ src: string; sizes: string; type: string; purpose?: string }>;
  };

  assert.equal(manifest.id, "/");
  assert.equal(manifest.name, "NEURAL//DECK");
  assert.equal(manifest.display, "standalone");
  assert.equal(manifest.start_url, "/");
  assert.equal(manifest.scope, "/");
  assert.ok(manifest.icons.length >= 3);
  for (const icon of manifest.icons) {
    assert.ok(icon.src.startsWith("/"));
    assert.equal(existsSync(resolve(root, "public", icon.src.slice(1))), true);
  }
});

test("index.html links manifest and external theme-init.js with zero inline scripts", () => {
  const html = readFileSync(resolve(root, "index.html"), "utf8");
  assert.match(html, /<link\s+rel="manifest"\s+href="\/manifest\.webmanifest"\s*\/>/);
  assert.match(html, /<script\s+src="\/theme-init\.js"><\/script>/);
  const inlineScripts = [...html.matchAll(/<script(?![^>]*\bsrc=)[^>]*>/gi)];
  assert.equal(inlineScripts.length, 0);
  assert.equal(existsSync(resolve(root, "public/theme-init.js")), true);
});

test("Cloudflare Pages public/_headers enforces strict CSP and no-cache HTML rules", () => {
  const headers = readFileSync(resolve(root, "public/_headers"), "utf8");
  assert.match(
    headers,
    /Content-Security-Policy:\s*default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self' https:\/\/generativelanguage\.googleapis\.com https:\/\/openrouter\.ai; object-src 'none'; base-uri 'self'; frame-ancestors 'none'/
  );
  assert.match(headers, /Referrer-Policy:\s*strict-origin/);
  assert.match(headers, /X-Content-Type-Options:\s*nosniff/);
  assert.match(headers, /X-Frame-Options:\s*DENY/);
  assert.match(headers, /^\/\r?\n\s+Cache-Control:\s*no-cache/m);
  assert.match(headers, /^\/index\.html\r?\n\s+Cache-Control:\s*no-cache/m);
  assert.match(headers, /^\/manifest\.webmanifest\r?\n\s+Cache-Control:\s*no-cache/m);
  assert.match(headers, /^\/theme-init\.js\r?\n\s+Cache-Control:\s*no-cache/m);
  assert.match(headers, /^\/assets\/\*\r?\n\s+Cache-Control:\s*public, max-age=31536000, immutable/m);
});

test("retired server files and stale lockfile are removed", () => {
  assert.equal(existsSync(resolve(root, "server.ts")), false);
  assert.equal(existsSync(resolve(root, ".env.example")), false);
  assert.equal(existsSync(resolve(root, "bun.lock")), false);
});
