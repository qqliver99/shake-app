import test from 'node:test';
import assert from 'node:assert/strict';
import { history, isChain, holds, cardFor, grow, newest, message, links } from '../public/chain.js';
const ana = { id: 'ana', name: 'ana' }, word = (id, text, more) => ({ id, kind: 'status', text, ts: 1, ...more });

test('an answer to your answer turns the card into a chain', () => {
  const photo = { id: 'x1', from: ana, kind: 'photo', ts: 1 }; assert.equal(isChain(photo), false);
  const one = grow(photo, word('y1', 'wow', { mine: true })); assert.equal(isChain(one), false, 'one answer is just a reply');
  const back = word('x2', 'thanks', { of: 'y1' }); assert.equal(cardFor([photo, one], 'ana', back), one);
  const two = grow(one, { ...back, ts: 5 }); assert.ok(isChain(two)); assert.deepEqual(history(two).map(m => [m.id, !!m.mine]), [['x1', false], ['y1', true], ['x2', false]]);
  assert.equal(two.ts, 5); assert.equal(newest(two).id, 'x2'); assert.equal(newest(two).from, ana); assert.ok(holds(two, 'x2') && holds(two, 'x1') && !holds(two, 'zz')); assert.equal(message(two, 'x2').text, 'thanks');
});
test('for whoever started it, what they sent is the first link', () => {
  const r = { id: 'y1', from: ana, kind: 'status', text: 'wow', of: 'x1', re: { kind: 'photo', text: '', thumb: 't' }, ts: 1 }, c = grow(r, word('x2', 'thanks', { mine: true }));
  assert.equal(isChain(r), false); assert.ok(isChain(c)); assert.deepEqual(history(c).map(m => m.kind), ['photo', 'status', 'status']); assert.ok(history(c)[0].mine);
  assert.equal(cardFor([c], 'ana', word('y2', 'again', { of: 'x1' })), c, 'a second answer to the same thing joins it');
});
test('nobody gets into a chain that isn’t theirs, and nothing but words joins one', () => {
  const c = grow({ id: 'x1', from: ana, kind: 'text', text: 'hi', ts: 1 }, word('y1', 'yo', { mine: true }));
  assert.equal(cardFor([c], 'bob', word('b1', 'hm', { of: 'y1' })), undefined); assert.equal(cardFor([c], 'ana', { id: 'p', kind: 'photo', of: 'y1' }), undefined); assert.equal(cardFor([c], 'ana', word('n', 'new')), undefined);
  assert.equal(cardFor([c], 'ana', word('n', 'x', { of: 'x1' })), undefined, 'x1 was theirs, so it can’t be what they answer');
});
test('the one answer that older versions kept is still there', () => {
  const r = { id: 'x1', from: ana, kind: 'text', text: 'hi', said: { kind: 'sticker', text: 'cool', re: { kind: 'text' } }, ts: 1 }; assert.equal(links(r)[0].text, 'cool'); assert.equal(links(r)[0].re, undefined);
  const c = grow(r, word('y2', 'hello?', { mine: true })); assert.equal(c.said, undefined); assert.equal(history(c).length, 3);
});
