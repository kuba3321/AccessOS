import test from 'node:test'
import assert from 'node:assert/strict'
import {open60,screenAction,screenPayload,validTask,next60} from './capabilities.mjs'

const task={id:'a'.repeat(32),seq:1,tools:['app_clock']}
const node={id:'n01',role:'EditText',text:'Opis',state:'write_only_101',box:[100,100,900,450],ops:['set_text']}
const screen={app:'clock',dialog:false,ops:[],image:'',nodes:[node],trail:[],phase:{context:[],next:''}}
const value='Zwykłe zdanie do pola. '.repeat(60).trim()
const text='Wpisz „'+value+'”'
const range={id:node.id,start:7,end:7+value.length}
const call=(args=range)=>({name:'set_text',args:JSON.stringify(args)})
const input={text,screen,task,features101:true}

test('editor range is available only in the negotiated private editor offer',()=>{
  assert.equal(validTask(task,screen),false)
  assert.equal(validTask(task,screen,true),true)
  const choice=screenPayload(input,'mock').tools.find(t=>t.function.name==='set_text')
  assert.deepEqual(choice.function.parameters.required,['id','start','end'])
  const selected=screenAction(call(),screen,task,input)
  assert.deepEqual(JSON.parse(selected.step),{op:'set_text',...range})
  assert.equal(next60(selected),false)
  assert.throws(()=>screenAction(call({...range,end:range.end-1}),screen,task,input))
  assert.throws(()=>screenAction(call(),screen,task,{}))
  assert.throws(()=>screenAction(call(),{...screen,dialog:true},task,input))
})

test('quoted boundaries remain hints, a quoted field name is not necessarily the value',()=>{
  const params=body=>screenPayload(body,'mock').tools.find(t=>t.function.name==='set_text').function.parameters.properties
  const p=params(input)
  assert.ok(p.start.description.includes(String(range.start)))
  assert.ok(p.end.description.includes(String(range.end)))
  const example={...input,text:'Wpisz Lis do pola „Nazwa”'}
  assert.equal(JSON.parse(screenAction(call({id:node.id,start:6,end:9}),screen,task,example).step).start,6)
  assert.throws(()=>screenAction(call({id:node.id,start:6,end:10}),screen,task,{...input,text:'Wpisz A  B'}))
  assert.equal(params({...input,text:'Pole bez cytatu'}).start.description,undefined)
  assert.equal(params({...input,text:'Wstaw „tekst A” albo „tekst B”'}).start.description,undefined)
})

test('disclose conditional editor preparation at routing, never on a read, recovery or a learning-only grant',()=>{
  const base={...input,screen:undefined,task:{...task,seq:0,tools:['app_clock','control61']}}
  const label=req=>open60(req.task,req).find(t=>t.function.name==='use_android').function.description
  assert.match(label(base),/set_text/u)
  for(const scope of [{features101:false},{paths82:true},{resume96:'read'},{task:{...task,seq:0}}])
    assert.doesNotMatch(label({...base,...scope}),/set_text/u)
  assert.match(screenPayload(input,'mock').messages[0].content,/set_text/u)
})
