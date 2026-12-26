import test from 'node:test';
import assert from 'node:assert/strict';
import {parsePairs} from '../public/import-csv.mjs';
const url='https://example.org/test.png';
test('legacy no-header two columns',()=>assert.deepEqual(parsePairs('ねこ,Cat\nいぬ,Dog',','),[{front:{text:'ねこ'},back:{text:'Cat'}},{front:{text:'いぬ'},back:{text:'Dog'}}]));
test('back image with quotes and blanks',()=>{const cards=parsePairs('front,back,image\r\nねこ,"Cat, domestic",'+url+'\r\nいぬ,Dog,',',');assert.equal(cards.length,2);assert.equal(cards[0].back.text,'Cat, domestic');assert.deepEqual(cards[0].back.image_upload,{url});assert.equal(cards[1].back.image_upload,undefined)});
test('images on two sides and image-only side',()=>{const [card]=parsePairs('front,back,front_image,back_image\n,Cat,'+url+','+url,',');assert.equal(card.front.image_upload.url,url);assert.equal(card.back.image_upload.url,url)});
test('invalid URL, wrong column width, missing side rejected',()=>{for(const data of ['front,back,image\na,b,http://example.org/a.png','front,back,image\na,b','front,back,image\n,b,','front,back,front_image,back_image\na,b,https://u:p@example.org/a.png,'])assert.throws(()=>parsePairs(data,','))});
test('TSV and BOM after file preprocessing',()=>{assert.equal(parsePairs('front\tback\timage\n日本\tJapan\t'+url,'\t')[0].back.image_upload.url,url)});
import {Library} from '../library.mjs';
import {mkdtempSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
test('parsed media refs save, survive restart and native backup',()=>{
 const dir=mkdtempSync(join(tmpdir(),'fc-image-csv-'));let a,b;
 try {
 a=new Library(join(dir,'a.sqlite'));b=new Library(join(dir,'b.sqlite'));
 const cards=parsePairs('front,back,front_image,back_image\nねこ,Cat,'+url+','+url+'\nいぬ,Dog,,',',');
 a.saveDeck({title:'Japanese images',cards,front_lang:'ja-JP',back_lang:'en-GB',direction:'inverse'},a.version());
 const d=a.snapshot().decks[0];assert.equal(d.cards[0].front.image_ref.url,url);assert.equal(d.cards[0].back.image_ref.url,url);
 a.close();a=new Library(join(dir,'a.sqlite'));assert.deepEqual(a.snapshot().decks[0],d);
 b.importBackup(a.backup(),b.version());assert.deepEqual(b.snapshot().decks[0],d);
 } finally {a?.close();b?.close();rmSync(dir,{recursive:true,force:true})}
});
