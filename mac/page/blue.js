// The Mac's Bluetooth, which only the page can reach. It calls one phone at a time and passes packets to and from mac/app/blue.js.
const id = n => '5a4b7e10-2d3c-4f61-9a0e-51a8e0a9b00' + n, native = window.Native, lines = new Map(); // number -> what to do with it
const text = v => { let s = ''; for (let i = 0; i < v.byteLength; i++) s += String.fromCharCode(v.getUint8(i)); return btoa(s); };
const bytes = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));
const within = (ms, p) => new Promise((ok, no) => { const t = setTimeout(() => no(new Error('late')), ms); p.then(v => { clearTimeout(t); ok(v); }, e => { clearTimeout(t); no(e); }); });

export const blue = {
  async look(n) {
    if (!navigator.bluetooth) return 'no'; let d;
    try { d = await navigator.bluetooth.requestDevice({ filters: [{ services: [id(2)] }] }); } catch { return 'none'; }
    const hear = e => native.blue('hear', n, text(e.target.value)); let from;
    const line = { turn: Promise.resolve(), shut() { if (!lines.delete(n)) return; d.removeEventListener('gattserverdisconnected', gone); from?.removeEventListener('characteristicvaluechanged', hear); try { d.gatt.disconnect(); } catch {} } };
    const gone = () => { if (lines.has(n)) { line.shut(); native.blue('down', n); } };
    lines.set(n, line); d.addEventListener('gattserverdisconnected', gone);
    try {
      await within(20000, (async () => {
        const s = await (await d.gatt.connect()).getPrimaryService(id(2)), to = await s.getCharacteristic(id(3)); from = await s.getCharacteristic(id(4));
        from.addEventListener('characteristicvaluechanged', hear); await from.startNotifications();
        line.say = b => { line.turn = line.turn.then(() => lines.has(n) && (to.writeValueWithoutResponse ? to.writeValueWithoutResponse(b) : to.writeValue(b))).catch(gone); }; // one at a time, or the engine refuses
      })());
    } catch (e) { console.warn('blue', e.message); line.shut(); return 'none'; }
    if (!lines.has(n)) return 'none'; native.blue('up', n); return 'up';
  },
  say(n, b64) { lines.get(n)?.say?.(bytes(b64)); },
  shut(n) { lines.get(n)?.shut(); },
};
