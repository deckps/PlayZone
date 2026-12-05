const enc=new TextEncoder();
const headers={'Cache-Control':'no-store','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer','X-Frame-Options':'DENY'};
const hex=b=>Array.from(new Uint8Array(b),x=>x.toString(16).padStart(2,'0')).join('');
async function mac(secret,value){const key=await crypto.subtle.importKey('raw',enc.encode(secret),{name:'HMAC',hash:'SHA-256'},false,['sign']);return hex(await crypto.subtle.sign('HMAC',key,enc.encode(value)))}
function equal(a,b){if(a.length!==b.length)return false;let n=0;for(let i=0;i<a.length;i++)n|=a.charCodeAt(i)^b.charCodeAt(i);return n===0}
const cookie=(value,age)=>'__Host-lg_session='+value+'; Path=/; Secure; HttpOnly; SameSite=Strict; Max-Age='+age;
function login(error='',status=200){return new Response('<!doctype html><html lang="pt-BR"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Link Games Admin</title><style>body{background:#080b12;color:white;font:16px system-ui;display:grid;place-items:center;min-height:95vh;margin:0}main{width:min(85vw,380px)}span{color:#348cff}input,button{box-sizing:border-box;width:100%;padding:15px;border-radius:10px;margin:10px 0;font:inherit}input{background:#111b2b;color:white;border:1px solid #354765}button{background:#0069e5;color:white;border:0}p{color:#aebed5}</style><main><h1>LINK <span>GAMES</span></h1><p>Acesso administrativo</p><form method="post" action="/login"><label for="password">Senha administrativa</label><input id="password" name="password" type="password" required autocomplete="current-password" maxlength="256"><button>Entrar</button></form><p>'+error+'</p></main></html>',{status,headers:{...headers,'Content-Type':'text/html; charset=utf-8','Content-Security-Policy':"default-src 'none'; style-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'"}})}
export default {async fetch(req,env){const u=new URL(req.url),secret=env.ADMIN_PASSWORD;if(!secret||secret.length<20)return new Response('Painel bloqueado: configure ADMIN_PASSWORD com pelo menos 20 caracteres.',{status:503,headers});const sameOrigin=req.headers.get('Origin')===u.origin;
if(u.pathname==='/login'&&req.method==='POST'){if(!sameOrigin)return new Response('Forbidden',{status:403,headers});if(Number(req.headers.get('Content-Length')||0)>4096)return new Response('Too large',{status:413,headers});let p;try{p=String((await req.formData()).get('password')||'')}catch{return login('Solicitação inválida.',400)}if(!equal(await mac(secret,p),await mac(secret,secret)))return login('Senha incorreta.',401);const v=String(Date.now()+3600000)+'.'+crypto.randomUUID();return new Response(null,{status:303,headers:{...headers,Location:'/','Set-Cookie':cookie(v+'.'+await mac(secret,v),3600)}})}
if(u.pathname==='/logout'&&req.method==='POST'&&sameOrigin)return new Response(null,{status:303,headers:{...headers,Location:'/','Set-Cookie':cookie('',0)}});
const raw=(req.headers.get('Cookie')||'').match(/(?:^|;\s*)__Host-lg_session=([^;]+)/)?.[1]||'';const [exp,nonce,sig]=raw.split('.');if(!exp||!nonce||!sig||Number(exp)<=Date.now()||!equal(sig,await mac(secret,exp+'.'+nonce)))return login();
if(u.pathname==='/api/sgdb'&&req.method==='GET'){
const reply=(data,status=200)=>Response.json(data,{status,headers});
if(!env.SGDB_API_KEY)return reply({error:'SteamGridDB não configurado'},503);
const kind=u.searchParams.get('kind'),id=u.searchParams.get('id')||'',name=(u.searchParams.get('name')||'').trim();
let endpoint;
if(kind==='search'&&name.length>0&&name.length<=150)endpoint='/search/autocomplete/'+encodeURIComponent(name);
else if(/^[0-9]{1,12}$/.test(id)&&['cover','clean','logo','background'].includes(kind)){
const routes={cover:'grids',clean:'grids',logo:'logos',background:'heroes'};
endpoint='/'+routes[kind]+'/game/'+id;
if(kind==='cover'||kind==='clean')endpoint+='?dimensions=600x900';
if(kind==='logo')endpoint+='?mimes=image%2Fpng';
}else return reply({error:'Consulta inválida'},400);
try{const r=await fetch('https://www.steamgriddb.com/api/v2'+endpoint,{headers:{Authorization:'Bearer '+env.SGDB_API_KEY},redirect:'error'});if(!r.ok)return reply({error:'SteamGridDB: '+r.status},502);const j=await r.json();return reply({data:Array.isArray(j.data)?j.data.slice(0,60):[]});}catch{return reply({error:'Falha na consulta'},502);}
}
if(req.method!=='GET'&&req.method!=='HEAD')return new Response('Method not allowed',{status:405,headers});if(u.pathname!=='/'&&u.pathname!=='/index.html')return new Response('Not found',{status:404,headers});const r=await env.ASSETS.fetch(new Request(new URL('/index.html',u),req));let h=new Headers(r.headers);for(const [k,v] of Object.entries(headers))h.set(k,v);h.set('Content-Security-Policy',"default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self' https://api.github.com; img-src https: data:; form-action 'self'; frame-ancestors 'none'");return new Response(req.method==='HEAD'?null:(await r.text()).replace('</main>','<form method="post" action="/logout"><button class="secondary">Sair</button></form></main>'),{status:r.status,headers:h})}};
