import test from 'node:test';
import assert from 'node:assert/strict';
import {spawn} from 'node:child_process';
import {once} from 'node:events';
import {createServer,createConnection} from 'node:net';
import {mkdtempSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {setTimeout as delay} from 'node:timers/promises';
const freePort=async()=>{const s=createServer();await new Promise(r=>s.listen(0,'127.0.0.1',r));const port=s.address().port;await new Promise(r=>s.close(r));return port};
async function reachable(port){return await new Promise(resolve=>{const c=createConnection({port,host:'127.0.0.1'});c.setTimeout(300);const done=v=>{c.destroy();resolve(v)};c.once('connect',()=>done(true));c.once('timeout',()=>done(false));c.once('error',()=>done(false))})}
test('installed service readiness, private LAN opt-in, stop and data persistence after restart',async t=>{
 const dir=mkdtempSync(join(tmpdir(),'fc-installed-'));let p;
 t.after(async()=>{if(p&&p.exitCode===null){p.kill();await once(p,'exit')}rmSync(dir,{recursive:true,force:true})});
 const web=await freePort(),sync=await freePort(),url='http://127.0.0.1:'+web,key='test-launcher-secret';
 const get=(path,headers={})=>fetch(url+path,{headers});
 const post=(path,data,headers={})=>fetch(url+path,{method:'POST',headers:{'X-Flashcard-Local':'1','Content-Type':'application/json',...headers},body:JSON.stringify(data)});
 async function start(){p=spawn(process.execPath,['server.mjs','--installed'],{cwd:new URL('..',import.meta.url),env:{...process.env,FLASHCARD_PORT:String(web),FLASHCARD_SYNC_PORT:String(sync),FLASHCARD_DATA:dir,FLASHCARD_LAUNCHER_KEY:key},stdio:'ignore'});for(let i=0;i<80;i++){try{const r=await get('/api/desktop-status',{'X-Flashcard-Instance':key});if(r.ok)return await r.json()}catch{}await delay(50)}throw Error('Service did not start')}
 async function stop(){const exited=once(p,'exit');const r=await post('/api/desktop-stop',{}, {'X-Flashcard-Instance':key});assert.equal(r.status,200);assert.deepEqual(await r.json(),{stopping:true});assert.equal((await exited)[0],0);assert.equal(await reachable(web),false)}
 let info=await start();assert.equal(info.product,'FlashCard ProMax Desktop');assert.equal(info.managed,true);assert.equal(info.matched,true);assert.equal(info.lan,false);
 assert.equal((await (await get('/api/desktop-status',{'X-Flashcard-Instance':'not-the-key'})).json()).matched,false);
 assert.equal(await reachable(sync),false);
 let library=await (await get('/api/library')).json();
 const r=await post('/api/deck',{revision:library.revision,deck:{title:'Persistence',cards:[{front:{text:'花'},back:{text:'Flower'}}]}});
 assert.equal(r.status,200);library=await (await get('/api/library')).json();assert.equal(library.decks.length,1);
 const unauthorized=await fetch(url+'/api/lan-toggle',{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify({revision:library.revision,enabled:true})});assert.equal(unauthorized.status,403);
 const cross=await post('/api/lan-toggle',{revision:library.revision,enabled:true},{Origin:'https://evil.invalid'});assert.equal(cross.status,403);
 assert.equal((await post('/api/lan-toggle',{revision:library.revision,enabled:true})).status,200);assert.equal(await reachable(sync),true);
 let pair=await (await get('/api/pairing')).json();assert.equal(pair.enabled,true);assert.ok(pair.key);
 assert.equal((await post('/api/lan-toggle',{revision:library.revision,enabled:false})).status,200);assert.equal(await reachable(sync),false);
 pair=await (await get('/api/pairing')).json();assert.equal(pair.enabled,false);assert.equal(pair.key,null);
 assert.equal((await post('/api/desktop-stop',{}, {'X-Flashcard-Instance':'wrong'})).status,403);
 await stop();info=await start();assert.equal(info.matched,true);assert.equal(info.lan,false);
 const saved=await (await get('/api/library')).json();assert.equal(saved.decks[0].cards[0].front.text,'花');assert.equal(await reachable(sync),false);await stop();
});
