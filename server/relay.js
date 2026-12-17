// Servidor de cosmeticos de Noctur Client. Sin dependencias: solo Node 14+.
// Uso:  node relay.js          (puerto 3000, o la variable PORT)
// Cada cliente sube lo que lleva puesto (POST /set) y pide lo de los jugadores cercanos (GET /get?names=a,b).
const http = require('http'), fs = require('fs'), path = require('path'), crypto = require('crypto');
const PORT = +process.env.PORT || 3000;
const TTL = 6 * 60 * 1000;                    // un jugador "desaparece" 6 min despues de su ultimo aviso
const FILE = process.env.DB || path.join(__dirname, 'owners.json');
const ALLOWED = ['cosCape', 'cosWings', 'cosDragon', 'cosDemon', 'cosHalo', 'cosSnow'];
let owners = {};                               // nombre -> hash de la clave del dueño (evita que otro se haga pasar por vos)
try { owners = JSON.parse(fs.readFileSync(FILE, 'utf8')); } catch (e) { }
const live = new Map();                        // nombre -> {c:[...], t:ms}
const hits = new Map();                        // ip -> {n, t}
let dirty = false;
setInterval(() => { if (dirty) { try { fs.writeFileSync(FILE, JSON.stringify(owners)); dirty = false; } catch (e) { } } }, 30000);
setInterval(() => { const n = Date.now(); for (const [k, v] of live) if (n - v.t > TTL) live.delete(k); hits.clear(); }, 60000);
const sha = s => crypto.createHash('sha256').update(s).digest('hex');
const send = (res, code, obj) => { res.writeHead(code, { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*' }); res.end(JSON.stringify(obj)); };
http.createServer((req, res) => {
  const ip = (req.headers['x-forwarded-for'] || req.socket.remoteAddress || '').split(',')[0].trim();
  const h = hits.get(ip) || { n: 0 }; h.n++; hits.set(ip, h);
  if (h.n > 240) return send(res, 429, { error: 'demasiadas peticiones' });
  const u = new URL(req.url, 'http://x');
  if (req.method === 'GET' && u.pathname === '/') return send(res, 200, { ok: true, name: 'Noctur cosmetics relay', online: live.size });
  if (req.method === 'GET' && u.pathname === '/get') {
    const names = (u.searchParams.get('names') || '').split(',').slice(0, 80), out = {}, now = Date.now();
    for (const n of names) { const e = live.get(n.toLowerCase()); if (e && now - e.t <= TTL) out[n.toLowerCase()] = e.c; }
    return send(res, 200, out);
  }
  if (req.method === 'POST' && u.pathname === '/set') {
    let body = '';
    req.on('data', d => { body += d; if (body.length > 2000) req.destroy(); });
    req.on('end', () => {
      let j; try { j = JSON.parse(body); } catch (e) { return send(res, 400, { error: 'json invalido' }); }
      const name = String(j.name || ''), key = String(j.key || '');
      if (!/^\w{3,16}$/.test(name)) return send(res, 400, { error: 'nombre invalido' });
      if (key.length < 16 || key.length > 64) return send(res, 400, { error: 'clave invalida' });
      const id = name.toLowerCase(), hk = sha(key);
      if (owners[id] && owners[id] !== hk) return send(res, 403, { error: 'ese nombre ya lo usa otra instalacion' });
      if (!owners[id]) { owners[id] = hk; dirty = true; }
      const c = (Array.isArray(j.c) ? j.c : []).filter(x => ALLOWED.includes(x));
      live.set(id, { c: [...new Set(c)], t: Date.now() });
      send(res, 200, { ok: true });
    });
    return;
  }
  send(res, 404, { error: 'no existe' });
}).listen(PORT, () => console.log('Noctur relay escuchando en el puerto ' + PORT));
