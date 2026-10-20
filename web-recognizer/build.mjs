import { build } from "esbuild";
import { copyFile, mkdir } from "node:fs/promises";
import { dirname, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const root = resolve(here, "..");
const assets = resolve(root, "app/src/main/assets");
const modules = resolve(here, "node_modules");

await mkdir(assets, { recursive: true });
await mkdir(resolve(assets, "ort"), { recursive: true });
await mkdir(resolve(assets, "models"), { recursive: true });

await build({
  entryPoints: [resolve(here, "src/bridge.js")],
  outfile: resolve(assets, "chess-recognizer.js"),
  bundle: true,
  minify: true,
  platform: "browser",
  format: "iife",
  target: ["chrome105"],
  legalComments: "eof",
  sourcemap: false,
  logLevel: "info",
});

const copyPairs = [
  [resolve(modules, "@scoriiu/fenshot/model/chess-tiles-v2.onnx"), resolve(assets, "models/chess-tiles-v2.onnx")],
  [resolve(modules, "onnxruntime-web/dist/ort-wasm-simd-threaded.mjs"), resolve(assets, "ort/ort-wasm-simd-threaded.mjs")],
  [resolve(modules, "onnxruntime-web/dist/ort-wasm-simd-threaded.wasm"), resolve(assets, "ort/ort-wasm-simd-threaded.wasm")],
];
for (const [source, destination] of copyPairs) await copyFile(source, destination);
console.log("Packaged the Fenshot ONNX model + threaded SIMD WASM runtime for Android WebView; document isolation headers are added by the native asset bridge.");
