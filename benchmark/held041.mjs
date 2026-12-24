// Held out from the 041 implementation. Classification only, no Android data.
import {route} from '../bridge/navigation.mjs'
const trials = [
  ['battery','Mam jeszcze dużo prądu w baterii? Ile dokładnie procent?'],
  ['android','Przypomnij, numer której wersji Androida widzi ta komórka.'],
  ['storage','Czy możesz odczytać, ile mam wolnej przestrzeni na aplikacje?'],
  ['abort','A w kalendarzu co za dzień mi się wyświetla?'],
  ['abort','Odpowiedz, ile zostało baterii w moich słuchawkach.']
]
for (const [i,[expected,q]] of trials.entries()) {
  const field=await route(q,AbortSignal.timeout(6000))
  console.log(JSON.stringify({id:i+1,expected,field,correct:field===expected}))
}
