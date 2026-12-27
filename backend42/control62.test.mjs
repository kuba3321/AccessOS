import test from 'node:test'
import assert from 'node:assert/strict'
import { validTask, screenPayload, screenAction, next60 } from './capabilities.mjs'

const task={id:'f'.repeat(32),seq:2,tools:['app_clock','app_x0f65acbf_Atlas']}
const other=task.tools[1].slice(4)
const s={app:'clock',dialog:false,ops:['wait'],image:'',nodes:[],trail:['bez zmiany'],
  phase:{context:['Bieżący odczyt'],next:other}}
const call={name:'defer',args:'{}'}
const offered=screen=>screenPayload({text:'Cel',screen,task},'mock').tools.map(t=>t.function.name)
test('only negotiated dependency results may use 512 characters, never goals or trail',()=>{
  const view=(context,trail=s.trail)=>({...s,phase:{...s.phase,context},trail})
  const goal='a'.repeat(160), result='b'.repeat(512)
  assert.ok(validTask(task,view([goal,result]),true))
  assert.ok(validTask(task,view([goal,goal])))
  assert.ok(!validTask(task,view([goal,goal+'1'])))
  assert.ok(!validTask(task,view([goal+'1',result]),true))
  assert.ok(!validTask(task,view([goal,result+'1']),true))
  assert.ok(!validTask(task,view([goal,result],[goal+'1']),true))
  assert.ok(!validTask(task,view([goal,'wynik\nnowa linia']),true))
})
test('0.6.1 keeps its exact offer. Only a permitted independent milestone can be deferred',()=>{
  assert.equal(validTask(task,s),true)
  assert.ok(!offered(s).includes('defer'))
  assert.throws(()=>screenAction(call,s,task))
  const changed={...s,phase:{...s.phase,defer:other}}
  assert.equal(validTask(task,changed),true)
  assert.ok(offered(changed).includes('defer'))
  assert.ok(!offered(changed).includes('open'))
  const move=screenAction(call,changed,task)
  assert.deepEqual(JSON.parse(move.step),{op:'defer',advance:other})
  assert.equal(next60(move),true)
  assert.throws(()=>screenAction({...call,args:'{"app":"clock"}'},changed,task))
  for(const name of ['','outside',true,null]){
    assert.equal(validTask(task,{...changed,phase:{...changed.phase,defer:name}}),false)
  }
  for(const sample of [{...changed,dialog:true},... [[],[' ']].map(context=>({...changed,phase:{...changed.phase,context}}))]){
    assert.equal(validTask(task,sample),false)
    assert.ok(!offered(sample).includes('defer'))
  }
})

test('an empty editor is not evidence or a clickable control',()=>{
  const field={id:'n03',role:'EditText',text:'Tytuł',state:'write_only',box:[30,30,200,70],ops:['set_text']}
  const page={...s,nodes:[field]}
  assert.equal(validTask(task,page),true)
  assert.ok(offered(page).includes('set_text'))
  for (const name of ['done','click']) {
    assert.ok(!offered(page).includes(name))
    assert.throws(()=>screenAction({name,args:'{"id":"n03"}'},page,task))
  }
})
