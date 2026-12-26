import kuromoji from 'kuromoji';
import {toHiragana,toKatakana} from 'wanakana';
import {fileURLToPath} from 'node:url';
import {readFileSync} from 'node:fs';
import {gunzipSync} from 'node:zlib';
let tokenizerPromise;
export const tokenizer=()=>tokenizerPromise??=new Promise((resolve,reject)=>kuromoji.builder({dicPath:fileURLToPath(new URL('./node_modules/kuromoji/dict/',import.meta.url))}).build((err,t)=>err?reject(err):resolve(t)));
const clean=s=>String(s??'').normalize('NFKC').replace(/[\s\p{P}\p{S}]+/gu,'');
const strip=s=>String(s??'').replace(/\([^()]*\)|（[^（）]*）/g,'').trim();
const kana=s=>toHiragana(s,{passRomaji:true,convertLongVowelMark:false});
export async function reading(text){
 const input=strip(text).normalize('NFKC');if(!input)return null;
 const ts=(await tokenizer()).tokenize(input), out=[];
 for(const t of ts){const raw=t.surface_form;
  if(!clean(raw))continue;
  const part=t.reading&&t.reading!=='*'?t.reading:raw;
  if(/[\p{Script=Han}]/u.test(part))return null;
  out.push(kana(part));
 }
 return clean(out.join(''))||null;
}
export async function compareJapanese(given,expected){
 const a=clean(strip(given)),b=clean(strip(expected));
 if(!a||!b)return {correct:false,available:true};
 if(a===b)return {correct:true,available:true,kind:'exact'};
 const [ar,br]=await Promise.all([readings(given),readings(expected)]);
 const matched=ar.find(r=>br.includes(r));
 return {correct:!!matched,available:!!ar.length&&!!br.length,kind:'reading',givenReading:matched||ar[0],expectedReading:matched||br[0]};
}
let reverse, forward;
function dictionary(){
 if(!reverse){reverse=new Map();forward=new Map();for(const line of gunzipSync(readFileSync(new URL('./dictionary/kanji-candidates.tsv.gz',import.meta.url))).toString('utf8').split('\n')){const [r,...words]=line.split('\t');if(r&&words.length){reverse.set(r,words);for(const word of words){if(!forward.has(word))forward.set(word,new Set());forward.get(word).add(r)}}}}
}
export async function readings(text){
 const raw=strip(text).normalize('NFKC'), normalized=clean(raw);
 if(!normalized)return [];
 if(/^[\p{Script=Hiragana}\p{Script=Katakana}ー]+$/u.test(normalized))return [kana(normalized)];
 dictionary();
 const primary=await reading(raw);
 // Alternate dictionary readings only for the exact lexeme, not a guessed homophone.
 const alternatives=/\p{Script=Han}/u.test(normalized)?[...(forward.get(normalized)||[])]:[];
 return [...new Set([primary,...alternatives].filter(Boolean))];
}
export function candidates(input){
 const query=clean(toHiragana(input));if(!query||!/^\p{Script=Hiragana}+(?:ー\p{Script=Hiragana}*)*$/u.test(query))return [];
 dictionary();
 return (reverse.get(query)||[]).slice(0,12);
}
export {toHiragana,toKatakana};
