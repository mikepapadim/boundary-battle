const $ = id => document.getElementById(id);
const SIDE = 128, COLOURS = [[255, 112, 92], [74, 178, 255], [255, 205, 84], [120, 222, 150]], MOST = 1200;
const fighters = await (await fetch('/api/fighters')).json();
let socket, dots = [], board = 0, colour = 0, sent = -1, began = 0;
const hint = text => { $('hint').textContent = text; };

const cards = fighters.map(({name, idea}, i) => {
  const figure = document.createElement('figure'), canvas = document.createElement('canvas'), map = new OffscreenCanvas(SIDE, SIDE);
  figure.innerHTML = '<figcaption><b></b><span class="score"></span><small></small><span><small class="time"></small></span></figcaption>'; figure.querySelector('b').textContent = name; figure.querySelector('small').textContent = idea;
  figure.append(canvas); $('panel').before(figure);
  const card = {i, figure, canvas, map, pen: map.getContext('2d'), kept: -1, done: false, any: false};
  canvas.onpointerdown = e => { canvas.setPointerCapture(e.pointerId); card.down = true; spray(card, e); }; canvas.onpointermove = e => { if (card.down) spray(card, e); }; canvas.onpointerup = canvas.onpointercancel = () => { card.down = false; };
  return card;
});
const text = (card, what, value) => { card.figure.querySelector(what).textContent = value; };
const percent = part => `${Math.round(100 * part)}%`;

// painting: every card shows the same dots
function changed() { board++; cards.forEach(card => { card.done = false; card.figure.classList.add('waiting'); card.figure.classList.remove('best'); }); }
function spray(card, e) {
  const r = card.canvas.getBoundingClientRect(), x = (e.clientX - r.left) / r.width, y = (e.clientY - r.top) / r.height, now = performance.now();
  if (colour < 0) { const left = dots.filter(d => Math.hypot(d[0] - x, (d[1] - y) * .75) > .05); if (left.length !== dots.length) { dots = left; changed(); } return; }
  if (now - (card.last ?? 0) < 28 || dots.length >= MOST) return; card.last = now;
  for (let k = 0; k < 2; k++) { const a = Math.random() * 6.283, q = .035 * Math.sqrt(Math.random()), u = x + q * Math.cos(a), v = y + q * Math.sin(a) / .75; if (u > 0 && u < 1 && v > 0 && v < 1) dots.push([u, v, colour]); }
  changed();
}
setInterval(() => { // not more often than the GPU can follow
  if (sent === board || socket?.readyState !== WebSocket.OPEN) return;
  const message = new ArrayBuffer(4 + 12 * dots.length), view = new DataView(message); view.setInt32(0, board, true);
  dots.forEach((d, i) => d.forEach((v, k) => view.setFloat32(4 + 12 * i + 4 * k, v, true))); socket.send(message); sent = board; began = performance.now();
  if (new Set(dots.map(d => d[2])).size < 2) hint(dots.length ? 'Now choose another colour and paint a second group' : 'Paint a group of dots, then one in another colour'); else hint(RULES);
}, 120);
const RULES = 'Rings are dots kept back: nobody learned from them, and the big number says how many of them each gets right. The frame is around the best.';

function draw() {
  requestAnimationFrame(draw);
  for (const {canvas, map, any} of cards) {
    const r = canvas.getBoundingClientRect(), d = Math.min(2, devicePixelRatio), w = Math.round(r.width * d), h = Math.round(r.height * d); if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    const pen = canvas.getContext('2d'); pen.clearRect(0, 0, w, h); if (any && dots.length) { pen.imageSmoothingEnabled = true; pen.imageSmoothingQuality = 'high'; pen.drawImage(map, 0, 0, w, h); }
    const size = w / 130;
    dots.forEach(([x, y, c], i) => { const kept = i % 5 === 4, rgb = `rgb(${COLOURS[c]})`; pen.beginPath(); pen.arc(x * w, y * h, kept ? size * 1.1 : size, 0, 7); if (kept) { pen.lineWidth = size * .62; pen.strokeStyle = '#0b0e15'; pen.stroke(); pen.lineWidth = size * .45; pen.strokeStyle = rgb; pen.stroke(); } else { pen.fillStyle = rgb; pen.fill(); pen.lineWidth = size * .3; pen.strokeStyle = '#0b0e15'; pen.stroke(); } });
  }
}
requestAnimationFrame(draw);

function receive(data) {
  const view = new DataView(data), number = view.getInt32(0, true); if (number !== board) return;
  const card = cards[view.getInt32(4, true)], millis = view.getFloat32(8, true), learned = view.getFloat32(12, true), kept = view.getFloat32(16, true), steps = view.getInt32(20, true), bytes = new Uint8Array(data, 24);
  const image = new ImageData(SIDE, SIDE);
  for (let y = 0; y < SIDE; y++) for (let x = 0; x < SIDE; x++) {
    const i = y * SIDE + x, c = COLOURS[bytes[2 * i]], edge = x < SIDE - 1 && bytes[2 * i + 2] !== bytes[2 * i] || y < SIDE - 1 && bytes[2 * (i + SIDE)] !== bytes[2 * i], sure = .2 + .38 * bytes[2 * i + 1] / 255;
    for (let k = 0; k < 3; k++) image.data[4 * i + k] = edge ? 235 : 14 + (c[k] - 14) * sure; image.data[4 * i + 3] = 255;
  }
  card.pen.putImageData(image, 0, 0); card.any = card.done = true; card.kept = kept; card.figure.classList.remove('waiting');
  text(card, '.score', kept < 0 ? percent(learned) : percent(kept)); text(card, '.time', steps ? `${steps.toLocaleString('en')} steps, ${(millis / 1000).toFixed(1)} s` : `${millis >= 1000 ? `${(millis / 1000).toFixed(1)} s` : `${Math.round(millis)} ms`}`);
  if (cards.every(c => c.done)) { const best = Math.max(...cards.map(c => c.kept)); cards.forEach(c => c.figure.classList.toggle('best', c.kept === best && best >= 0)); }
}

const noise = s => s * (Math.random() + Math.random() + Math.random() - 1.5);
const make = (n, f) => Array.from({length: n}, (_, i) => f(i, i / n)).map(([x, y, c]) => [Math.min(.99, Math.max(.01, x)), Math.min(.99, Math.max(.01, y)), c]);
const BOARDS = {
  Spirals: () => make(480, (i, t) => { const c = i % 3, a = t * 8 + c * 2.094, q = .04 + t * .4; return [.5 + .8 * q * Math.cos(a) + noise(.014), .5 + q * Math.sin(a) + noise(.018), c]; }),
  Moons: () => make(360, (i, t) => { const c = i % 2, a = t * 3.14; return c ? [.62 - .26 * Math.cos(a) + noise(.05), .44 + .3 * Math.sin(a) + noise(.06), 1] : [.38 + .26 * Math.cos(a) + noise(.05), .58 - .32 * Math.sin(a) + noise(.06), 0]; }),
  Chessboard: () => make(560, () => { const x = .04 + .92 * Math.random(), y = .04 + .92 * Math.random(); return [x, y, (Math.floor(x * 4) + Math.floor(y * 3)) % 2]; }),
  Rings: () => make(480, i => { const c = i % 3, a = Math.random() * 6.283, q = [.05, .22, .4][c] + noise(.05); return [.5 + .75 * q * Math.cos(a), .5 + q * Math.sin(a), c]; }),
  Noisy: () => make(420, i => { const c = i % 4, lie = Math.random() < .12; return [.3 + .4 * (c & 1) + noise(.17), .3 + .4 * (c >> 1) + noise(.2), lie ? Math.floor(4 * Math.random()) : c]; }),
};
for (const name in BOARDS) { const b = document.createElement('button'); b.textContent = name; b.onclick = () => { dots = BOARDS[name](); for (let i = dots.length - 1; i > 0; i--) { const k = Math.floor(Math.random() * (i + 1)); [dots[i], dots[k]] = [dots[k], dots[i]]; } changed(); }; $('boards').append(b); }
[...COLOURS, null].forEach((rgb, i) => { const b = document.createElement('button'); b.className = rgb ? 'brush' : ''; b.ariaPressed = String(i === 0); b.ariaLabel = rgb ? `Paint colour ${i + 1}` : 'Erase'; if (rgb) { const dot = document.createElement('i'); dot.style.background = `rgb(${rgb})`; b.append(dot); } else b.textContent = 'Erase'; b.onclick = () => { colour = rgb ? i : -1; [...$('brushes').children].forEach(o => { o.ariaPressed = String(o === b); }); }; $('brushes').append(b); });
$('clear').onclick = () => { dots = []; changed(); cards.forEach(card => { card.any = false; text(card, '.score', ''); text(card, '.time', ''); }); };
$('forget').onclick = () => { if (socket?.readyState === WebSocket.OPEN) socket.send('forget'); };

let started = false, ready = false;
async function facts() {
  const server = await (await fetch('/api/server')).json(), s = ms => (ms / 1000).toFixed(2);
  started = server.gpuMillis > 0;
  $('server-facts').textContent = `Java ${server.java}, page after ${s(server.startMillis)} s, ${started ? `GPU after ${s(server.gpuMillis)} s` : 'GPU starting'}, ${server.aotCache ? 'with' : 'without'} Leyden AOT cache`;
  return server;
}
function connect() {
  socket = new WebSocket(`${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/arena`); socket.binaryType = 'arraybuffer';
  socket.onopen = async () => { sent = -1; const {version} = await facts(); $('server').className = 'server'; $('server-name').textContent = `Quarkus ${version} is running`; };
  socket.onmessage = ({data}) => receive(data);
  socket.onclose = () => { started = ready = false; $('server').className = 'server down'; $('server-name').textContent = 'Quarkus has stopped'; $('server-facts').textContent = 'waiting for it to come back'; $('speed').textContent = ''; setTimeout(connect, 1500); };
}
connect(); $('boards').firstChild.click();
setInterval(async () => {
  if (socket.readyState !== WebSocket.OPEN) return;
  try {
    if (!started) await facts();
    const s = await (await fetch('/api/status')).json(); ready = s.ready;
    if (s.problem) hint(`It cannot run here: ${s.problem}`);
    $('speed').textContent = s.ready && s.stepMillis ? `${s.stepMillis.toFixed(1)} ms for a step of the network on the ${s.device}` : '';
  } catch { /* the socket tells when the server is gone */ }
}, 500);

const escape = s => s.replace(/[&<>]/g, c => ({'&': '&amp;', '<': '&lt;', '>': '&gt;'})[c]);
const highlight = text => escape(text).replace(
  /(\/\*[\s\S]*?\*\/|\/\/.*)|("[^"\n]*")|(@\w+)|\b(static|final|void|float|double|int|long|for|while|if|else|return|new|var|private|public|char|byte|boolean|class|extends)\b|\b(\d[\w.]*)/g,
  (all, comment, string, annotation, keyword) => `<span class="${comment ? 'c' : string || annotation ? 'a' : keyword ? 'k' : 'n'}">${all}</span>`);
let code;
const select = tab => { document.querySelectorAll('[data-tab]').forEach(b => { b.ariaSelected = String(b.dataset.tab === tab); }); $('code').innerHTML = highlight(code[tab]); $('code').scrollTop = 0; };
document.querySelectorAll('[data-tab]').forEach(b => { b.onclick = () => select(b.dataset.tab); });
$('show').onclick = async () => { const on = $('show').ariaPressed !== 'true'; $('show').ariaPressed = String(on); if (on) { code = await (await fetch('/api/code')).json(); select('fighters'); } $('panel').hidden = !on; };
