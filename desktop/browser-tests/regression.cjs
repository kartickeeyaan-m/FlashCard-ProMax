const {chromium}=require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const assert=require('node:assert/strict');
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROME_PATH,headless:true,args:['--no-sandbox']});
 const page=await browser.newPage({viewport:{width:1360,height:900}});
 page.on('pageerror',e=>console.error('PAGE ERROR',e));
 await page.addInitScript(()=>{window.chimeCount=0;const start=AudioBufferSourceNode.prototype.start;AudioBufferSourceNode.prototype.start=function(...args){window.chimeCount++;return start.apply(this,args)};const play=HTMLMediaElement.prototype.play;HTMLMediaElement.prototype.play=function(){if(this.src.endsWith('/speak_correct.wav')){window.chimeCount++;return Promise.resolve()}return play.call(this)};window.SpeechRecognition=class{start(){setTimeout(()=>this.onresult({results:[[{transcript:window.mockSpeech||'日本'}]]}),50)}}});
 await page.goto('http://127.0.0.1:19781');await page.getByRole('button',{name:'New deck',exact:false}).first().click();
 await page.locator('#title').fill('Japanese regression');
 await page.locator('#coverEditor input[type=file]').setInputFiles({name:'poster.png',mimeType:'image/png',buffer:Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jPPkAAAAASUVORK5CYII=','base64')});await page.locator('#coverEditor img').waitFor();
 await page.locator('#front_lang').selectOption('ja-JP');await page.locator('#back_lang').selectOption('en-GB');
 await page.locator('#direction').selectOption('inverse');await page.locator('#shuffle_enabled').check();await page.locator('#paste').fill('日本\tJapan\nにほん\tNihon\nコーヒー\tCoffee');await page.locator('#appendPaste').click();
 await page.getByRole('button',{name:'Save deck'}).click();await page.locator('.cover-large img').waitFor();await page.getByRole('button',{name:'Edit deck'}).click();await page.locator('#coverEditor img').waitFor();assert(await page.locator('#shuffle_enabled').isChecked());await page.locator('#shuffle_enabled').uncheck();await page.getByRole('button',{name:'Save deck'}).click();
 await page.getByRole('button',{name:'Study all',exact:true}).click();
 await page.getByRole('button',{name:'Start study',exact:true}).click();
 await page.getByText('Expected writing: Kanji / mixed Japanese').waitFor();await page.locator('.review-answer input').fill('nihon');await page.locator('.candidate-list').getByRole('button',{name:'日本',exact:true}).waitFor();await page.getByRole('button',{name:'Check',exact:true}).click();await page.getByText('✓ Correct answer').waitFor();
 await page.getByRole('button',{name:'Speak this word'}).click();await page.getByText('✓ Speech matched').waitFor();
 // Study layout must remain usable with revealed Japanese cards across viewport sizes.
 for(const [width,height] of [[1888,872],[1366,768],[1024,600],[390,844],[320,568]]){
   await page.setViewportSize({width,height});
   const layout=await page.evaluate(()=>{
     const rect=s=>document.querySelector(s).getBoundingClientRect();
     const title=rect('header'), review=rect('.review'), card=rect('.study-card');
     const grades=[...document.querySelectorAll('.review-grades .grade')].map(e=>e.getBoundingClientRect());
     return {overflow:document.documentElement.scrollWidth>innerWidth+1,titleLeft:title.left,reviewLeft:review.left,cardWidth:card.width,reviewWidth:review.width,grades:grades.map(r=>({left:r.left,right:r.right,top:r.top,bottom:r.bottom,height:r.height})),columnCount:getComputedStyle(document.querySelector('.review-grades')).gridTemplateColumns.split(' ').length};
   });
   assert(!layout.overflow,'No horizontal page overflow at '+width);
   assert(Math.abs(layout.titleLeft-layout.reviewLeft)<2,'Heading and card alignment at '+width);
   assert(Math.abs(layout.cardWidth-layout.reviewWidth)<2,'Card fits study width');
   assert(layout.grades.every(r=>r.left>=0&&r.right<=width+1&&r.height>=44),'Readable grades stay inside viewport width');
   assert.equal(layout.columnCount,width<=480?2:4);
 }
 await page.setViewportSize({width:1360,height:900});
 await page.getByRole('button',{name:'Easy',exact:false}).click();
 await page.getByText('Expected writing: Hiragana').waitFor();await page.evaluate(()=>window.mockSpeech='日本');await page.getByRole('button',{name:'Speak answer'}).click();await page.getByText('✓ Speech matched').waitFor();assert((await page.locator('.study-card .word').textContent())==='にほん');
 await page.locator('.review-answer input').fill('inu');await page.getByRole('button',{name:'Check',exact:true}).click();await page.getByText('✕ Not matched').waitFor();assert(await page.locator('.verdict.wrong').isVisible());await page.getByRole('button',{name:'Hard',exact:false}).click();
 await page.getByText('Expected writing: Katakana').waitFor();await page.locator('.review-answer input').fill('ko-hi-');await page.getByRole('button',{name:'Check',exact:true}).click();await page.getByText('✓ Correct answer').waitFor();await page.getByRole('button',{name:'Good',exact:false}).click();await page.getByText('Session complete').waitFor();await page.waitForFunction(()=>window.chimeCount>=4);assert.equal(await page.evaluate(()=>window.chimeCount),4);
 await page.getByRole('button',{name:'Back to decks'}).click();await page.reload();await page.getByText('Japanese regression').waitFor();console.log('PASS: actual Chromium UI, saved shuffle toggle, script hints, kanji/kana and inverse study, Japanese speech mock on hidden and revealed side, feedback, persistence');await browser.close();
})().catch(e=>{console.error(e);process.exit(1)});
