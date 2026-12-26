// CSV/TSV front/back and optional HTTPS image references. No network fetch at import.
export function parsePairs(text,separator) {
 let rows=[],row=[],cell='',quoted=false;
 const field=()=>{row.push(cell.trim());cell=''};
 const line=()=>{field();if(row.some(Boolean))rows.push(row);row=[]};
 for(let i=0;i<text.length;i++){const c=text[i];if(c==='"'){if(quoted&&text[i+1]==='"'){cell+='"';i++}else if(!quoted&&cell)cell+=c;else quoted=!quoted}
 else if(!quoted&&c===separator)field();
 else if(!quoted&&(c==='\n'||c==='\r')){if(c==='\r'&&text[i+1]==='\n')i++;line()}
 else cell+=c}
 if(quoted)throw Error('Unclosed CSV quote');line();
 const header=rows[0]?.map(s=>s.toLowerCase())||[];
 const declared=header[0]==='front'&&header[1]==='back';
 let width=2;
 if(declared){const h=header.join(',');if(!['front,back','front,back,image','front,back,front_image,back_image'].includes(h))throw Error('Use front,back[,image] or front,back,front_image,back_image.');width=header.length;rows.shift()}
 if(!rows.length)throw Error('No cards found.');
 function image(value,n){if(!value)return undefined;let u;try{u=new URL(value)}catch{throw Error('Row '+n+': use a direct HTTPS image URL.')}
 if(u.protocol!=='https:'||u.username||u.password||/\s/.test(value)||/(^|\.)loopky\.app$/i.test(u.hostname))throw Error('Row '+n+': use a direct HTTPS image URL.');return {url:u.href}}
 return rows.map((r,i)=>{const n=i+(declared?2:1);if(r.length!==width)throw Error('Row '+n+': wrong column count. '+(declared?'Check the CSV header.':'For images, use a front,back,image header.'));
 const front={text:r[0]},back={text:r[1]};if(width===4)front.image_upload=image(r[2],n);if(width>=3)back.image_upload=image(r.at(-1),n);
 if(!front.text&&!front.image_upload||!back.text&&!back.image_upload)throw Error('Row '+n+': both sides need text or an image.');
 return {front,back}})
}
export function imagePairKey(c){return JSON.stringify([c.front.text,c.back.text,c.front.image_upload?.url,c.back.image_upload?.url])}
