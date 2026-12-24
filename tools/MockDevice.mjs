// Offline only. Input energy advances fixed scenarios. No speech recognition.
// All readings and the two size comparisons really cross the Android bridge.
import { readFileSync } from 'node:fs'
import { QWEN_MODEL } from '../bridge/qwen-rt.mjs'
import { deviceReadNames } from '../bridge/device-registry.mjs'
import { recording, usage } from './MockVoice.mjs'

const samples = JSON.parse(readFileSync(new URL('./voice-samples.json', import.meta.url), 'utf8'))
const sequence = [
  [['battery', 'storage', 'network'], ['power']],
  [['volume', 'outputs', 'bluetooth']],
  [['storage_fit']],
  [['storage_fit']],
  [['device', 'system', 'memory', 'apps']],
  [['clock', 'wifi', 'permissions']],
]
function check(ok) { if (!ok) throw Error() }

export function mockDevice(log, contradict = false) {
  function socketFactory() {
    const socket = new EventTarget()
    socket.readyState = 1
    let serial = 0, index = -1, step, speaking = false, silence = 0, elapsed = 0
    const pending = new Map()
    let clip
    function event(type, payload = {}) {
      if (socket.readyState === 1)
        socket.dispatchEvent(new MessageEvent('message', { data: JSON.stringify({ type, ...payload }) }))
    }
    function respond() {
      check(!pending.size)
      const id = 'r' + ++serial
      event('response.created', { response: { id } })
      const group = sequence[index][step++]
      if (group) {
        const output = group.map((name, i) => {
          const args = name !== 'storage_fit' ? {} : index === 2 ? { size_gb: 6.5, count: 1 } : { additional_count: 2 }
          const call = { id: id + '_' + i, status: 'completed', type: 'function_call',
            call_id: id + '_c' + i, name, arguments: JSON.stringify(args) }
          pending.set(call.call_id, name)
          event('response.function_call_arguments.done', { response_id: id, item_id: call.id,
            call_id: call.call_id, name, arguments: call.arguments })
          return call
        })
        event('response.done', { response: { id, status: 'completed', usage: usage(0), output } })
        return
      }
      const transcript = samples['v-' + clip]
      const data = recording(clip)
      event('response.audio_transcript.delta', { response_id: id, delta: transcript })
      for (let i = 0; i < data.length; i += 4800)
        event('response.audio.delta', { response_id: id, delta: data.subarray(i, i + 4800).toString('base64') })
      event('response.audio_transcript.done', { response_id: id, transcript })
      event('response.done', { response: { id, status: 'completed', usage: usage(Math.ceil(data.length / 3840)),
        output: [{ type: 'message', status: 'completed', role: 'assistant', content: [{ type: 'audio', transcript }] }] } })
    }
    function listen(audio) {
      const buf = Buffer.from(audio, 'base64')
      elapsed += 40
      if (elapsed < 750 || (!speaking && index + 1 >= sequence.length)) return
      let energy = 0
      for (let i = 0; i < buf.length; i += 2) energy += buf.readInt16LE(i) ** 2
      if (energy / (buf.length / 2) > 600 ** 2) {
        silence = 0
        if (!speaking) {
          index++
          speaking = true
          step = 0
          clip = ['trip', 'music', null, null, 'system', 'switch'][index]
          event('input_audio_buffer.speech_started', { item_id: 's' + index })
        }
      } else if (speaking && (silence += 40) >= 1000) {
        speaking = false
        event('input_audio_buffer.speech_stopped', { item_id: 's' + index })
        respond()
      }
    }
    function accept({ type, session, audio, item }) {
      if (type === 'session.update') {
        const expected = [...deviceReadNames, 'storage_fit', 'time_plan', 'scale_plan', 'finish_conversation']
        if (session.tools.some(t => t.function.name === 'screen')) expected.push('screen', 'mailbox')
        check(session.tools.length === expected.length && expected.every(name => session.tools.some(t => t.function.name === name)))
        event('session.updated', { session: { ...session, model: QWEN_MODEL } })
      } else if (type === 'input_audio_buffer.append') listen(audio)
      else if (type === 'conversation.item.create') {
        check(item.type === 'function_call_output' && pending.has(item.call_id))
        const name = pending.get(item.call_id)
        pending.delete(item.call_id)
        const v = JSON.parse(item.output)
        check(!v.unavailable)
        if (contradict && name === 'battery') {
          clip = v.percent === 1 ? 'false2' : 'false1'
          log('contradiction_injected')
        }
        if (name === 'network') check(v.airplane && !v.validated && v.transport === 'none')
        if (name === 'wifi') check(v.state === 'off')
        if (name === 'permissions') check(v.microphone && !v.camera && !v.contacts && !v.location)
        if (name === 'storage_fit') {
          const count = index === 2 ? 1 : 3
          check(v.status === 'ok' && v.count === count && v.size_mb === 6500 &&
            v.required_bytes === count * 6500000000 && v.fits === (v.available_bytes >= v.required_bytes))
          clip = v.fits ? 'fits' : 'lacks'
          log('verified_' + count + '_' + clip)
        }
      } else if (type === 'response.create') respond()
      else throw Error()
    }
    socket.send = raw => queueMicrotask(() => {
      if (socket.readyState !== 1) return
      try { accept(JSON.parse(raw)) }
      catch { log('mockError'); event('error') }
    })
    socket.close = () => { socket.readyState = 3 }
    queueMicrotask(() => event('session.created', { session: { model: QWEN_MODEL } }))
    return socket
  }
  return { socketFactory }
}
