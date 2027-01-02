// The SHAKE ZERO!! icon as a real 3D thing on a shiny black floor, the way 2010 liked it. Only used to make the pictures (ending.cjs).
const FRAG = `precision highp float; uniform vec2 size; uniform float turn, tilt, near, glow;
const float FLOOR = -.57;
mat2 rot(float a) { float c = cos(a), s = sin(a); return mat2(c, -s, s, c); }
float box2(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return min(max(q.x, q.y), 0.) + length(max(q, 0.)) - r; }
float thick(float d, float z, float h, float r) { vec2 w = vec2(d, abs(z) - h) + r; return min(max(w.x, w.y), 0.) + length(max(w, 0.)) - r; }
float arc(vec2 p) { p.x = abs(p.x); float a = clamp(atan(p.y, p.x), -.40, .40); return length(p - .405 * vec2(cos(a), sin(a))) - .024; }
vec2 inPhone(vec2 p) { return rot(-.23) * p; }
vec2 map(vec3 p) {
  p.yz = rot(tilt) * p.yz; p.xz = rot(turn) * p.xz;
  vec2 o = vec2(thick(box2(p.xy, vec2(.5), .15), p.z, .1, .04), 1.); float a = thick(box2(inPhone(p.xy), vec2(.205, .355), .07), p.z - .17, .06, .028), b = thick(arc(p.xy), p.z - .12, .04, .016);
  if (a < o.x) o = vec2(a, 2.); if (b < o.x) o = vec2(b, 3.); return o;
}
vec3 normal(vec3 p) { vec2 e = vec2(.0008, 0.); return normalize(vec3(map(p + e.xyy).x - map(p - e.xyy).x, map(p + e.yxy).x - map(p - e.yxy).x, map(p + e.yyx).x - map(p - e.yyx).x)); }
vec2 march(vec3 o, vec3 d) { float t = 0.; for (int i = 0; i < 110; i++) { vec2 m = map(o + d * t); if (m.x < .0006) return vec2(t, m.y); t += m.x * .85; if (t > 7.) break; } return vec2(-1.); }
// a photo studio: one big lamp above, a strip on each side
vec3 studio(vec3 d) { float top = smoothstep(.45, .6, d.y) * smoothstep(-.9, .1, d.z), l = smoothstep(.06, .0, abs(d.x + .72) - .1) * smoothstep(-.4, .3, d.y), r = smoothstep(.05, .0, abs(d.x - .8) - .05); return vec3(1.) * (top * .95 + l * .6 + r * .5) + vec3(.06, .09, .15) * (d.y * .5 + .5); }
vec3 paint(vec3 p, vec3 d, float what) {
  vec3 n = normal(p), q = p, m = n; q.yz = rot(tilt) * q.yz; q.xz = rot(turn) * q.xz; m.yz = rot(tilt) * m.yz; m.xz = rot(turn) * m.xz; vec3 c; float shine = .25, face = smoothstep(.8, .95, m.z);
  if (what < 1.5) {
    c = mix(vec3(1., .60, .0), vec3(1., .86, .10), smoothstep(-.5, .5, q.y)); c = mix(c * vec3(.95, .72, .5), c, max(face, smoothstep(.0, .5, m.y))); float g = q.y - .02 - .16 * (1. - q.x * q.x * 4.) + .1; c = mix(c, vec3(1., .97, .78), face * smoothstep(-.004, .004, g) * (.28 + .5 * smoothstep(.1, .5, q.y)));
    float s = box2(inPhone(q.xy - vec2(.02, -.035)), vec2(.205, .355), .07); c *= 1. - .5 * face * smoothstep(.07, -.05, s); if (m.z < -.8) c = vec3(.9, .55, .0);
  } else if (what < 2.5) {
    vec2 v = inPhone(q.xy); c = mix(vec3(.20, .21, .24), vec3(.62, .64, .68), smoothstep(-.35, .35, v.y)); shine = .5;
    if (m.z > .9) { float e = box2(v, vec2(.182, .332), .05); c = mix(c, vec3(.035, .037, .045), smoothstep(.003, -.003, e)); float s = box2(v - vec2(0., .055), vec2(.155, .215), .015); vec3 lit = mix(vec3(.10, .08, .0), vec3(.24, .19, .02), smoothstep(-.1, .3, v.y));
      vec2 x = v; x.x = abs(x.x) - .058; float h = (x.y - .0) / .2, bang = max(abs(x.x) - mix(.021, .042, h), abs(x.y - .115) - .085), dot = box2(x - vec2(0., -.035), vec2(.026), .004); lit = mix(lit, vec3(1., .84, .05) * 1.15, smoothstep(.003, -.003, min(bang, dot))); lit = mix(lit, lit + .16, smoothstep(.003, -.003, .3 * v.x - v.y + .1)); c = mix(c, lit, smoothstep(.003, -.003, s));
      float k = min(abs(length(v - vec2(0., -.24)) - .036) - .006, min(box2(v - vec2(-.105, -.24), vec2(.028, .008), .004), box2(v - vec2(.105, -.24), vec2(.028, .008), .004))); k = min(k, box2(v - vec2(0., .298), vec2(.04, .006), .005)); c = mix(c, vec3(.75, .78, .82), smoothstep(.003, -.003, k)); shine = .22; }
  } else { c = vec3(.92, .05, .16); shine = .35; }
  float day = .62 + .6 * max(0., dot(n, normalize(vec3(-.35, .8, .75)))), f = pow(1. - max(0., dot(n, -d)), 4.); vec3 h = normalize(normalize(vec3(-.45, .9, .8)) - d); return c * day + studio(reflect(d, n)) * (shine * (what < 1.5 ? .22 : .55) + f * .6) + pow(max(0., dot(n, h)), 90.) * .7;
}
void main() {
  vec3 sum = vec3(0.);
  for (int j = 0; j < 9; j++) {
    vec2 uv = (gl_FragCoord.xy + vec2(mod(float(j), 3.), floor(float(j) / 3.)) / 3. - size * .5) / size.y * 2.; vec3 o = vec3(0., .16, near), d = normalize(vec3(uv.x, uv.y - .10, -2.35)), c = vec3(.05, .20, .42) * glow * pow(max(0., 1. - length(uv * vec2(.95, 1.15) + vec2(0., -.02))), 2.);
    vec2 h = march(o, d); if (h.x > 0.) c = paint(o + d * h.x, d, h.y); else if (d.y < 0.) { float t = (FLOOR - o.y) / d.y; vec3 p = o + d * t, r = vec3(d.x, -d.y, d.z); vec2 k = march(p, r); float far = length(p.xz); c = c * .6 + vec3(.05, .13, .24) * glow * exp(-far * far * 2.2); if (k.x > 0.) c += paint(p + r * k.x, r, k.y) * .6 * exp(-k.x * 2.); }
    sum += c;
  }
  vec2 e = abs(gl_FragCoord.xy / size - .5) * 2.; gl_FragColor = vec4(sum / 9. * smoothstep(1., .82, e.x) * smoothstep(1., .82, e.y), 1.);
}`;
export function icon3d(n) {
  const canvas = Object.assign(document.createElement('canvas'), { width: n, height: n }), gl = canvas.getContext('webgl', { preserveDrawingBuffer: true }), prog = gl.createProgram();
  for (const [k, s] of [[gl.VERTEX_SHADER, 'attribute vec2 a; void main() { gl_Position = vec4(a, 0., 1.); }'], [gl.FRAGMENT_SHADER, FRAG]]) { const x = gl.createShader(k); gl.shaderSource(x, s); gl.compileShader(x); if (!gl.getShaderParameter(x, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(x)); gl.attachShader(prog, x); }
  gl.linkProgram(prog); gl.useProgram(prog); gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer()); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW); gl.enableVertexAttribArray(0); gl.bindAttribLocation(prog, 0, 'a'); gl.vertexAttribPointer(0, 2, gl.FLOAT, false, 0, 0); gl.viewport(0, 0, n, n);
  const set = (k, ...v) => gl[`uniform${v.length}f`](gl.getUniformLocation(prog, k), ...v); set('size', n, n);
  return { canvas, draw({ turn = 0, tilt = 0, near = 2.85, glow = 1 }) { set('turn', turn); set('tilt', tilt); set('near', near); set('glow', glow); gl.drawArrays(gl.TRIANGLES, 0, 3); gl.finish(); return canvas; } };
}
