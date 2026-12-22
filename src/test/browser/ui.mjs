import fs from 'node:fs';import path from 'node:path';import http from 'node:http';
const port=Number(process.env.EDGE_TEST_PORT);
if(!Number.isInteger(port)||port<1||port>65535) throw Error('Set EDGE_TEST_PORT for an isolated Edge test profile');
const payment=process.argv.includes('--payment'),mobile=process.argv.includes('--mobile');
const base='http://127.0.0.1:'+port,dir='target/browser-fixtures',root=path.resolve('src/main/resources/static'),results=[],missing=new Set();
const booking=process.argv.includes('--booking');
const triage=process.argv.includes('--triage');
const intake=process.argv.includes('--intake');
const files=intake?['Profile_Edit.html','Profile_Index.html','Areas_Admin_EmergencyWorkspace_Index_retry.html','Areas_Admin_ReceptionWorkspace_Index_retry.html']:triage?['Areas_Admin_EmergencyWorkspace_Index.html']:booking?['Account_Login.html','Areas_Admin_Account_Login.html','BookingDoctor.html']:payment?['Areas_Admin_CashierWorkspace_Index.html','DoctorQR.html','Areas_Admin_PharmacyWorkspace_Index.html','Areas_Admin_LabWorkspace_Index.html','Areas_Admin_ReceptionWorkspace_Index.html']:fs.readdirSync(dir).filter(x=>x.endsWith('.html'));
if (!files.length) throw Error("No fixtures");
const server=http.createServer((req,res)=>{
 const u=new URL(req.url,'http://localhost'),key=decodeURIComponent(u.pathname.slice(1));
 const fixture=/^[A-Za-z0-9_]+\.html$/.test(key);
 const file=fixture?path.join(dir,key):path.resolve(root,key);
 res.setHeader('Content-Security-Policy',"default-src 'self' data: blob:; script-src 'self' 'unsafe-inline' 'unsafe-eval'; style-src 'self' 'unsafe-inline'; form-action 'none'; frame-src 'none'; connect-src 'self'");
 if(req.method!=='GET'|| (!fixture&&!file.startsWith(root+path.sep))){res.writeHead(403);res.end();return}
 if(!fs.existsSync(file)||!fs.statSync(file).isFile()){
 if(/\.(js|css)$/.test(key))missing.add(key);
 res.setHeader('Content-Type','application/json');res.end(key.includes("GenerateVnpay")?JSON.stringify({success:true,image:'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw=='}):'[]');return}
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
await send('Page.enable');await send('Emulation.setDeviceMetricsOverride',{width:mobile?390:1440,height:mobile?844:950,deviceScaleFactor:1,mobile});
await send('Page.addScriptToEvaluateOnNewDocument',{source:'window.faults=[];window.submits=0;window.alert=()=>faults.push("dialog");window.confirm=()=>false;window.print=()=>{};window.open=()=>null;window.addEventListener("error",e=>{if(e.message)faults.push(e.message.slice(0,100))});window.addEventListener("unhandledrejection",e=>faults.push(String(e.reason).slice(0,90)));document.addEventListener("submit",e=>{e.preventDefault();submits++},true)'});
try{while(files.length){const file=files.pop(); const url=origin+'/'+file;await send('Page.navigate',{url});
for(let k=0;k<80;k++){if(await ev("location.href==="+JSON.stringify(url)+" && document.readyState==='complete'"))break;await wait(30)}
await wait(100);
let info=await ev('('+(intake?inspectIntake:triage?inspectTriage:booking?inspectBooking:payment?inspectPayment:inspect).toString()+')()');results.push({file,info})}
}finally{ws.close();await fetch(base+'/json/close/'+tab.id)}}
async function inspect(){
 const wait=ms=>new Promise(r=>setTimeout(r,ms)),d=document,$q=s=>d.querySelector(s),all=s=>[...d.querySelectorAll(s)];
 let forms=0,invalid=0;let tabs=0,modals=0,fields=0;
 try{
 if(window.jQuery)jQuery.fx.off=true;
 for(const el of all('[data-toggle=tab],[data-bs-toggle=tab]')){
  let id=el.getAttribute("href")||el.dataset.bsTarget||el.dataset.target;
  if(!id||!id.startsWith('#')||id==='#')continue;
  if(!$q(id)){faults.push('missing tab '+id);continue}
  if(el.closest('.modal')||el.offsetWidth===0)continue;
  el.click();await wait(25);tabs++;
 }
 for(const el of all('[data-toggle=modal],[data-bs-toggle=modal]')){
  const id=el.dataset.target||el.dataset.bsTarget;
  if(!id||!/^#[\w-]+$/.test(id))continue;
  if(!$q(id)){faults.push('missing modal '+id.replace(/\d+/g,'N'));continue}
  if(el.offsetWidth===0||el.closest('.modal')||modals>7)continue;
  let m=$q(id);m.classList.remove('fade');el.click();await wait(25);modals++;
  if(!m.classList.contains('show'))faults.push('modal not open '+id);
  if(window.jQuery&&jQuery.fn.modal)jQuery(m).modal('hide');else if(window.bootstrap)bootstrap.Modal.getInstance(m)?.hide();
 }
 for(const el of all('input[type=search],input[name=searchString],input[type=number],select:not(.select2-hidden-accessible)').filter(el=>el.offsetWidth>0).slice(0,14)){
 el.dispatchEvent(new Event('input',{bubbles:true}));if(!location.pathname.includes("Profile_"))el.dispatchEvent(new Event('change',{bubbles:true}));fields++}
 for(const f of all("form")){forms++; if(!f.checkValidity())invalid++}
 await wait(120);
 return {tabs,modals,fields,forms,invalid,errors:[...new Set(faults)]}
 }catch(e){return {errors:[e.message]}}
}
async function inspectIntake(){
 const q=s=>document.querySelector(s), errors=window.faults;
 const check=(ok,label)=>{if(!ok)errors.push(label)};
 if(q('#CitizenId')){
  for(const key of ['CitizenId','BhytCode','Occupation','WorkplaceOrSchool','Email']){
   const field=q('[name='+key+']');
   field.focus();field.value=key==='Email'?'me@example.org':'012345678901';
   check(document.activeElement===field&&!field.readOnly&&field.value===new FormData(field.form).get(key),key);
  }
  check(document.documentElement.scrollWidth<=innerWidth+1,'overflow');
 }else if(q('.his-profile')){
  for(const label of ['Mã thẻ BHYT','Nơi làm việc'])check(document.body.innerText.includes(label),label);
 }else{
  const until=async predicate=>{
   for(let n=0;n<100&&!predicate();n++)await new Promise(r=>setTimeout(r,40));
  };
  await until(()=>q('.modal.show [role=alert]') && q('.modal.show').contains(document.activeElement));
  const modal=q('.modal.show');
  if(!modal)return {errors:['intake modal not reopened']};
  const form=modal.querySelector('form'),data=new FormData(form);
  check(!!modal.querySelector('[role=alert]'),'missing feedback');
  const values=modal.id==='modalWalkIn'
   ?{Email:'retry@example.org',Reason:'Thử <lại>',DateOfBirth:'2000-02-01'}
   :{TriageNotes:'Dữ liệu thử',PulseRate:'85',Address:'Địa chỉ nhập lại',TriageLevel:'3'};
  for(const [key,value] of Object.entries(values))check(data.get(key)===value,key);
  check(!data.has('IsAnonymous')&&!data.has('Ignore'),'unexpected data');
  jQuery(modal).modal('hide');
  await until(()=>!form.querySelector('[role=alert]'));
  check(!form.elements.namedItem('FullName').value&&!form.querySelector('[role=alert]'),'did not clear');
 }
 return {errors};
}
async function inspectTriage(){
 const phone=document.getElementById('Phone'),name=document.getElementById('FullName');
 const anonymous=document.getElementById('IsAnonymous'), notices=[], requests=[];
 const input=(field,value)=>{field.value=value;field.dispatchEvent(new Event('input',{bubbles:true}))};
 const info={errors:faults};
 window.alert=message=>notices.push(message);
 jQuery.getJSON=()=>{
   const req=jQuery.Deferred();
   req.abort=()=>{req.aborted=true};
   requests.push(req);
   return req;
 };
 info.disabled=anonymous.checked&&phone.disabled;
 anonymous.click();
 input(phone,'0900000000');searchExistingPatient();
 input(phone,'0900000001');searchExistingPatient();
 requests[1].resolve({success:true,patientId:12,fullName:'Second',age:42,gender:false,address:'Vinh'});
 requests[0].resolve({success:true,fullName:'First'});
 info.latest=requests[0].aborted&&name.value==='Second'&&notices.length===1;
 const field=key=>phone.form.elements.namedItem(key);
 info.identified=name.readOnly&&field('Age').readOnly&&field('Address').value==='Vinh'&&field('MatchedPatientId').value==='12';
 input(phone,'0900000003');
 info.cleared=!name.readOnly&&['FullName','Gender','Age','Address','OriginalAddress','MatchedPatientId'].every(k=>!field(k).value);
 searchExistingPatient();
 requests.pop().resolve({success:true,patientId:13,fullName:'Third',age:19,gender:true,address:'New'});
 jQuery('#triageRegisterModal').trigger('hide.bs.modal');
 info.closed=!name.value;
 input(phone,'0900000002');searchExistingPatient();
 requests[2].resolve({success:false,ambiguous:true});
 info.shared=notices.at(-1).includes('xác minh')&&!name.value;
 searchExistingPatient();input(name,'Edited');requests[3].resolve({success:true,fullName:'First'});
 info.manual=name.value==='Edited';
 searchExistingPatient();anonymous.click();requests[4].resolve({success:true,fullName:'First'});
 const data=new FormData(phone.form);
 info.anonymous=name.value==='Edited'&&!data.has('Phone')&&!data.has('Address')&&requests[4].aborted;
 return info;
}
async function inspectBooking(){
 const wait=ms=>new Promise(r=>setTimeout(r,ms)),d=document,$q=s=>d.querySelector(s),all=s=>[...d.querySelectorAll(s)];
 let info={};try{
if(window.jQuery)jQuery.fx.off=true;
const change=(s,v)=>{let e=$q(s);e.value=v;e.dispatchEvent(new Event('change',{bubbles:true}))};
if($q('#PhoneNumber')||$q('#username')){
 const id=$q('#PhoneNumber')||$q('#username'), f=id.form,p=f.querySelector('input[type=password]');
 id.value=p.value='';f.requestSubmit();info.emptyBlocked=!submits;
 id.value='0900000000';p.value='Example-12345';const eye=$q('.toggle-password');if(eye){eye.click();info.show=p.type==='text';eye.click();info.hide=p.type==='password'}
 const box=$q('#RememberMe');if(box){box.click();info.remember=new FormData(f).has('RememberMe');box.click();info.off=!new FormData(f).has('RememberMe')}
 f.requestSubmit();info.validSubmit=submits===1;
}
if($q('#AppDate')){
 info.preselected=!!$q('#doctorSelect').value && !!$q('#deptSelect').value && all('#doctorSelect option[data-dept]').every(o=>o.dataset.dept===$q('#deptSelect').value);const name=$q('#Patient_FullName'),prev=name.value;
 const edits={Email:'self@example.org',CitizenId:'012345678901',BhytCode:'GD1234567890123',Dob:'1999-01-01',Gender:'false',Address:'Vinh',Occupation:'Sinh viên',WorkplaceOrSchool:'Đại học Vinh'};
 const editable=Object.keys(edits).map(key=>$q('#Patient_'+key));
 info.editable=name.readOnly&&$q('#Patient_Phone').readOnly&&editable.every(el=>!el.disabled&&!el.readOnly&&getComputedStyle(el).pointerEvents!=='none');
 for(const [key,value] of Object.entries(edits))change('#Patient_'+key,value);
 $q('.booking-type-card[data-type=relative]').click();change('#relativeSelect','');
 info.relative=$q('#BookingType').value==='relative'&&!name.readOnly&&editable.every(el=>el.id==='Patient_Gender'||!el.value);
 name.value='TEST';change('#Patient_Email','relative@example.org');$q('.booking-type-card[data-type=self]').click();
 const payload=new FormData($q('#bookingForm'));
 info.restored=name.value===prev&&name.readOnly&&payload.get('BookingType')==='self'&&Object.entries(edits).every(([key,value])=>payload.get('Patient.'+key)===value);
 $q('.booking-type-card[data-type=relative]').click();
 info.relativeDraft=name.value==='TEST'&&$q('#Patient_Email').value==='relative@example.org';
 $q('.booking-type-card[data-type=self]').click();
 const docs=all('#doctorSelect option[data-dept]');info.doctors=docs.length;
 if(docs.length){const dep=docs[0].dataset.dept;change('#deptSelect',dep);info.filteredDept=all('#doctorSelect option[data-dept]').every(o=>o.dataset.dept===dep)&&$q('#doctorSelect').length>1;change('#deptSelect','');info.reset=$q('#doctorSelect').length>=docs.length+1&&!$q('#doctorSelect').value;}
 const today=new Date().toLocaleDateString('sv-SE');change('#AppDate','2099-01-01');change('#TimeSlot','07:00');change('#AppDate',today);let clock=new Date().getHours();info.past=all('#TimeSlot option').filter(o=>o.value).every(o=>o.disabled===(parseInt(o.value)<=clock));info.clear=clock<7||!$q('#TimeSlot').value;
 change('#AppDate','2099-01-01');info.future=!$q('#TimeSlot option:disabled');change('#AppDate','2000-01-01');info.preventPast=!$q('#AppDate').checkValidity();
}
info.errors=faults;return info;
}catch(e){return {errors:[e.message]}}
}
async function inspectPayment(){
 const wait=ms=>new Promise(r=>setTimeout(r,ms)),d=document,$q=s=>d.querySelector(s),all=s=>[...d.querySelectorAll(s)];
 let info={};try{
if(window.jQuery)jQuery.fx.off=true;
if($q('#modalPayment')){
 const button=$q('button[onclick*="openPaymentModal"]'); info.payButtons=all('button[onclick*="openPaymentModal"]').length;
 if(button){
 const m=$q('#modalPayment');m.classList.remove('fade');button.click();await wait(150);
 const set=(k,v)=>{const el=$q(k);el.value=v;el.dispatchEvent(new Event("input",{bubbles:true}));el.dispatchEvent(new Event("change",{bubbles:true}))};
 set('#payBhytAmount',1000);set('#payDiscountAmount',500);set('#paymentMethodSelect','VNPay');await wait(230);
 info.modal=m.classList.contains('show');info.amount=$q('#payFinalAmountDisplay').innerText.replace(/[^0-9]/g,'')===String(Math.max(0,Number(button.dataset.total)-1500));info.vnPay=$q('#vnpayNotice').offsetWidth>0;
 $q('#btnSubmitPayment').click();$q('#btnSubmitPayment').click();info.submits=window.submits;info.payload=new FormData($q('#modalPayment form')).get('paymentMethod')==='VNPay';
 jQuery(m).modal('hide');await wait(120);button.click();await wait(240);info.reset=$q('#paymentMethodSelect').value==='Tiền mặt'&&$q('#vnpayNotice').offsetWidth===0;
 }}
if($q('.btn-qr-payment')){
 const m=$q('#modalQrPayment');m.classList.remove('fade');$q('.btn-qr-payment').click();await wait(200);$q('#vnpay-tab').click();for(let n=0;n<50&&!$q('#vnpay-qr-image').naturalWidth;n++)await wait(60);
 info.image=$q('#vnpay-qr-image').naturalWidth>0;info.tab=$q('#vnpayPay').classList.contains('active');
 jQuery(m).modal('hide');await wait(240);$q('.btn-qr-payment').click();await wait(330);
 info.reopened=$q('#bank-tab').classList.contains('active')||$q('#vnpay-qr-image').naturalWidth>0;
}
if($q('.btn-qr-payment')){
 const m=$q('#modalQrPayment'), orig=jQuery.ajax;let aborted=false;window.alert=()=>{};
 jQuery.ajax=o=>{if(!o.url.includes('GenerateVnpay'))return orig(o);const timer=setTimeout(()=>{o.error();o.complete()},80);return {abort:()=>{aborted=true;clearTimeout(timer);o.error();o.complete()}}};
 $q('#vnpay-tab').click();await wait(500);info.retry=$q('#vnpay-retry').offsetWidth>0;
 $q('#vnpay-retry').click();jQuery(m).modal('hide');await wait(200);info.abort=aborted;
 jQuery.ajax=orig;$q('.btn-qr-payment').click();await wait(270);$q('#vnpay-tab').click();for(let n=0;n<50&&!$q('#vnpay-qr-image').naturalWidth;n++)await wait(60);info.recovered=$q('#vnpay-qr-image').naturalWidth>0;
}
info.table=all('div.dataTables_wrapper').length;
if(info.table){const search=$q('div.dataTables_filter input');search.value='NoResultAZ998';search.dispatchEvent(new Event('keyup',{bubbles:true}));await wait(200);info.filtered=!!$q('.dataTables_empty')}
info.errors=faults;return info
}catch(e){info.errors=[e.message];return info}
}

await Promise.all(Array.from({length:4},worker));server.close();
console.log('screens',results.length,'missing',JSON.stringify([...missing].slice(0,18)));for(let k of ['tabs','modals','fields','forms','invalid'])console.log(k,results.reduce((a,x)=>a+(x.info?.[k]||0),0));
console.log(JSON.stringify(results.filter(x=>!x.info||x.info.errors.length).slice(0,35)));
if(missing.size||results.some(x=>!x.info||x.info.errors.length))process.exitCode=1;
if(payment)for(const {file,info} of results){
 console.log(file,info);
 if(file==='DoctorQR.html'?!['image','tab','reopened','retry','abort','recovered'].every(k=>info?.[k]):
 (!info?.filtered || (file.includes('Cashier') && (info.submits!==1 || !['modal','amount','vnPay','payload','reset'].every(k=>info[k])))))process.exitCode=1;
}
if(booking) for(const {file,info} of results){
 console.log(file,info);
 const checks=file==='BookingDoctor.html'?['preselected','editable','relative','restored','relativeDraft','filteredDept','reset','past','clear','future','preventPast']:
 ['emptyBlocked','validSubmit',...(file.startsWith('Areas_')?['show','hide']:['remember','off'])];
 if(checks.some(key=>info?.[key]!==true))process.exitCode=1;
}

if(triage){
 const info=results[0]?.info;
 console.log(info);
 if(!['disabled','latest','identified','cleared','closed','shared','manual','anonymous'].every(key=>info?.[key]===true))process.exitCode=1;
}
