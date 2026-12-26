import {tokenizer} from './japanese.mjs';
import {toHiragana} from 'wanakana';
import {writeFileSync} from 'node:fs';
import {gzipSync} from 'node:zlib';
const token=await tokenizer(),d=token.token_info_dictionary, index=new Map();
for(const list of Object.values(d.target_map))for(const id of list){
 const f=d.getFeatures(id).split(','),surface=f[0],reading=f[8];
 if(!surface||!reading||reading==='*'||!/[\p{Script=Han}]/u.test(surface)||/[\s\t\n]/.test(surface))continue;
 const r=toHiragana(reading,{passRomaji:true});if(!/^[\u3041-\u3096ー]+$/.test(r))continue;
 const cost=d.dictionary.getShort(id+4);let m=index.get(r);if(!m){m=new Map();index.set(r,m)}m.set(surface,Math.min(m.get(surface)??Infinity,cost));
}
const rows=[...index].sort(([a],[b])=>a.localeCompare(b,'ja')).map(([r,m])=>r+'\t'+[...m].sort((a,b)=>a[1]-b[1]||a[0].localeCompare(b[0],'ja')).slice(0,20).map(x=>x[0]).join('\t'));
writeFileSync(new URL('./dictionary/kanji-candidates.tsv.gz',import.meta.url),gzipSync(rows.join('\n')));console.log(rows.length,'readings indexed');
