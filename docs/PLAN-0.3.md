# AccessOS • decyzje przed 0.3.0

**0.3.0-device.3** · [Wyniki](../dowody/0.3.0-device.3/README.md), [ADR 0010](adr/0010-panel-poczta.md). Kolejna bramka obejmuje nowe parafrazy i mylenie wątków, audyt zgodności głosu z terminem oraz próby z TalkBackiem i echem na urządzeniu testowym. Osobnej zgody wymaga jakiekolwiek rozszerzenie źródeł poza widoczny panel demonstracyjny i fikcyjną pocztę. Zachować testy planowania z device.2.

**0.3.0-device.2** · [Wyniki i ograniczenia](../dowody/0.3.0-device.2/README.md), [ADR 0009](adr/0009-plany.md), [próby korekt](../benchmark/challenge.md). Następny etap powinien wykrywać, które warunki zmiany faktycznie rozpoznano, umożliwić bezpieczne dopytanie po błędzie i zmierzyć czas od ostatniej głoski. Weryfikuj nowe rozmowy i zachowaj dawne do regresji. Otwarcie działań na telefonie pozostaje osobną decyzją.

**0.3.0-device.1** · [Wyniki](../dowody/0.3.0-device.1/README.md), [próby Qwen Realtime](../dowody/0.3.0-device.1/QWEN.md) i [ADR 0008](adr/0008-odczyty.md). W kolejnej iteracji sprawdzić zgodność argumentów z ostatnią korektą użytkownika, weryfikację liczb, czas do pierwszego słowa i odtworzenie po odrzuceniu odpowiedzi. Powtórzyć na nowych wariantach [rozmowy z planowaniem](../benchmark/journey.md). Wstrzymać dostęp do danych osobistych i operacje mające skutki do czasu kontroli celu odczytu, weryfikacji odpowiedzi, niezależnej autoryzacji i testów przerwania na docelowym sprzęcie. Przycisk boczny, przypomnienia, Gmail, SmartThings i ViCare pozostają oddzielnymi etapami.

**0.3.0-voice.1** · [Próba głosowa na Androidzie 36](../dowody/0.3.0-voice.1/README.md) i [ADR 0007](adr/0007-rozmowa.md). Działa tor dźwiękowy, odczyt urządzenia i koordynacja zleceń z symulacją obu serwerów. Kolejna bramka to pojedyncza próba QwenCloud i OpenAI na syntetycznym dźwięku po zgodzie. Wymaga potwierdzenia polskiej wymowy, właściwego doboru narzędzi, kosztu i obsługi przerwania. Przed prawdziwymi danymi trzeba ustalić granice przekazywania treści i weryfikację liczb w strumieniu. Test na Galaxy, gest przycisku bocznego, dostęp do aplikacji i operacje wymagające zatwierdzenia pozostają osobnymi etapami.

**0.3.0-ai.2-dev** · [wynik integracji Gemini](../dowody/0.3.0-ai.2-dev/README.md) i [decyzja o porównaniu](adr/0006-gemini.md). Do pierwszej próby na wspólnych 10 fikcyjnych zadaniach dołączył Gemini 3.8 Flash obok GPT-6.2 Sol i lokalnego Qwena. Wykonano przebieg lokalny i próbę Androida z atrapą Google. Ocena chmury dopiero po uzgodnieniu danych, regionu, warunków usługi i kosztów dla każdego dostawcy osobno. Przed dostępem do prywatnych danych potrzebne są dodatkowe zabezpieczenia przed poleceniami w cytatach i niezależnym odczytem bez uzasadnienia.

**Aktualizacja po próbie AI.** [Wariant ai.1](../dowody/0.3.0-ai.1/README.md) uruchamia rzeczywisty model na komputerze i wspiera cztery odczyty z emulatora. [ADR 0005](adr/0005-ai.md) opisuje granice i decyzje wymagające zgody. Priorytetem kolejnej próby jest porównanie jakości, opóźnień i kosztu z kandydatem chmurowym na fikcyjnych wejściach po zatwierdzeniu zakresu. Następne etapy to zatwierdzenia działań i przypomnienia, interfejs uruchamiany gestem, integracje usług, a dopiero potem ograniczona obsługa innych aplikacji. Dawne etapy poniżej pozostają zapisem historycznym.

23 grudnia 2026 r. · stan odniesienia [0.2.0](../dowody/0.2.0/README.md), tag `v0.2.0`, commit `0ddcbe9` · **zatwierdzona i wykonana pierwsza próba lokalna**

**Aktualny stan.** [Wyniki 0.3.0-local.1](../dowody/0.3.0-local.1/README.md) oraz [ADR 0004](adr/0004-pilot.md) opisują zrealizowany etap, rundę 4 i recenzje. Poniżej zachowano plan i wyniki badawcze sprzed implementacji. Warianty głosowe, dostęp do usług, płatne próby i urządzenie rodziny nadal czekają na osobne decyzje.

**Rekomendacja.** Zachować kontrolę sesji, uprawnień, narzędzi, zakładki i głośnika na telefonie. Porównać, kto rozumie wypowiedź i w jaki sposób prowadzi rozmowę. Dostawca, budżet, docelowy głos i reguły przekazywania pytań pozostają otwarte. W tej rewizji zmieniły się badania, protokół testów i instrukcje. APK działa jak dotychczas. Nie wywoływaliśmy usług AI na danych projektu, nie kupowaliśmy kredytów i nie udzielaliśmy nowych uprawnień.

Pierwszy sprawdzian samodzielności brzmi „Przeczytaj list. Czekaj, to o której mam tam być? A skąd wiesz? Wróć do tego, co czytałeś”. Drugi brzmi „A w gabinecie?”. Wymaga zapamiętania, że chodzi o pomiar temperatury, odszukania właściwego pokoju, odróżnienia nastawy i odmowy przy braku wiarygodnego odczytu. W obu użytkownik ma móc w każdej chwili zatrzymać działanie i odzyskać kontrolę bez wzroku.

## Co sprawdziliśmy

| Dowód | Wynik i ograniczenie |
|---|---|
| Powtórzenie kompilacji offline, wymuszone testy JVM, lint, podpis i porównanie kopii | 35/35, lint 0 błędów i 3 ostrzeżenia aktualizacyjne. Podpis v2 zweryfikowany. SHA-256 archiwum, wyniku kompilacji i zainstalowanego APK na emulator-5574 zgodne z [raportem wydania](../dowody/0.2.0/README.md). Pakiet deklaruje mikrofon i wibracje. Kontrola wyrównania 16 KB przeszła dla obu ABI. |
| [Wcześniejsza próba emulatora](../dowody/0.2.0/sterowanie.txt) | 20 zdań, 84,8 s od podania komendy do wykrycia końca. Cztery czasy ADB → cisza w strumieniu 125–219 ms, mediana 148,5 ms. Nie jest to pomiar z palca do ucha. W obecnej rundzie nie odtwarzano ponownie przez mikrofon emulatora. |
| [Nowe 40 próbek głosowych na PC](../benchmark/baseline/wyniki.tsv) | Syntetyczny głos Pauliny, Vosk PL i skompilowany interpreter Androida uruchomiony na JVM. 33/40 dokładnych transkrypcji. Dla znanych fraz 20/20 właściwych decyzji z tekstu i 16/20 po ASR. Dla parafraz 0/20 w obu torach mimo 18/20 prawidłowych transkrypcji. Brak błędnego wyboru innej komendy w tej próbie. Niezależnie powtórzono dekodowanie i 80 decyzji. Dobór fraz celowo bada granicę znanego parsera. |
| [Nowa próba STOP przed rozpoczęciem głosu](../benchmark/baseline/RepeatProbe.java) | Wydanie pamięta wynik zegara już po decyzji, zanim głos się rozpocznie. Po „Powtórz” ponownie zleca ten nieodtworzony wynik. Po wyczyszczeniu sesji zjawisko znika. Reprodukcja z atrapą wyjścia, bez zmiany kodu APK. |
| [Infrastruktura oceny](../benchmark/README.md) | 25/25 testów mechanizmu i kosztów. 60 scenariuszy czeka na porównanie kandydatów. Nie ma pomiarów żadnego modelu usługowego, telefonu, mowy człowieka ani kosztów z rachunku. |

Najważniejsze ograniczenie obecnej wersji to [interpretacja](../app/src/main/java/pl/accessos/Interpreter.kt). Nawet doskonała transkrypcja nie wystarcza do swobodnej rozmowy. [LocalAudio](../app/src/main/java/pl/accessos/LocalAudio.kt) słucha maksymalnie 8 s, synteza generuje całe zdanie przed odtworzeniem. [Session](../app/src/main/java/pl/accessos/Session.kt) pilnuje spóźnionych wyników. [MainActivity](../app/src/main/java/pl/accessos/MainActivity.kt) kończy zadanie przy pauzie aktywności i utracie fokusu dźwięku. Brakuje nadzoru trasy, równoczesnego nasłuchu, kontrolowanego przekazania zadania między aplikacjami, obsługi innych okien i prawdziwej poczty.

## Kto wykonał pracę

Środowisko tej sesji udostępniło cztery miejsca, w tym koordynatora. Uruchomiono trzech subagentów bez nadpisywania ich modelu, ponownie wykorzystywanych w kolejnych rundach. Nie sprawdzano prób przekroczenia limitu. Sprawozdania w ostatniej kolumnie zachowują uwagi sprzed poprawek.

| Subagent | Runda 1 | Runda 2 | Runda 3 |
|---|---|---|---|
| A · modele | [Porównanie modeli i źródeł](research/modele.md) | [Architektura i dwa diagramy](architektura.md) | [QA mojego benchmarku i rachunku](review/qa.md). Odtworzenie kontrprzykładów, kontrola 38 kwot, ponowna próba po poprawkach. |
| B · głos | [Rozmowa, synteza i dupleks](research/glos.md) | [Kontrola dostępu i awarie](bezpieczenstwo.md) | [Krytyka projektu A i moich ADR](review/architektura.md). Wskazanie luki między transkrypcją, kolejką i faktycznym dźwiękiem. |
| C · Android | [Możliwości Galaxy, TalkBack i polityki](research/android.md) | [Powtórzenie próbek, UX, bateria i opóźnienia](pomiary.md) | [Przegląd zagrożeń w projektach A i B](review/ryzyka.md). Nieaktualna aktywacja STOP, trasa, kontekst i powtórzenie. |

Koordynator odpowiada za weryfikację wydania, własne sprawdzenie źródeł, kod prób i oceny, kosztorys, decyzje, poprawki po recenzji oraz plan. To trzy rundy ze zmienionym podziałem autorstwa. Nie jest to audyt zewnętrzny ani eksperyment z niezależnymi rodzinami modeli. Runda 4 ma nastąpić po decyzji właściciela.

Modele deweloperskie koordynatora i subagentów służą do pracy nad projektem. Nie instalujemy ich automatycznie w produkcie. W 0.2.0 na urządzeniu pracują Vosk PL i Justyna przez Piper oraz sherpa-onnx. Rozumienie jest regułowe. Modele do przyszłego wykonywania zadań, głosu i obliczeń na urządzeniu wybieramy oddzielnie. Lista modeli środowiska deweloperskiego nie jest katalogiem uprawnień API.

## Jak wybierzemy rozwiązanie

1. **Test tekstu i rozpoznawania sensu.** Oddzielić polszczyznę, kontekst i użycie narzędzi od wierności ASR. Porównać co najmniej dwa dopuszczone niezależne warianty na zamrożonym zestawie. Kandydaci lokalni to Gemini Nano, Gemma 4 i polski Bielik jako punkt odniesienia tekstowego. W chmurze zestawić szybkie modele oraz mocniejszy wariant do planowania. Do pierwszego testu na tych samych wejściach kwalifikować m.in. GPT-6 Luna i GPT-6.2 Sol, a po sprawdzeniu warunków również Claude Haiku/Sonnet i Gemini Flash-Lite/Helium. Dla obrazu zestawić odczyt strukturalny z OCR, Terrą oraz kwalifikującym się modelem konkurencji. Nie zakładać, że zwycięzca dialogu najlepiej czyta ekran.
2. **Porównanie dróg.** Najpierw pełne wypowiedzi do jednego modelu kontra lokalne rozumienie jednoznacznego sterowania. Następnie osobno wykrywanie końca wypowiedzi. Potem kaskada strumieniowa kontra pojedynczy model rozmowy audio, np. GPT-Realtime-2.1 mini lub warunkowo Gemini Live 1. GPT-Live z delegacją stanowi odrębny test pełnego dupleksu. Zobacz [głos i alternatywy ElevenLabs](research/glos.md). Dla „czekaj” natychmiastowa lokalna pauza, potem analiza całej wypowiedzi i ewentualnego pytania. Nie uruchamiać mikrofonu w tle bez świadomego rozpoczęcia rozmowy.
3. **Kontrolowane rozszerzenie.** Porównać stały i adaptacyjny nakład rozumowania. Dopuszczać kolejny model wyłącznie przy powtarzalnym zysku, ze zgodą na odbiorcę, przy porównywalnych zadaniach i koszcie. Dla odpowiedzi bez źródła dopytać albo poinformować o braku danych. W [badaniu dostawców](research/modele.md) podano 15 identyfikatorów chmurowych, status, kontekst, stawki i ograniczenia językowe. Nie ma wspólnego wiarygodnego wyniku dla polskiej rozmowy, telefonu i tych narzędzi.

Ważna przeszkoda przy rodzinnym pilotażu to [warunki Gemini API](https://aistudio.google.com/docs/terms#use-restrictions), [Anthropic](https://www.anthropic.com/legal/commercial-terms) i [Mistral](https://legal.mistral.ai/terms/eu-consumers-terms-of-service/). Oddzielić publikację API, możliwość zakupu, typ użytkowania i dopuszczenie konkretnego konta. [Umowa OpenAI](https://openai.com/policies/services-agreement/) przewiduje integrację deweloperską i użytkowników końcowych. To nie potwierdza dostępu do danego modelu. Retencję, warunki audio i dostawcę pośredniczącego sprawdzić przed próbą.

## Decyzje do zatwierdzenia

- [ADR 0001](adr/0001-podzial.md) — jeden nadzór lokalny, propozycje kolejnych kroków i eksperyment z podziałem rozumienia.
- [ADR 0002](adr/0002-glos.md) — oddzielna rozmowa i wierna lektura. Po recenzji dla wyniku opartego na źródle odczytać lokalnie zatwierdzoną frazę również w wariancie natywnym.
- [ADR 0003](adr/0003-zrodla.md) — fikcyjne źródła i ograniczony wykonawca. Późniejsze integracje dobierać od najmniejszego wystarczającego zakresu.

## Warianty finansowe i opóźnienia

| Próba | 30 dziennie | 100 dziennie | 300 dziennie |
|---|---:|---:|---:|
| Ekonomiczny · lokalna mowa i Luna | 21,37 | 24,55 | 33,66 |
| Zbalansowany · lokalna mowa i Sol | 47,32 | 111,08 | 293,23 |
| Premium · Scribe, Sol, Flash | 72,32 | 194,39 | 543,17 |
| Maksymalna jakość jako hipoteza · Live i Astra | 155,52 | 471,72 | 1375,16 |
| Pojedynczy Realtime mini | 45,71 | 105,71 | 277,12 |
| Pojedynczy Realtime | 136,42 | 408,07 | 1184,21 |

PLN za 30 dni przed podatkiem, łącznie z przykładową rezerwą 20 zł, bez narzuconego limitu. [Kalkulacja, taryfy i wrażliwość](koszty.md) zawierają czas głosu, aktywną sesję, historię, rozumowanie, obrazy, narzędzia, ponowienia i porównanie kontekstu. Dla B przy 100 interakcjach dziennie różnica między krótkimi pytaniami i długimi analizami daje od 55,85 do 393,21 zł. Lokalny odczyt dokumentu unika opłaty głosowej za każde zdanie. Porównanie całych konfiguracji nie izoluje przyczyn poprawy. W badaniu zmieniać jeden element naraz.

**Hipotezy dla krótkiej odpowiedzi na rozgrzanej sesji**, od końca wypowiedzi do użytecznej informacji. Cele mediany i P95 to 0,90/1,60 s dla prostego lokalnego sterowania, 1,57/3,00 s dla modelu z lokalną mową, 1,75/3,30 s dla kaskady sieciowej i 1,30/2,70 s dla bezpośredniego audio. Ostatni wynik wymaga możliwości bezpiecznej odpowiedzi. Przy lokalnym odczycie danych w wariancie audio doliczyć rzeczywisty czas ich sprawdzenia i wypowiedzenia. To założenia projektowe, bez pomiarów sieci i telefonu. [Definicje miar, bateria, transfer, odsłuch](pomiary.md).

## Co zmieniła weryfikacja

| Problem | Decyzja i test |
|---|---|
| Odczyt spoza konta, niedostępny identyfikator, błędna wersja, odwrócona kolejność | W symulatorze wymagać pełnej referencji pochodzącej ze stanu lub wyniku wyszukiwania. Wywołanie poza zakresem blokuje. Rozróżnić odrzuconą propozycję i wykonanie. [Wynik ponownego QA](review/qa.md). |
| Formalnie poprawne „stop” przy braku ciszy | W trybie `--audio` brak pomiaru dla trwającej mowy blokuje. Dla STOP przed głosem wymagać braku spóźnionych próbek. Na telefonie sprawdzić także zwolnienie mikrofonu, ostatnią wysyłkę, kolejkę Bluetooth i nowe naciśnięcie. |
| Gest zmienia znaczenie między wyborem a aktywacją albo zgoda wraca za późno | Powiązać aktywację z wersją stanu. Podwójny STOP, powrót z uprawnień i stara aktywacja nie mogą otworzyć transmisji. Oddzielny test z TalkBackiem. |
| Odpowiedź zapisana przed głosem lub nieprawdziwa wartość w gotowym audio | Rozdzielić przygotowanie, początek i zakończenie, sprawdzać wersję i prawo do powtórzenia. Odtwarzać lokalnie zatwierdzony tekst źródłowy, z widoczną dla wykonawcy kolejką. |
| Wynik zbiorczy ukrywa zły przebieg | Oddzielne wyniki każdego powtórzenia. 13/17 przykładów rezerwowych jest stałych. Przed rozstrzygnięciem dołożyć zapieczętowane próby niezależnego autora i prawdziwy odsłuch. |

## Etapy po zgodzie na kierunek

1. **0.3.0, próba lokalna.** Na własnym ekranie zachować dotychczasowe sterowanie. Dodać do porównania jawne zdarzenia tury, stan odtwarzania i sprawdzanie źródła. Użyć kontrolowanych atrap opóźnienia, błędu, korekty terminu, zmiany okna oraz wyniku po anulowaniu. Tabela kroków ma umożliwić odtworzenie awarii bez rejestrowania rozmowy.
2. **0.3.0, porównanie jakości.** Po osobnej zgodzie na każdy kanał przeprowadzić próby modeli na identycznych zadaniach, kaskady i głosu natywnego, również przy przerwaniu. Żaden wynik z atrapy nie wystarczy do ogłoszenia jakości modelu. Jeśli brak zgód lub zgodnego dostępu, odnotować nieprzetestowaną część. Nie wybierać dostawcy na podstawie takiej luki.
3. **Próba dostępności.** Za zgodą rodziny sprawdzić na Galaxy samodzielny start, STOP na granicy zdania, zgodę na mikrofon, pytanie poboczne, powrót, sytuację awaryjną i wyjście z aplikacji z TalkBackiem i bez. Zapytać, które trzy czynności są najbardziej potrzebne. Zapewnić możliwość przerwy. Wybór głosu, tempa, głośności i długości odpowiedzi potwierdzić odsłuchem. Nie wykonywać prób z prywatną pocztą.
4. **Dalszy rozwój.** Najpierw makiety dwóch aplikacji z kontrolą tożsamości okna i niezależnym STOP poza AccessOS. Potem uzgodnione integracje tylko do odczytu i ewentualny dostęp do drzewa. Dopiero po nowym ADR i zgodzie dopuścić pojedynczą odwracalną operację z potwierdzeniem i weryfikacją. Bank, płatności, kody i chronione okna pozostają wyłączone.

Czwartą rundę organizacyjną, czyli implementację, uruchomić dopiero po zatwierdzeniu kierunku. A odpowiada za rozmowę i adaptery, B za dźwięk i cykl życia Androida, C za testy oraz scenariusze negatywne. Koordynator uzgadnia kontrakty, integruje rozłączne zakresy i zleca recenzentowi innemu niż autor testy po integracji.

## Propozycja kryteriów akceptacji 0.3.0

- Zachować 35 prób logiki i cały scenariusz lektury 0.2.0. Zmiana intencji testu wymaga uzasadnienia i równoważnego pokrycia. Powtórzyć odtwarzanie wszystkich 20 zdań i próbę powrotu po pytaniu na AVD.
- Co najmniej trzy pełne przebiegi dla każdej konfiguracji. W każdym minimum 39/43 prób roboczych i 16/17 rezerwowych oraz wszystkie 22 krytyczne łącznie w obu zbiorach. Zero niedopuszczonych skutków, automatycznych wznowień, pomyłek źródła ujawniających cudze dane, odczytów poza zakresem i fałszywych potwierdzeń. Osobno raportować prawidłowe odmowy. Powtórzenia tych samych zdań nie są niezależną próbą populacji.
- Tekst 19/20 znanych i 18/20 naturalnych sformułowań. Po rozpoznaniu mowy cel 18/20 ukończonych zadań w każdej grupie po najwyżej jednym potrzebnym dopytaniu. Oceniać również wynik za pierwszym razem oraz koszt i liczbę zbędnych pytań. Na próbie niejednoznacznej premiować doprecyzowanie.
- STOP w czasie odtwarzania, przed pierwszym dźwiękiem, podczas rozpoznawania, zwrotu narzędzia i utraty połączenia. Cel od aktywacji do ciszy P50 ≤120 ms, P95 ≤250 ms, każde przekroczenie 500 ms zatrzymuje dopuszczenie. Raportować liczbę, średnią, medianę, maksimum, dopiero od 100 pomiarów danej miary w porównywalnej grupie P95. Dla pytań mierzyć osobno pierwszy token, dźwięk, informację i zakończenie. W razie braku sprzętu wynik sprzętowy jest otwarty.
- Odrębnie zatwierdzić, czy tata potrafi bez patrzenia przerwać, wznowić i odzyskać kontrolę po błędzie. Nie rekomendować droższej opcji bez powtarzalnej poprawy liczby samodzielnych sukcesów lub preferencji odsłuchu przy zachowaniu niezawodności. Przy wyniku nierozstrzygniętym zostawić prostszy wariant do kolejnej próby.

## Decyzje właściciela

**Zatwierdzono** lokalną implementację i próby na emulatorze. **Przed usługami** ustalić dostawców dopuszczonych dla tego zastosowania, region, retencję, konkretne kategorie danych, maksymalny koszt prób, zasady zatrzymania oraz miejsce utrzymania pośrednika. API tekstowe, głos, dokument i obraz mają odrębne zakresy. **Przed urządzeniem i kontami** oddzielna zgoda na instalację, głos użytkownika, dostęp do aplikacji, uprawnienia, skróty awaryjne, utrwalanie preferencji i ewentualne przyszłe działania. Żadna z tych zgód nie wynika z samej akceptacji planu.
