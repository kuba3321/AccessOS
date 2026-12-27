import {test} from 'node:test'
import assert from 'node:assert/strict'
import {catalog,open60,validTask,ownerTask105,ownerTask106,ownerEvent106,screenAction,privateImage106,privateHybrid149} from './capabilities.mjs'

const app='x12345678_Ogrod'
const web='x12345678_Ogrod_WebView'
const task=(alias=app,seq=1)=>({id:'a'.repeat(32),seq,tools:['app_'+alias,...(seq?[]:['control61'])]})
const node={id:'n01',role:'TextView',text:'Pomiar',state:'',box:[20,20,400,120],ops:[]}
const screen={app,dialog:false,image:'/9j/2Q==',nodes:[],trail:[],phase:{next:'',context:[]},ops:['read_chart']}
const hybrid=s=>ownerTask106(task(s.app),s,false,true,false,false,false,true)
const input={owner106:true,image106:true,agent70:true,features101:true,hybrid149:true,screen,task:task()}
const read=(source,text,name='read_image',box=node.box)=>screenAction({name,
  args:JSON.stringify({box,[name==='read_image'?'answer':'value']:text})},source.screen,source.task,source)

const apps158=(n,label='A')=>Array.from({length:n},(_,i)=>'app_x'+i.toString(16).padStart(8,'0')+'_'+label)
const route158=apps=>({...task(app,0),tools:['control61',...apps]})
const view158=apps=>({...screen,app:apps.at(-1).slice(4),ops:[],image:'',nodes:[node]})

test('OWNER106 binds up to 128 apps and 3072 UTF-8 bytes on route and all screen steps',()=>{
  const apps=apps158(128,'Żółt')
  assert.equal(apps.reduce((sum,id)=>sum+Buffer.byteLength(id)+3,0),3072)
  const route=route158(apps)
  const request={owner106:true,agent70:true,features101:true,planning104:true,task:route}
  assert.ok(ownerTask106(route,undefined,true))
  const offered=catalog(open60(route,request),request)
  const use=offered.find(item=>item.id==='use_android')
  assert.ok(use.available)
  assert.deepEqual(use.parameters.properties.app.enum,apps.map(id=>id.slice(4)))
  for(const seq of [1,2]){
    const step={...route,tools:apps,seq}
    assert.ok(ownerTask106(step,view158(apps)))
    assert.ok(ownerTask106(step,view158(apps),true))
    assert.ok(ownerTask106(step,{...screen,app:view158(apps).app},false,true,false,false,false,true))
  }
  for(const invalid of [apps158(129),[apps[0].slice(0,-1)+'ć',...apps.slice(1)]]){
    assert.equal(ownerTask106(route158(invalid),undefined,true),false)
    assert.equal(ownerTask106({...task(),tools:invalid},view158(invalid)),false)
  }
})

test('only the closed OWNER106 application scope can exceed the old tool limit',()=>{
  const apps=apps158(17)
  const route=route158(apps)
  assert.ok(ownerTask106(route158(['app_clock',...apps]),undefined,true))
  assert.equal(ownerTask105({...route,tools:apps.slice(0,9)}),false)
  assert.ok(validTask({...route,tools:apps.slice(0,16)},undefined,true))
  assert.equal(validTask(route,undefined,true,false,true),false)
  assert.equal(validTask(route,undefined,true,true,true,true),false)
  assert.equal(validTask(route,undefined,false,false,true,true),false)
  assert.equal(validTask({...task(),tools:apps},view158(apps),true),false)
  assert.equal(ownerTask106({...route,tools:apps},undefined,true),false)
  assert.equal(ownerTask106({...route,seq:1},view158(apps)),false)
  assert.equal(ownerTask106(route,undefined,false),false)
  for(const extra of [apps[0],'app_calendar','agenda','gmail_read','proposal','control61','android_control']){
    const mixed=route158([...apps,extra])
    assert.equal(validTask(mixed,undefined,true,false,true,true),false,extra)
    assert.equal(ownerTask106(mixed,undefined,true),false,extra)
  }
  assert.equal(ownerTask106(route158([...apps,'app_xffffffff_Bank']),undefined,true),false)
})

test('hybrid labels and bounded visual replies accept whole public dates and measurements',()=>{
  for(const text of ['29.02.2024','Data: 5/3/2026','Pomiar 2026-01-02','Chart: 1-2-2004',
    'Cena 1 234,56 zł','1234,56 km','1 234 m','Trasa 12 345 km','Route: 12345.6 km','Dystans 12 345,67 km',
    'Oś X: 1234','Y axis 12 345','Wykres 12 345 678','Pomiar 12 345 m','Measurement: 1234 km']){
    assert.ok(hybrid({...screen,nodes:[{...node,text}]}),text)
    for(const op of ['read_image','read_chart']){
      assert.ok(ownerEvent106(input,read(input,text,op)),text)
      assert.throws(()=>read({...input,hybrid149:false},text,op),text)
    }
  }
  assert.ok(privateImage106('Kod 123456'))
  assert.ok(privateHybrid149('123456'))
  assert.throws(()=>read(input,'Data: 5/3/2026','read_image',[0,0,1000,1000]))
})

test('an identifier, active field or invalid date cannot masquerade as a public datum',()=>{
  for(const text of ['29.02.1900','31/04/2026','2026-02-29','2026-2-02','3/02-2026','Data: 5/3/2100',
    '20260305','Trasa 123456 km','Wykres 123456789','PIN 123456 m','Kod: 123 456 zł','Urodziny 01.02.2020','12 34']){
    assert.equal(hybrid({...screen,nodes:[{...node,text}]}),false,text)
    assert.throws(()=>read(input,text),text)
  }
  for(const text of ['SMS','ID','Data urodzenia','Data_urodzenia','Birthdate','Born','Patient','Passport','Saldo',
    'Nazwisko','Surname','Imię','Imie','FirstName','LastName','2_LastName7']){
    const nodes=[{...node,text}]
    assert.equal(hybrid({...screen,nodes:[...nodes,{...node,id:'n02',text:'29.02.2024'}]}),false,text)
    assert.throws(()=>read({...input,screen:{...screen,nodes}},'29.02.2024'),text)
  }
  for(const props of [{ops:['click']},{state:'disabled'},{state:'checked=true'}])
    assert.equal(hybrid({...screen,nodes:[{...node,text:'29.02.2024',...props}]}),false)
})

test('a passive WebView leaves native siblings available but never its own descendants or tap',()=>{
  const root={...node,role:'WebView'}
  const child={...node,id:'n02',state:'parent=n01'}
  const button={...node,id:'n03',role:'Button',text:'Widok',ops:['click'],box:[20,200,400,300]}
  const nodes=[root,child,button]
  assert.ok(hybrid({...screen,nodes}))
  assert.equal(hybrid({...screen,nodes,ops:['tap']}),false)
  for(const state of ['parent=n01','parent=n02 focused','parent=n03','parent=n04','parent=n01 parent=n02'])
    assert.equal(hybrid({...screen,nodes:[root,child,{...button,state}]}),false,state)
  const offered={...screen,nodes:[{...root,ops:['down']}]}
  assert.ok(hybrid(offered))
  assert.equal(ownerTask106(task(app),{...offered,image:'',ops:[]}),false)
})

test('WebView in a public alias admits a route and passive readings only',()=>{
  assert.ok(ownerTask106(task(web,0),undefined,true))
  const page={...screen,app:web,nodes:[node]}
  assert.ok(hybrid(page))
  assert.ok(ownerTask106(task(web),{...page,image:'',ops:['wait']}))
  assert.equal(ownerTask106(task(web),{...page,image:'',ops:[],nodes:[{...node,text:'Konto'}]}),false)
  for(const ops of [['back'],['tap']])assert.equal(hybrid({...page,ops}),false)
  for(const ops of [['click'],['down'],['set_text']])
    assert.equal(hybrid({...page,nodes:[{...node,ops}]}),false)
  assert.equal(ownerTask106(task(web),{...page,nodes:[]},false,true),false)
  assert.equal(ownerTask106(task(web),{...page,image:'',ops:['vision']},false,true),false)
  for(const suffix of ['_bank','_browser','_konto','_PIN','_Nazwisko'])
    assert.equal(ownerTask106(task(web+suffix,0),undefined,true),false)
})
