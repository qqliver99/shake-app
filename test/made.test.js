import test from 'node:test'; import assert from 'node:assert'; import { madeOn, signed } from '../public/made.js';
test('the label says which app made it', async () => {
  for (const type of ['video/mp4', 'video/webm', 'image/jpeg']) for (const app of ['shake', 'zero']) { const b = new Blob(['x'.repeat(100)], { type }), s = signed(b, app); assert.equal(await madeOn(b), null); assert.equal(await madeOn(s), app); assert.equal(s.type, type); }
  const b = new Blob(['x']); assert.equal(signed(b, null), b); assert.equal(await madeOn(b), null); assert.equal(await madeOn(new Blob([])), null);
});
