import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
const root = new URL('../composeApp/src/commonMain/composeResources/files/', import.meta.url);
const templates = JSON.parse(await readFile(new URL('training_templates.json', root), 'utf8'));
const catalog = JSON.parse(await readFile(new URL('exercise_catalog.json', root), 'utf8'));
const ids = new Set(catalog.map(item => item.id));
assert.equal(templates.length, 8);
assert.equal(new Set(templates.map(item => item.id)).size, 8);
let days = 0, exercises = 0, withoutExactMedia = new Set();
for (const template of templates) {
  assert.ok(template.title && template.description && template.frequency);
  assert.ok(template.days.length >= 3);
  for (const day of template.days) {
    days++;
    assert.ok(day.title && day.items.length >= 4);
    for (const item of day.items) {
      exercises++;
      assert.ok(item.name && item.reps && item.sets > 0 && item.rest >= 60 && item.rest <= 120);
      if (item.catalogId) assert.ok(ids.has(item.catalogId), `${item.name}: missing catalog id`);
      else withoutExactMedia.add(item.name);
    }
  }
}
console.log(JSON.stringify({ templates: templates.length, days, exercises, withoutExactMedia: [...withoutExactMedia] }, null, 2));
