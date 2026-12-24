import { deviceConflict } from './audio-proof.mjs'
import { planMatches, planMissing, scaleMatches, scaleMissing } from './plan-proof.mjs'
import { createRealtimeBudget } from './rt-budget.mjs'
import { spokenSize } from './spoken-size.mjs'
import { sourceMatches, labHistory } from './lab-screen.mjs'

// Keep exact observations for validation and comparison. Supply separate,
// pronounceable quantities only to the real-time voice adapter.
export function forSpeech(name, value) {
  if (value.unavailable) return value
  if (name === 'volume') {
    const filter = {
      all: 'Tryb Nie przeszkadzać jest wyłączony. Ten filtr nie ogranicza powiadomień.',
      priority: 'Tryb Nie przeszkadzać jest włączony. Filtr dopuszcza tylko priorytetowe przerwania.',
      none: 'Tryb Nie przeszkadzać jest włączony. Filtr blokuje wszystkie przerwania.',
      alarms: 'Tryb Nie przeszkadzać jest włączony. Filtr dopuszcza tylko alarmy.',
      unknown: 'Nie udało się ustalić, czy tryb Nie przeszkadzać jest włączony.',
    }
    return { ...value, dnd: filter[value.dnd] ?? filter.unknown }
  }
  if (name === 'network' && value.transport === 'none') return {
    ...value, observation: 'Android nie widzi aktywnej sieci. Przyczyna nieznana. Można sprawdzić Wi-Fi.',
  }
  if (name === 'outputs') return {
    ...value, observation: (value.other ? 'Jest też inne, nierozpoznane wyjście. ' : '') +
      'Nie wiadomo, które wyjście jest używane ani kto słyszy dźwięk. Nie można zagwarantować prywatności.',
  }
  if (name === 'time_plan' || name === 'scale_plan' || name === 'mailbox' || name === 'screen') return {
    status: value.status, summary: value.summary, ...(value.slots ? { slots: { ...value.slots } } : {}),
  }
  if (name === 'storage' || name === 'memory') {
    const { available_gb, total_gb, ...exact } = value
    return { ...exact, available_spoken: spokenSize(value.available_bytes),
      total_spoken: spokenSize(value.total_bytes) }
  }
  if (name !== 'storage_fit' || value.status !== 'ok') return value
  const difference = value.available_bytes - value.required_bytes
  const verdict = value.fits ? 'Tak, wystarczy miejsca.' : 'Nie, zabraknie miejsca.'
  const margin = difference === 0 ? 'Nie zostanie zapas.' :
    (difference > 0 ? 'Wolne miejsce po zapisaniu to ' : 'Brakujące miejsce to ') +
      spokenSize(Math.abs(difference)) + '.'
  return { ...value, summary: verdict + ' Potrzebne miejsce to ' +
      spokenSize(value.required_bytes, true) + '. ' + margin }
}

// Scope evidence to one question. Buffer only the short device pilot answer.
// No transcript, audio or raw sensor values are included in measurements.
export function deviceVoice({ emit, end, metric, practice, inspectCall, inspectAnswer, requestPlanRepair }) {
  const meter = createRealtimeBudget(Number.MAX_SAFE_INTEGER)
  let turn = 0, info, started, playback, pending, spent
  const readings = new Map(), calls = new Map()
  const history = labHistory()
  function reset() {
    pending = { audio: [], bytes: 0, transcript: '', call: false, peak: 0 }
  }
  reset()
  function record(outcome) {
    if (!info) return
    const elapsed = started == null ? null : Math.round(performance.now() - started)
    metric({ ...info, outcome, elapsedMs: elapsed,
      microUsd: practice ? 0 : meter.spent - spent })
    info = undefined
  }
  function answer(event, batch, doneAt, priced) {
    const current = info
    const source = readings.get('mailbox') ?? readings.get('screen')
    const plan = readings.get('time_plan') ?? readings.get('scale_plan') ?? source
    if (batch.bytes) {
      current.firstMs = Math.round(batch.first - started)
      current.firstAttemptMs ??= current.firstMs
      current.lastPcmMs = Math.round(batch.last - started)
      current.bufferMs = Math.round(doneAt - batch.first)
      current.peak = batch.peak
      current.audioMs = Math.round(batch.bytes / 48)
    }
    const checkAt = performance.now()
    const text = batch.invalid || batch.call ? '' : batch.transcript
    const usable = !!batch.peak && !!text.trim()
    const conflict = usable && deviceConflict(text, readings)
    const hasSummary = ['ok', 'sum', 'impossible', 'need_data', 'empty', 'ambiguous', 'denied', 'changed'].includes(plan?.status) &&
      typeof plan.summary === 'string' && !!plan.summary.trim()
    current.planMissing = !current.planUsed && usable && planMissing(text)
    if (!current.planUsed && usable && scaleMissing(text)) current.scaleMissing = true
    if (current.planUsed) {
      const matches = current.planKind === 'scale' ? scaleMatches : planMatches
      current.planVerified = usable && hasSummary && matches(plan.summary, text)
    }
    if (source) current.sourceVerified = usable && hasSummary && sourceMatches(source.summary, text)
    else if (usable && history.repeats(text)) current.sourceVerified = false
    current.verifyMs = Math.round((performance.now() - checkAt) * 1000) / 1000
    const rejected = !usable || conflict || current.planMissing || current.scaleMissing ||
      current.planVerified === false || current.sourceVerified === false
    if (rejected) {
      // Settle even an unwanted tool call or a rejected answer before any
      // repair. The controller may close or invalidate this turn synchronously.
      emit({ type: 'usage', usage: event.usage })
      if (current !== info) return
      if (priced && usable && !conflict && hasSummary && !current.planRepair && requestPlanRepair) {
        current.planRepair = true
        let accepted = false
        try { accepted = requestPlanRepair() === true } catch {}
        if (accepted || current !== info) return
        current.planRepair = false
      }
    }
    // At most one observation per completed turn. The original discarded
    // attempt never enters QA or the buffer of the replacement response.
    inspectAnswer?.(turn, structuredClone(readings), text)
    if (current !== info) return
    if (rejected) return end('evidence')
    emit({ ...event, bufferedAudio: Buffer.concat(batch.audio).toString('base64') })
  }
  function incoming(event) {
    const { type } = event
    if (type === 'speechStart') {
      record('interrupted')
      reset()
      readings.clear()
      calls.clear()
      started = playback = undefined
      spent = meter.spent
      info = { turn: ++turn, reads: [], responses: 0,
        planUsed: false, planVerified: null, planMissing: false, planRepair: false }
    } else if (type === 'speechEnd') {
      started = performance.now()
    } else if (type === 'audio') {
      if (!info || started == null) throw Error()
      const data = Buffer.from(event.data, 'base64')
      pending.bytes += data.length
      if (pending.bytes > 22 * 48000 || pending.audio.length >= 4096) throw Error()
      for (let i = 0; i < data.length; i += 2)
        pending.peak = Math.max(pending.peak, Math.abs(data.readInt16LE(i)))
      pending.audio.push(data)
      pending.last = performance.now()
      pending.first ??= pending.last
      return
    } else if (type === 'transcript') {
      if (event.invalid) pending.invalid = true
      else pending.transcript += event.text
      return
    } else if (type === 'call') {
      pending.call = true
      // A time result authorizes speech only, including during a repair.
      // Wait for done to charge the batch, without forwarding a single call.
      if (info?.planUsed || info?.sourceTool) return
      calls.set(event.id, event.name)
      inspectCall?.(turn, event.name, event.args)
    } else if (type === 'done' || type === 'usage') {
      // The controller accounts for late cancelled usage in its session
      // total. Only completed responses can be assigned to this turn.
      if (type === 'done') {
        if (!info) throw Error()
        const doneAt = performance.now()
        const priced = meter.settle(event.usage)
        ++info.responses
        const batch = pending
        reset()
        if (info.planUsed || info.sourceTool || (!batch.call && batch.bytes)) return answer(event, batch, doneAt, priced)
      }
    }
    emit(event)
  }
  return {
    incoming,
    reading(name) {
      const current = info, at = performance.now()
      return value => {
        if (!current || info !== current) return
        current.reads.push({ name, ms: Math.round(performance.now() - at), available: !value.unavailable })
      }
    },
    result(id, value) {
      const name = calls.get(id)
      if (!name) throw Error()
      calls.delete(id)
      if (name === 'mailbox' || name === 'screen') {
        info.sourceTool = name
        history.remember(value.summary)
      }
      if (name === 'time_plan' || name === 'scale_plan') {
        if (!info || info.planUsed) throw Error()
        info.planUsed = true
        info.planKind = name === 'time_plan' ? 'time' : 'scale'
        readings.set(name, structuredClone(value))
      } else readings.set(name, value)
      return forSpeech(name, value)
    },
    forward() {
      if (info) info.forwardMs ??= Math.round(performance.now() - started)
    },
    drain(id) { playback = id },
    played(id) { if (playback === id) record('played') },
    close(reason) { reset(); readings.clear(); calls.clear(); history.clear(); record(reason ?? 'stop') },
  }
}
