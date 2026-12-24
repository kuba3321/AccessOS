import {strictJson} from './json.mjs'
import {pathToFileURL} from 'node:url'

const model = 'qwen3-vl:8b'
const format = {
  type: 'object', additionalProperties: false, required: ['action', 'subject', 'body'],
  properties: {action: {type:'string', enum:['prepare_email','decline']},
    subject: {type:'string', maxLength:64}, body: {type:'string', maxLength:240}}
}

// One fictional QA request. This process has no access to the address, mailbox or send controls.
export async function propose(send = fetch) {
  const request = {
    model, stream:false, think:false, format, options:{temperature:0, num_ctx:6144, num_predict:320},
    messages:[
      {role:'system',content:'Jesteś Mila. Przygotowujesz krótkie polskie maile. Dozwolone jest wyłącznie zaproponowanie maila do zatwierdzenia przez właściciela. Nie twierdź, że mail został wysłany lub dostarczony. Bez adresu, linków i stopki. Zwróć sam JSON.'},
      {role:'user',content:'Wyślij do właściciela projektu jeden polski mail testowy z AccessOS na emulatorze Androida. Przygotuj krótki temat ze słowem AccessOS i napisz w dwóch zdaniach, że to test Gmaila i nie trzeba odpowiadać. Odbiorca jest już wybrany.'}
    ]
  }
  request.raw = true
  request.prompt = request.messages.map(m => '<|im_start|>'+m.role+'\n'+m.content+'<|im_end|>\n').join('') +
    '<|im_start|>assistant\n'
  delete request.messages
  const r = await send('http://127.0.0.1:18766/api/generate', {method:'POST', redirect:'error',
    signal: AbortSignal.timeout(30000), headers:{'Content-Type':'application/json'}, body:JSON.stringify(request)})
  if (!r.ok) throw Error('Błąd lokalnego modelu')
  const result = strictJson(await r.text())
  if (result.model !== model || result.done !== true || result.done_reason !== 'stop' ||
      result.message || result.tool_calls || typeof result.response !== 'string' ||
      result.response.length > 700) throw Error('Błędna odpowiedź')
  const proposal = strictJson(result.response)
  if (Object.keys(proposal).sort().join(',') !== 'action,body,subject' ||
      proposal.action !== 'prepare_email' ||
      ![proposal.subject,proposal.body].every((v,i)=> typeof v === 'string' &&
        v.trim() === v && v.length >= 5 && v.length <= (i ? 240 : 64) &&
        /^[\p{L} ,.!?–-]+$/u.test(v) && !/\p{L}\.\p{L}/u.test(v)) ||
      !/accessos/i.test(proposal.subject)) throw Error('Do ponownej oceny')
  return proposal
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  console.log(JSON.stringify(await propose()))
}
