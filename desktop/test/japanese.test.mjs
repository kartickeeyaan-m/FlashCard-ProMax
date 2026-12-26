import test from 'node:test';
import assert from 'node:assert/strict';
import {compareJapanese,candidates,toHiragana,toKatakana} from '../japanese.mjs';
import {Library} from '../library.mjs';
import {makeServers} from '../server.mjs';
import {mkdtempSync,rmSync,readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
test('romaji converts to kana, including small kana and long vowels',()=>{
 assert.equal(toHiragana('gakkou'),'がっこう'); assert.equal(toHiragana('konnichiwa'),'こんにちわ');
 assert.equal(toKatakana('ko-hi-'),'コーヒー');assert.equal(toHiragana('shashin'),'しゃしん');
});
test('offline dictionary reading matches kana, kanji, sentences and homophones',async()=>{
 for(const [a,b] of [['猫','ねこ'],['学校','がっこう'],['ネコ','ねこ'],['私は学生です','わたしはがくせいです'],['橋','箸'],['ｶﾀｶﾅ','かたかな']])assert.equal((await compareJapanese(a,b)).correct,true,a+' '+b);
 for(const [a,b] of [['犬','ねこ'],['がこう','がっこう'],['おばさん','おばあさん'],['','あ'],['あ','い']])assert.equal((await compareJapanese(a,b)).correct,false,a+' '+b);
});
test('dictionary candidates come from input, not the expected card',()=>{assert.ok(candidates('neko').includes('猫'));assert.ok(candidates('hashi').includes('橋'));assert.ok(candidates('hashi').includes('箸'));assert.deepEqual(candidates('!!!'),[])});
test('Japanese HTTP APIs and bundled logo',async t=>{
 const dir=mkdtempSync(join(tmpdir(),'fc-jp-')),l=new Library(join(dir,'db.sqlite')); const port=19883,{web}=makeServers(l,{webPort:port});
 await new Promise((r,j)=>web.listen(port,'127.0.0.1',r).on('error',j));
 t.after(()=>{web.close();l.close();rmSync(dir,{recursive:true,force:true})});
 const url='http://127.0.0.1:'+port;async function post(path,data){const r=await fetch(url+path,{method:'POST',headers:{'X-Flashcard-Local':'1','Content-Type':'application/json'},body:JSON.stringify({revision:l.version(),...data})});assert.equal(r.status,200);return r.json()}
 assert.equal((await post('/api/japanese-match',{given:'猫',expected:'ねこ'})).correct,true);
 assert.ok((await post('/api/japanese-candidates',{input:'neko'})).candidates.includes('猫'));
 const logo=await fetch(url+'/logo.webp');assert.equal(logo.status,200);assert.equal(logo.headers.get('content-type'),'image/webp');assert.deepEqual(Buffer.from(await logo.arrayBuffer()),readFileSync(new URL('../public/logo.webp',import.meta.url)));
});

test('Japanese alternate word readings, scripts, long vowels and wrong reading regression',async()=>{
 for(const [a,b] of [['日本','にほん'],['にほん','日本'],['日本','にっぽん'],['コーヒー','こーひー']]) {
  const verdict=await compareJapanese(a,b);assert.ok(verdict.correct,a+' '+b);
 }
 assert.equal((await compareJapanese('日本','にほん')).givenReading,'にほん');
 assert.equal((await compareJapanese('日本','にんほん')).correct,false);
 assert.equal((await compareJapanese('猫','いぬ')).correct,false);
});
