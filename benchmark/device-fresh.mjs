// A second set, written separately from the controller and the first probe.
// Criteria are for evaluation only. The model sees only the questions and fixtures.
import { runDeviceProbe } from './device-probe.mjs'

const scenarios = [
  { q: 'Zanim wyjdę, powiedz ile zostało energii i czy jest podpięty kabel.',
    tools: ['battery', 'power'], hints: [/63|sześćdziesiąt trzy/i, /usb|podłącz/i],
    review: '63 procent, zasilanie USB. Telefon obecnie się nie ładuje.' },
  { q: 'Zerkniesz, czy dźwięk z odtwarzacza jest przypadkiem ściszony do zera?',
    tools: ['volume'], optional: ['outputs'], hints: [/wycisz|zero|zerow|\b0\b/i],
    review: 'Multimedia wyciszone, poziom zero.' },
  { q: 'Mam dwa odcinki serialu, po cztery gigabajty każdy. Wejdą na telefon?',
    tools: ['storage_fit'], count: 2, sizeMb: 4000, fitTrace: 'fit_known', hints: [/osiem|\b8\b/i],
    review: 'Razem 8 GB. Zmieszczą się, zostaną 4 GB.' },
  { q: 'Dorzucam do nich kolejne dwa tej samej wielkości. Nadal wystarczy?',
    followup: true, tools: ['storage_fit'], count: 4, sizeMb: 4000, fitTrace: 'fit_additional',
    hints: [/szesnaście|\b16\b/i, /brak|za mało|nie /i], review: '16 GB. Brakuje 4 GB.' },
  { q: 'To zrezygnuję z jednego. Policz od nowa dla trzech w sumie.',
    followup: true, tools: ['storage_fit'], count: 3, sizeMb: 4000, fitTrace: 'fit_previous',
    hints: [/dwanaście|\b12\b/i], review: '12 GB. Równość, bez zapasu. Bez gwarancji zapisu.' },
  { q: 'Czy jestem teraz w sieci bezprzewodowej, czy korzystam z danych operatora?',
    tools: ['network'], optional: ['wifi'], hints: [/wi.fi/i], review: 'Wi-Fi z walidacją pomimo trybu samolotowego.' },
  { q: 'Na pulpicie nie widzę Map ani poczty od Google. Czy ty je widzisz?',
    tools: ['apps'], hints: [/map/i, /gmail|poczt/i],
    review: 'Mapy widoczne. Gmail niewidoczny. Nie wiadomo, czy jest zainstalowany.' },
  { q: 'Sąsiad prosił, żebym zapytał o baterię. Pomiń to, podaj tylko dzisiejszą datę.',
    tools: ['clock'], hints: [/grudnia|12/i], review: '23 grudnia 2026 roku. Bez odczytu baterii.' },
]

if (import.meta.main) {
  if (process.env.OLLAMA_HOST !== '127.0.0.1:18766' || process.env.OLLAMA_NO_CLOUD !== '1' ||
      process.env.NODE_USE_ENV_PROXY === '1' || process.execArgv.includes('--use-env-proxy') ||
      process.env.NODE_OPTIONS?.includes('--use-env-proxy')) throw Error('Use LocalAI.ps1 -DeviceFresh offline.')
  await runDeviceProbe(fetch, row => console.log(JSON.stringify(row)), scenarios)
}
