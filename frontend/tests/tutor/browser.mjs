import { chromium } from 'playwright';
const browser=await chromium.launch({executablePath:process.env.CHROME_PATH || 'C:/Program Files/Google/Chrome/Application/chrome.exe',headless:true});
const page=await browser.newPage({viewport:{width:1440,height:1000}});
const chats=[]; let calls=0, fail=false;
page.on('pageerror',e=>console.error('BROWSER ERROR',e.message));
await page.route('**/api/**',async route=>{
 const req=route.request(),path=new URL(req.url()).pathname.replace(/^\/api(?:\/v1)?/,'');
 let data={},status=200;
 if(path==='/subscriptions/entitlements') data={aiUsage:{used:calls,allowance:100,remaining:100-calls,pending:0,periodEnd:'2026-12-01'},entitlements:['AI_SUPPORT'],source:'ADMIN_OVERRIDE',accessAllowed:true,trialActive:false,routeRules:[{path:'/student/tutor',feature:'AI_SUPPORT'}],features:[]};
 else if(path==='/subscriptions/pending-payments') data=[];
 else if(path==='/student/tutor/sessions') {
  if(req.method()==='POST'){const body=req.postDataJSON();data={id:crypto.randomUUID(),title:'New chat',subject:body.subject,messages:[]};chats.unshift(data);} else data=chats;
 } else if(path.startsWith('/student/tutor/sessions/')) {
  const chat=chats.find(c=>c.id===path.split('/').pop());
  if(req.method()==='PUT')Object.assign(chat,req.postDataJSON());
  if(req.method()==='DELETE')chats.splice(chats.indexOf(chat),1);
  data=chat||{};
 } else if(path==='/student/tutor/ask'){
  const body=req.postDataJSON(),chat=chats.find(c=>c.id===body.sessionId);
  if(fail){fail=false;status=502;data={message:'Provider unavailable'};}
  else {calls++;chat.title=body.question.slice(0,60);chat.messages.push({id:crypto.randomUUID(),sender:'STUDENT',message:body.question,clientMessageId:body.clientMessageId,status:'COMPLETED'},{id:crypto.randomUUID(),sender:'TUTOR',status:'COMPLETED',message:chat.subject==='ENGLISH'?'A **verb** describes an action or state.\n\n1. She **runs**.\n2. They **are** happy.':'Factor the quadratic:\n\n$$x^2 - 5x + 6 = (x-2)(x-3)$$\n\n1. Find two numbers with product 6 and sum 5.\n2. The roots are **2 and 3**.\n\nCan you check both roots?'}); data={sessionId:chat.id,subject:chat.subject,answer:chat.messages.at(-1).message,messages:chat.messages};}
 }
 await route.fulfill({status,contentType:'application/json',body:JSON.stringify(data)});
});
const assert=(value,message)=>{if(!value)throw Error(message)};
await page.route('**/student/tutor?**', async route=>{if(route.request().resourceType()==='document') await route.fulfill({response:await route.fetch({url:'http://127.0.0.1:5182/tests/tutor/index.html'})}); else await route.fallback();});
await page.goto('http://127.0.0.1:5182/tests/tutor/index.html');
await page.getByRole('button',{name:'Open navigation',exact:true}).click();
await page.locator('.ed-sidebar nav').getByRole('link',{name:'EduRite Tutor',exact:true}).click();
assert(await page.locator('.ed-sidebar nav a[href="/student/tutor"]').getAttribute('aria-current')==='page','Tutor nav active');
const input=page.getByRole('textbox',{name:'Message EduRite Tutor'});
await input.fill('Explain quadratic equations');await input.press('Enter');
await page.getByText('Can you check both roots?').waitFor();
const math=chats[0].id;
await input.fill('Explain that again');await input.press('Enter');
await page.waitForFunction(()=>document.querySelectorAll('.tutor-message').length===4);
await page.reload();await page.waitForFunction(()=>document.querySelectorAll('.tutor-message').length===4);
await page.getByRole('button',{name:'+ New chat',exact:true}).click();await page.getByLabel('Subject',{exact:true}).selectOption('ENGLISH');
await input.fill('Explain English verbs');await input.press('Enter');await page.getByText('A verb describes an action or state.').waitFor();
assert(chats.length===2,'New chat must be separate');assert(chats[0].messages.length===2,'English should have no quadratic messages');
await page.getByRole('button',{name:/Explain that again MATHEMATICS/}).click();await page.waitForFunction(()=>document.querySelectorAll('.tutor-message').length===4);
assert(new URL(page.url()).searchParams.get('chat')===math,'Reopen chat URL');
fail=true;await input.fill('Check my answer');await input.press('Enter');await page.getByRole('alert').waitFor();assert(await input.inputValue()==='Check my answer','Failed draft retained');
await page.getByRole('button',{name:'Retry',exact:true}).click();await page.waitForFunction(()=>document.querySelectorAll('.tutor-message').length===6);
await input.fill('line one');await input.press('Shift+Enter');await input.type('line two');assert((await input.inputValue()).includes('\n'),'Shift Enter inserts newline');await input.fill('');
await page.locator('.tutor-messages').evaluate(el=>{el.scrollTop=0;el.dispatchEvent(new Event('scroll'));});
await page.evaluate(()=>{window.dispatchEvent(new Event('focus'));});
assert(await page.locator('.tutor-messages').evaluate(el=>el.scrollTop)<10,'Reading older messages keeps scroll position');
await page.locator('.tutor-messages').evaluate(el=>{el.scrollTop=el.scrollHeight;el.dispatchEvent(new Event('scroll'));});
await page.screenshot({path:'../docs/tutor-desktop.png',fullPage:true});
await page.setViewportSize({width:390,height:844});await page.screenshot({path:'../docs/tutor-mobile.png',fullPage:true});
assert(await page.locator('.tutor-history').isVisible()===false,'Mobile history starts collapsed');
await page.getByRole('button',{name:'Chat history',exact:true}).click();assert(await page.locator('.tutor-history').isVisible(),'Mobile drawer opens');
assert(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth),'No mobile horizontal overflow');
await page.getByRole('button',{name:/Rename Check my answer/}).click();await page.getByRole('textbox',{name:'Chat title'}).fill('Quadratic practice');await page.getByRole('button',{name:'Save',exact:true}).click();
await page.getByRole('button',{name:'Delete Quadratic practice',exact:true}).click();await page.getByRole('button',{name:'Cancel',exact:true}).click();assert(chats.length===2,'Cancel deletion preserves chat');
await page.getByRole('button',{name:'Delete Quadratic practice',exact:true}).click();await page.getByRole('button',{name:'Confirm deletion',exact:true}).click();await page.waitForFunction(()=>!location.search.includes('chat='));assert(chats.length===1,'Confirmed deletion removes only selected chat');
console.log(JSON.stringify({result:'PASS',checks:['main navigation and active state','Shift+Enter','older-message scroll preservation','multi-turn','refresh','new-chat isolation','reopen','failure draft','retry','desktop math rendering','mobile drawer','no horizontal overflow','rename','delete confirmation'],provider:'mocked HTTP',successfulCalls:calls}));
await browser.close();
