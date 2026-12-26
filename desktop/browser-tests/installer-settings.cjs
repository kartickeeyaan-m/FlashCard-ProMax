const {chromium}=require(process.env.PLAYWRIGHT_MODULE||'playwright');
const assert=require('node:assert/strict');
(async()=>{const b=await chromium.launch({headless:true,executablePath:process.env.CHROME_PATH,args:['--no-sandbox']});try{
 const p=await b.newPage();p.on('dialog',d=>d.accept());await p.goto('http://127.0.0.1:19781');
 await p.getByRole('button',{name:'Settings'}).click();
 await p.getByRole('button',{name:'Enable LAN sync',exact:true}).click();
 await p.getByRole('button',{name:'Disable LAN sync',exact:true}).waitFor();
 assert(await p.getByText('Private device key — do not share').isVisible());
 await p.getByRole('button',{name:'Disable LAN sync',exact:true}).click();
 await p.getByRole('button',{name:'Enable LAN sync',exact:true}).waitFor();
 await p.getByRole('button',{name:'Stop desktop service'}).click();
 await p.getByRole('heading',{name:'FlashCard ProMax stopped'}).waitFor();
 console.log('PASS: browser Settings LAN toggle and graceful local service stop');
 }finally{await b.close()}})().catch(e=>{console.error(e);process.exit(1)});
