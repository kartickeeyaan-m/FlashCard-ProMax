import {deflateRawSync,inflateRawSync} from 'node:zlib';
const TABLE=Array.from({length:256},(_,i)=>{for(let j=0;j<8;j++) i=(i&1)?0xedb88320^(i>>>1):i>>>1;return i>>>0});
const crc=b=>{let c=0xffffffff;for(const n of b)c=TABLE[(c^n)&255]^(c>>>8);return (c^0xffffffff)>>>0};
export const MAX_BYTES=256*1024*1024;
export function encodeZip(entries){
 let locals=[],central=[],offset=0;
 if(entries.size>=65535)throw Error('ZIP requires ZIP64; split your backup.');
 for(const [name,raw] of entries){const n=Buffer.from(name),b=Buffer.from(raw),d=deflateRawSync(b),c=crc(b);
 const h=Buffer.alloc(30);h.writeUInt32LE(0x04034b50);h.writeUInt16LE(20,4);h.writeUInt16LE(0x800,6);h.writeUInt16LE(8,8);h.writeUInt32LE(c,14);h.writeUInt32LE(d.length,18);h.writeUInt32LE(b.length,22);h.writeUInt16LE(n.length,26);
 const k=Buffer.alloc(46);k.writeUInt32LE(0x02014b50);k.writeUInt16LE(20,4);k.writeUInt16LE(20,6);k.writeUInt16LE(0x800,8);k.writeUInt16LE(8,10);k.writeUInt32LE(c,16);k.writeUInt32LE(d.length,20);k.writeUInt32LE(b.length,24);k.writeUInt16LE(n.length,28);k.writeUInt32LE(offset,42);
 locals.push(h,n,d);central.push(k,n);offset+=h.length+n.length+d.length;}
 const cd=Buffer.concat(central),e=Buffer.alloc(22);e.writeUInt32LE(0x06054b50);e.writeUInt16LE(entries.size,8);e.writeUInt16LE(entries.size,10);e.writeUInt32LE(cd.length,12);e.writeUInt32LE(offset,16);
 return Buffer.concat([...locals,cd,e]);
}
export function decodeZip(b){
 if(b.length>MAX_BYTES)throw Error('Backup exceeds 256 MiB transfer limit.');
 let end=-1;for(let i=b.length-22;i>=Math.max(0,b.length-65557);i--)if(b.readUInt32LE(i)===0x06054b50&&i+22+b.readUInt16LE(i+20)===b.length){end=i;break}
 if(end<0||b.readUInt16LE(end+4)||b.readUInt16LE(end+6))throw Error('Invalid or multi-disk ZIP.');
 let count=b.readUInt16LE(end+10),p=b.readUInt32LE(end+16),out=new Map(),total=0;
 if(p+b.readUInt32LE(end+12)!==end||count===65535)throw Error('Unsupported ZIP structure.');
 for(let i=0;i<count;i++){
 if(p+46>end||b.readUInt32LE(p)!==0x02014b50)throw Error('Invalid ZIP directory.');
 const flag=b.readUInt16LE(p+8),method=b.readUInt16LE(p+10),checksum=b.readUInt32LE(p+16),size=b.readUInt32LE(p+20),raw=b.readUInt32LE(p+24),nl=b.readUInt16LE(p+28),extra=b.readUInt16LE(p+30),comment=b.readUInt16LE(p+32),local=b.readUInt32LE(p+42);
 if(flag&1||![0,8].includes(method)||p+46+nl+extra+comment>end||local+30>p||b.readUInt32LE(local)!==0x04034b50)throw Error('Unsupported ZIP entry.');
 const name=b.subarray(p+46,p+46+nl).toString('utf8');p+=46+nl+extra+comment;
 const start=local+30+b.readUInt16LE(local+26)+b.readUInt16LE(local+28);
 if(start+size>end||out.has(name)||raw>MAX_BYTES-total)throw Error('Duplicate or oversized ZIP entry.');
 const compressed=b.subarray(start,start+size),data=method===0?Buffer.from(compressed):inflateRawSync(compressed,{maxOutputLength:Math.max(1,raw)});
 if(data.length!==raw||crc(data)!==checksum)throw Error('Corrupted ZIP record.');
 total+=raw;out.set(name,data);}
 if(p!==end)throw Error('Invalid ZIP directory length.');return out;
}
