import fs from 'node:fs';import path from 'node:path';import http from 'node:http';
const port=Number(process.env.EDGE_TEST_PORT);
if(!Number.isInteger(port)||port<1||port>65535) throw Error("Use a dedicated Edge test profile");
const base='http://127.0.0.1:'+port,dir='target/browser-fixtures',root=path.resolve('src/main/resources/static'),results=[],missing=new Set();
const longPrint=process.argv.includes('--long-print');
const files=fs.readdirSync(dir).filter(x=>x.endsWith('.html') && (!longPrint || /_Print(Invoice|Prescription|Requisition)\.html$/.test(x)));
if(!files.length) throw Error("Missing test fixtures");
const out=longPrint?'target/print-check':'target/audit';fs.mkdirSync(out,{recursive:true});const server=http.createServer((req,res)=>{
 const u=new URL(req.url,'http://localhost'),key=decodeURIComponent(u.pathname.slice(1));
 const fixture=/^[A-Za-z0-9_]+\.html$/.test(key);
 const file=fixture?path.join(dir,key):path.resolve(root,key);
 res.setHeader('Content-Security-Policy',"default-src 'self' data: blob:; script-src 'self' 'unsafe-inline' 'unsafe-eval'; style-src 'self' 'unsafe-inline'; form-action 'none'; frame-src 'none'; connect-src 'self'");
 if(req.method!=='GET'|| (!fixture&&!file.startsWith(root+path.sep))){res.writeHead(403);res.end();return}
 if(!fs.existsSync(file)||!fs.statSync(file).isFile()){
 if(/\.(js|css)$/.test(key))missing.add(key);
 res.setHeader('Content-Type','application/json');res.end(key.endsWith("GetTimeSlots")?JSON.stringify(["07:30","08:00","08:30","09:00","09:30","10:00","10:30","11:00"]):key.includes("GenerateVnpay")?JSON.stringify({success:true,image:'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw=='}):'[]');return}
 const ext=path.extname(file);res.setHeader('Content-Type',({'.html':'text/html; charset=utf-8','.js':'application/javascript','.css':'text/css','.woff2':'font/woff2','.jpg':'image/jpeg','.png':'image/png','.svg':'image/svg+xml'})[ext]||'application/octet-stream');
 if(fixture){res.end(fs.readFileSync(file,'utf8'))}
 else fs.createReadStream(file).pipe(res)
});
await new Promise(r=>server.listen(0,'127.0.0.1',r)); const origin='http://127.0.0.1:'+server.address().port;
const wait=ms=>new Promise(r=>setTimeout(r,ms));
async function worker(){
const tab=await(await fetch(base+'/json/new?about:blank',{method:'PUT'})).json();
const ws=new WebSocket(tab.webSocketDebuggerUrl);await new Promise(r=>ws.onopen=r);
let seq=0;const pending=new Map();ws.onmessage=({data})=>{const v=JSON.parse(data);if(v.id)pending.get(v.id)?.(v.result)};
const send=(method,params={})=>new Promise(resolve=>{const id=++seq;pending.set(id,resolve);ws.send(JSON.stringify({id,method,params}))});
const ev=async expression=>(await send('Runtime.evaluate',{expression,awaitPromise:true,returnByValue:true}))?.result?.value;
await send('Page.enable');await send('Emulation.setDeviceMetricsOverride',{width:1440,height:950,deviceScaleFactor:1,mobile:false});
await send('Page.addScriptToEvaluateOnNewDocument',{source:'window.faults=[];window.submits=0;window.alert=()=>faults.push("dialog");window.confirm=()=>false;window.print=()=>{};window.open=()=>null;window.addEventListener("error",e=>{if(e.message)faults.push(e.message.slice(0,100))});window.addEventListener("unhandledrejection",e=>faults.push(String(e.reason).slice(0,90)));document.addEventListener("submit",e=>{e.preventDefault();submits++},true)'});
try{while(files.length){const file=files.pop(); const url=origin+'/'+file;await send('Page.navigate',{url});
for(let k=0;k<80;k++){if(await ev("location.href==="+JSON.stringify(url)+" && document.readyState==='complete'"))break;await wait(30)}
await wait(/FinancialReport|Home_Index|About_|Guide_|News_|Doctor_|Login/.test(file)?1450:180);
const info=await ev('('+review.toString()+')()');results.push({file,info});
if(/_Print|FinancialReport_Index/.test(file)){
if(longPrint){
 const count=await ev('('+longTable.toString()+')()');
 if(count!==96)throw Error('Missing print rows '+file);
}
await ev("document.fonts.ready.then(()=>true)");
const pdf=await send('Page.printToPDF',{printBackground:true,preferCSSPageSize:true,paperWidth:8.27,paperHeight:11.69});
fs.writeFileSync(out+'/'+file.replace('.html','.pdf'),Buffer.from(pdf.data,'base64'));
}
const shot=await send('Page.captureScreenshot',{format:'jpeg',quality:68,clip:{x:0,y:0,width:1440,height:950,scale:0.25}});
fs.writeFileSync(out+'/'+file+'.jpg',Buffer.from(shot.data,'base64'))
}
}finally{ws.close();await fetch(base+'/json/close/'+tab.id)}}
async function review(){
const schedule=document.querySelector("#ScheduleIdSelect");
let slotFlow=null;
if(schedule){
 const slot=document.querySelector('#TimeSlotSelect'),opt=[...schedule.options].find(o=>o.value);
 if(opt){schedule.value=opt.value;schedule.dispatchEvent(new Event("change",{bubbles:true}));for(let i=0;i<30&&slot.options.length<2;i++)await new Promise(r=>setTimeout(r,50));
 slotFlow=slot.options.length===9&&slot.options[1].value==="07:30";
 }
}
const invalid=[],failed=[],fields={};let total=0;
for(const f of document.forms){total++;
const bad=[...f.elements].filter(e=>e.willValidate&&!e.validity.valid);
if(!bad.length)continue;
invalid.push(bad.map(e=>(e.name||e.id||e.type)+':'+(Object.keys(Object.getPrototypeOf(e.validity)).find(k=>e.validity[k])||'unknown')));
for(const e of bad){
 if(e.tagName==='SELECT'){const v=[...e.options].find(o=>o.value&&!o.disabled);if(v)e.value=v.value}
 else if(e.type==='radio'||e.type==='checkbox')e.checked=true;
 else if(e.type==='file'){const dt=new DataTransfer();dt.items.add(new File(['TEST'],'sample.pdf',{type:'application/pdf'}));e.files=dt.files}
 else e.value=({email:'sample@example.org',number:e.min||'1',date:e.min||'2026-10-01',time:'08:00','datetime-local':'2026-10-01T08:00',tel:'0900000000',url:'https://example.org'})[e.type]||(/phone/i.test(e.name)?'0900000000':'Test12345678');
}
if(!f.checkValidity())failed.push([...f.elements].filter(e=>e.willValidate&&!e.validity.valid).map(e=>e.name||e.id));
}
return {slotFlow,total,invalid,failed,faults,overflow:document.documentElement.scrollWidth>innerWidth+8}
}
await Promise.all(Array.from({length:4},worker));server.close();fs.writeFileSync(out+'/summary.json',JSON.stringify(results));console.log(results.length,missing.size);
const issues=results.filter(r=>!r.info||r.info.failed.length||r.info.faults.length||r.info.slotFlow===false);
console.log('Forms with unresolved fields or browser errors:',issues.map(r=>r.file));
if(issues.length||missing.size) process.exitCode=1;

function longTable(){
 const body=document.querySelector('table:has(thead) > tbody');
 const row=body.rows[0].cloneNode(true);
 body.replaceChildren();
 for(let i=1;i<=96;i++){
  const clone=row.cloneNode(true);
  clone.cells[0].textContent=String(i);
  clone.cells[1].textContent='TEST'+String(i).padStart(3,'0')+' '+(i%4===0?'Kiểm tra hiển thị tiếng Việt trên nhiều dòng '.repeat(3):'Mẫu kiểm tra')+' END'+String(i).padStart(3,'0');
  body.append(clone);
 }
 return body.rows.length;
}
