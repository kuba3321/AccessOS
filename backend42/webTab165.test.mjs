import {test} from 'node:test'
import assert from 'node:assert/strict'
import {prepare70} from './plan.mjs'
import {ownerTask106,ownerEvent106,screenAction} from './capabilities.mjs'
import {assertOffered70} from './registry70.mjs'

const app='x12345678_Ogrod'
const root={id:'n01',role:'WebView',state:'',text:'',ops:[],box:[0,0,1000,950]}
const strip={...root,id:'n02',role:'View',state:'parent=n01',box:[0,10,1000,100]}
const selected={id:'n03',role:'Tab',state:'parent=n02 selected',text:'Rośliny',ops:[],box:[10,20,300,90]}
const tab={...selected,id:'n04',state:'parent=n02',text:'Drzewa',ops:['click'],box:[330,20,600,90]}
const withheld={...tab,id:'n05',text:'Kwiaty',ops:[],box:[650,20,920,90]}
const input=(nodes,hybrid=true,alias=app)=>({
  owner106:true,agent70:true,features101:true,history:[],voices:['local'],text:'Sprawdź widok.',
  task:{id:'b'.repeat(32),seq:1,tools:['app_'+alias]},
  ...(hybrid?{image106:true,hybrid149:true}:{}),
  screen:{app:alias,nodes,ops:[],dialog:false,image:hybrid?'/9j/2Q==':'',trail:[],phase:{next:'',context:[]}}
})
const proposal=id=>({name:'click',args:JSON.stringify({id})})
const choose=(request,call)=>screenAction(call,request.screen,request.task,request)

const host175={...root,ops:['up','down']}
const line175={...strip,role:'TextView',text:'Szlak w lesie'}
const scroll175=(name,id=root.id)=>({name,args:JSON.stringify({id})})
test('a hybrid document offers only its current vertical directions by WebView host id',()=>{
  for(const ops of [['up'],['down'],['up','down']]){
    const request=input([{...host175,ops},line175])
    const body=prepare70(request)
    assert.deepEqual(body.tools.map(t=>t.function.name).sort(),['abort','done','read_image',...ops].sort())
    for(const name of ops){
      const call=scroll175(name)
      assert.ok(assertOffered70(body,call))
      const event=choose(request,call)
      assert.deepEqual(JSON.parse(event.step),{op:name,id:root.id})
      assert.ok(ownerEvent106(request,event))
      assert.throws(()=>choose(request,scroll175(name,line175.id)))
    }
    for(const name of ['click','right','left','tap','vision','up','down'].filter(op=>!ops.includes(op)))
      assert.throws(()=>choose(request,scroll175(name)))
  }
})

test('a scrolling host cannot acquire tabs, form fields, a second scroller or another grant',()=>{
  const plain=input([host175],false)
  assert.throws(()=>prepare70(plain))
  assert.throws(()=>choose(plain,scroll175('up')))
  assert.throws(()=>prepare70(input([host175],true,app+'_WebView')))
  const request=input([host175])
  for(const change of [{owner106:false},{hybrid149:false},{image106:false},{gesture127:true},
    {screen:{...request.screen,image:''}},{screen:{...request.screen,ops:['tap']}}])
    assert.throws(()=>prepare70({...request,...change}))
  for(const nodes of [
    [host175,strip,selected,tab],[host175,strip,selected],[host175,strip,withheld],
    [host175,{...line175,ops:['click']}],[host175,{...line175,state:'',ops:['down']}],
    ...['Button','EditText','SearchField','Switch','ToggleButton','CheckBox','RadioButton','SeekBar',
      'NumberPicker','Spinner','Slider','OCR','WebView','ListView','RecyclerView','ScrollView']
      .map(role=>[host175,{...line175,role}]),
    ...['editable','masked','write_only','checked=true','range=0..10'].map(state=>[host175,{...line175,state}]),
    ...['disabled','interactive','focused','parent=n02'].map(state=>[{...host175,state},line175]),
    ...[['click'],['up','down','right'],['down','up'],['down','down']].map(ops=>[{...host175,ops}]),
    [{...host175,role:'MyWebView'}],[{...host175,text:'Twoje konto'}],[host175,{...line175,text:'Hasło'}]
  ])assert.throws(()=>prepare70(input(nodes)))
})

test('a hybrid web tab uses the ordinary click contract, only on the offered ID',()=>{
  const request=input([root,strip,selected,tab,withheld])
  const body=prepare70(request)
  const click=body.tools.find(t=>t.function.name==='click')
  assert.deepEqual(click.function.parameters.properties.id.enum,[tab.id])
  assert.ok(assertOffered70(body,proposal(tab.id)))
  const event=choose(request,proposal(tab.id))
  assert.deepEqual(JSON.parse(event.step),{op:'click',id:tab.id})
  assert.ok(ownerEvent106(request,event))
  for(const node of [root,strip,selected,withheld]){
    assert.throws(()=>assertOffered70(body,proposal(node.id)))
    assert.throws(()=>choose(request,proposal(node.id)))
  }
  const tap={name:'tap',args:JSON.stringify({value:'Drzewa',box:tab.box})}
  assert.throws(()=>assertOffered70(body,tap))
  assert.throws(()=>choose(request,tap))
  assert.throws(()=>prepare70({...request,screen:{...request.screen,ops:['tap']}}))
})

test('web tab actions need a passive ancestry, one selected sibling and an authorized hybrid grant',()=>{
  const nodes=[root,strip,selected,tab]
  assert.ok(prepare70(input([root,{...selected,state:'parent=n01 selected'},{...tab,state:'parent=n01'}])))
  const plain=input(nodes,false)
  assert.equal(ownerTask106(plain.task,plain.screen),false)
  assert.throws(()=>choose(plain,proposal(tab.id)))
  assert.throws(()=>prepare70(input(nodes,true,app+'_WebView')))
  for(const bad of [
    [root,strip,tab], [root,strip,{...selected,state:'parent=n01 selected'},tab],
    [root,strip,selected,tab,{...withheld,state:selected.state}],
    [root,strip,{...selected,ops:['click']},tab],
    [root,strip,selected,{...tab,text:selected.text.toUpperCase()}],
    [root,strip,selected,tab,{...root,id:'n05'}],
    [root,strip,selected,tab,{...withheld,state:'parent=n01',ops:['click']}],
    [root,{...strip,role:'Button'},selected,tab],
    [root,{...strip,ops:['down']},selected,tab],
    [root,{...strip,state:'parent=n09'},selected,tab],
    [root,{...strip,state:'parent=n02'},selected,tab],
    ...[{role:'Button'},{state:'parent=n02 disabled'},{state:selected.state},{text:''},{text:'a'.repeat(49)},
      {text:'Zaloguj'},{ops:['click','down']},{ops:['right']}].map(change=>[root,strip,selected,{...tab,...change}])
  ])assert.throws(()=>prepare70(input(bad)))
})

test('a web tab must stay within its projected ancestors and clear of siblings',()=>{
  // Wire60 can order the offered target before its container.
  assert.ok(prepare70(input([tab,strip,selected,root])))
  for(const nodes of [
    [root,strip,selected,{...tab,state:''}],
    [root,{...strip,state:''},selected,tab],
    [root,{...strip,box:[0,10,1000,970]},selected,tab],
    [root,strip,selected,{...tab,box:[330,20,600,110]}],
    [root,strip,{...selected,box:[10,5,300,90]},tab],
    [root,strip,selected,{...tab,box:selected.box}],
    [root,strip,selected,tab,{...withheld,box:tab.box}],
    [root,strip,selected,tab,{...withheld,role:'TextView',state:'parent=n01',box:[500,70,900,130]}]
  ]){
    const request=input(nodes)
    assert.equal(ownerTask106(request.task,request.screen,false,true,false,false,false,true),false)
    assert.throws(()=>prepare70(request))
    assert.throws(()=>choose(request,proposal(tab.id)))
  }
})

test('the projected menu cannot gain a thirteenth tab, even without an action',()=>{
  const tabs=Array.from('ABCDEFGHIJKLM',(text,i)=>({
    ...(i===0?selected:tab),id:'n'+String(10+i),text,box:[i*70,20,i*70+60,90]
  }))
  assert.ok(prepare70(input([root,strip,...tabs.slice(0,12)])))
  tabs[12].ops=[]
  assert.throws(()=>prepare70(input([root,strip,...tabs])))
})
