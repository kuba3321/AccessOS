import {test} from 'node:test'
import assert from 'node:assert/strict'
import {compute} from './compute.mjs'
import {safePlanHistory} from './plan.mjs'

const run = (tool, args) => compute(tool, JSON.stringify(args))
const calc = (expression,unit='number') => run('calculate',{expression,unit})
const clock = (start,minutes) => run('shift_clock',{minutes,start})
const date = (start,days) => run('shift_date',{days,start})

test('Polish numbers use exact arithmetic, parentheses and conventional precedence',()=>{
  for(const [expr,result] of [
    ['0.1+0,2','zero przecinek trzy'], ['1/3*3','jeden'], ['1/-8','minus zero przecinek jeden dwa pięć'],
    ['-0+0','zero'],['3+5*2','trzynaście'],['(3+5)*2','szesnaście'],['1/100000','zero przecinek zero zero zero zero jeden'],
    ['1000+12000','trzynaście tysięcy'],['-(-2+1)','jeden'],['900000-2','osiemset dziewięćdziesiąt dziewięć tysięcy dziewięćset dziewięćdziesiąt osiem']
  ]) assert.equal(calc(expr),'Wynik to '+result+'.')
})

test('currency morphology includes teens and rejects fractions of a grosz',()=>{
  for(const [expr,result] of [
    ['1.01*1','jeden złoty i jeden grosz'],['12.12*1','dwanaście złotych i dwanaście groszy'],
    ['22.24*1','dwadzieścia dwa złote i dwadzieścia cztery grosze'],['-1.10*1','minus jeden złoty i dziesięć groszy'],
    ['50-(13.30+34.50)','dwa złote i dwadzieścia groszy']
  ]) assert.equal(calc(expr,'PLN'),'Wynik to '+result+'.')
  assert.equal(calc('5/8','PLN'),null)
})

test('no code evaluation, ambiguous tokens, malformed arguments or silent truncation',()=>{
  for(const expr of ['1234567','0.0000001','1/3','1/0','1/(2-2)','1+','2(3)','1e3','1 2',
    '1.0.0','1,0,0','','x','()','1=2','3**2','1/2;','0x11','7'.repeat(100),[],null]) {
    assert.equal(calc(expr),null,String(expr))
  }
  assert.equal(compute('toString','{}'),undefined)
  assert.equal(compute('calculate','{"unit":"number","expression":"3","expression":"5"}'),null)
  assert.equal(compute('calculate','{"unit":"number","expression":"3","__proto__":""}'),null)
  assert.equal(compute('shift_date','{"start":"2025-12-11","days":null}'),null)
})

test('civil times do not imply reading the current phone clock',()=>{
  for(const [start,minutes,spoken] of [
    ['06:00',15,'szósta piętnaście'],['06:00',-15,'piąta czterdzieści pięć'],
    ['00:01',-2,'dwudziesta trzecia pięćdziesiąt dziewięć poprzedniego dnia'],
    ['23:59',3,'zerowa zero dwa następnego dnia'],['01:30',30,'druga zero zero']
  ])assert.equal(clock(start,minutes),'Po przeliczeniu czasu wychodzi '+spoken+'.')
  for(let i=0;i<24;i++)assert.ok(safePlanHistory({answer:clock('00:00',60*i)}))
  for(const [start,n] of [['1:20',1],['24:00',0],['00:60',0],['00:00',1.8],['01:00',-1441]])assert.equal(clock(start,n),null)
})

test('calendar checks leap days, year boundaries, dates normalized by JS and range',()=>{
  assert.equal(date('2000-03-01',-1),'Po przeliczeniu daty wychodzi wtorek, dwudziesty dziewiąty lutego dwutysięcznego roku.')
  assert.equal(date('2022-12-31',1),'Po przeliczeniu daty wychodzi niedziela, pierwszy stycznia dwa tysiące dwudziestego trzeciego roku.')
  for(const [start,n] of [['2000-01-01',-1],['2099-12-31',1],['2024-01-01',3661],['2024-02-30',0],['2023-02-29',0],['2024-12-32',0],['2025-13-02',0]])assert.equal(date(start,n),null)
})
test('clock and date accept integral tokens only, not floating point rounding artifacts',()=>{
  for(const n of ['1e-500','1.00000000000000000001','2.0','-1.0','4e1','[2]','"two"']){
    assert.equal(compute('shift_clock','{"start":"02:01","minutes":'+n+'}'),null,n)
    assert.equal(compute('shift_date','{"days":'+n+',"start":"2026-03-01"}'),null,n)
  }
})
test('unverified numeric literals are not calculations',()=>{
  for(const expr of ['5','-1.1','-0','(9)','-(2)','( 1 )','3,25','+56']) assert.equal(calc(expr),null,expr)
})
