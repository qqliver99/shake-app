// The Timeline screen, the full-screen videos, comments and SHAKE LIKE!!
import { el, sticker, stickerBtns } from './ui.js';
import { COMMENT_MAX } from './names.js';
import { play } from './sounds.js';
import { T, lang } from './lang.js';

export function createTimeline({ feed, icon, face, tag, address, person, sheet, closeSheet, toast, paintStatus, buzz, newPost, keepFile }) {
  const $ = id => document.getElementById(id), urls = new Map(), name = p => person(p).name || T('them');
  const src = p => { if (!urls.has(p.id)) urls.set(p.id, URL.createObjectURL(p.blob)); return urls.get(p.id); };
  const ago = t => { const m = Math.floor((Date.now() - t) / 60000); return m < 1 ? T('now') : m < 60 ? T('{0}m', m) : m < 1440 ? T('{0}h', Math.floor(m / 60)) : T('{0}d', Math.floor(m / 1440)); };
  let reel = null, talking = null, liking = null; // the videos, the post whose comments are open, the post waiting for a shake

  const locked = (p, what) => { play('oops'); toast(T(what === 'comment' ? 'Locked. Get near {0} to comment.' : 'Locked. Get near {0} to SHAKE LIKE!!', name(p))); };
  const lock = () => icon('lock', 'lock');
  // Saves a copy with the watermark of whoever posted it.
  const saver = p => (p.kind === 'photo' || p.kind === 'video') && p.blob && el('button', { className: 'keep', ariaLabel: T('Save'), onclick: async e => { const b = e.currentTarget; b.disabled = true; await keepFile(p); b.disabled = false; } }, icon('save'));
  // The buttons under a post, or down the side of a video.
  function acts(p, video) {
    const v = feed.view(p), can = feed.can(p), n = x => el('span', {}, x ? String(x) : ''), solid = video && window.Desk;
    const vote = (way, label, k) => el('button', { className: 'a-' + k, ariaPressed: String(v.my.vote === way), ariaLabel: `${label}, ${v[k]}`, onclick: () => { play('pick', way > 0 ? 4 : 1); feed.react(p, { vote: v.my.vote === way ? 0 : way }); } }, icon(k), n(v[k]));
    return el('div', { className: 'acts' }, video && saver(p), vote(1, T('Upvote'), 'up'), vote(-1, T('Downvote'), 'down'),
      el('button', { className: 'a-sticker', ariaPressed: String(!!v.my.sticker), ariaLabel: T('React with a sticker'), onclick: () => pickReaction(p) }, v.my.sticker ? sticker(v.my.sticker) : icon(solid ? 'stickerFull' : 'sticker')),
      el('button', { className: 'a-comment' + (can ? '' : ' locked'), ariaLabel: `${T('Comments')}, ${v.said}${can ? '' : ', ' + T('locked')}`, onclick: () => can || v.said ? comments(p) : locked(p, 'comment') }, icon('comment'), n(v.said), !can && lock()),
      el('button', { className: 'a-like' + (can ? '' : ' locked'), ariaPressed: String(!!v.my.like), ariaLabel: `SHAKE LIKE!!, ${v.likes}${can ? '' : ', ' + T('locked')}`, onclick: () => askShake(p) }, icon(solid ? 'shakeFull' : 'shake'), el('b', {}, 'SHAKE LIKE!!'), n(v.likes), !can && !v.my.like && lock()));
  }
  function chips(p) { const s = Object.entries(feed.view(p).stickers); return s.length > 0 && el('div', { className: 'chips' }, ...s.map(([id, n]) => el('span', {}, sticker(id), String(n)))); }
  function body(p) {
    if (p.kind === 'text') return el('p', { className: 'txt' }, p.text);
    if (p.kind === 'status') return paintStatus(el('p', { className: 'txt status' }, p.text), p);
    if (p.kind === 'sticker') return sticker(p.text);
    const still = p.kind === 'photo' && p.blob ? src(p) : p.thumb, wait = !p.blob && el('small', { className: 'wait' }, feed.can(p) ? T('Loading…') : T('Get near {0} to load it', name(p)));
    if (p.kind === 'photo') return el('div', { className: 'pic' }, still && el('img', { src: still, alt: T('Photo from {0}', name(p)) }), wait);
    return el('button', { className: 'pic vid', ariaLabel: T('Video from {0}', name(p)) }, still && el('img', { src: still, alt: '' }), icon('play', 'go'), wait);
  }
  const watch = p => p.blob ? openReel(p) : toast(feed.can(p) ? T('Still loading. Give it a moment.') : T('Get near {0} to load it', name(p)));
  // Two quick taps upvote. A single tap waits a moment first, to be sure it isn't half of a double one.
  let last = {};
  function tap(p, e, one) {
    if (e.detail === 0) return one?.(); // pressed with a keyboard or a screen reader
    const now = performance.now(), twice = last.id === p.id && now - last.t < 300; clearTimeout(last.timer);
    last = { id: p.id, t: now, timer: !twice && one && setTimeout(one, 300) };
    if (!twice) return;
    if (feed.view(p).my.vote !== 1) feed.react(p, { vote: 1 });
    play('upvote'); buzz(30);
    const pop = el('div', { className: 'upPop', ariaHidden: 'true' }, icon('up'), ...[-1, 0, 1].map(i => { const s = icon('up', 'bit'); s.style.setProperty('--i', i); return s; }));
    pop.style.left = e.clientX + 'px'; pop.style.top = e.clientY + 'px'; document.body.append(pop); setTimeout(() => pop.remove(), 850);
  }
  const card = p => el('div', { className: 'card post', id: 'post-' + p.id },
    el('div', { className: 'who' }, face(person(p)), el('span', {}, p.mine ? T('You') : address(person(p)), ' ', !p.mine && tag(person(p))), el('time', {}, ago(p.ts)), saver(p), p.mine && el('button', { className: 'plain bin', onclick: () => sure(p) }, T('Delete'))),
    el('div', { className: 'taps', onclick: e => tap(p, e, p.kind === 'video' && (() => watch(p))) }, body(p)), p.cap && el('p', { className: 'cap' }, p.cap), chips(p), acts(p));
  function sure(p) {
    sheet(el('h2', {}, T('Delete this post?')), el('p', {}, T('It also goes from your buddies’ phones the next time you’re near them.')),
      el('div', { className: 'row' }, el('button', { onclick: closeSheet }, T('Keep it')), el('button', { id: 'reallyDelete', style: 'background:var(--hot)', onclick: () => { closeSheet(); play('out'); feed.erase(p); } }, T('Delete'))));
  }

  // Only what changed is drawn again: replacing a button under someone's finger would lose the tap.
  const cards = new Map(), looks = p => { const w = person(p); return JSON.stringify([feed.view(p), feed.can(p), !!p.blob, w.name, w.addr, w.zero, w.hue, w.pic, ago(p.ts), lang()]); };
  function lay(all) {
    const host = $('posts');
    if (!all.length) { cards.clear(); return host.replaceChildren(el('p', {}, T('Nothing here yet. Post something, or get near a shake buddy to see their posts.'))); }
    if (!cards.size) host.replaceChildren();
    for (const [id, c] of cards) if (!feed.posts.has(id)) { c.box.remove(); cards.delete(id); }
    all.forEach((p, i) => {
      const look = looks(p); let c = cards.get(p.id);
      if (c?.look !== look) { const box = card(p); c?.box.replaceWith(box); cards.set(p.id, c = { look, box }); }
      if (host.children[i] !== c.box) host.insertBefore(c.box, host.children[i] || null);
    });
  }
  let due = 0;
  function draw() { if (!due) due = requestAnimationFrame(() => { due = 0; paint(); }); }
  function paint() {
    for (const [id, u] of urls) if (!feed.posts.has(id)) { URL.revokeObjectURL(u); urls.delete(id); }
    if (reel) for (const i of reel.items) { const look = looks(i.p); if (i.look === look) continue; i.look = look; i.side.replaceChildren(acts(i.p, true)); i.chips.replaceChildren(chips(i.p) || ''); }
    if (talking) fillComments();
    if ($('v-timeline').hidden) return;
    const near = [...new Set(feed.near())].map(id => person({ by: id }).name).filter(Boolean), all = feed.list();
    $('tlNear').textContent = near.length ? T('Near {0}. Comments and SHAKE LIKE!! are unlocked on their posts.', near.join(', ')) : T('Get near a shake buddy to update your feed.');
    $('tlNear').classList.toggle('yes', near.length > 0);
    lay(all);
  }

  // ---------- reactions ----------
  function pickReaction(p) {
    const now = feed.view(p).my.sticker, set = id => { closeSheet(); play('place'); feed.react(p, { sticker: id }); };
    sheet(el('h2', {}, T('React')), el('div', { className: 'stickers' }, ...stickerBtns(set)), now && el('button', { className: 'plain', style: 'width:100%', onclick: () => set('') }, T('Take my sticker off')));
  }
  function askShake(p) {
    if (feed.view(p).my.like) return toast(T('You already SHAKE LIKED this!!'));
    if (!feed.can(p)) return locked(p, 'SHAKE LIKE!!');
    sheet(el('h2', { style: 'text-align:center' }, T('Shake your phone!!')), el('div', { className: 'likeShake', ariaHidden: 'true' }, icon('shake')), el('button', { className: 'plain', id: 'likeTap', style: 'width:100%', onclick: () => like(p) }, T('Can’t shake? Press here')));
    liking = p; $('sheet').onclose = () => { liking = null; };
  }
  function like(p) {
    if (liking) { liking = null; closeSheet(); }
    if (feed.view(p).my.like) return toast(T('You already SHAKE LIKED this!!'));
    if (!feed.like(p)) return locked(p, 'SHAKE LIKE!!');
    burst();
  }
  function burst() { buzz([60, 40, 120]); play('like'); const b = el('div', { className: 'burst', ariaHidden: 'true' }, el('b', { className: 'logo' }, 'SHAKE LIKE!!')); document.body.append(b); setTimeout(() => b.remove(), 1100); }
  // True when this shake was a SHAKE LIKE!!, so it doesn't also send an envelope.
  function onShake() {
    if (liking && $('likeTap')) { like(liking); return true; }
    if (!reel || $('sheet').open) return false;
    if (reel.now) like(reel.now.p); return true;
  }

  // ---------- comments ----------
  function comments(p) {
    const box = el('input', { id: 'sayBox', type: 'text', maxLength: COMMENT_MAX, placeholder: T('Say something'), ariaLabel: T('Your comment'), autocomplete: 'off' });
    sheet(el('h2', {}, T('Comments')), el('div', { id: 'comments' }), el('form', { id: 'sayForm', onsubmit: e => {
      e.preventDefault(); if (!box.value.trim()) return;
      if (feed.comment(p, box.value)) { box.value = ''; play('note'); } else locked(p, 'comment');
    } }, box, el('button', { id: 'sayIt' }, T('Post'))), el('p', { id: 'sayLock' }));
    talking = p; $('sheet').onclose = () => { talking = null; }; fillComments(true);
  }
  function fillComments(first) {
    const p = talking, list = $('comments'); if (!list || !p) return;
    const v = feed.view(p), can = feed.can(p), low = first || list.scrollHeight - list.scrollTop - list.clientHeight < 40;
    list.replaceChildren(...(v.comments.length ? v.comments.map(c => el('div', { className: 'said' }, face(person({ by: c.by, from: c })), el('p', {}, el('b', {}, c.name), ' ', c.text), p.mine && el('button', { className: 'plain', ariaLabel: T('Delete this comment'), onclick: () => { play('out'); feed.eraseComment(p, c.id); } }, '×'))) : [el('p', {}, T('No comments yet. Be first!'))]));
    if (low) list.scrollTop = list.scrollHeight;
    $('sayForm').hidden = !can; $('sayLock').hidden = can; $('sayLock').replaceChildren(lock(), ' ' + T('Get near {0} to comment.', name(p)));
  }

  // ---------- videos, one per screen ----------
  function openReel(first) {
    const items = feed.list().filter(p => p.kind === 'video' && p.blob).map(p => {
      const v = el('video', { loop: true, playsInline: true, preload: 'auto' }), side = el('div', { className: 'side' }), got = el('div', {}), bar = el('i');
      const blur = el('div', { className: 'reelBack' }); if (p.thumb) blur.style.backgroundImage = `url(${p.thumb})`;
      const box = el('div', { className: 'reelItem' }, blur, v, el('div', { className: 'reelPaused', ariaHidden: 'true' }, icon('play')), side,
        el('div', { className: 'reelWho' }, el('div', { className: 'who' }, face(person(p)), el('span', {}, p.mine ? T('You') : address(person(p)), ' ', !p.mine && tag(person(p)), ' ', el('time', {}, ago(p.ts)))), p.cap && el('p', { className: 'cap', onclick: e => e.currentTarget.classList.toggle('all') }, p.cap), got),
        el('div', { className: 'reelBar' }, bar));
      v.addEventListener('click', e => tap(p, e, () => { if (v.paused) { box.classList.remove('paused'); v.play().catch(() => {}); } else { box.classList.add('paused'); v.pause(); } }));
      v.addEventListener('playing', () => box.classList.add('on'));
      return { p, v, side, box, bar, chips: got };
    });
    const list = el('div', { className: 'reels' }, ...items.map(i => i.box));
    const box = el('section', { id: 'reel', role: 'dialog', ariaLabel: T('Videos') }, list, el('button', { id: 'reelClose', className: 'round', ariaLabel: T('Close'), onclick: closeReel }, '×'));
    document.body.append(box); reel = { box, items, now: null }; paint(); play('open');
    items.find(i => i.p === first)?.box.scrollIntoView({ behavior: 'instant' });
    const drop = i => { if (!i.v.src) return; i.v.pause(); i.v.removeAttribute('src'); i.v.load(); i.box.classList.remove('on'); };
    // The videos just above and below are made ready too, so swiping is smooth. The rest are let go, to spare the phone.
    reel.watch = new IntersectionObserver(all => { for (const e of all) {
      const i = items.find(k => k.box === e.target), n = items.indexOf(i); if (!reel) return;
      if (!e.isIntersecting) { i.v.pause(); continue; }
      reel.now = i; items.forEach((k, m) => { if (Math.abs(m - n) > 1) drop(k); else if (!k.v.src) k.v.src = src(k.p); if (k !== i) { k.v.pause(); k.box.classList.remove('paused'); } });
      if (i.v.currentTime > 0 && !i.box.classList.contains('paused')) i.v.currentTime = 0;
      start(i);
    } }, { root: list, threshold: .6 });
    items.forEach(i => reel.watch.observe(i.box));
    const tick = () => { if (!reel) return; const i = reel.now; if (i) { const all = Number.isFinite(i.v.duration) ? i.v.duration : i.p.secs; i.bar.style.transform = `scaleX(${all ? Math.min(1, i.v.currentTime / all) : 0})`; } requestAnimationFrame(tick); }; tick();
  }
  const start = i => i.v.play().catch(e => { if (e.name !== 'NotAllowedError') return; i.v.muted = true; i.v.play().catch(() => {}); });
  function closeReel() {
    if (!reel) return; const r = reel; reel = null; r.watch.disconnect(); play('close');
    r.items.forEach(i => i.v.pause()); r.box.classList.add('out'); r.box.inert = true; setTimeout(() => { r.box.remove(); r.items.forEach(i => { i.v.removeAttribute('src'); i.v.load(); }); }, 240);
  }
  const rest = () => reel?.items.forEach(i => i.v.pause()); // the app went to the background, or something else needs the sound
  const wake = () => { const i = reel?.now; if (i && !i.box.classList.contains('paused')) start(i); };

  $('tlPost').onclick = newPost;
  $('tlUpdate').onclick = () => { const near = [...new Set(feed.near())]; if (!near.length) { play('oops'); return toast(T('No shake buddy nearby. Get close, with SHAKE!! open on both phones.')); } near.forEach(id => feed.sync(id, true)); feed.pull(); };
  return { draw, burst, onShake, closeReel, rest, wake, watching: () => !!reel };
}
