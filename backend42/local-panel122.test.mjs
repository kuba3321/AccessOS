import {test} from 'node:test'
import assert from 'node:assert/strict'
import {assertOffered70,screenAction,next60,ownerEvent106,validTask} from './capabilities.mjs'
import {prepare70} from './plan.mjs'

const app='x12345678_example'
const task={id:'a'.repeat(32),seq:1,tools:['app_'+app]}
const graphic={id:'n103',role:'ImageView',state:'',text:'',ops:[],box:[100,100,900,300]}
const label={id:'n01',role:'TextView',state:'heading',text:'Nazwa szlaku',ops:[],box:[0,0,1000,100]}
const view={app,dialog:false,image:'',ops:['read_local'],phase:{next:'',context:[]},trail:[],nodes:[label,graphic]}
const input={task,screen:view,text:'Odczytaj Drzewo.',history:[],voices:['local'],agent70:true,features101:true,localRead106:true}
const invoke=(request,name,args)=>screenAction({name,args:JSON.stringify(args)},request.screen,task,request)
const id={id:graphic.id},word={value:'Drzewo'}

test('DEV and OWNER offer only terminal, distinct graphic and text targets without pixels',()=>{
  const more=Array.from({length:5},(_,i)=>({...label,id:'n1'+i,state:'focused heading',
    text:'Ż'.repeat(100),box:[0,300+i*100,1000,400+i*100]}))
  for(const owner106 of [true,false])for(const nodes of [view.nodes,[graphic,label,...more]]){
    const req={...input,owner106,screen:{...view,nodes}}
    const body=prepare70(req,{review:true})
    assert.deepEqual(body.tools.map(t=>t.function.name).sort(),['abort','done','read_local'])
    assert.ok(body.messages.every(m=>typeof m.content==='string'))
    assert.doesNotMatch(body.messages[0].content,/\b(?:vision|read_image)\b/)
    assert.match(body.messages[0].content,/\bread_local\b/)
    const check=(name,args)=>assertOffered70(body,{name,args:JSON.stringify(args)})
    for(const [name,args] of [['abort',{}],['read_local',id],...nodes.filter(n=>n.role==='TextView').map(n=>['done',{id:n.id}])]){
      assert.ok(check(name,args))
      const event=invoke(req,name,args)
      assert.deepEqual(JSON.parse(event.step),{op:name,...args})
      assert.equal(next60(event),false)
      if(owner106)assert.ok(ownerEvent106(req,event))
    }
    for(const [name,args] of [['read_local',{}],['read_local',word],['read_local',{...id,...word}],
        ['read_local',{id:label.id}],['done',id],['vision',{}],['read_image',{}],['click',{id:label.id}]]){
      assert.throws(()=>check(name,args))
      assert.throws(()=>invoke(req,name,args))
    }
  }
})

test('unsafe mixed local panels never fall back to a word selector or expose active targets',()=>{
  const bad=[{ops:['read_local','vision']},{ops:['wait','read_local']},{image:'/9j/2Q=='},{dialog:true},
    {phase:{context:[],next:app}},{nodes:[graphic,label,{...graphic,id:'n44',box:[0,500,500,900]}]},
    {nodes:[graphic,label,{...label,id:'n02',box:[30,30,40,40]}]},
    {nodes:[graphic,...Array.from({length:7},(_,i)=>({...label,id:'n2'+i,box:[0,300+i*100,900,400+i*100]}))]}]
  for(const fix of [{role:'Button'},{text:''},{text:'  '},{text:'Ż'.repeat(99)+'🟣'},{text:'Kod ٢'},{text:'Sala 1'},
      {text:'Hasło'},{text:'konto'},{text:'Dane prywatne'},{text:'Mail test@example.org'},
      {state:'selected'},{ops:['click']},{id:'o01'},{id:'n00'},{id:'n003'},{id:'n161'},{id:graphic.id},{box:graphic.box}]){
    bad.push({nodes:[graphic,{...label,...fix}]})
  }
  for(const fix of [{state:'heading focused'},{ops:['click']},{text:'Opis'},{id:'o01'}])
    bad.push({nodes:[label,{...graphic,...fix}]})
  for(const fix of bad){
    const screen={...view,...fix}
    assert.equal(validTask(task,screen,true),false,JSON.stringify(fix))
    assert.throws(()=>prepare70({...input,screen}))
    for(const args of [id,word])assert.throws(()=>invoke({...input,screen},'read_local',args))
  }
  for(const flag of ['agent70','features101','localRead106'])
    assert.throws(()=>invoke({...input,[flag]:false},'read_local',id))
})

test('earlier word, empty screen and single graphic contracts keep their own shapes',()=>{
  const run=(nodes,args)=>invoke({...input,screen:{...view,nodes}},'read_local',args)
  for(const [nodes,args] of [[[],{}],[[],word],[[graphic],id],[[label],word]])
    assert.deepEqual(JSON.parse(run(nodes,args).step),{op:'read_local',...args})
  for(const [nodes,args] of [[[],id],[[graphic],word],[[label],id]])assert.throws(()=>run(nodes,args))
  const request={...input,screen:{...view,nodes:[],ops:['read_local','vision']}}
  assert.deepEqual(JSON.parse(invoke(request,'vision',{}).step),{op:'vision'})
})
