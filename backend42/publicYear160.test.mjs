import {test} from 'node:test'
import assert from 'node:assert/strict'
import {ownerTask106,ownerEvent106,screenAction} from './capabilities.mjs'

const app='x12345678_Ogrod'
const task={id:'a'.repeat(32),seq:1,tools:['app_'+app]}
const box=[30,50,500,130]
const node=(text,props={})=>({id:'n01',text,state:'',role:'TextView',ops:[],box,...props})
const frame=nodes=>({app,nodes,image:'/9j/2Q==',dialog:false,ops:['read_chart'],trail:[],phase:{next:'',context:[]}})
const admit=(...nodes)=>ownerTask106(task,frame(nodes),false,true,false,false,false,true)
function reading(text,nodes=[],hybrid149=true,op='read_image'){
  const screen=frame(nodes)
  const input={task,screen,owner106:true,image106:true,agent70:true,features101:true,hybrid149}
  const args=JSON.stringify({box,[op==='read_image'?'answer':'value']:text})
  return ownerEvent106(input,screenAction({name:op,args},screen,task,input))
}

test('only a whole public year label extends the hybrid reading, never a control',()=>{
  for(const label of ['Rok 1900','YEAR: 2099','Rok:１９９９','Styczeń 2000','Września: 2026',
    'październik 2001','December:2025','MARCH 1998']){
    assert.ok(admit(node(label)),label)
    assert.ok(reading(label,[node(label)]),label)
    assert.ok(reading(label,[],true,'read_chart'),label)
    assert.throws(()=>reading(label,[],false),label)
    assert.equal(admit(node(label,{ops:['click']})),false,label)
    assert.equal(admit(node(label,{state:'disabled'})),false,label)
  }
  for(const label of ['2026','Rok 1899','year 2100','2025 rok','Maj2025','Maj 2025 opis','Kod 2026'])
    assert.throws(()=>reading(label),label)
  assert.throws(()=>reading('2026',[node('Rok'),node('2026',{id:'n02'})]))
})

test('four digits in one label require a non-identifying context even outside a measurement',()=>{
  for(const label of ['Rok 2026','July 2026','2026','Wynik 4567','A1B2C3D4','A１B２C３D４','12.34 km']){
    assert.ok(admit(node(label)),label)
    for(const text of ['Nazwisko','Birthdate','Kod','ID','SMS']){
      const context=node(text,{id:'n02'})
      assert.equal(admit(context,node(label)),false,label)
      assert.equal(admit(node(label),context),false,label)
    }
  }
  for(const text of ['Rok 2026','12.34 km'])assert.throws(()=>reading(text,[node('Nazwisko')]))
})

test('ordinary decimal measures with units remain readable without relaxing bare codes',()=>{
  for(const text of ['12.34 km','Cena 123.45 zł','45,67 °C','3 kg','0.25 m','12 345,67 km']){
    assert.ok(admit(node(text)),text)
    assert.ok(reading(text),text)
  }
  for(const text of ['12.34','Kod 12.34 km','Trasa 123456 km'])assert.throws(()=>reading(text),text)
})
