import {test} from 'node:test'
import assert from 'node:assert/strict'
import {prepare70} from './plan.mjs'
import {assertOffered70} from './registry70.mjs'
import {screenAction,ownerEvent106} from './capabilities.mjs'

const app='x12345678_Ogrod'
const request=(nodes,ops,hybrid=false)=>({
  owner106:true,agent70:true,features101:true,history:[],voices:['local'],text:'Sprawdź widok.',
  task:{id:'a'.repeat(32),seq:1,tools:['app_'+app]},
  ...(hybrid?{image106:true,hybrid149:true}:{}),
  screen:{app,nodes,ops,dialog:false,image:hybrid?'/9j/2Q==':'',trail:[],phase:{next:'',context:[]}}
})
const list={id:'n01',role:'RecyclerView',text:'',state:'',box:[0,0,1000,800],ops:['down','up']}
const row={id:'n02',role:'TextView',text:'Rośliny',state:'parent=n01',box:[50,100,900,300],ops:['click']}
const pager={...list,role:'ViewPager',ops:['left','right']}
const icon={box:[80,130,140,200],value:'Liść'}
const call=(name,args)=>({name,args:JSON.stringify(args)})

function check(input,accepted,denied){
  const body=prepare70(input)
  assert.deepEqual(body.tools.map(t=>t.function.name).sort(),Object.keys(accepted).sort())
  for(const [name,args] of Object.entries(accepted)){
    const proposal=call(name,args)
    assert.ok(assertOffered70(body,proposal),name)
    const result=screenAction(proposal,input.screen,input.task,input)
    assert.ok(ownerEvent106(input,result),name)
    assert.equal(JSON.parse(result.step).op,name)
  }
  for(const [name,args] of Object.entries(denied)){
    const proposal=call(name,args)
    assert.throws(()=>assertOffered70(body,proposal),name)
    assert.throws(()=>screenAction(proposal,input.screen,input.task,input),name)
  }
  return body
}

const tree={abort:{},wait:{},back:{},down:{id:list.id},up:{id:list.id},click:{id:row.id},done:{id:row.id}}
const denied={click:{id:list.id},down:{id:row.id},done:{id:list.id},home:{},long:{id:row.id}}
test('ordinary OWNER navigation only describes operations from the current offer',()=>{
  const body=check(request([list,row],['wait','back']),tree,{...denied,tap:icon})
  assert.doesNotMatch(body.messages[0].content,/\b(?:tap|vision|read_image|defer|progress|suwaka)\b/u)
  check(request([pager],[]),{abort:{},left:{id:pager.id},right:{id:pager.id}},{back:{},wait:{},up:{id:pager.id}})
})

test('a control proposal is bound to the exact control and cannot carry over to a reading',()=>{
  const toggle={...row,state:'checked=false',role:'Switch',ops:['toggle']}
  const slider={...row,id:'n03',text:'Rozmiar pola',role:'SeekBar',ops:['progress'],
    state:'range=0.0..10.0 current=4.0 step=1.0',box:[50,400,900,550]}
  const input={...request([toggle,slider],[]),controls106:true}
  const change={toggle:{id:toggle.id},progress:{id:slider.id,value:'6'}}
  check(input,{...change,abort:{},done:{id:toggle.id}},{toggle:{id:slider.id},progress:{id:toggle.id,value:'6'}})
  const passive=request([{...toggle,ops:[]}],[])
  check(passive,{abort:{},done:{id:toggle.id}},change)
})

test('an image consent request without a readable node offers no done or gesture',()=>{
  const input={...request([],['vision']),image106:true}
  const body=check(input,{abort:{},vision:{}},{tap:icon,done:{id:row.id}})
  assert.doesNotMatch(body.messages[0].content,/\bdone\b/u)
})

test('hybrid retains offered container actions, native navigation, bounded visual selection and readings',()=>{
  const input=request([list,row],['wait','back','read_chart','tap'],true)
  check(input,{...tree,tap:icon,read_image:{answer:'Liść',box:icon.box},read_chart:{value:'Słupki',box:list.box}},
    {...denied,swipe_up:icon,vision:{}})
  for(const box of [[1,1,20,20],[0,0,1000,1000]])
    assert.throws(()=>screenAction(call('tap',{...icon,box}),input.screen,input.task,input))
  const both={...input.screen,nodes:[list,row,{...row,id:'n03',text:'Widok'}]}
  const narrowed=prepare70({...input,screen:both})
  assert.ok(!narrowed.tools.some(t=>t.function.name==='tap'))
  assert.doesNotMatch(narrowed.messages[0].content,/\btap\b/u)
  assert.deepEqual(JSON.parse(narrowed.messages[2].content[0].text).ops,['wait','back','read_chart'])
  assert.ok(both.ops.includes('tap'))
  assert.throws(()=>screenAction(call('tap',icon),both,input.task,{...input,screen:both}))
  const third={...row,id:'n04',text:'Drzewa',box:[50,400,900,550]}
  const oneClear={...input,screen:{...both,nodes:[...both.nodes,third]}}
  const hit=call('tap',{...icon,box:[80,420,140,500]})
  assert.ok(assertOffered70(prepare70(oneClear),hit))
  assert.ok(ownerEvent106(oneClear,screenAction(hit,oneClear.screen,oneClear.task,oneClear)))
  assert.throws(()=>screenAction(call('tap',icon),oneClear.screen,oneClear.task,oneClear))
})

test('a passive WebView cannot acquire its native sibling’s click or any tap',()=>{
  const web={...row,role:'WebView',id:'n03',box:[0,850,1000,990],state:'',ops:[]}
  const input=request([list,row,web],['wait','back'],true)
  check(input,{...tree,read_image:{answer:'Liść',box:web.box}},{...denied,click:{id:web.id},tap:icon})
  assert.throws(()=>prepare70(request([list,row,web],['tap'],true)))
  assert.throws(()=>prepare70(request([web,{...row,state:'parent=n03'}],[],true)))
})

test('a later hybrid observation cannot restore earlier steps or advance from navigation',()=>{
  const first=request([list,row],['wait','back','tap'],true)
  const later={...first,planning104:true,task:{...first.task,seq:2,tools:[...first.task.tools,'app_clock']},
    screen:{...first.screen,nodes:[list],ops:['back'],phase:{next:'clock',context:['Odczytaj widok.']}}}
  const read_image={answer:'Liść',box:icon.box}
  check(later,{abort:{},back:{},down:{id:list.id},up:{id:list.id},read_image},
    {tap:icon,click:{id:row.id},wait:{},read_chart:{value:'Słupki',box:list.box}})
  const event=screenAction(call('read_image',read_image),later.screen,later.task,later)
  assert.equal(JSON.parse(event.step).advance,'clock')
  assert.equal(ownerEvent106(later,{type:'step',step:'{"op":"back","advance":"clock"}'}),false)
})
