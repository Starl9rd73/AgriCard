// Maintenance for this machine's existing DEMO records only. Does not unblock/reissue cards.
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {execFileSync,spawn} from 'node:child_process';
import {createDecipheriv,createHash} from 'node:crypto';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const cfg=JSON.parse(fs.readFileSync(path.join(root,'data/config.json'),'utf8'));
const manifest=JSON.parse(fs.readFileSync(path.join(root,'demo/employees.json'),'utf8'));
const tools=fs.existsSync(path.join(root,'tools/SmartCard/tools'))?path.join(root,'tools/SmartCard'):cfg.smartcardHome;
const env={...process.env,PGPASSWORD:cfg.dbPassword};
function sql(query){return execFileSync(path.join(root,'tools/pgsql/bin/psql.exe'),['-X','-h','127.0.0.1','-p','55432','-U','agricard','-d','agricard','-At','-v','ON_ERROR_STOP=1'],{input:query,encoding:'utf8',env}).trim();}
function decrypt(cipher){
 const [iv,data]=cipher.split('.').map(x=>Buffer.from(x,'base64'));
 const d=createDecipheriv('aes-256-gcm',Buffer.from(cfg.masterKey,'hex'),iv);d.setAuthTag(data.subarray(-16));
 return Buffer.concat([d.update(data.subarray(0,-16)),d.final()]).toString('utf8');
}
function photo(aid,pin,bytes){return new Promise((resolve,reject)=>{
 const sim=path.join(tools,'tools/oracle-javacard-26.0');
 const child=spawn(path.join(tools,'tools/jdk-25.0.5+8/bin/java.exe'),['--module-path',path.join(sim,'client/AMService')+';'+path.join(sim,'client/COMService'),'--add-modules','ALL-MODULE-PATH','-cp',path.join(root,'bridge/build'),'CardWorker',tools,root],{windowsHide:true});
 let out='';child.stdout.on('data',b=>out+=b);child.stderr.resume();
 const timer=setTimeout(()=>{child.kill();reject(Error('Card timeout'));},45000);
 child.on('error',e=>{clearTimeout(timer);reject(e)});
 child.on('close',()=>{clearTimeout(timer);const result=out.split(/\r?\n/).findLast(x=>x.startsWith('OK|')||x.startsWith('SW|')||x.startsWith('ERROR|'));if(result!=='OK|'+bytes.toString('hex'))reject(Error('Photo APDU readback failed for '+aid));else resolve();});
 child.stdin.end('PHOTO;'+aid+';'+Buffer.from(pin,'ascii').toString('hex')+';;'+bytes.toString('hex')+'\n');
});}
const report=[];
const fixtureUsers=['nv01','qa_76768038','qa_76888403','ui_77160653','qa_77834892','ui_77843807','qa_77927263','ui_77937890'];
for(const p of manifest){
 const id=p.runtimeUserId;
 const row=JSON.parse(sql(`SELECT row_to_json(u) FROM (SELECT id,username FROM app_users WHERE id=${Number(id)} AND role='NV') u;`)||'null');
 if(!row || row.username!==fixtureUsers[id-2])continue;
 const bytes=fs.readFileSync(path.join(root,p.photo));if(bytes.length>12288)throw Error('Photo too large');
 const url='data:image/jpeg;base64,'+bytes.toString('base64');
 const cards=JSON.parse(sql(`SELECT coalesce(json_agg(c),'[]') FROM (SELECT id,aid,status,pin_cipher,request_id FROM cards WHERE user_id=${Number(id)} ORDER BY id) c;`));
 for(const c of cards){
  if(!['ACTIVE','LOCKED'].includes(c.status)){report.push({username:row.username,cardId:c.id,status:'SKIPPED',reason:'Card is '+c.status+'; no unlock or write was attempted'});continue;}
  await photo(c.aid,decrypt(c.pin_cipher),bytes);
  sql(`BEGIN; UPDATE cards SET photo='${url}' WHERE id=${Number(c.id)}; UPDATE card_requests SET photo='${url}',updated_at=now() WHERE id=${Number(c.request_id)}; COMMIT;`);
  report.push({username:row.username,cardId:c.id,status:'PASS',bytes:bytes.length,sha256:createHash('sha256').update(bytes).digest('hex')});
  console.log('PASS actual card JPEG: '+row.username);
 }
}
fs.writeFileSync(path.join(root,'test-results/existing-card-photos.json'),JSON.stringify(report,null,2));
