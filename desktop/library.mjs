import {plainPair} from './study-options.mjs';
import {DatabaseSync} from 'node:sqlite';
import {createHash,randomBytes,randomInt} from 'node:crypto';
import {encodeZip,decodeZip,MAX_BYTES} from './zip.mjs';
export const OWNER='y'.repeat(52), ROOT='pub/loopky/', MARK='loopky-private-v1', GRADES=['Again','Hard','Good','Easy'];
const hash=b=>createHash('sha256').update(b).digest('hex');
export const digest=hash;
const json=b=>JSON.parse(Buffer.from(b).toString('utf8'));
const bytes=v=>Buffer.from(JSON.stringify(v));
const deckRoot=id=>ROOT+'decks/'+id+'/', srsRoot=id=>ROOT+'srs/'+OWNER+'/'+id+'/';
const manifestPath=id=>deckRoot(id)+'manifest.json', cardPath=(id,n)=>deckRoot(id)+'cards/'+n+'.json';
const ident=()=>Array.from({length:12},()=> 'abcdefghijklmnopqrstuvwxyz0123456789'[randomInt(36)]).join('');
const validId=id=>typeof id==='string'&&/^[a-zA-Z0-9_-]{1,128}$/.test(id);
const pathOK=p=>typeof p==='string'&&p.startsWith(ROOT)&&p.split('/').every(x=>/^[A-Za-z0-9_.-]+$/.test(x)&&x!=='.'&&x!=='..'&&!x.startsWith('.private-'));
export function validate(records){
 let total=0;for(const [p,b] of records){if(!pathOK(p)||!Buffer.isBuffer(b))throw Error('Invalid library record');total+=b.length;if(total>MAX_BYTES)throw Error('Library exceeds 256 MiB transfer limit.')}
 for(const [p,b] of records){if(!/^pub\/loopky\/decks\/[^/]+\/manifest\.json$/.test(p))continue;
 const m=json(b),id=m.deck_id;
 if(!validId(id)||p!==manifestPath(id)||m.author_pubky!==OWNER||m.schema_version!==1||typeof m.title!=='string'||!Array.isArray(m.chunks||[])||m.incomplete||m.reorder_pending)throw Error('Invalid or incomplete deck: '+p);
 let cnt=0,ids=new Set(),chunks=new Set();
 for(const c of m.chunks||[]){if(!Number.isSafeInteger(c.n)||c.n<0||chunks.has(c.n))throw Error('Invalid chunk index');chunks.add(c.n);
 const raw=records.get(cardPath(id,c.n));if(!raw)throw Error('Missing card chunk: '+id+'/'+c.n);
 const ch=json(raw);if(ch.deck_id!==id||ch.chunk!==c.n||!Array.isArray(ch.cards)||ch.cards.length!==c.count)throw Error('Invalid card chunk: '+id);
 for(const card of ch.cards){if(!validId(card.id)||ids.has(card.id)||card.deck_id!==id||!card.front||!card.back)throw Error('Invalid card: '+id);ids.add(card.id);cnt++}}
 if(cnt!==(m.card_count||0))throw Error('Card count mismatch: '+id);}
}
export const recordHashes=records=>Object.fromEntries([...records].map(([p,b])=>[p,hash(b)]));
export function mergeRecords(base,phone,server){
 const paths=new Set([...Object.keys(base),...phone.keys(),...server.keys()]),result=new Map(),conflicts=[];
 for(const p of paths){if(!pathOK(p))throw Error('Invalid sync path');const b=base[p]??null,l=phone.get(p),r=server.get(p),lh=l?hash(l):null,rh=r?hash(r):null;
 // Missing baseline on the very first connection is not a deletion.
 let chosen;if(lh===rh)chosen=l;else if(lh===b)chosen=r;else if(rh===b)chosen=l;else {conflicts.push(p);continue}if(chosen)result.set(p,chosen);}
 if(conflicts.length)return {conflicts};
 try{validate(result)}catch(e){return {conflicts:['Merged deck is inconsistent: '+e.message]}}
 return {result};
}
export function gradeState(old,cardId,grade,settings={},now=Date.now()){
 if(!Number.isInteger(grade)||grade<0||grade>3)throw Error('Invalid grade');
 const clamp=(x,d)=>Number.isFinite(x)?Math.max(1,Math.min(365,Math.trunc(x))):d;
 const days=[0,clamp(settings.first_hard_days,1),clamp(settings.first_good_days,3),clamp(settings.first_easy_days,7)][grade],ease=old?.ease_factor??2.5;
 return {schema_version:1,card_id:cardId,due_at:now+(grade===0?600000:days*86400000),interval_days:days,ease_factor:grade===0?Math.max(1.3,ease-.2):grade===1?Math.max(1.3,ease-.15):grade===3?ease+.15:ease,repetitions:grade===0?0:(old?.repetitions??0)+1,last_grade:grade};
}
// User-selected media are stored in the native deck's content-addressed records.
const mediaTypes={image:{'image/png':'png','image/jpeg':'jpg','image/webp':'webp','image/gif':'gif'},audio:{'audio/mpeg':'mp3','audio/wav':'wav','audio/x-wav':'wav','audio/mp4':'m4a','audio/ogg':'ogg','audio/aac':'aac'}};
function saveMedia(rec,id,kind,upload,old){
 if(upload===undefined)return old??null;
 if(upload===null)return null;
 if(kind==='image'&&upload.url){let u;try{u=new URL(upload.url)}catch{throw Error('Invalid image URL')}if(u.protocol!=='https:'||u.username||u.password||/(^|\.)loopky\.app$/i.test(u.hostname))throw Error('Use a direct HTTPS image URL');return {path:'',mime:'image/jpeg',sha256:'',url:u.href}}
 const ext=mediaTypes[kind]?.[upload.mime];if(!ext)throw Error('Unsupported '+kind+' file type');
 if(typeof upload.data!=='string'||upload.data.length>8*1024*1024||!/^[A-Za-z0-9+/]+={0,2}$/.test(upload.data))throw Error('Invalid or oversized media');
 const b=Buffer.from(upload.data,'base64');if(!b.length||b.length>6*1024*1024)throw Error('Media must be under 6 MB');
 // Never store HTML/SVG as an image. Basic magic checks reject mislabeled content.
 if(kind==='image'&&!({png:b.subarray(0,8).equals(Buffer.from([137,80,78,71,13,10,26,10])),jpg:b[0]===255&&b[1]===216,webp:b.toString('ascii',0,4)==='RIFF'&&b.toString('ascii',8,12)==='WEBP',gif:/^GIF8[79]a$/.test(b.toString('ascii',0,6))}[ext]))throw Error('Invalid image bytes');
 const sha256=hash(b),path='media/'+sha256+'.'+ext; rec.set(deckRoot(id)+path,b);
 return {path,mime:upload.mime,sha256};
}
export class Library{
 constructor(file){this.db=new DatabaseSync(file);this.db.exec('PRAGMA journal_mode=WAL; PRAGMA synchronous=FULL; CREATE TABLE IF NOT EXISTS records(path TEXT PRIMARY KEY, data BLOB NOT NULL); CREATE TABLE IF NOT EXISTS meta(key TEXT PRIMARY KEY, value TEXT NOT NULL); CREATE TABLE IF NOT EXISTS seen_requests(id TEXT PRIMARY KEY);');}
 claimRequest(id){if(!/^[a-f0-9-]{16,64}$/.test(id))throw Error('Invalid request id');return this.db.prepare('INSERT OR IGNORE INTO seen_requests VALUES(?)').run(id).changes===1}
 close(){this.db.close()}
 records(){return new Map(this.db.prepare('SELECT path,data FROM records ORDER BY path').all().map(x=>[x.path,Buffer.from(x.data)]))}
 version(){return this.db.prepare("SELECT value FROM meta WHERE key='revision'").get()?.value??'0'}
 key(){let key=this.db.prepare("SELECT value FROM meta WHERE key='pairKey'").get()?.value;if(!key){key=randomBytes(32).toString('base64url');this.db.prepare("INSERT INTO meta VALUES('pairKey',?)").run(key)}return key}
 rotateKey(){const key=randomBytes(32).toString('base64url');this.db.prepare("INSERT OR REPLACE INTO meta VALUES('pairKey',?)").run(key);return key}
 replace(records,expected=this.version()){if(expected!==this.version())throw Error('Library changed; reload and retry.');validate(records);
 this.db.exec('BEGIN IMMEDIATE');try{this.db.exec('DELETE FROM records');const add=this.db.prepare('INSERT INTO records VALUES(?,?)');for(const [p,b] of records)add.run(p,b);const rev=randomBytes(12).toString('hex');this.db.prepare("INSERT OR REPLACE INTO meta VALUES('revision',?)").run(rev);this.db.exec('COMMIT');return rev}catch(e){this.db.exec('ROLLBACK');throw e}}
 backup(){return encodeZip(new Map([[MARK,Buffer.from('private-library')],...this.records()]))}
 importBackup(buffer,expected){const records=decodeZip(buffer);if(records.get(MARK)?.toString()!=='private-library')throw Error('Not a FlashCard ProMax backup');records.delete(MARK);
 const current=this.records();if(current.size)throw Error('Import requires empty desktop library. Export existing data first.');return this.replace(records,expected)}
 snapshot(){const rec=this.records(),decks=[];for(const [p,b] of rec){if(!/^pub\/loopky\/decks\/[^/]+\/manifest\.json$/.test(p))continue;const m=json(b);if(m.incomplete)continue;
 const cards=(m.chunks||[]).flatMap(c=>json(rec.get(cardPath(m.deck_id,c.n))).cards.map(x=>({...x,_chunk:c.n}))).sort((a,b)=>(a.ord??0)-(b.ord??0)||a.id.localeCompare(b.id));
 const states={};for(const [k,v] of rec)if(k.startsWith(srsRoot(m.deck_id))&&k.endsWith('.json'))for(const s of json(v).states||[])states[s.card_id]=s;
 decks.push({...m,cards,states})}return {revision:this.version(),decks:decks.sort((a,b)=>a.title.localeCompare(b.title)),settings:rec.has(ROOT+'settings.json')?(json(rec.get(ROOT+'settings.json')).study??{}):{}}}
 saveDeck(input,expected){const rec=this.records(),id=input.deck_id||ident();if(!validId(id))throw Error('Invalid deck ID');const old=rec.has(manifestPath(id))?json(rec.get(manifestPath(id))):null;
 const currentCards=new Map();for(const c of old?.chunks||[])for(const card of json(rec.get(cardPath(id,c.n))).cards)currentCards.set(card.id,{card,chunk:c.n});
 const now=Date.now();const title=String(input.title||'').trim();if(!title||title.length>200)throw Error('Deck title required (max 200 characters).');
 if(!Array.isArray(input.cards)||!input.cards.length)throw Error('Add at least one card.');
 const groups=new Map(),used=new Set();let next=Math.max(-1,...(old?.chunks||[]).map(c=>c.n))+1;
 input.cards.forEach((x,i)=>{const prev=x.id?currentCards.get(x.id):null;if(x.id&&!prev)throw Error('Unknown card ID');const cid=prev?.card.id||ident();if(used.has(cid))throw Error('Duplicate card');used.add(cid);
 const side=(key)=>{const old=prev?.card[key],incoming=x[key]??{};return {...old,text:String(incoming.text??''),...(incoming.image_upload!==undefined?{image_ref:saveMedia(rec,id,'image',incoming.image_upload,old?.image_ref)}:{}),...(incoming.audio_upload!==undefined?{audio_ref:saveMedia(rec,id,'audio',incoming.audio_upload,old?.audio_ref)}:{})}};
 const front=side('front'),back=side('back');
 if(!front.text.trim()&&!front.image_ref&&!front.audio_ref||!back.text.trim()&&!back.image_ref&&!back.audio_ref)throw Error('Both card sides need text or media.');
 let n=prev?.chunk;if(n===undefined){n=next-1;if(n<0||!groups.has(n)||groups.get(n).length>=100)n=next++}
 const ord=i*1000,card={...prev?.card,schema_version:1,id:cid,deck_id:id,updated_at:now,front,back,ord};
 if(prev&&JSON.stringify({...card,updated_at:prev.card.updated_at})===JSON.stringify(prev.card))card.updated_at=prev.card.updated_at;
 if(!groups.has(n))groups.set(n,[]);groups.get(n).push(card)});
 const seenPairs=new Map();
 for(const card of [...groups.values()].flat()){
  const key=plainPair(card);if(!key)continue;
  const previous=seenPairs.get(key);const unchanged=plainPair(currentCards.get(card.id)?.card||{})===key;
  if(previous&&(!unchanged||!previous.unchanged)&&!input.allowExistingDuplicates)throw Error('Duplicate card: '+card.front.text+' / '+card.back.text);
  seenPairs.set(key,{unchanged});
 }
 const tags=[...new Set((input.tags||[]).map(t=>String(t).trim().toLowerCase()).filter(Boolean))];
 const chunks=[];for(const c of old?.chunks||[])if(!groups.has(c.n))rec.delete(cardPath(id,c.n));
 for(const [n,cards] of groups){const p=cardPath(id,n),record={schema_version:1,deck_id:id,chunk:n,cards};const existing=rec.get(p);const encoded=bytes(record);const same=existing&&JSON.stringify(json(existing))===JSON.stringify(record);if(!same)rec.set(p,encoded);chunks.push({n,count:cards.length,updated_at:same?(old.chunks.find(c=>c.n===n)?.updated_at??now):now})}
 const m={...old,schema_version:1,deck_id:id,author_pubky:OWNER,title,description:String(input.description??''),cover_emoji:input.cover_emoji===undefined?old?.cover_emoji??null:String(input.cover_emoji||'').slice(0,24)||null,cover_image_ref:saveMedia(rec,id,'image',input.cover_upload,old?.cover_image_ref),tags,created_at:old?.created_at??now,updated_at:now,card_count:input.cards.length,chunks:chunks.sort((a,b)=>a.n-b.n),listen_enabled:!!input.listen_enabled,speak_enabled:!!input.speak_enabled,type_enabled:!!input.type_enabled,reverse_enabled:input.direction==='both',inverse_enabled:input.direction==='inverse',speech_both_sides:!!input.speech_both_sides,shuffle_enabled:!!(input.shuffle_enabled??old?.shuffle_enabled),front_lang:input.front_lang||null,back_lang:input.back_lang||null};rec.set(manifestPath(id),bytes(m));
 // Derived tag records are maintained for the native app.
 const uri='pubky://'+OWNER+'/'+manifestPath(id);for(const [p,b] of rec)if(p.startsWith(ROOT+'tags/')){try{if(json(b).uri===uri)rec.delete(p)}catch{}}
 for(const tag of tags)rec.set(ROOT+'tags/'+hash(Buffer.from(uri+':'+tag)).slice(0,32),bytes({uri,label:tag,created_at:now}));
 // Existing SRS states are keyed by stable card ID; rehome them when chunk membership changes.
 const states=new Map();for(const [p,b] of rec)if(p.startsWith(srsRoot(id))){for(const s of json(b).states||[])if(used.has(s.card_id))states.set(s.card_id,s);rec.delete(p)}
 for(const [n,cards] of groups){const ss=cards.map(c=>states.get(c.id)).filter(Boolean);if(ss.length)rec.set(srsRoot(id)+n+'.json',bytes({schema_version:1,deck_id:id,author_pubky:OWNER,chunk:n,states:ss}))}
 return {id,revision:this.replace(rec,expected)};}
 duplicateDeck(id,title,expected){const source=this.snapshot().decks.find(d=>d.deck_id===id);if(!source)throw Error('Deck not found');const rec=this.records(),upload=(ref)=>{if(!ref)return undefined;if(ref.url)return {url:ref.url};const b=rec.get(deckRoot(id)+ref.path);if(!b)throw Error('A media file is missing; sync the source first.');return {mime:ref.mime,data:b.toString('base64')}};
 const cards=source.cards.map(c=>Object.fromEntries(['front','back'].map(side=>[side,{text:c[side].text??'',image_upload:upload(c[side].image_ref),audio_upload:upload(c[side].audio_ref)}])));
 return this.saveDeck({...source,allowExistingDuplicates:true,deck_id:undefined,title:String(title||source.title+' — copy'),cards,cover_upload:upload(source.cover_image_ref),direction:source.inverse_enabled?'inverse':source.reverse_enabled?'both':'normal'},expected)}
 deleteDeck(id,expected){if(!validId(id))throw Error('Invalid deck ID');const rec=this.records(),uri='pubky://'+OWNER+'/'+manifestPath(id);for(const [p,b] of rec){if(p.startsWith(deckRoot(id))||p.startsWith(srsRoot(id)))rec.delete(p);else if(p.startsWith(ROOT+'tags/')){try{if(json(b).uri===uri)rec.delete(p)}catch{}}}return this.replace(rec,expected)}
 reset(id,expected){const rec=this.records();if(!rec.has(manifestPath(id)))throw Error('Deck not found');for(const p of rec.keys())if(p.startsWith(srsRoot(id)))rec.delete(p);return this.replace(rec,expected)}
 review(id,cid,grade,expected,baseState){const rec=this.records();const m=json(rec.get(manifestPath(id)));const ch=(m.chunks||[]).find(c=>json(rec.get(cardPath(id,c.n))).cards.some(x=>x.id===cid));if(!ch)throw Error('Card not found');
 const path=srsRoot(id)+ch.n+'.json',s=rec.has(path)?json(rec.get(path)):{schema_version:1,deck_id:id,author_pubky:OWNER,chunk:ch.n,states:[]};
 const old=s.states.find(x=>x.card_id===cid);const settings=rec.has(ROOT+'settings.json')?json(rec.get(ROOT+'settings.json')).study??{}:{};const next=gradeState(baseState===undefined?old:baseState,cid,grade,settings);s.states=s.states.filter(x=>x.card_id!==cid);s.states.push(next);rec.set(path,bytes(s));return this.replace(rec,expected)}
 undoReview(id,cid,previous,expected){
 const rec=this.records();const m=json(rec.get(manifestPath(id)));const ch=(m.chunks||[]).find(c=>json(rec.get(cardPath(id,c.n))).cards.some(x=>x.id===cid));if(!ch)throw Error('Card not found');
 if(previous!==null&&(!previous||previous.card_id!==cid||!Number.isFinite(previous.due_at)||!Number.isInteger(previous.last_grade)||previous.last_grade<0||previous.last_grade>3))throw Error('Invalid previous review');
 const path=srsRoot(id)+ch.n+'.json',s=rec.has(path)?json(rec.get(path)):{schema_version:1,deck_id:id,author_pubky:OWNER,chunk:ch.n,states:[]};
 s.states=s.states.filter(x=>x.card_id!==cid);if(previous)s.states.push(previous);
 if(s.states.length)rec.set(path,bytes(s));else rec.delete(path);
 return this.replace(rec,expected)
 }
 saveSettings(settings,expected){const rec=this.records();const old=rec.has(ROOT+'settings.json')?json(rec.get(ROOT+'settings.json')):{};const clamp=(x,d,max)=>Number.isFinite(+x)?Math.max(1,Math.min(max,Math.trunc(+x))):d;rec.set(ROOT+'settings.json',bytes({...old,schema_version:1,updated_at:Date.now(),study:{...old.study,new_cards_per_day:clamp(settings.new_cards_per_day,10,999),first_hard_days:clamp(settings.first_hard_days,1,365),first_good_days:clamp(settings.first_good_days,3,365),first_easy_days:clamp(settings.first_easy_days,7,365)}}));return this.replace(rec,expected)}
}
