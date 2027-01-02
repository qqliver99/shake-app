// A label nobody sees at the end of every photo and video that has a mark: which app it was made on, 'shake' or 'zero'. It keeps that app's mark and ending, and never gets a second one. Pics.java has the same.
const SAYS = { shake: 'made on SHAKE!!', zero: 'made on SHAKE ZERO!!' };
export async function madeOn(blob) { const s = new TextDecoder('latin1').decode(await blob.slice(Math.max(0, blob.size - 40)).arrayBuffer()); return Object.keys(SAYS).find(k => s.endsWith(SAYS[k])) || null; }
// Players skip it: in a WebM it's a Void, in an MP4 a free box, and a JPEG is over by then.
export function signed(blob, app) {
  if (!app) return blob; const t = new TextEncoder().encode(SAYS[app]), head = /webm/.test(blob.type) ? [0xec, 0x80 | t.length] : [0, 0, 0, 8 + t.length, ...new TextEncoder().encode('free')]; return new Blob([blob, new Uint8Array(head), t], { type: blob.type });
}
