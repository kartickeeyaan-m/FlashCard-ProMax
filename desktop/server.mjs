import http from 'node:http';
import {dailyBackup,backupNames,readBackup} from './daily-backups.mjs';
import {readFileSync,mkdirSync} from 'node:fs';
import {join,dirname} from 'node:path';
import {fileURLToPath} from 'node:url';
import {networkInterfaces} from 'node:os';
import {createCipheriv,createDecipheriv,randomBytes} from 'node:crypto';
import {Library,mergeRecords,validate,recordHashes} from './library.mjs';
import {MAX_BYTES} from './zip.mjs';
import {compareJapanese,candidates} from './japanese.mjs';
const dir=dirname(fileURLToPath(import.meta.url));
const b64=b=>Buffer.from(b).toString('base64');
const decode=s=>Buffer.from(s,'base64');
const keyBytes=s=>Buffer.from(s,'base64url');
export function seal(value,key,direction){
 const iv=randomBytes(12),cipher=createCipheriv('aes-256-gcm',keyBytes(key),iv);cipher.setAAD(Buffer.from('FlashCard-ProMax-sync-v1:'+direction));
 const data=Buffer.concat([cipher.update(JSON.stringify(value),'utf8'),cipher.final(),cipher.getAuthTag()]);
 return {iv:b64(iv),data:b64(data)};
}
export function open(envelope,key,direction){
 const iv=decode(envelope.iv),b=decode(envelope.data);if(iv.length!==12||b.length<16)throw Error('Invalid envelope');
 const c=createDecipheriv('aes-256-gcm',keyBytes(key),iv);c.setAAD(Buffer.from('FlashCard-ProMax-sync-v1:'+direction));c.setAuthTag(b.subarray(-16));
 return JSON.parse(Buffer.concat([c.update(b.subarray(0,-16)),c.final()]).toString('utf8'));
}
async function body(req,limit=MAX_BYTES){const a=[];let total=0;for await(const chunk of req){total+=chunk.length;if(total>limit)throw Error('Request too large');a.push(chunk)}return Buffer.concat(a)}
function reply(res,status,data,type='application/json; charset=utf-8',extra={}){res.writeHead(status,{'Content-Type':type,'Cache-Control':'no-store','X-Content-Type-Options':'nosniff','Referrer-Policy':'no-referrer','Content-Security-Policy':"default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' blob: data: https:; media-src 'self' blob: data:; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'",...extra});res.end(type.startsWith('application/json')?JSON.stringify(data):data)}
const staticFiles={'/licenses.txt':'licenses.txt','/':'index.html','/app.js':'app.js','/import-csv.mjs':'import-csv.mjs','/study-options.mjs':'study-options.mjs','/style.css':'style.css','/icon.svg':'icon.svg','/logo.webp':'logo.webp','/speak_correct.wav':'speak_correct.wav','/vendor/wanakana.js':'vendor/wanakana.js'};
const MIME={txt:'text/plain; charset=utf-8',mjs:'text/javascript; charset=utf-8',html:'text/html; charset=utf-8',js:'text/javascript; charset=utf-8',css:'text/css; charset=utf-8',svg:'image/svg+xml',webp:'image/webp',wav:'audio/wav'};
export function makeServers(library,{webPort=8765,syncPort=8766,lan=false,backupDir=null,managed=false,launcherKey=null,onShutdown=null}={}){
 let lanEnabled=lan, lanChanging=false;
 const web=http.createServer(async(req,res)=>{try{
 const host=req.headers.host;if(host!==`127.0.0.1:${webPort}`&&host!==`localhost:${webPort}`)return reply(res,403,{error:'Access from localhost only'});
 if(req.headers.origin&&req.headers.origin!==`http://${host}`)return reply(res,403,{error:'Cross-origin request rejected'});
 if(req.headers['sec-fetch-site']==='cross-site')return reply(res,403,{error:'Cross-site request rejected'});
 const u=new URL(req.url,'http://'+host),p=u.pathname;
 if(req.method==='GET'&&staticFiles[p]){const f=staticFiles[p];return reply(res,200,readFileSync(join(dir,'public',f)),MIME[f.split('.').pop()]);}
 if(req.method==='GET'&&p==='/api/desktop-status')return reply(res,200,{product:'FlashCard ProMax Desktop',version:'1.0.2',managed,lan:lanEnabled,matched:!!launcherKey&&req.headers['x-flashcard-instance']===launcherKey});
 if(req.method==='GET'&&p==='/api/library')return reply(res,200,library.snapshot());
 if(req.method==='GET'&&p==='/api/automatic-backups')return reply(res,200,{files:backupNames(backupDir)});
 if(req.method==='GET'&&p==='/api/automatic-backup'){const name=u.searchParams.get('name');return reply(res,200,readBackup(backupDir,name),'application/zip',{'Content-Disposition':'attachment; filename="'+name+'"'});}
 if(req.method==='GET'&&p==='/api/backup')return reply(res,200,library.backup(),'application/zip',{'Content-Disposition':'attachment; filename="flashcard-promax-backup.zip"'});
 if(req.method==='GET'&&p==='/api/media'){const path=u.searchParams.get('path');if(!/^pub\/loopky\/decks\/[A-Za-z0-9_-]+\/media\/[A-Za-z0-9_.-]+$/.test(path||''))return reply(res,404,{error:'Media not found'});const b=library.records().get(path);if(!b)return reply(res,404,{error:'Media not found'});const ext=path.split('.').pop().toLowerCase();const types={png:'image/png',jpg:'image/jpeg',jpeg:'image/jpeg',webp:'image/webp',gif:'image/gif',mp3:'audio/mpeg',wav:'audio/wav',m4a:'audio/mp4',ogg:'audio/ogg',aac:'audio/aac'};return reply(res,200,b,types[ext]||'application/octet-stream')}
 if(req.method==='GET'&&p==='/api/pairing'){let ips=[];try{ips=Object.values(networkInterfaces()).flat().filter(x=>x.family==='IPv4'&&!x.internal).map(x=>x.address)}catch{};return reply(res,200,{enabled:lanEnabled,addresses:ips.map(ip=>ip+':'+syncPort),key:lanEnabled?library.key():null});}
 if(req.method!=='POST')return reply(res,404,{error:'Not found'});
 if(!req.headers['x-flashcard-local'])return reply(res,403,{error:'Local application header required'});
 if(p==='/api/desktop-stop'){if(!managed||!onShutdown||(req.headers['x-flashcard-instance']&&req.headers['x-flashcard-instance']!==launcherKey))return reply(res,403,{error:'Only the installed desktop service can be stopped here'});res.once('finish',onShutdown);return reply(res,200,{stopping:true});}
 if(p==='/api/import'){if(typeof req.headers['x-library-revision']!=='string')throw Error('Library revision required');const result=library.importBackup(await body(req),req.headers['x-library-revision']);return reply(res,200,{revision:result})}
 const data=JSON.parse((await body(req,48*1024*1024)).toString('utf8')),rev=data.revision; if(typeof rev!=='string')throw Error('Library revision required');
 if(p==='/api/lan-toggle'){if(typeof data.enabled!=='boolean')throw Error('Invalid LAN setting');await setLan(data.enabled);return reply(res,200,{enabled:lanEnabled});}
 if(p==='/api/japanese-match'){return reply(res,200,await compareJapanese(data.given,data.expected))}
 if(p==='/api/japanese-candidates'){return reply(res,200,{candidates:candidates(String(data.input||'').slice(0,100))})}
 if(p==='/api/deck')return reply(res,200,library.saveDeck(data.deck,rev));
 if(p==='/api/duplicate')return reply(res,200,library.duplicateDeck(data.id,data.title,rev));
 if(p==='/api/delete')return reply(res,200,{revision:library.deleteDeck(data.id,rev)});
 if(p==='/api/reset')return reply(res,200,{revision:library.reset(data.id,rev)});
 if(p==='/api/review')return reply(res,200,{revision:library.review(data.id,data.cardId,data.grade,rev,data.baseState)});
 if(p==='/api/undo-review')return reply(res,200,{revision:library.undoReview(data.id,data.cardId,data.previous,rev)});
 if(p==='/api/settings')return reply(res,200,{revision:library.saveSettings(data.settings,rev)});
 if(p==='/api/rotate-key')return reply(res,200,{key:library.rotateKey()});
 return reply(res,404,{error:'Not found'});
 }catch(e){reply(res,400,{error:e.message})}});
 const sync=http.createServer(async(req,res)=>{
 if(req.method!=='POST'||req.url!=='/sync/v1'||!lanEnabled)return reply(res,404,{error:'Not found'});
 let request,key;
 try{key=library.key();request=open(JSON.parse((await body(req,MAX_BYTES)).toString('utf8')),key,'request');
 if(request.version!==1||typeof request.requestId!=='string'||!request.base||typeof request.base!=='object'||!Array.isArray(request.records))throw Error('Invalid sync request');
 }catch{return reply(res,401,{error:'Authentication failed or request invalid'})}
 try{if(!library.claimRequest(request.requestId))throw Error('Repeated sync request; send a new request');const phone=new Map();for(const item of request.records){if(!Array.isArray(item)||item.length!==2||typeof item[0]!=='string'||typeof item[1]!=='string'||phone.has(item[0]))throw Error('Invalid record');phone.set(item[0],decode(item[1]))}validate(phone);
 const base=Object.create(null);for(const [p,v] of Object.entries(request.base)){if(typeof v!=='string'||!(/^[0-9a-f]{64}$/).test(v))throw Error('Invalid baseline');base[p]=v;}
 const merged=mergeRecords(base,phone,library.records());if(merged.conflicts)return reply(res,200,seal({requestId:request.requestId,conflicts:merged.conflicts},key,'response'));
 const records=merged.result;const response=seal({requestId:request.requestId,records:[...records].map(([p,b])=>[p,b64(b)]),base:recordHashes(records)},key,'response');
 if(Buffer.byteLength(JSON.stringify(response))>Math.min(MAX_BYTES,Number.isSafeInteger(request.maxBytes)&&request.maxBytes>0?request.maxBytes:MAX_BYTES))throw Error('Sync snapshot is too large');
 const old=library.records();if(old.size!==records.size||[...old].some(([p,b])=>!records.get(p)?.equals(b)))library.replace(records);
 return reply(res,200,response);
 }catch(e){return reply(res,200,seal({requestId:request.requestId,error:e.message},key,'response'))}
 });
 async function setLan(enabled){
  if(lanChanging)throw Error('LAN connection is changing. Please try again.');
  if(enabled===lanEnabled&&sync.listening===enabled)return;
  lanChanging=true;
  try{
   if(enabled){
    await new Promise((resolve,reject)=>{
     const fail=e=>{sync.off('listening',ready);reject(e)};
     const ready=()=>{sync.off('error',fail);resolve()};
     sync.once('error',fail);sync.once('listening',ready);
     sync.listen(syncPort,'0.0.0.0');
    });
    lanEnabled=true;
   }else{
    lanEnabled=false;
    if(sync.listening)await new Promise(resolve=>{sync.close(resolve);sync.closeAllConnections()});
   }
  }finally{lanChanging=false}
 }
 return {web,sync,setLan};
}
if(process.argv[1]&&fileURLToPath(import.meta.url)===process.argv[1]){
 const webPort=Number(process.env.FLASHCARD_PORT||8765),syncPort=Number(process.env.FLASHCARD_SYNC_PORT||8766),lan=process.argv.includes('--lan');
 if(!Number.isInteger(webPort)||!Number.isInteger(syncPort)||webPort<1024||syncPort<1024||webPort>65535||syncPort>65535||webPort===syncPort)throw Error('Invalid ports');
 const data=process.env.FLASHCARD_DATA||join(dir,'data');mkdirSync(data,{recursive:true});const library=new Library(join(data,'library.sqlite'));
 const backupDir=join(data,'backups');const backup=()=>{try{dailyBackup(library,backupDir)}catch(e){console.warn('Automatic backup failed:',e.message)}};backup();setInterval(backup,60*60*1000).unref();
 const managed=process.argv.includes('--installed');
 let stopping=false;
 const stop=()=>{
  if(stopping)return;stopping=true;
  // SQLite operations are synchronous and committed before the response.
  for(const s of [web,sync]){if(s.listening)s.close();s.closeAllConnections()}
  library.close();process.exit(0);
 };
 const {web,sync,setLan}=makeServers(library,{webPort,syncPort,lan:false,backupDir,managed,launcherKey:process.env.FLASHCARD_LAUNCHER_KEY||null,onShutdown:stop});
 process.on('SIGINT',stop);process.on('SIGTERM',stop);
 web.listen(webPort,'127.0.0.1',()=>console.log('Open http://127.0.0.1:'+webPort+' in your browser. Keep this window running.'));
 if(lan)setLan(true).then(()=>console.log('Encrypted LAN sync endpoint active. View private pairing key in Settings.')).catch(e=>console.error('LAN sync unavailable:',e.message));
 else console.log('LAN sync disabled; enable it in Settings.');
 web.on('error',e=>{console.error(e.message);library.close();process.exit(1)});
 sync.on('error',e=>console.error('LAN sync:',e.message));
}
