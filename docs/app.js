"use strict";
const $=id=>document.getElementById(id);
const demoDecks={
  es:{name:"Spanish",cards:[["gato","Cat"],["hola","Hello"],["agua","Water"]]},
  ja:{name:"Japanese",cards:[["ねこ","Cat","neko"],["こんにちは","Hello","konnichiwa"],["みず","Water","mizu"]]},
  ta:{name:"Tamil",cards:[["பூனை","Cat"],["வணக்கம்","Hello"],["தண்ணீர்","Water"]]},
  te:{name:"Telugu",cards:[["పిల్లి","Cat"],["నమస్కారం","Hello"],["నీరు","Water"]]},
  fr:{name:"French",cards:[["chat","Cat"],["bonjour","Hello"],["eau","Water"]]},
  de:{name:"German",cards:[["Katze","Cat"],["Hallo","Hello"],["Wasser","Water"]]},
  ko:{name:"Korean",cards:[["고양이","Cat"],["안녕하세요","Hello"],["물","Water"]]}
};
let index=0,revealed=false,finished=false;
let highlightTimeout;
function render(){
  const lang=$("demoLanguage").value, deck=demoDecks[lang], cards=deck.cards, w=cards[index];
  $("counter").textContent=(finished?cards.length:index+1)+" / "+cards.length;
  $("progressFill").style.width=((finished?cards.length:index)/cards.length*100)+"%";
  $("demoProgress").setAttribute("aria-valuenow",String(finished?cards.length:index));
  $("flip").classList.toggle("revealed",revealed||finished);
  $("cardLabel").textContent=finished?"DEMO COMPLETE":revealed?"ENGLISH":deck.name.toUpperCase();
  $("word").textContent=finished?"Nice work!":revealed?w[1]:w[0];
  $("word").lang=finished||revealed?"en":lang;
  $("reading").textContent=finished?cards.length+" sample cards reviewed":revealed?w[0]+(w[2]?" · "+w[2]:""):"Tap to reveal";
  $("flip").setAttribute("aria-label",finished?"Restart demo":revealed?"Show "+deck.name+" again":"Reveal English meaning");
  $("reveal").textContent=finished?"Try again":revealed?"Show question":"Reveal answer";
  $("grades").hidden=finished||!revealed;
  $("demoStatus").textContent=finished?"Ready to make your own decks?":revealed?"How well did you remember?":"Think of the meaning, then reveal.";
}
function resetDemo(){index=0;finished=false;revealed=false;render()}
function flip(){if(finished){resetDemo();return}revealed=!revealed;render()}
$("tryFlashcard").addEventListener("click",()=>{
  const demoWindow=document.querySelector("#demo .demo-window");
  demoWindow.classList.remove("highlight");
  window.requestAnimationFrame(()=>demoWindow.classList.add("highlight"));
  window.clearTimeout(highlightTimeout);
  highlightTimeout=window.setTimeout(()=>demoWindow.classList.remove("highlight"),1800);
});
$("demoLanguage").addEventListener("change",resetDemo);
$("flip").addEventListener("click",flip);$("reveal").addEventListener("click",flip);
document.querySelectorAll("[data-grade]").forEach(b=>b.addEventListener("click",()=>{if(!revealed||finished)return;if(index===demoDecks[$("demoLanguage").value].cards.length-1)finished=true;else index++;revealed=false;render()}));
render();
const aliases={bn:"Bengali",my:"Myanmar",nb:"Norwegian",zh:"Mandarin Cantonese Simplified Traditional",fa:"Farsi",fil:"Tagalog"};
const languageCatalog=window.FLASHCARD_LANGUAGES||[];
const normalized=s=>String(s||"").normalize("NFKC").toLocaleLowerCase("en").trim();
function renderLanguages(){
  const query=normalized($("languageSearch").value);
  const android=$("languageFilter").value==="android";
  const pool=languageCatalog.filter(l=>!android||l.androidLocales?.length);
  const shown=pool.filter(l=>{
    const locales=android?l.androidLocales:l.locales;
    const haystack=normalized([l.name,l.native,l.code,aliases[l.code],...locales.flatMap(t=>[t.tag,t.label])].join(" "));
    return query.split(/\s+/).every(part=>haystack.includes(part));
  });
  $("clearSearch").hidden=!query;
  $("languageCount").textContent=shown.length+" of "+pool.length+" languages · "+shown.reduce((sum,l)=>sum+(android?l.androidLocales:l.locales).length,0)+" locale options";
  const results=$("languageResults");
  const fragment=document.createDocumentFragment();
  for(const l of shown){
    const loc=android?l.androidLocales:l.locales;
    const detail=document.createElement("details");detail.className="language-item";
    const summary=document.createElement("summary");
    const line=document.createElement("span");line.className="language-name";
    const name=document.createElement("strong");name.textContent=l.name;
    const native=document.createElement("span");native.className="native-name";native.lang=l.code;native.textContent=l.native&&l.native!==l.name?l.native:"";
    line.append(name,native);
    const meta=document.createElement("span");meta.className="locale-count";meta.textContent=loc.length+" "+(loc.length===1?"option":"options");
    summary.append(line,meta);
    detail.append(summary);
    const variants=document.createElement("ul");variants.className="locale-list";
    for(const v of loc){const item=document.createElement("li");const text=document.createElement("span");text.textContent=v.label;const code=document.createElement("code");code.textContent=v.tag;item.append(text,code);variants.append(item)}
    detail.append(variants);fragment.append(detail);
  }
  if(!shown.length){const empty=document.createElement("p");empty.className="language-empty";empty.textContent="No matching languages. Try another name, region or language code.";fragment.append(empty)}
  results.replaceChildren(fragment);
  results.scrollTop=0;
}
$("languageSearch").addEventListener("input",renderLanguages);
$("languageFilter").addEventListener("change",renderLanguages);
$("clearSearch").addEventListener("click",()=>{$("languageSearch").value="";renderLanguages();$("languageSearch").focus()});
renderLanguages();
const scripts={neko:["ねこ","ネコ","猫"],nihon:["にほん","ニホン","日本"],sakura:["さくら","サクラ","桜"]};
let script=0;
const scriptNames=["Hiragana","Katakana","Kanji"];
const scriptButtons=[...document.querySelectorAll("[data-script]")];
function showScript(){
  $("scriptOutput").textContent=scripts[$("romaji").value][script];
  $("scriptName").textContent=scriptNames[script];
  scriptButtons.forEach((b,i)=>b.setAttribute("aria-pressed",String(i===script)));
}
scriptButtons.forEach((b,i)=>b.addEventListener("click",()=>{script=i;showScript()}));
$("romaji").addEventListener("change",showScript);showScript();
const config=window.FLASHCARD_RELEASE||{};
const repo=(config.repository||"").trim().replace(/\/$/,"");
if(/^https:\/\/github\.com\/[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/.test(repo)&&config.tag){
  const base=repo+"/releases/download/"+encodeURIComponent(config.tag)+"/";
  const paths={source:repo,releases:repo+"/releases/tag/"+encodeURIComponent(config.tag)};
  for(const key of ["android","desktop","checksums"]){
    const value=config[key];
    if(typeof value!=="string")continue;
    if(/^[A-Za-z0-9_.-]+$/.test(value))paths[key]=base+encodeURIComponent(value);
    else if(value.startsWith(base)&&/^[A-Za-z0-9_.-]+$/.test(value.slice(base.length)))paths[key]=value;
  }
  document.querySelectorAll("[data-release]").forEach(a=>{const url=paths[a.dataset.release];if(url){a.href=url;a.removeAttribute("aria-disabled");a.target="_blank";a.rel="noopener noreferrer"}});
  $("releaseNotice").querySelector("span:last-child").textContent="Release candidate · Downloads hosted on GitHub.";
}else{
  document.querySelectorAll("[data-release]").forEach(a=>{a.title="Awaiting official GitHub release";a.setAttribute("aria-disabled","true")});
}
