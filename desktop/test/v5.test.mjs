import test from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync,rmSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {Library} from '../library.mjs';
import {dailyBackup,backupNames,readBackup} from '../daily-backups.mjs';
import {sessionDeck,plainPair,distinctTags} from '../study-options.mjs';
import {makeServers} from '../server.mjs';
function fixture(t){const dir=mkdtempSync(join(tmpdir(),'fc-v5-'));const lib=new Library(join(dir,'db.sqlite'));t.after(()=>{lib.close();rmSync(dir,{recursive:true,force:true})});return {lib,dir}}
const deck=(title,word='猫')=>({title,tags:['japanese'],front_lang:'ja-JP',back_lang:'en-GB',direction:'normal',listen_enabled:true,speak_enabled:true,type_enabled:true,cards:[{front:{text:word},back:{text:'Cat'}}]});
test('tag-wise session overrides apply to each deck without modifying originals',t=>{
 const {lib}=fixture(t);lib.saveDeck(deck('Kanji'),lib.version());lib.saveDeck(deck('Hiragana','ねこ'),lib.version());
 const original=lib.snapshot();const group=original.decks.filter(d=>d.tags.includes('japanese'));
 const chosen=group.map(d=>sessionDeck(d,{direction:'inverse',shuffle_enabled:true,type_enabled:true,speak_enabled:true}));
 assert.equal(chosen.length,2);for(const d of chosen){assert.equal(d.inverse_enabled,true);assert.equal(d.reverse_enabled,false);assert.equal(d.front_lang,'ja-JP');assert.equal(d.speak_enabled,true);assert.equal(d.type_enabled,true);assert.equal(d.shuffle_enabled,true)}
 assert.deepEqual(lib.snapshot(),original);assert.deepEqual(distinctTags('Japanese,#japanese, Hiragana,  '),['japanese','hiragana']);
});
test('undo restores actual state, paired direction, and only the chosen deck; persists after reload',t=>{
 const {lib,dir}=fixture(t);const {id}=lib.saveDeck(deck('Kanji'),lib.version());const {id:other}=lib.saveDeck(deck('Hiragana','ねこ'),lib.version());
 let d=lib.snapshot().decks.find(d=>d.deck_id===id),cid=d.cards[0].id;const otherCard=lib.snapshot().decks.find(d=>d.deck_id===other).cards[0].id;
 lib.review(other,otherCard,1,lib.version());const untouched=lib.snapshot().decks.find(d=>d.deck_id===other).states;
 lib.review(id,cid,3,lib.version());const first=lib.snapshot().decks.find(d=>d.deck_id===id).states[cid];lib.review(id,cid,0,lib.version(),null);
 lib.undoReview(id,cid,first,lib.version());assert.deepEqual(lib.snapshot().decks.find(d=>d.deck_id===id).states[cid],first);
 assert.throws(()=>lib.undoReview(id,cid,null,'stale'),/changed/);lib.undoReview(id,cid,null,lib.version());
 const reload=new Library(join(dir,'db.sqlite'));try{assert.deepEqual(reload.snapshot().decks.find(d=>d.deck_id===id).states,{});assert.deepEqual(reload.snapshot().decks.find(d=>d.deck_id===other).states,untouched)}finally{reload.close()}
});
test('daily backup keeps 7 dates, is importable, and rejects traversal',t=>{
 const {lib,dir}=fixture(t);lib.saveDeck(deck('Kanji'),lib.version());const folder=join(dir,'backups');
 for(let day=1;day<=9;day++)dailyBackup(lib,folder,new Date(2026,11,day));
 assert.equal(backupNames(folder).length,7);assert.equal(backupNames(folder)[0],'backup-2026-12-09.zip');assert.throws(()=>readBackup(folder,'../db.sqlite'));
 const copy=new Library(join(dir,'copy.sqlite'));try{copy.importBackup(readBackup(folder,backupNames(folder)[0]),copy.version());assert.deepEqual(copy.snapshot().decks,lib.snapshot().decks)}finally{copy.close()}
});
test('duplicate plain vocabulary rejected within a deck, other decks may contain same word',t=>{
 const {lib}=fixture(t);const d=deck('Kanji');assert.equal(plainPair(d.cards[0]),JSON.stringify(['猫','Cat']));assert.throws(()=>lib.saveDeck({...d,cards:[...d.cards,...d.cards]},lib.version()),/Duplicate card/);assert.equal(lib.snapshot().decks.length,0);lib.saveDeck(d,lib.version());lib.saveDeck(deck('Other tag'),lib.version());assert.equal(lib.snapshot().decks.length,2);
});
test('v5 HTTP helper, automatic backup, and undo endpoint',async t=>{
 const {lib,dir}=fixture(t);const {id}=lib.saveDeck(deck('Test'),lib.version());const cardId=lib.snapshot().decks[0].cards[0].id;lib.review(id,cardId,2,lib.version());const backupDir=join(dir,'backups');dailyBackup(lib,backupDir,new Date(2026,11,24));
 const port=19788,{web}=makeServers(lib,{webPort:port,backupDir});await new Promise((resolve,reject)=>web.listen(port,'127.0.0.1',resolve).on('error',reject));t.after(()=>web.close());const url='http://127.0.0.1:'+port;
 const page=await fetch(url+'/');const html=await page.text(),version=JSON.parse(readFileSync(new URL('../package.json',import.meta.url),'utf8')).version;assert(html.includes('DESKTOP · '+version));assert(html.includes('/style.css?v='+version));assert(html.includes('/app.js?v='+version));const importer=await fetch(url+'/import-csv.mjs');assert.equal(importer.status,200);assert.match(await importer.text(),/parsePairs/);const helper=await fetch(url+'/study-options.mjs');assert.equal(helper.status,200);assert.match(await helper.text(),/sessionDeck/);
 const list=await (await fetch(url+'/api/automatic-backups')).json();assert.equal(list.files[0],'backup-2026-12-24.zip');assert.equal((await fetch(url+'/api/automatic-backup?name='+list.files[0])).status,200);
 const response=await fetch(url+'/api/undo-review',{method:'POST',headers:{'Content-Type':'application/json','X-Flashcard-Local':'1'},body:JSON.stringify({id,cardId,previous:null,revision:lib.version()})});assert.equal(response.status,200);assert.deepEqual(lib.snapshot().decks[0].states,{});
});
test('actual combined tag queue uses N inverse/normal and 2N both, retains each side language',async t=>{
 const {queueFor,orderCards}=await import('../study-options.mjs');const {lib}=fixture(t);
 lib.saveDeck(deck('Kanji'),lib.version());lib.saveDeck(deck('Hiragana','ねこ'),lib.version());
 const ds=lib.snapshot().decks;
 for(const direction of ['normal','inverse','both']){
  const presentations=queueFor(orderCards(ds.flatMap(original=>{const d=sessionDeck(original,{direction,speak_enabled:true,type_enabled:true,shuffle_enabled:false});return d.cards.map(card=>({deck:d,card}))})));
  assert.equal(presentations.length,direction==='both'?4:2);
  assert.equal(presentations.filter(x=>x.reversed).length,direction==='normal'?0:2);
  assert.equal(new Set(presentations.map(x=>x.deck.deck_id)).size,2);
  for(const x of presentations){assert.equal(x.deck.speak_enabled,true);assert.equal(x.deck.type_enabled,true);assert.equal(x.reversed?x.deck.front_lang:x.deck.back_lang,x.reversed?'ja-JP':'en-GB')}
 }
});
