import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {randomUUID} from 'node:crypto';
import {Library,OWNER,ROOT,mergeRecords,recordHashes,gradeState} from '../library.mjs';
import {decodeZip,encodeZip} from '../zip.mjs';
import {makeServers,seal,open} from '../server.mjs';
const deck=(title='Japanese',direction='inverse')=>({title,description:'',tags:['hiragana'],direction,front_lang:'ja-JP',back_lang:'en-GB',listen_enabled:true,speak_enabled:true,type_enabled:true,speech_both_sides:true,cards:[{front:{text:'あい'},back:{text:'Love'}},{front:{text:'あう'},back:{text:'To meet'}}]});
function fixture(t){const dir=mkdtempSync(join(tmpdir(),'flashcard-'));const a=new Library(join(dir,'a.sqlite')),b=new Library(join(dir,'b.sqlite'));t.after(()=>{a.close();b.close();rmSync(dir,{recursive:true,force:true})});return {a,b,dir}}
test('deck, UTF-8, settings, grade, reset, compatible backup round-trip',t=>{const {a,b}=fixture(t);const {id}=a.saveDeck(deck(),a.version());let d=a.snapshot().decks[0];assert.equal(d.inverse_enabled,true);assert.equal(d.reverse_enabled,false);assert.equal(d.cards[0].front.text,'あい');assert.equal(d.author_pubky,OWNER);
 a.saveSettings({first_hard_days:2,first_good_days:4,first_easy_days:8,new_cards_per_day:12},a.version());a.review(id,d.cards[0].id,2,a.version());d=a.snapshot().decks[0];assert.equal(d.states[d.cards[0].id].interval_days,4);
 b.importBackup(a.backup(),b.version());assert.deepEqual(b.snapshot().decks,a.snapshot().decks);assert.equal(b.snapshot().settings.first_easy_days,8);assert.deepEqual(recordHashes(b.records()),recordHashes(a.records()));
 a.reset(id,a.version());assert.equal(Object.keys(a.snapshot().decks[0].states).length,0);assert.equal(a.snapshot().decks[0].cards.length,2);assert.equal(a.snapshot().decks[0].inverse_enabled,true);assert.throws(()=>b.importBackup(a.backup(),b.version()),/empty/);
});
test('persistent database and optimistic revision reject stale edit',t=>{const {a,dir}=fixture(t);const stale=a.version();a.saveDeck(deck(),stale);assert.throws(()=>a.saveDeck(deck('Stale'),stale),/changed/);const reopened=new Library(join(dir,'a.sqlite'));assert.equal(reopened.snapshot().decks.length,1);reopened.close()});
test('two-way merge includes disjoint edits, propagates deletes and detects conflicts',t=>{const {a,b}=fixture(t);a.saveDeck(deck(),a.version());b.importBackup(a.backup(),b.version());const base=recordHashes(a.records());a.saveDeck(deck('Tamil'),a.version());b.saveDeck(deck('Spanish'),b.version());let merged=mergeRecords(base,b.records(),a.records());assert.ok(merged.result);a.replace(merged.result);b.replace(merged.result);assert.equal(a.snapshot().decks.length,3);
 const baseline=recordHashes(a.records());let d=a.snapshot().decks[0];const old=d.deck_id;a.deleteDeck(old,a.version());merged=mergeRecords(baseline,b.records(),a.records());assert.ok(merged.result);assert.equal([...merged.result.keys()].some(p=>p.startsWith(ROOT+'decks/'+old+'/')),false);
 const a2=b.records(),b2=b.records(),p=[...a2.keys()].find(k=>k.endsWith('manifest.json'));const l=JSON.parse(a2.get(p)),r=JSON.parse(b2.get(p));l.title='left';r.title='right';a2.set(p,Buffer.from(JSON.stringify(l)));b2.set(p,Buffer.from(JSON.stringify(r)));assert.equal(mergeRecords(baseline,a2,b2).conflicts[0],p);
});
test('malicious archive paths and malformed chunks rejected; state untouched',t=>{const {a}=fixture(t);const evil=encodeZip(new Map([['loopky-private-v1',Buffer.from('private-library')],['pub/loopky/../escape',Buffer.from('x')]]));assert.throws(()=>a.importBackup(evil,a.version()),/Invalid/);assert.equal(a.records().size,0);assert.throws(()=>decodeZip(Buffer.from('bad')));});
test('scheduler matches V3 fixed intervals and worse paired review',()=>{const baseline=gradeState(null,'c',3,{},100);assert.equal(baseline.interval_days,7);assert.equal(baseline.repetitions,1);const again=gradeState(baseline,'c',0,{},100);assert.equal(again.due_at,600100);assert.equal(again.repetitions,0);assert.equal(again.last_grade,0)});
test('authenticated LAN endpoint, both directions, conflict safety and replay',async t=>{const {a,b}=fixture(t);const {web,sync}=makeServers(a,{lan:true,webPort:19765,syncPort:19766});await new Promise((res,rej)=>sync.listen(0,'127.0.0.1',res).on('error',rej));t.after(()=>sync.close());const url='http://127.0.0.1:'+sync.address().port+'/sync/v1',key=a.key();
 async function send(records,base,requestId=randomUUID(),secret=key){const payload={version:1,requestId,base,records:[...records].map(([p,b])=>[p,b.toString('base64')])};const response=await fetch(url,{method:'POST',body:JSON.stringify(seal(payload,secret,'request'))});return response.ok?open(await response.json(),secret,'response'):{status:response.status}}
 b.saveDeck(deck(),b.version());let out=await send(b.records(),{});assert.equal(out.records.length,b.records().size);assert.equal(a.snapshot().decks.length,1);
 let base=out.base;a.saveDeck(deck('Laptop deck'),a.version());out=await send(b.records(),base);assert.ok(out.records);b.replace(new Map(out.records.map(([p,v])=>[p,Buffer.from(v,'base64')])));assert.equal(b.snapshot().decks.length,2);base=out.base;
 const id=randomUUID();await send(b.records(),base,id);assert.match((await send(b.records(),base,id)).error,/Repeated/);assert.equal((await send(b.records(),base,randomUUID(),Buffer.alloc(32).toString('base64url'))).status,401);
 const d=a.snapshot().decks[0],d2=b.snapshot().decks.find(x=>x.deck_id===d.deck_id);a.saveDeck({...d,title:'Laptop edit',direction:'inverse'},a.version());b.saveDeck({...d2,title:'Phone edit',direction:'inverse'},b.version());const rev=a.version();out=await send(b.records(),base);assert.ok(out.conflicts.length);assert.equal(a.version(),rev);
});
test('local HTTP API serves UI, persists deck, rejects unsafe origins and stale requests',async t=>{
 const {a}=fixture(t);const port=19773;const {web}=makeServers(a,{webPort:port});await new Promise((res,rej)=>web.listen(port,'127.0.0.1',res).on('error',rej));t.after(()=>web.close());const url='http://127.0.0.1:'+port;
 const home=await fetch(url);assert.equal(home.status,200);assert.match(await home.text(),/FlashCard/);
 const response=await fetch(url+'/api/deck',{method:'POST',headers:{'Content-Type':'application/json','X-Flashcard-Local':'1'},body:JSON.stringify({revision:a.version(),deck:deck()})});assert.equal(response.status,200);
 const data=await (await fetch(url+'/api/library')).json();assert.equal(data.decks[0].cards.length,2);
 const bad=await fetch(url+'/api/library',{headers:{Origin:'http://evil.invalid'}});assert.equal(bad.status,403);
 const badPost=await fetch(url+'/api/delete',{method:'POST',body:JSON.stringify({revision:a.version(),id:data.decks[0].deck_id})});assert.equal(badPost.status,403);
 const stale=await fetch(url+'/api/reset',{method:'POST',headers:{'X-Flashcard-Local':'1'},body:JSON.stringify({revision:'0',id:data.decks[0].deck_id})});assert.equal(stale.status,400);
 const backup=await fetch(url+'/api/backup');assert.equal(backup.status,200);assert.equal(decodeZip(Buffer.from(await backup.arrayBuffer())).get('loopky-private-v1').toString(),'private-library');
});

test('shuffle flag persists through reset and compatible ZIP backup',()=>{
 const dir=mkdtempSync(join(tmpdir(),'fc-shuffle-'));
 const a=new Library(join(dir,'a.db')),b=new Library(join(dir,'b.db'));
 try {
  const {id}=a.saveDeck({title:'Shuffle',cards:[{front:{text:'あ'},back:{text:'a'}},{front:{text:'い'},back:{text:'i'}}],shuffle_enabled:true},a.version());
  const before=a.snapshot().decks[0];assert.equal(before.shuffle_enabled,true);
  a.reset(id,a.version());assert.equal(a.snapshot().decks[0].shuffle_enabled,true);
  b.importBackup(a.backup(),b.version());assert.equal(b.snapshot().decks[0].shuffle_enabled,true);
  assert.deepEqual(b.snapshot().decks[0].cards.map(c=>c.front.text),['あ','い']);
 } finally {a.close();b.close();rmSync(dir,{recursive:true,force:true})}
});

test('deck cover and card media use native-compatible records, survive backup and sync, and can be edited',t=>{
 const {a,b}=fixture(t);
 const data='iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jPPkAAAAASUVORK5CYII=';
 const image={mime:'image/png',data};
 const {id}=a.saveDeck({title:'Deck with media',cover_emoji:'📚',cover_upload:image,cards:[{front:{text:'愛',image_upload:image},back:{text:'Love'}}]},a.version());
 const d=a.snapshot().decks[0],ref=d.cover_image_ref;
 assert.match(ref.path,/^media\/[a-f0-9]{64}\.png$/);
 assert.equal(d.cards[0].front.image_ref.path,ref.path);
 assert.equal(a.records().get(ROOT+'decks/'+id+'/'+ref.path).toString('base64'),data);
 b.importBackup(a.backup(),b.version());
 assert.deepEqual(b.snapshot().decks[0].cover_image_ref,ref);
 const base=recordHashes(a.records());
 a.saveDeck({...d,cover_upload:null,direction:'normal',cards:d.cards},a.version());
 const merged=mergeRecords(base,b.records(),a.records());assert.ok(merged.result);
 b.replace(merged.result,b.version());assert.equal(b.snapshot().decks[0].cover_image_ref,null);
 assert.deepEqual(b.snapshot().decks[0].cards[0].front.image_ref,ref);
 assert.throws(()=>a.saveDeck({...d,cover_upload:{mime:'image/png',data:Buffer.from('<html>').toString('base64')}},a.version()),/Invalid image/);
});

test('desktop duplicate retains cover and media, new IDs and no old progress', t=>{
 const {a}=fixture(t),image={mime:'image/png',data:'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jPPkAAAAASUVORK5CYII='};
 const {id}=a.saveDeck({title:'Original',cover_upload:image,cards:[{front:{text:'日本',image_upload:image},back:{text:'Japan'}}],direction:'inverse'},a.version());
 let original=a.snapshot().decks[0];a.review(id,original.cards[0].id,3,a.version());
 const copyId=a.duplicateDeck(id,'Copy',a.version()).id;
 const copy=a.snapshot().decks.find(d=>d.deck_id===copyId);
 assert.notEqual(copy.cards[0].id,original.cards[0].id);assert.deepEqual(copy.states,{});
 assert.deepEqual(copy.cover_image_ref,original.cover_image_ref);
 assert.equal(copy.inverse_enabled,true);
 assert.ok(a.records().has(ROOT+'decks/'+copyId+'/'+copy.cover_image_ref.path));
});
