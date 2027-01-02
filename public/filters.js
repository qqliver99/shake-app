// The filters, for both apps: the page draws them with the graphics chip (here), SHAKE ZERO!! with zero/native/fx.c. After a change run `node zero/native/table.mjs`.
// sat, con, light: colour, contrast and light (1 is unchanged). rgb: how much of each. lift: what black becomes. ramp: colours from dark to light, over the picture by rampK.
// glow: bright parts shine. edge: dark corners (white ones below 0). leaks: [x, y, size, colour, strength]. split: colours slide apart. lines, grain, jit (lines wobble), glitch (strips jump),
// pixel: size of the blocks. mirror, bulge, poster (how many steps of each colour), ink: outlines. Sizes are in hundredths of the short side.
export const FILTERS = [
  { name: 'None' },
  { name: 'Golden', sat: 1.3, con: 1.1, light: 1.04, rgb: [1.2, .99, .74], lift: [.05, .02, 0], glow: .45, leaks: [[.95, .05, 1, '#ff9a1f', .6]], edge: .25 },
  { name: 'Faded', sat: .62, con: .78, light: 1.06, rgb: [1.03, 1, .97], lift: [.17, .14, .2], grain: .1 },
  { name: 'Pop', sat: 2, con: 1.32, light: 1.05, glow: .18 },
  { name: 'Moody', sat: .6, con: 1.35, light: .84, ramp: ['#021016', '#1c5560', '#d9a679', '#fff0dc'], rampK: .5, edge: .7 },
  { name: 'Film', sat: .9, con: 1.15, rgb: [1.1, 1, .86], lift: [.08, .05, .07], leaks: [[0, .6, .75, '#ff4a1c', .7]], edge: .45, grain: .16, split: .35 },
  { name: 'Rosy', sat: 1.1, con: .98, light: 1.05, rgb: [1.14, .9, 1.04], lift: [.1, .02, .08], glow: .7, leaks: [[.1, .1, 1, '#ff5fa8', .5]] },
  { name: 'Frost', sat: .5, con: 1.15, light: 1.06, rgb: [.84, 1.02, 1.24], lift: [0, .04, .1], glow: .4, edge: -.75 },
  { name: 'Dusk', sat: 1.1, con: 1.15, ramp: ['#12052e', '#6b1f7a', '#ff6a5c', '#ffe3a0'], rampK: .55, glow: .25, edge: .35 },
  { name: 'Noir', sat: 0, con: 1.75, light: .97, grain: .15, edge: .75 },
  { name: 'Sunburst', sat: 1.25, con: 1.05, light: 1.02, rgb: [1.08, 1, .9], glow: .5, leaks: [[1, 0, 1.25, '#ff7a00', .95], [.1, 1, .8, '#ff2f6d', .7]] },
  { name: 'Dream', sat: 1.15, con: .86, light: 1.04, lift: [.1, .07, .14], glow: 1.5, edge: -.35 },
  { name: 'Cinema', sat: 1.05, con: 1.3, light: .95, ramp: ['#00141c', '#0f5b66', '#f0955a', '#ffe9cf'], rampK: .42, edge: .5, grain: .06 },
  { name: 'Old', sat: 0, con: 1.12, ramp: ['#1d0e04', '#7b4f27', '#d9b27c', '#fff0cd'], rampK: 1, edge: .65, grain: .2, lines: .06 },
  { name: 'VHS', sat: 1.5, con: 1.08, rgb: [1.05, .97, 1.1], lift: [.05, .03, .1], split: 1.5, lines: .34, jit: 1.1, grain: .18, edge: .3 },
  { name: 'Glitch', sat: 1.4, con: 1.22, split: 2.2, glitch: 15, lines: .15 },
  { name: 'Neon', sat: 1, con: 1.5, ramp: ['#0a0030', '#7a00ff', '#ff1f9c', '#4dfcff'], rampK: .88, glow: .8, edge: .35 },
  { name: 'Duo', sat: 0, con: 1.4, ramp: ['#0a2a8c', '#2f5bd6', '#ffb400', '#fff3a8'], rampK: 1 },
  { name: 'Heat', sat: 0, con: 1.3, ramp: ['#08004a', '#b3009e', '#ff7a00', '#ffff9c'], rampK: 1, glow: .35 },
  { name: 'Night', sat: 0, con: 1.3, light: 1.15, ramp: ['#001a06', '#0b7a2c', '#4dff6a', '#eaffdf'], rampK: 1, glow: .5, lines: .3, grain: .24, edge: .9 },
  { name: 'Comic', sat: 1.9, con: 1.25, light: 1.1, poster: 4, ink: 1 },
  { name: 'Sketch', sat: 0, con: .1, light: 1.85, ink: 1.4, grain: .05 },
  { name: 'Blocks', sat: 1.35, con: 1.12, pixel: 3.4 },
  { name: 'Mirror', sat: 1.2, con: 1.1, mirror: 1 },
  { name: 'Bubble', sat: 1.2, con: 1.08, bulge: .75, edge: .55 },
  { name: 'Flip', sat: 1.3, con: 1.1, light: -1 },
];
export const rgb = s => [1, 3, 5].map(i => parseInt(s.slice(i, i + 2), 16) / 255);

const VERT = 'attribute vec2 a;varying vec2 v;void main(){v=a*.5+.5;gl_Position=vec4(a,0.,1.);}';
const FRAG = `precision highp float;varying vec2 v;uniform sampler2D pic,soft;uniform vec2 size;
uniform float t,k,sat,con,light,rampK,glow,edge,split,lines,grain,jit,glitch,pixel,mirror,bulge,poster,ink;uniform vec3 rgb,lift,r0,r1,r2,r3;uniform vec4 l0,l1;uniform vec3 c0,c1;
float h(vec3 p){p=fract(p*vec3(.1031,.1030,.0973));p+=dot(p,p.yzx+33.33);return fract((p.x+p.y)*p.z);}
float lum(vec3 c){return dot(c,vec3(.299,.587,.114));}
vec3 at(vec2 p){return texture2D(pic,clamp(p/size,.5/size,1.-.5/size)).rgb;}
vec3 scr(vec3 a,vec3 b){return a+b-a*b;}
vec3 leak(vec3 c,vec2 p,vec4 l,vec3 col){if(l.w<=0.)return c;float d=clamp(1.-length((p-l.xy*size)/(l.z*min(size.x,size.y))),0.,1.);return scr(c,col*l.w*d*d);}
void main(){vec2 p=vec2(v.x,1.-v.y)*size,o=p,mid=size*.5;float u=min(size.x,size.y)/100.,T=floor(t*12.);
if(mirror>0.)p.x=min(p.x,size.x-p.x);
if(bulge>0.){vec2 d=(p-mid)/(50.*u);float r=length(d);if(r<1.)p=mid+d*50.*u*mix(1.,r,bulge*k);}
if(pixel>0.){float s=pixel*u;p=(floor(p/s)+.5)*s;}
if(jit>0.){float b=floor(p.y/(1.5*u)),n=h(vec3(b,T,3.));p.x+=(h(vec3(b,T,7.))-.5)*jit*u*k*(n>.93?9.:1.);}
if(glitch>0.){float b=floor(p.y/(5.*u));if(h(vec3(b,floor(t*6.),1.))>.7)p.x+=(h(vec3(b,floor(t*6.),2.))-.5)*glitch*2.*u*k;}
vec3 was=at(p),c=was;
if(split>0.){vec2 s=vec2(split*u*k,0.);c.r=at(p-s).r;c.b=at(p+s).b;}
if(glow>0.){vec3 b=vec3(0.);vec2 q=p/size,s=vec2(3.*u)/size;for(int i=-1;i<2;i++)for(int j=-1;j<2;j++)b+=texture2D(soft,q+vec2(float(i),float(j))*s).rgb;b/=9.;c=scr(c,min(b*b*glow,1.));}
float line=1.;if(ink>0.){float e=.45*u;float a=lum(at(p+vec2(-e,-e))),b=lum(at(p+vec2(e,-e))),d=lum(at(p+vec2(-e,e))),f=lum(at(p+vec2(e,e)));line=1.-clamp((abs(a-f)+abs(b-d))*3.2*ink-.25,0.,1.);}
if(light<0.)c=1.-c;
c=mix(vec3(lum(c)),c,sat)*rgb;c=clamp(((c-.5)*con+.5)*abs(light),0.,1.);c=lift+c*(1.-lift);
if(rampK>0.){float l=lum(c)*3.;c=mix(c,l<1.?mix(r0,r1,l):l<2.?mix(r1,r2,l-1.):mix(r2,r3,l-2.),rampK);}
if(poster>0.)c=floor(c*poster+.5)/poster;
c*=line;c=leak(leak(c,o,l0,c0),o,l1,c1);
if(edge!=0.){float d=clamp((length(o-mid)/length(mid)-.3)/.7,0.,1.);d*=d;c=edge>0.?c*(1.-edge*d):mix(c,vec3(1.),-edge*d);}
if(lines>0.)c*=1.-lines*(.5+.5*sin(o.y/u*4.2));
if(grain>0.)c+=(h(vec3(floor(o/max(1.,.35*u)),T+9.))-.5)*grain;
gl_FragColor=vec4(mix(was,clamp(c,0.,1.),k),1.);}`;

// Draws a picture or a video through a filter on its own canvas. null when this phone can't.
export function painter(w, h) {
  const canvas = document.createElement('canvas'); canvas.width = w; canvas.height = h; const gl = canvas.getContext('webgl', { alpha: false, preserveDrawingBuffer: true, antialias: false }); if (!gl) return null;
  const make = (kind, code) => { const s = gl.createShader(kind); gl.shaderSource(s, code); gl.compileShader(s); return s; }, prog = gl.createProgram();
  gl.attachShader(prog, make(gl.VERTEX_SHADER, VERT)); gl.attachShader(prog, make(gl.FRAGMENT_SHADER, FRAG)); gl.linkProgram(prog); if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) { if (!gl.isContextLost()) console.warn('filters', gl.getProgramInfoLog(prog)); return null; } gl.useProgram(prog);
  gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW); const a = gl.getAttribLocation(prog, 'a'); gl.enableVertexAttribArray(a); gl.vertexAttribPointer(a, 2, gl.FLOAT, false, 0, 0);
  const spots = {}, spot = n => spots[n] ??= gl.getUniformLocation(prog, n), one = (n, x) => gl.uniform1f(spot(n), x), three = (n, x) => gl.uniform3fv(spot(n), x);
  ['pic', 'soft'].forEach((n, i) => { gl.activeTexture(gl.TEXTURE0 + i); gl.bindTexture(gl.TEXTURE_2D, gl.createTexture()); for (const [k, x] of [[gl.TEXTURE_MIN_FILTER, gl.LINEAR], [gl.TEXTURE_MAG_FILTER, gl.LINEAR], [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE]]) gl.texParameteri(gl.TEXTURE_2D, k, x); gl.uniform1i(spot(n), i); });
  const little = document.createElement('canvas'); little.width = Math.max(1, Math.round(w / Math.min(w, h) * 36)); little.height = Math.max(1, Math.round(h / Math.min(w, h) * 36)); const lg = little.getContext('2d'); lg.imageSmoothingQuality = 'medium';
  const load = (i, from) => { gl.activeTexture(gl.TEXTURE0 + i); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGB, gl.RGB, gl.UNSIGNED_BYTE, from); };
  return {
    canvas, lost: () => gl.isContextLost(), close() { gl.getExtension('WEBGL_lose_context')?.loseContext(); },
    // f: one of FILTERS. k: how much of it, 0 to 1. t: seconds, for the ones that move.
    draw(from, f, k = 1, t = 0) {
      load(0, from); if (f.glow) { lg.drawImage(from, 0, 0, little.width, little.height); load(1, little); }
      gl.viewport(0, 0, w, h); gl.uniform2f(spot('size'), w, h); one('t', t % 600); one('k', f.name === 'None' ? 0 : k);
      for (const n of ['sat', 'con', 'light']) one(n, f[n] ?? 1); for (const n of ['rampK', 'glow', 'edge', 'split', 'lines', 'grain', 'jit', 'glitch', 'pixel', 'mirror', 'bulge', 'poster', 'ink']) one(n, f[n] ?? 0);
      three('rgb', f.rgb ?? [1, 1, 1]); three('lift', f.lift ?? [0, 0, 0]); [0, 1, 2, 3].forEach(i => three('r' + i, f.ramp ? rgb(f.ramp[i]) : [0, 0, 0]));
      [0, 1].forEach(i => { const l = f.leaks?.[i]; gl.uniform4fv(spot('l' + i), l ? [l[0], l[1], l[2], l[4]] : [0, 0, 1, 0]); three('c' + i, l ? rgb(l[3]) : [0, 0, 0]); });
      gl.drawArrays(gl.TRIANGLES, 0, 3); return canvas;
    },
  };
}
