/* Nova Fluxo – funciona offline: guarda o app e as bibliotecas no celular */
const V='novafluxo-v11';
const CORE=['./','./index.html','./manifest.webmanifest','./logo.webp','./emblema.png','./letreiro.webp','./centro-distribuicao.webp','./centro-distribuicao.jpg','./icons/icon-192.png','./icons/icon-512.png','./icons/apple-touch-icon.png','./icons/favicon-32.png'];
const CDN=['https://cdn.jsdelivr.net/npm/jsqr@1.4.0/dist/jsQR.min.js','https://cdnjs.cloudflare.com/ajax/libs/qrcodejs/1.0.0/qrcode.min.js','https://cdn.jsdelivr.net/npm/datamaps@0.5.9/dist/datamaps.world.hires.min.js','https://cdn.jsdelivr.net/npm/datamaps@0.5.9/dist/datamaps.bra.min.js'];
self.addEventListener('install',e=>{e.waitUntil(caches.open(V).then(async c=>{await c.addAll(CORE);await Promise.all(CDN.map(u=>c.add(new Request(u,{mode:'no-cors'})).catch(()=>{})))}).then(()=>self.skipWaiting()))});
self.addEventListener('activate',e=>{e.waitUntil(caches.keys().then(ks=>Promise.all(ks.filter(k=>k!==V).map(k=>caches.delete(k)))).then(()=>self.clients.claim()))});
self.addEventListener('fetch',e=>{
  const r=e.request;if(r.method!=='GET')return;
  const u=new URL(r.url);
  const tile=u.hostname.endsWith('tile.openstreetmap.org');
  e.respondWith(caches.open(V).then(async c=>{
    const hit=await c.match(r,{ignoreSearch:u.origin===location.origin});
    const net=fetch(r).then(res=>{if(res&&(res.ok||res.type==='opaque')){if(!tile||Math.random()<.5)c.put(r,res.clone())}return res}).catch(()=>hit);
    return hit||net;
  }));
});
