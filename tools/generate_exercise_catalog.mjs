#!/usr/bin/env node

/**
 * Generates the small, Spanish-first catalog metadata shipped with the app.
 * It downloads only the dataset JSON; images/GIFs are never fetched here.
 * Usage: node tools/generate_exercise_catalog.mjs [--source path/to/exercises.json]
 */

import { readFile, mkdir, writeFile } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';
import process from 'node:process';

const SOURCE_URL = 'https://raw.githubusercontent.com/hasaneyldrm/exercises-dataset/main/data/exercises.json';
const DEFAULT_OUTPUT = 'composeApp/src/commonMain/composeResources/files/exercise_catalog.json';

// One translation table keeps the exercise taxonomy consistent throughout the app.
export const translations = {
  category: {
    abdominals: 'Abdominales', abductors: 'Abductores', adductors: 'Aductores', arms: 'Brazos',
    back: 'Espalda', calves: 'Pantorrillas', cardio: 'Cardio', chest: 'Pecho', core: 'Zona media',
    forearms: 'Antebrazos', full_body: 'Cuerpo completo', glutes: 'Glúteos', hamstrings: 'Isquiotibiales',
    shoulders: 'Hombros', thighs: 'Muslos', waist: 'Zona media', 'upper arms': 'Brazos',
    'lower arms': 'Antebrazos', 'upper legs': 'Piernas', 'lower legs': 'Pantorrillas',
  },
  equipment: {
    'body weight': 'Peso corporal', barbell: 'Barra', dumbbell: 'Mancuernas', cable: 'Polea',
    'leverage machine': 'Máquina de palanca', 'smith machine': 'Máquina Smith', kettlebell: 'Pesa rusa',
    band: 'Banda elástica', 'stability ball': 'Balón de estabilidad', 'medicine ball': 'Balón medicinal',
    'ez barbell': 'Barra Z', 'olympic barbell': 'Barra olímpica', 'weighted': 'Con peso',
    'roller': 'Rodillo', 'rope': 'Cuerda', 'bench': 'Banco', 'chair': 'Silla', 'box': 'Cajón',
    'bosu ball': 'Bosu', 'resistance band': 'Banda elástica', 'suspension': 'Suspensión',
    'assisted': 'Asistido', 'trap bar': 'Barra hexagonal', 'wheel roller': 'Rueda abdominal',
  },
  muscle: {
    abs: 'Abdominales', abductors: 'Abductores', adductors: 'Aductores', biceps: 'Bíceps',
    calves: 'Pantorrillas', cardio: 'Cardio', delts: 'Deltoides', forearms: 'Antebrazos',
    glutes: 'Glúteos', hamstrings: 'Isquiotibiales', lats: 'Dorsales', 'levator scapulae': 'Elevador de la escápula',
    pectorals: 'Pectorales', quads: 'Cuádriceps', 'serratus anterior': 'Serrato anterior',
    'spine': 'Espalda baja', traps: 'Trapecios', triceps: 'Tríceps', 'upper back': 'Espalda alta',
    'lower back': 'Espalda baja', 'hip flexors': 'Flexores de cadera', 'neck': 'Cuello',
    'obliques': 'Oblicuos', 'rotator cuff': 'Manguito rotador', 'wrists': 'Muñecas',
    waist: 'Zona media', 'upper legs': 'Piernas', 'lower legs': 'Pantorrillas',
    'upper arms': 'Brazos', 'lower arms': 'Antebrazos', shoulders: 'Hombros',
    chest: 'Pecho', back: 'Espalda', 'full body': 'Cuerpo completo',
  },
};

// Hand-reviewed Spanish names for the exercises most likely to appear in existing routines.
export const nameOverrides = {
  'barbell full squat': 'Sentadilla libre con barra',
  'barbell bench press': 'Press de banca plano con barra',
  'cable lat pulldown full range of motion': 'Jalón al pecho en polea',
  'twin handle parallel grip lat pulldown': 'Jalón al pecho con agarre paralelo',
  'dumbbell seated shoulder press': 'Press de hombros sentado con mancuernas',
  'dumbbell one arm bent-over row': 'Remo con mancuerna a una mano',
  'barbell romanian deadlift': 'Peso muerto rumano con barra',
  'walking lunge': 'Zancadas caminando',
  'front plank': 'Plancha frontal',
  'barbell bent over row': 'Remo inclinado con barra',
  'dumbbell lateral raise': 'Elevación lateral con mancuernas',
  'dumbbell biceps curl': 'Curl de bíceps con mancuernas',
  'barbell curl': 'Curl de bíceps con barra',
  'cable triceps pushdown': 'Extensión de tríceps en polea',
  'push-up': 'Flexiones de brazos',
  'pull-up': 'Dominadas',
  'bodyweight squat': 'Sentadilla con peso corporal',
  'barbell deadlift': 'Peso muerto con barra',
  'dumbbell bench press': 'Press de banca con mancuernas',
  'dumbbell romanian deadlift': 'Peso muerto rumano con mancuernas',
  'dumbbell one arm shoulder press': 'Press de hombros a una mano con mancuerna',
  'dumbbell one arm shoulder press v 2': 'Press de hombros a una mano con mancuerna (variante)',
  'barbell front squat': 'Sentadilla frontal con barra',
  'barbell incline bench press': 'Press inclinado con barra',
  'barbell decline bench press': 'Press declinado con barra',
  'barbell hip thrust': 'Empuje de cadera con barra',
  'dumbbell goblet squat': 'Sentadilla goblet con mancuerna',
  'dumbbell shrug': 'Encogimiento de hombros con mancuernas',
  'plank': 'Plancha abdominal',
};

const wordTranslations = {
  'barbell': 'barra', 'dumbbell': 'mancuerna', 'cable': 'polea', 'machine': 'máquina',
  'smith': 'smith', 'kettlebell': 'pesa rusa', 'band': 'banda', 'resistance': 'resistencia',
  'bodyweight': 'peso corporal', 'body': 'cuerpo', 'weight': 'peso', 'weighted': 'con peso',
  'bench': 'banco', 'incline': 'inclinado', 'decline': 'declinado', 'front': 'frontal',
  'rear': 'posterior', 'side': 'lateral', 'seated': 'sentado', 'sitting': 'sentado',
  'standing': 'de pie', 'lying': 'acostado', 'kneeling': 'arrodillado', 'bent': 'inclinado',
  'over': 'sobre', 'one': 'una', 'two': 'dos', 'single': 'una', 'arm': 'brazo', 'leg': 'pierna',
  'grip': 'agarre', 'close': 'cerrado', 'wide': 'amplio', 'reverse': 'invertido',
  'neutral': 'neutro', 'parallel': 'paralelo', 'alternating': 'alterno', 'assisted': 'asistido',
  'squat': 'sentadilla', 'press': 'press', 'row': 'remo', 'curl': 'curl', 'pulldown': 'jalón',
  'pull-up': 'dominada', 'push-up': 'flexión', 'deadlift': 'peso muerto', 'lunge': 'zancada',
  'raise': 'elevación', 'extension': 'extensión', 'fly': 'apertura', 'crunch': 'abdominal',
  'plank': 'plancha', 'shrug': 'encogimiento', 'kickback': 'patada', 'rotation': 'rotación',
  'calf': 'pantorrilla', 'calves': 'pantorrillas', 'hip': 'cadera', 'thrust': 'empuje',
  'triceps': 'tríceps', 'biceps': 'bíceps', 'shoulder': 'hombro', 'chest': 'pecho',
  'back': 'espalda', 'abdominal': 'abdominal', 'abs': 'abdominales', 'overhead': 'sobre la cabeza',
  'rope': 'cuerda', 'plate': 'disco', 'stability': 'estabilidad', 'ball': 'balón',
  'medicine': 'medicinal', 'step': 'paso', 'box': 'cajón', 'with': 'con', 'and': 'y',
  'to': 'a', 'from': 'desde', 'on': 'sobre', 'the': '', 'v.': 'variante',
};

function normalizeEnglish(value) {
  return String(value ?? '').toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim().replace(/\s+/g, ' ');
}

export function translateName(name) {
  const normalized = normalizeEnglish(name);
  if (nameOverrides[normalized]) return nameOverrides[normalized];
  return normalized.split(' ').map((word) => wordTranslations[word] ?? word)
    .filter(Boolean).join(' ').replace(/\s+/g, ' ').replace(/^./, (m) => m.toLocaleUpperCase('es'));
}

function translated(map, value) {
  const source = String(value ?? '').trim().toLowerCase();
  if (!source) return '';
  return map[source] ?? source.split(/\s+/).map((word) => wordTranslations[word] ?? word).join(' ');
}

export function toCatalogItem(item) {
  const spanishSteps = item.instruction_steps?.es;
  const spanishInstruction = item.instructions?.es;
  const steps = Array.isArray(spanishSteps) && spanishSteps.length > 0
    ? spanishSteps
    : (spanishInstruction ? [spanishInstruction] : []);
  return {
    id: String(item.id),
    nameEs: translateName(item.name),
    nameEn: String(item.name ?? ''),
    category: translated(translations.category, item.category),
    bodyPart: translated(translations.muscle, item.body_part),
    target: translated(translations.muscle, item.target),
    equipment: translated(translations.equipment, item.equipment),
    muscleGroup: translated(translations.muscle, item.muscle_group),
    secondaryMuscles: Array.isArray(item.secondary_muscles)
      ? item.secondary_muscles.map((muscle) => translated(translations.muscle, muscle))
      : [],
    steps,
    imagePath: String(item.image ?? ''),
    gifPath: String(item.gif_url ?? ''),
    attribution: String(item.attribution ?? '© Gym visual — https://gymvisual.com/'),
  };
}

async function loadSource(sourcePath) {
  if (sourcePath) return JSON.parse(await readFile(resolve(sourcePath), 'utf8'));
  const response = await fetch(SOURCE_URL, { headers: { 'user-agent': 'GYM-VIP-mobile-catalog-generator' } });
  if (!response.ok) throw new Error(`No se pudo descargar el dataset (${response.status}).`);
  return response.json();
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  const sourceIndex = process.argv.indexOf('--source');
  const outputIndex = process.argv.indexOf('--output');
  const sourcePath = sourceIndex >= 0 ? process.argv[sourceIndex + 1] : undefined;
  const outputPath = resolve(outputIndex >= 0 ? process.argv[outputIndex + 1] : DEFAULT_OUTPUT);

  try {
    const source = await loadSource(sourcePath);
    if (!Array.isArray(source)) throw new Error('El dataset debe ser un arreglo JSON de ejercicios.');
    const catalog = source.map(toCatalogItem).filter((item) => item.id && item.nameEs && item.gifPath);
    await mkdir(dirname(outputPath), { recursive: true });
    const output = `${JSON.stringify(catalog)}\n`;
    await writeFile(outputPath, output, 'utf8');
    console.log(`Catálogo generado: ${catalog.length} ejercicios, ${(Buffer.byteLength(output) / 1024).toFixed(1)} KB.`);
    console.log(`Salida: ${outputPath}`);
  } catch (error) {
    console.error(error instanceof Error ? error.message : error);
    process.exitCode = 1;
  }
}
