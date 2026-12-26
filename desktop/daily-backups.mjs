import {existsSync,mkdirSync,readdirSync,writeFileSync,renameSync,unlinkSync,readFileSync} from 'node:fs';
import {join} from 'node:path';
export function backupNames(dir){if(!dir||!existsSync(dir))return [];return readdirSync(dir).filter(x=>/^backup-\d{4}-\d{2}-\d{2}\.zip$/.test(x)).sort().reverse()}
export function dailyBackup(library,dir,date=new Date()){
 mkdirSync(dir,{recursive:true});
 const stamp=[date.getFullYear(),String(date.getMonth()+1).padStart(2,'0'),String(date.getDate()).padStart(2,'0')].join('-');
 const name='backup-'+stamp+'.zip',dest=join(dir,name),temp=dest+'.tmp';
 if(!existsSync(dest)){try{writeFileSync(temp,library.backup(),{mode:0o600});renameSync(temp,dest)}finally{if(existsSync(temp))unlinkSync(temp)}}
 for(const old of backupNames(dir).slice(7))unlinkSync(join(dir,old));
 return name;
}
export function readBackup(dir,name){if(!backupNames(dir).includes(name))throw Error('Backup not found');return readFileSync(join(dir,name))}
