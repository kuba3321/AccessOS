# AccessOS 0.4.7 · Obsidian i rozmowa

25 grudnia 2026 · **Podpisany pilot. Odbiór szybkości, jakości Flash i Samsunga pozostaje otwarty.**

[APK](../../wydania/AccessOS-0.4.7.apk) · [Test na Galaxy](../../docs/Samsung047.md) · [Decyzje i wycofanie](../../docs/adr/0017-obsidian.md) · [Obsidian](../../docs/Obsidian047.md) · [12 ekranów](../../docs/obsidian047/Obsidian047.svg)

Pakiet pl.accessos.pilot, wersja 0.4.7, numer 20, minSdk 28, targetSdk 36. Apksigner potwierdził v2. SHA-256 pliku wydania i zainstalowanego APK jest identyczne.

```
7127F3C1030B38DE2F05E93D626CA099B12D6A324D97A206ECC2984E95BB6AE4
```

Cloud Run w Warszawie kieruje 100% ruchu do mila-00017-quh. Limit HTTP wynosi 200 s, limit rozmowy 180 s. Klucze są w Secret Managerze, na telefonie jest poświadczenie parowania. Po parowaniu ścieżka głosu nie potrzebuje pośrednika na PC. Stanowisko pomiarowe korzystało z PC do uruchomienia emulatora i podania próbek. Nie było fizycznego Samsunga, próby z wyłączonym komputerem ani testów TalkBacka.

## Co słychać na urządzeniu

Materiały prywatne pozostają lokalnie. Poniżej są kompletne próby po zgodzie na rozpoczęcie, od naciśnięcia Mów, bez cięć i skracania ciszy. Wideo i dźwięk rejestrowano osobno. Początki mogą się różnić o kilka klatek. W katalogu są też oryginalne MP4, WAV, osobne kanały wejścia i wyjścia oraz zdarzenia JSON. Nie nagrywano etapu wpisywania kodu. [Informacja przed zgodą](Informacja.png) · [Powrót po awarii](PoAwarii.png) · [Głosy](Glosy.png)

Na jednorazowym AOSP 36 AccessOS_Cloud047 bez kont wykorzystano próbki polskiej mowy syntetycznej w wirtualnym mikrofonie. Wykonano prawdziwe połączenia Scribe, Qwen3.8 Flash, ElevenLabs Flash v2.5 i odczyty Androida. Komunikaty oczekiwania i pomiary systemowe odtwarza telefon. Operator uruchamiał sesję, a w dwóch próbach dotknął STOP lub wyłączył sieć. Urządzenie po próbach usunięto z użycia, APK odinstalowano i emulator zamknięto.

| Nagranie | Przebieg i wynik |
|---|---|
| [Końcowa rozmowa](Final-z-dzwiekiem.mp4) · [audio](Final.wav) | Osiem wypowiedzi. Korekta z miejsca na baterię, 100%, nawiązanie do ładowania, wyjaśnienie tęczy, „Poczekaj”, krótsze wyjaśnienie, Bluetooth włączony, 2 + 3 = 5, koniec. Android potwierdził poziom 100, status ładowania 2 i Bluetooth 1. Przy 34 s słychać nakładanie przed przerwaniem. Pytanie o Bluetooth przy końcu odpowiedzi zostało obsłużone. |
| [Po przywróceniu sieci](Liczby-z-dzwiekiem.mp4) · [audio](Liczby.wav) | Pięć wypowiedzi. Kolejne wyniki 5, 10, 20 są prawidłowe. Po zmianie tematu na baterię błędne „Nie mam podglądu stanu baterii”. Następnie prawidłowe zakończenie. |
| [STOP](Dotyk-z-dzwiekiem.mp4) | Rozpoczęte słowo ucięte. Do końca nagrania brak dalszego głosu. |
| [Utrata sieci](Awaria-z-dzwiekiem.mp4) | Głosowa informacja awaryjna jeszcze w trakcie pytania, powrót na ekran startowy, przywrócenie sieci i nowa sesja powyżej. |
| [Wcześniejsza próba](Obsidian-z-dzwiekiem.mp4) | Utrata połączenia po około 41 s przy 40 s limicie Cloud Run. Zmieniono limit. |
| [Druga próba](Rozmowa-z-dzwiekiem.mp4) | Sesja przeżyła minutę, ale pytanie o Bluetooth nie dostało odpowiedzi. Wynik rozpoznania przy końcu odtwarzania odrzucała ochrona przed echem. Poprawiono rozpoznawanie kontynuacji po ustaniu głosu i powtórzono w próbie końcowej. |

Wcześniejsze uruchomienie skryptu nie doczekało się widoku głównego przed startem rejestracji. Poprawiono oczekiwanie. Nie wliczamy tego zdarzenia do pomiarów. Brak surowych transkrypcji z usługi celowo ogranicza diagnozę błędów mowy. Odmowa podania baterii mogła wynikać z instrukcji o braku podglądu telefonu obok instrukcji użycia read_phone. Po wykryciu dodano lokalną zmianę i test kontraktu. Żadna z tych obserwacji nie dowodzi przyczyny. Nowej instrukcji nie wdrożono ani nie zmierzono z modelem. Po teście została jedna tura dzienna. Pełne odtworzenie wymaga całego kontekstu.

## Pomiary słyszalne

W WAV na kanałach wejścia i wyjścia zastosowano okna 20 ms i próg RMS 30 w skali PCM16, z ręcznym rozdzieleniem zapowiedzi i głosu po odsłuchu. Czasy są przybliżone. Wliczamy oczekiwanie na wykrycie końca, drogę do dostawców, walidację, lokalne zapowiedzi i start odtwarzania. Bez aparatury akustycznej nie jest to pomiar przy uchu użytkownika.

| Pytanie | Koniec mowy, s | Początek odpowiedzi, s | Różnica, s |
|---|---:|---:|---:|
| Final · bateria | 5,24 | 10,52 | 5,28 |
| ładowanie | 14,16 | 17,74 | 3,58 |
| tęcza | 26,30 | 31,62 | 5,32 |
| krócej | 38,72 | 43,78 | 5,06 |
| Bluetooth | 53,16 | 56,86 | 3,70 |
| 2 + 3 | 65,66 | 70,96 | 5,30 |
| Liczby · 2 + 3 | 4,40 | 8,10 | 3,70 |
| razy dwa | 11,76 | 15,44 | 3,68 |
| jeszcze raz razy dwa | 21,76 | 25,78 | 4,02 |
| bateria, błędna odmowa | 31,18 | 34,64 | 3,46 |

- **Dziewięć użytecznych odpowiedzi, mediana 4,02 s**, zakres 3,58–5,32 s. Cel 3 s niespełniony. Dla wszystkich dziesięciu odpowiedzi z odmową mediana 3,86 s. Nie wliczono przerwanego dotykiem początku, poleceń sterujących, awarii ani poprzednich buildów.
- **Gotowość po potwierdzeniu** w czterech sesjach 1,281 / 1,156 / 1,141 / 1,031 s, mediana 1,15 s. Znacznik gotowości aplikacji od wejścia z informacją i czasem na potwierdzenie miał medianę 17,53 s. To nie jest pomiar zimnego startu z przycisku Samsunga.
- **Głosowe przerwanie** od 34,40 do 35,86 s zajęło około 1,46 s. Od końca polecenia 0,94 s. W logach cancel_ms=0 opisuje tylko pracę po decyzji. Jedna próba nie wystarcza do wyznaczenia mediany. Wymagany szybszy sygnał lokalny niezależny od pełnego rozpoznania. Przy prywatnym odczycie mikrofon do chmury jest osłonięty, należy korzystać z dotyku.
- **STOP** od wysłania dotyku w 9,219 s do ostatniej ramki 9,40 s około 181 ms. Próg RMS 100 wskazuje 161 ms. Obejmuje opóźnienie sterowania ADB. Brak spóźnionego odtworzenia w tej jednej próbie. Nie jest to dowód gwarancji.
- [Metryki serwera](metrics.json) z prób wersji 0.4.7. W 19 planach mediana pierwszego fragmentu Qwen 1800 ms, pełnego żądania serwera 2552 ms. W 12 syntezach mediana pierwszej porcji 260 ms. Przy 28 częściowych wynikach ASR mediana 926 ms. Przy 29 ostatecznych wynikach mediana po zatwierdzeniu 150 ms. Nie sumować różnych rozkładów. Brak podstaw do p95.

## Trafność i mowa

[Ocena każdej pary](../../docs/Score047.md) · [Analiza 0.4.6 i narzędzi](../../docs/Reason047.md) · [Dane](benchmark.jsonl) · [Rozpoznawanie](../../docs/ASR047.md)

50 nowych zadań w 10 historiach po 5 tur. Oba modele dostały tę samą historię wzorcową, narzędzia i instrukcje. 100 realnych wywołań Qwen International przez testową kopię kodu serwera. Flash osiągnął 33/50 ścisłych, 42/50 po ocenie sensu, Max 46/50 i 50/50. W odczytach Androida 16/21 i 21/21. Mediana pełnego wyniku na tym stanowisku 1167 i 1166 ms. Ocena parafraz z widoczną nazwą modelu. Po ujawnieniu zestaw służy wyłącznie do regresji. Próg 90% osiągnął tylko Max. Dziesięć rozmów głosowych po pięć wypowiedzi na wydaniu nie zostało wykonanych. Telefon korzysta nadal z Flash.

Na tych samych 43 nagraniach Scribe miał 39 pełnych zgodności, Qwen ASR 26, Vosk 17. Klucz ElevenLabs skutecznie rozpoznawał mowę. Użytkownik może odmówić lub wycofać odrębną zgodę na mikrofon w chmurze. Zaakceptowanie tekstu lub syntezy jej nie zastępuje. Test wirtualnego mikrofonu nie rozstrzyga zachowania sprzętowego echa ani poziomu zakłóceń.

## Koszty i profile

Dzienny licznik pilota po próbach 25 grudnia czasu Warszawy wynosił **119/120 tur, 807/3000 znaków, 380/900 sekund rezerwacji Scribe**. Kwota według zużycia tokenów Qwen 0,302005 USD, w tym 0,294005 USD za benchmark i 0,007999 USD za 19 planów. Synteza zgłosiła 405 jednostek, bez braków dziennych. Miesiąc razem z wcześniejszymi próbami to 239/600 tur, 1755/6000 znaków, 380/3600 s, 880 zgłoszonych jednostek i dwa starsze braki rozliczenia. Scribe w teście 43 próbek liczony osobno, 78,43 s sygnału. Przy cenach poniżej sygnał testu to około 0,0048 USD, rezerwacja 380 s odpowiada 0,0232 USD, a 807 znaków 0,0323 USD. To orientacyjny ekwiwalent, bez rozliczenia planu, zaokrągleń, Cloud Run, budowania, składowania, transferu i podatków. Nie jest to rachunek. Nie zmieniano abonamentu ani limitów Qwena i syntezy.

Założono 30 dni, 100 znaków odpowiedzi i 12 sekund Scribe na interakcję. Przy dłuższych sesjach używać rzeczywistego czasu i długości tekstu. Stawki [ElevenLabs](https://elevenlabs.io/pricing/api) przyjęte do scenariusza to 0,22 USD/h ASR i 0,04 USD/1000 znaków Flash. Średnia dla [Flash](https://docs.qwencloud.com/models/qwen3-8-flash) i [Max](https://docs.qwencloud.com/models/qwen3-8-max) z wykonanej próby. Przed zmianą trzeba sprawdzić realne saldo konta i taryfę.

| Profil orientacyjny | Tury/miesiąc | Znaki | Scribe | Flash z głosem, USD | Max z głosem, USD |
|---|---:|---:|---:|---:|---:|
| 30 dziennie | 900 | 90 000 | 3 h | 4,63 | 9,18 |
| 100 dziennie | 3000 | 300 000 | 10 h | 15,43 | 30,61 |
| 300 dziennie | 9000 | 900 000 | 30 h | 46,28 | 91,84 |

Żaden profil nie jest aktywny. Obecny limit syntezy przy tych założeniach wystarczy na ok. 60 tur miesięcznie. Odczyty lokalne mogą obniżyć liczbę znaków. Rekomendacja to kontrolowany test Max w pełnej rozmowie przed zmianą ustawień stałych.

## Wykonanie i recenzje

- Agent asr47, 29276fd. Serwer WebSocket, obsługa Scribe i wariant porównawczy Qwen, rezerwacje, ograniczenia i testy. Superpowers i oficjalna dokumentacja. Recenzja argumentów obliczeń i dat.
- Agent reason47, 57d68f0. Narzędzia deterministyczne, historia, walidacja, test porównawczy i ocena. Superpowers i dokumentacja dostawcy. Recenzja powtórnych wyników końcowych Scribe.
- Agent obsidian47, c9cc028. Kotlin, Android Views, stany, animacja, dostępność, lokalny projekt. Obejrzał oba nagrania i użył Kombai Gallery. Brak autoryzacji prywatnej sesji Kombai. Wtyczka Figma odczytała starszy projekt i utworzyła pusty plik. Limit Starter uniemożliwił zapis. Dostępny lokalny importer. Recenzja ochrony bufora mikrofonu.
- Koordynator. Integracja aplikacji i serwera, zgody, osłona pomiarów, zakładka lektury, konfiguracja chmury, próby API i Androida, odsłuch oraz korekty. Usługi Qwen i ElevenLabs były wywoływane przez API. Samo działanie API nie potwierdza użycia wtyczki. Bez instalacji systemów analitycznych i bez publikacji.
- 394 testy JVM, 263 testy serwera w pilocie i 264 po lokalnej zmianie instrukcji. Lint bez błędów, 13 ostrzeżeń. Nie potwierdzono płynności 120 Hz, obsługi sprzętowych słuchawek, wznowienia lektury w akustyce pomieszczenia ani sterowania bocznym przyciskiem. Priorytety kolejnej próby to szybsze przerwanie, czas do pierwszego słowa, bateria po zmianie tematu i pełny scenariusz Galaxy.
