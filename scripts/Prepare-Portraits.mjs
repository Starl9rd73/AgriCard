// Uses the same Canvas crop/size limits as the employee upload form. No Python/image packages required.
import {chromium} from '../frontend/node_modules/@playwright/test/index.mjs';
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const manifest=JSON.parse(fs.readFileSync(path.join(root,'demo/employees.json'),'utf8'));
const browser=await chromium.launch({channel:'msedge',headless:true});
try{
 const page=await browser.newPage();
 for(const p of manifest){
  const source='data:image/png;base64,'+fs.readFileSync(path.join(root,p.original)).toString('base64');
  const url=await page.evaluate(async(source)=>{
   const im=await createImageBitmap(await(await fetch(source)).blob());
   const c=document.createElement('canvas');c.width=160;c.height=200;const g=c.getContext('2d');
   const s=Math.max(160/im.width,200/im.height);g.drawImage(im,(160-im.width*s)/2,(200-im.height*s)/2,im.width*s,im.height*s);im.close();
   for(let q=.85;q>=.15;q-=.1){let u=c.toDataURL('image/jpeg',q);if(atob(u.split(',')[1]).length<=12288)return u;}
   throw Error('Cannot fit card photo');
  },source);
  fs.writeFileSync(path.join(root,p.photo),Buffer.from(url.split(',')[1],'base64'));
  console.log(p.username+': '+fs.statSync(path.join(root,p.photo)).size+' bytes');
 }
}finally{await browser.close();}
