import test from 'node:test';
import assert from 'node:assert/strict';
import { toCatalogItem, translateName } from './generate_exercise_catalog.mjs';

test('transforms dataset fields into a compact Spanish catalog entry without media bytes', () => {
  const item = toCatalogItem({
    id: '0025',
    name: 'barbell bench press',
    category: 'chest',
    body_part: 'chest',
    equipment: 'barbell',
    instructions: { es: 'Empuja la barra hacia arriba.' },
    instruction_steps: { es: ['Recuéstate en el banco.', 'Empuja la barra.'] },
    muscle_group: 'pectorals',
    secondary_muscles: ['triceps'],
    target: 'pectorals',
    image: 'images/0025-EIeI8Vf.jpg',
    gif_url: 'videos/0025-EIeI8Vf.gif',
    attribution: '© Gym visual — https://gymvisual.com/',
  });
  assert.equal(item.nameEs, 'Press de banca plano con barra');
  assert.equal(item.nameEn, 'barbell bench press');
  assert.equal(item.category, 'Pecho');
  assert.equal(item.equipment, 'Barra');
  assert.deepEqual(item.steps, ['Recuéstate en el banco.', 'Empuja la barra.']);
  assert.equal(item.gifPath, 'videos/0025-EIeI8Vf.gif');
  assert.equal(Object.hasOwn(item, 'gif'), false);
});

test('falls back to the Spanish instruction paragraph when steps are unavailable', () => {
  const item = toCatalogItem({ id: 1, name: 'front plank', instructions: { es: 'Mantén el cuerpo alineado.' } });
  assert.deepEqual(item.steps, ['Mantén el cuerpo alineado.']);
});

test('manual exercise names are deterministic and reviewed', () => {
  assert.equal(translateName('walking lunge'), 'Zancadas caminando');
});
