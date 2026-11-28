#!/usr/bin/env node

/** Downloads a local-only pack of 40 exercise thumbnails/GIFs for offline APK demos.
 * Run: node tools/download_exercise_demo_media.mjs
 * Files go to ignored local-media/ and are copied into the local app resources at build time.
 */
import { mkdir, writeFile } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import process from 'node:process';

const DATASET_URL = 'https://raw.githubusercontent.com/hasaneyldrm/exercises-dataset/main/data/exercises.json';
const MEDIA_BASE = 'https://raw.githubusercontent.com/hasaneyldrm/exercises-dataset/main/';
const OUTPUT_ROOT = resolve('local-media');
const PINNED_IDS = ['0043', '0025', '2330', '0405', '0292', '0085', '1460'];
const POPULAR_NAMES = [
  /barbell bench press/i, /barbell full squat/i, /dumbbell seated shoulder press/i,
  /dumbbell one arm bent-over row/i, /barbell romanian deadlift/i, /walking lunge/i,
  /push-up$/i, /pull-up$/i, /dumbbell biceps curl/i, /barbell curl$/i,
  /dumbbell lateral raise/i, /cable triceps pushdown/i, /barbell deadlift/i,
  /dumbbell bench press/i, /dumbbell goblet squat/i, /front plank/i,
  /cable lat pulldown full range/i, /barbell front squat/i, /barbell incline bench press/i,
];

function safeRelativePath(path) {
  return typeof path === 'string' && /^(images|videos)\/[A-Za-z0-9._-]+\.(jpg|gif)$/i.test(path) && !path.includes('..');
}

async function fetchJson(url) {
  const response = await fetch(url, { headers: { 'user-agent': 'GYM-VIP-local-demo-media' } });
  if (!response.ok) throw new Error(`Descarga fallida (${response.status}): ${url}`);
  return response.json();
}

const dataset = await fetchJson(DATASET_URL);
const byId = new Map(dataset.map((item) => [String(item.id), item]));
const selected = new Map();
for (const id of PINNED_IDS) if (byId.has(id)) selected.set(id, byId.get(id));
for (const pattern of POPULAR_NAMES) {
  const match = dataset.find((item) => pattern.test(item.name));
  if (match) selected.set(String(match.id), match);
}
for (const item of dataset) {
  if (selected.size >= 40) break;
  if (['chest', 'back', 'upper legs', 'shoulders', 'waist', 'upper arms'].includes(item.category)) {
    selected.set(String(item.id), item);
  }
}

if (selected.size < 30) throw new Error(`Solo se encontraron ${selected.size} ejercicios; se requieren al menos 30.`);
let downloaded = 0;
for (const item of selected.values()) {
  for (const relativePath of [item.image, item.gif_url]) {
    if (!safeRelativePath(relativePath)) continue;
    const url = MEDIA_BASE + relativePath;
    const response = await fetch(url, { headers: { 'user-agent': 'GYM-VIP-local-demo-media' } });
    if (!response.ok) {
      console.warn(`Se omitió ${relativePath} (${response.status}).`);
      continue;
    }
    const target = resolve(OUTPUT_ROOT, relativePath);
    await mkdir(dirname(target), { recursive: true });
    await writeFile(target, new Uint8Array(await response.arrayBuffer()));
    downloaded++;
  }
}

console.log(`Descargas locales completadas: ${downloaded} medios de ${selected.size} ejercicios.`);
console.log(`Carpeta: ${OUTPUT_ROOT}`);
console.log('Uso académico local; no incluir ni redistribuir estos archivos. Atribución: © Gym visual — https://gymvisual.com/');
