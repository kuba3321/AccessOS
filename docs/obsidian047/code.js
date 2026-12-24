function screens() {
  const bg='#0D0D0F', fg='#F8F8FA', sub='#BCBBC2', warm='#FFB7AE', panel='#19191C', line='#36363C'
  const pages = []
  let elements
  function page(name){ elements=[]; pages.push({name,elements}) }
  function box(name,x,y,w,h,r,c){elements.push({name,x,y,w,h,r,c})}
  function label(name,value,y,size=17,c=fg,left=24,width=342,align='CENTER',medium=false) {
    elements.push({name,value,x:left,y,w:width,h:Math.ceil(size*1.28),size,c,align,medium})
  }
  function header(){label('Mila','Mila',35,26,fg,24,180,'LEFT',true);label('Połączenie','Online',43,15,fg,240,126,'RIGHT',true)}
  function wave(heights,y) {
    heights.forEach((h,i)=>box('Sygnał '+(i+1),136+18*i,y-h/2,10,h,5,'#DCDCE2'))
  }
  function action(value,y,fill=fg,x=24,width=342,h=64) {
    box(value,x,y,width,h,23,fill)
    label('Etykieta',value,y+(h-24)/2,18,fill===panel?fg:bg,x,width,'CENTER',true)
  }
  function link(value,y) {
    label('Akcja',value,y,17,fg,32,280,'LEFT',true)
    label('Dalej','›',y-4,23,sub,318,32,'RIGHT')
  }
  function end() {
    box('Tło zakończenia',24,728,342,72,24,warm)
    box('STOP',98,757,14,14,3,bg)
    label('Etykieta','Zakończ rozmowę',752,19,bg,125,218,'LEFT',true)
  }
  function section(value,y=38) {label('Nagłówek',value,y,23,fg,24,342,'LEFT',true)}
  page('01  Gotowość')
  header()
  wave([11,14,17,20,17,14,11],173)
  label('Tytuł','Tu Mila',260,38,fg,24,342,'CENTER',true)
  label('Pomoc','Dotknij środka ekranu.',320,17,sub)
  action('Mów',382,fg,78,234,72)
  label('Zgoda','Rozmowa po potwierdzeniu',484,15,sub)
  ;['Głos Mili','Sprawdź telefon','Rozmawiaj bez internetu','Co potrafi Mila?','Ustawienia i połączenie'].forEach((a,i)=>link(a,548+i*54))
  const states=[
    ['02  Rozpoczęcie','Mikrofon wyłączony','Naciśnij Mów, żeby zacząć',[11,14,17,20,17,14,11]],
    ['03  Mikrofon','Słucham','Możesz mówić',[14,41,87,36,64,83,17]],
    ['04  Rozumienie','Analizuję','Już sprawdzam',null],
    ['05  Odczyt','Wykonuję','Sprawdzam szczegóły',null],
    ['06  Odpowiedź','Odpowiadam','Możesz mi przerwać',[16,44,71,91,36,48,20]],
    ['07  Przerwanie','Wstrzymano','Możesz mówić',null],
    ['08  Błąd','Nie udało się','Sprawdź połączenie',[10,10,10,10,10,10,10]]
  ]
  for (const [name,heading,detail,levels] of states) {
    page(name);header()
    if(levels)wave(levels,305)
    else if(heading==='Wstrzymano')for (const x of [172,208])box('Pauza',x,289,10,32,5,fg)
    else {
      const positions=heading==='Analizuję'?[[0,-36],[31,18],[-31,18]]:[[-26,7],[0,-9],[26,1]]
      positions.forEach(([x,y],i)=>box('Punkt '+(i+1),190+x,300+y,10,10,5,[fg,sub,'#808087'][i]))
    }
    label('Etap',heading,465,heading.length>13?28:36,heading==='Nie udało się'?warm:fg,24,342,'CENTER',true)
    label('Wskazówka',detail,525,17,sub)
    if(name.startsWith('02'))action('Mów',644,fg,78,234,72)
    end()
  }
  page('09  Głos Mili')
  section('Głos Mili')
  action('STOP',28,warm,256,110,52)
  label('Aktywny','Głos rozmowy. Elara.',115,20,fg,24,342,'LEFT',true)
  label('Pomoc','Odsłuch działa bez internetu.',154,16,sub,24,342,'LEFT')
  action('Odczytaj głosy i moje wybory',204,panel)
  action('Sprawdź głosy na serwerze',284)
  section('Rozmowa online',390)
  ;['Elara','Hekate','Lira'].forEach((n,i)=>action(n,452+i*85,panel))
  page('10  Próbki')
  section('Tylko do odsłuchu')
  label('Opis','12 nagrań do porównania brzmienia.',104,16,sub,24,342,'LEFT')
  ;['Ciepłe i spokojne','Dojrzałe i głębokie','Jasne i energiczne','Miękkie i pogodne','Neutralne i wyraźne'].forEach((a,i)=>link(a,190+75*i))
  action('STOP',720,warm)
  page('11  Ustawienia')
  section('Ustawienia')
  label('Sekcja','Rozmowa',120,19,sub,24,342,'LEFT',true)
  ;['Głos Mili','Połączenie Mili','Ogranicz ruch podczas rozmowy','Domyślny asystent','Mikrofon','Prywatność i informacje'].forEach((a,i)=>link(a,183+i*72))
  page('12  Parowanie')
  section('Połączenie Mili')
  label('Sekcja','Kod jednorazowy',121,19,fg,24,342,'LEFT',true)
  label('Instrukcja','Wpisz kod z okna „Połącz Milę”.',171,17,sub,24,342,'LEFT')
  label('Instrukcja','Masz pięć minut i pięć prób.',202,17,sub,24,342,'LEFT')
  action('•   •   •   •      •   •   •   •',258,panel)
  ;['Rozpoznawanie głosu i tekst','Głos ElevenLabs'].forEach((v,i)=>{
    box('Pole zgody',24,390+i*71,24,24,4,line)
    label('Zakres',v,390+i*71,17,fg,62,300,'LEFT')
  })
  action('Sprawdź połączenie i zapisz',612)
  action('Wróć do ustawień',694,panel)
  return pages
}

async function importObsidian(){
const root=figma.currentPage
if(root.children.some(n=>n.name==='AccessOS · Obsidian · 0.4.7'))throw new Error('Plansza już istnieje na tej stronie.')
const pages=screens()
for(const style of ['Regular','Medium'])await figma.loadFontAsync({family:'Roboto',style})
const paint = c=>[{type:'SOLID',color:{r:parseInt(c.slice(1,3),16)/255,g:parseInt(c.slice(3,5),16)/255,b:parseInt(c.slice(5,7),16)/255}}]
const board=figma.createFrame()
board.name='AccessOS · Obsidian · 0.4.7'
board.resize(1776,2838)
board.x=root.children.filter(n=>n!==board).reduce((v,n)=>Math.max(v,n.x+n.width+120),0)
board.fills=paint('#25252A')
const texts=[]
for(let i=0;i<pages.length;i++){
 const page=pages[i], x=60+(i%4)*422, y=86+Math.floor(i/4)*925
 const frame=figma.createFrame()
 board.appendChild(frame)
 frame.resize(390,836)
 frame.x=x;frame.y=y;frame.name=page.name
 frame.cornerRadius=32;frame.fills=paint('#0D0D0F')
 for(const e of [{name:'Ekran',value:page.name,size:19,c:'#E0E0E6',x,y:y-38,w:390,align:'LEFT',medium:true,outer:true}].concat(page.elements)){
   const n=e.value?figma.createText():figma.createRectangle()
   const dest=e.outer?board:frame
   dest.appendChild(n)
   if(e.value){
     n.fontName={family:'Roboto',style:e.medium?'Medium':'Regular'}
     n.fontSize=e.size
     n.characters=e.value
     n.textAutoResize='HEIGHT'
     n.resize(e.w,n.height)
     n.textAlignHorizontal=e.align
     texts.push(n)
   }else{
     n.resize(e.w,e.h);n.cornerRadius=e.r
   }
   n.name=e.name;n.fills=paint(e.c);n.x=e.x;n.y=e.y
 }
}
figma.viewport.scrollAndZoomIntoView([board])
return {screens:pages.length,texts:texts.length,overflow:texts.filter(n=>n.height>n.fontSize*1.6).length}
}

importObsidian().then(result => {
  figma.closePlugin('Obsidian · ' + result.screens + ' ekranów, ' + result.texts + ' etykiet. Sprawdź zawijanie tekstu w ' + result.overflow + ' miejscach.')
}).catch(error=>figma.closePlugin(error.message))
