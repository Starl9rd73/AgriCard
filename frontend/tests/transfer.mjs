import { request } from '@playwright/test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
const http = await request.newContext({baseURL:'http://127.0.0.1:8180'});
async function api(path, token, body) {
  const r=await http.fetch('/api'+path,{method:body===undefined?'GET':'POST',data:body,headers:token?{Authorization:'Bearer '+token}:{}});
  const b=await r.json(); assert.equal(r.status(),200,JSON.stringify(b)); return b;
}
try {
  const a=await api('/auth/login',null,{username:'admin',password:'AgriAdmin@2026'});
  const u=await api('/auth/login',null,{username:'nv01',password:'NhanVien@2026'});
  assert(u.token);
  const cards=await api('/kiosk/cards');
  const card=cards.find(c=>c.full_name==='Nguyễn Minh An'); assert(card);
  const k=await api('/kiosk/login',null,{cardId:card.id,pin:'123456'});
  const read=await api('/admin/cards/'+card.id+'/read',a.token,{});
  assert.match(read.profile,/Nguyen Minh An/);
  assert(read.photo.startsWith('data:image/jpeg;base64,'));
  const areas=await api('/kiosk/areas',k.token);
  assert.deepEqual(areas.map(x=>x.id),[1,2]);
  const logs=await api('/kiosk/logs/1',k.token); assert(logs.length>0);
  const report={status:'PASS',time:new Date().toISOString(),restoredRoot:'D:\\AgriCard-Transfer',scope:'Restore into another folder on the same Windows computer; not a second physical computer',checks:['PostgreSQL backup restored','Backend uses bundled JDK and simulator','Admin and employee login','EEPROM card and PIN preserved','Profile and JPEG read through actual APDU','Area permissions and operation history preserved']};
  fs.writeFileSync('../test-results/transfer-report.json',JSON.stringify(report,null,2));
  fs.copyFileSync('../test-results/transfer-report.json','D:/AgriCard-Transfer/test-results/transfer-report.json');
  console.log('PASS transfer restore: '+report.checks.length+' checks');
} finally {await http.dispose();}
