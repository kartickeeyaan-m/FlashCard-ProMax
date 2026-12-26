export function sessionDeck(deck, options={}) {
 const d={...deck};
 for(const k of ['listen_enabled','speak_enabled','type_enabled','shuffle_enabled']) if(options[k]!==undefined&&options[k]!==null)d[k]=options[k];
 if(options.direction&&options.direction!=='default'){d.inverse_enabled=options.direction==='inverse';d.reverse_enabled=options.direction==='both'}
 if(options.listen_enabled===true||options.speak_enabled===true)d.speech_both_sides=true;
 return d;
}
export function plainPair(card) {
 for(const side of [card.front,card.back])if(!side?.text?.trim()||side.image_ref||side.audio_ref||side.image_upload||side.audio_upload)return null;
 return JSON.stringify([card.front.text.trim(),card.back.text.trim()]);
}
export function distinctTags(text){return [...new Set(String(text).split(',').map(t=>t.trim().replace(/^#/,'').toLowerCase()).filter(Boolean))]}
function shuffled(cards){const out=[...cards];for(let i=out.length-1;i>0;i--){const j=Math.floor(Math.random()*(i+1));[out[i],out[j]]=[out[j],out[i]]}return out}
export function orderCards(cards,force=false){if(force)return shuffled(cards);const groups=new Map();for(const x of cards){if(!groups.has(x.deck.deck_id))groups.set(x.deck.deck_id,[]);groups.get(x.deck.deck_id).push(x)}const queues=new Map([...groups].map(([id,items])=>[id,items[0].deck.shuffle_enabled?shuffled(items):items]));return cards.map(x=>queues.get(x.deck.deck_id).shift())}
export function queueFor(cards,dailyGoal=10){const gap=Math.min(5,Math.max(1,dailyGoal)),q=[];for(let i=0;i<cards.length;i++){const x=cards[i];q.push({...x,reversed:!!x.deck.inverse_enabled,pair:false});const owed=cards[i-gap];if(owed?.deck.reverse_enabled&&!owed.deck.inverse_enabled)q.push({...owed,reversed:true,pair:true})}for(let i=Math.max(0,cards.length-gap);i<cards.length;i++){const x=cards[i];if(x.deck.reverse_enabled&&!x.deck.inverse_enabled)q.push({...x,reversed:true,pair:true})}return q}
