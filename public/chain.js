// Chains: when two people keep answering each other, all of it stays together on one card in Stuff.
// A card is the first thing that came in, and links holds what was said after it: { id, mine, kind, text, font, color, size, ts }.
const WORDS = ['status', 'sticker'], MOST = 300;
const link = ({ id, mine, kind, text, font, color, size, ts }) => ({ id, ...(mine && { mine: true }), kind, text, font, color, ...(size && { size }), ts });
export const links = r => r.links || (r.said ? [link({ ...r.said, mine: true })] : []); // said: the one answer that older versions kept
// From the very first thing to the newest. What a card answers was mine, and only a little of it travelled along.
export const history = r => [...(r.re ? [{ ...r.re, mine: true }] : []), { ...r, links: undefined, said: undefined, re: undefined }, ...links(r)];
// One thing and an answer is just a reply. Once that gets answered too, it's a chain.
export const isChain = r => history(r).length > 2;
export const holds = (r, id) => r.id === id || links(r).some(l => l.id === id);
// Where something new belongs: the card with the thing it answers, or the card of an earlier answer to the same thing.
export const cardFor = (all, from, { of, kind }) => of && WORDS.includes(kind) ? all.find(r => r.from.id === from && (r.of === of || links(r).some(l => l.mine && l.id === of))) : undefined;
export const grow = (r, l) => { const { said, ...card } = r; return { ...card, links: [...links(r), link(l)].slice(-MOST), ts: l.ts }; };
// What you answer: the newest thing they said.
export const newest = r => { const l = links(r).filter(l => !l.mine).at(-1); return l ? { ...l, from: r.from } : r; };
export const message = (r, id) => r.id === id ? r : { ...links(r).find(l => l.id === id), from: r.from };
