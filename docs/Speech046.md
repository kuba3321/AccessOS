# AccessOS 0.4.6 · Polska mowa i przerywanie

## Wybór dla pilota

Zostawiamy strumieniowe rozpoznawanie Vosk na telefonie i Qwena do rozumienia wypowiedzi. Próba na PC wykazała realną przewagę Qwen ASR dla kilku krótkich pytań. Połączenie z Singapurem ma jednak koszt czasowy, a wynik dla zakłóconego „A razy dwa?” wciąż jest błędny. Samo rozpoznanie w chmurze nie rozwiąże przedwczesnego końca wypowiedzi.

Następnym kandydatem jest strumień ASR uruchamiany po świadomej zgodzie na wysłanie mowy, z utrzymanym połączeniem w czasie rozmowy. Telefon powinien nadal lokalnie zatrzymywać dźwięk, wykrywać pauzę i anulować pracę. Do sterowania przekazuje się wyłącznie końcową transkrypcję. Stan telefonu nadal wymaga pomiaru Androida. Nie dodano wysyłania nagrań z aplikacji ani klucza dostawcy do APK. Objęcie mikrofonu chmurą wymaga osobnego ujawnienia odbiorcy, zakresu i retencji, rozliczania dźwięku oraz odrębnej próby odrzucania spóźnionych wyników.

## Rozpoznawanie na PC

24 grudnia 2026. Jedno odtworzenie każdej z 43 syntetycznych próbek po 40 ms w tempie rzeczywistym, mono PCM16 16 kHz. W jednym wariancie lokalny Vosk Python 0.3.45 z tym samym małym modelem polskim co w projekcie. W drugim prawdziwy `qwen3-asr-flash-realtime` w QwenCloud International przez Singapur z językiem `pl`, bez podpowiedzi i bez serwerowej detekcji końca. Aplikacja używa `vosk-android:0.3.75`. Wyniki PC nie dowodzą zachowania mikrofonu Androida.

[Wyniki każdej próby](../benchmark/speech46/results.tsv) zawierają czas, liczbę próbek i błędy, bez nagrań ani transkrypcji. [Przygotowanie próbek i ocena](../benchmark/speech46/compare.py) oraz [obsługa protokołu](../benchmark/speech46/realtime.py). Próba płatna zakończona, bez ponowień. Łącznie 78,4315 s dźwięku. Warianty powstały z 27 plików o sprawdzonej sumie kontrolnej. Osiem to [wcześniejsze pytania](../dowody/0.4.5-voice.2/README.md), 19 to nowa seria syntetyczna p1–p19. Próbki i lokalny moduł uruchamiania z uprawnieniami pozostają poza Git.

| Zestaw | Vosk zgodne w całości | Qwen zgodne w całości | Vosk WER | Qwen WER |
|---|---:|---:|---:|---:|
| Wcześniejsze pytania | 5/8 | 7/8 | 6,52% | 2,17% |
| Nowa seria | 9/19 | 13/19 | 10,78% | 14,71% |
| Sygnał na 4% amplitudy | 1/5 | 4/5 | 31,58% | 5,26% |
| Kopia opóźniona o 220 ms na 45% amplitudy | 0/5 | 1/5 | 47,37% | 26,32% |
| Druga syntetyczna mowa w tle | 2/5 | 1/5 | 26,32% | 26,32% |
| Korekta z dodatkową pauzą 600 ms | 0/1 | 0/1 | 14,29% | 28,57% |
| Łącznie | 17/43 | 26/43 | 16,51% | 13,68% |

WER to liczba zamian, opuszczeń i dodanych słów podzielona przez liczbę słów wzorca. Wyniki to 35 i 29 zmian na 212 słów. Pomijamy wielkość liter i interpunkcję, ujednolicamy „Wi-Fi”. Zapis liczby cyframi może dać błąd mimo tej samej wartości. W próbkach p3 i p4 z nazwiskiem, adresem, datą i kwotą Qwen miał łącznie 11 różnic na 20 słów. Brak zapisu transkrypcji uniemożliwia późniejsze oddzielenie formatowania od pomyłek w wartościach.

W czystym dźwięku Qwen trafił „A razy dwa?”, „A jutro?” i „Nie, ten drugi”. Vosk trafił drugie z nich. Qwen pomylił jedno słowo w każdej z trzech zmienionych wersji „A razy dwa?”. „Poczekaj” rozpoznały oba, „Zakończ rozmowę” dokładnie rozpoznał Vosk. Dodatkowa pauza w p5 ujawniła ryzyko odcięcia korekty „Nie, przepraszam, sprawdź baterię”. Oba modele w tej próbie dostały pełne pliki.

Trzy warianty zakłóceń wykorzystują te same pięć próbek. Druga mowa to p4 na 25% przy głównej wypowiedzi na 70%. Odbicie jest kopią własnej wypowiedzi. To przybliżenia zakłóceń. Brakuje pomiarów z odległości, przy telewizorze oraz z głośnikiem odtwarzającym Milę do rzeczywistego mikrofonu. Liczba prób jest zbyt mała do oceny niezawodności dla innych głosów.

| Pomiar | Vosk mediana (zakres) | Qwen mediana (zakres) |
|---|---:|---:|
| Nowe połączenie i konfiguracja | nie dotyczy | 967 ms (952–1069) |
| Pierwsza niepusta hipoteza od początku PCM | 668 ms (509–917), 41/43 | 633 ms (617–709), 43/43 |
| Koniec pliku do końcowego wyniku | 24 ms (6–67) | 363 ms (297–499) |

Każdy plik miał osobne połączenie lub nowy rozpoznawacz z wczytanym już modelem. Koniec pliku oznacza planowany czas ostatniej próbki w strumieniu, wraz z ciszą w pliku. Pomiar zawiera narzut podawania PCM i domknięcia przez klienta. Nie dodano pauzy VAD ani generowania i odtwarzania odpowiedzi. Wynik częściowy może się zmienić.

## Ceny i źródła

| Usługa | Możliwość | Cena katalogowa USD |
|---|---|---:|
| Vosk | Lokalny strumień | 0 za API |
| Qwen3 ASR Flash Realtime International | WebSocket, częściowe i końcowe wyniki, tryb ręczny lub VAD | 0,000090/s = 0,324/h |
| Qwen3 ASR Flash | Gotowy plik | 0,000035/s = 0,126/h |
| ElevenLabs Scribe v2 Realtime | WebSocket, ręczne zatwierdzenie lub VAD | 0,22/h |
| ElevenLabs Scribe v3 Live | WebSocket, przewidywanie końca tury | 0,22/h |
| ElevenLabs Scribe v2 | Gotowy plik | 0,20/h |

Qwen ASR dla 78,4315 s kosztuje szacunkowo 0,007058835 USD według czasu PCM. Gdyby każdy klip zaokrąglono w górę do sekundy, 101 s kosztowałoby 0,00909 USD. Brak potwierdzenia kwoty z faktury. Tabela API ElevenLabs nie określa zużycia konkretnego abonamentu. W tej serii nie wykonywano połączeń z ElevenLabs.

- [QwenCloud, lista języków](https://docs.qwencloud.com/developer-guides/speech/speech-to-text-models) wymienia polski dla tego modelu. Skrócona [karta modelu i cena](https://docs.qwencloud.com/models/qwen3-asr-flash-realtime) mówi o 11 językach. Parametr `pl` z [kontraktu](https://www.alibabacloud.com/help/en/model-studio/qwen-asr-realtime-client-events) sprawdzono w rzeczywistej próbie przez [adres QwenCloud](https://docs.qwencloud.com/api-reference/speech-recognition/qwen-asr-realtime/python-sdk). [Wariant plikowy](https://docs.qwencloud.com/models/qwen3-asr-flash).
- ElevenLabs publikuje [języki](https://elevenlabs.io/docs/overview/capabilities/speech-to-text), [protokół strumieniowy](https://elevenlabs.io/docs/api-reference/speech-to-text/v-1-speech-to-text-realtime) i [cennik API](https://elevenlabs.io/pricing/api). Przeczytano instrukcję STT i sprawdzono schemat narzędzia transkrypcji, który wymieniał jedynie v1. Odczyt Context7 dla Vosk zwrócił starszą dokumentację 0.3.50. Sprawdzono także dokumentację klienta websockets oraz lokalną wersję 17.4.

## Zmiany w telefonie

- [Detekcja mowy](../app/src/main/java/pl/accessos/MilaDialog.kt) zachowuje krótką pauzę 720 ms przy krótkich pytaniach i komendach zatrzymania. Po 24 aktywnych ramkach z rozpoznanym tekstem pozwala na 1040 ms wahania. To kompromis zwiększający czas części odpowiedzi o 320 ms. Wczesny koniec segmentu w ciszy nie dopisuje fikcyjnych 520 ms pauzy. Przy szumie wykrytym jako pauza przez Vosk te ramki są odejmowane od czasu mowy.
- Podczas odtwarzania stabilny początek hipotezy rozwinięty o kolejne słowo może wcześniej przerwać głos przy aktywnym tłumieniu echa. Na przekazanie pytania czekamy do końcowej transkrypcji. Bez potwierdzonego tłumienia echa pozostają komendy przerwania i STOP dotykiem. Ochrona przed echem obejmuje 400 ms po dźwięku. Może też odrzucić prawdziwe pytanie podobne do ostatniej odpowiedzi.
- [Odtwarzacz](../app/src/main/java/pl/accessos/MilaVoiceStream.kt) przekazuje poziom dźwięku z faktycznie odtworzonych fragmentów PCM po 40 ms. Nie przechowuje ich do wizualizacji. Gdy urządzenie nie przyjmuje próbek przez 3 s, zgłasza błąd. STOP odrzuca czekające aktualizacje poziomu, początku i końca. Po przerwaniu użytkownik może ponownie uruchomić rozmowę.

## Weryfikacja

[Testy pauz i przerwania](../app/src/test/java/pl/accessos/Speech46Test.kt) oraz [testy odtwarzania](../app/src/test/java/pl/accessos/Playback46Test.kt) najpierw ujawniły błędy. Próba p5 z wydłużoną pauzą skorygowała pierwszy próg 30 ramek. Po obniżeniu progu regresja stałego szumu wymusiła odliczenie czasu szumu. Końcowo 379 testów JVM przeszło w wydzielonej kopii źródeł. Testy odtwarzania używają kontrolowanego wyjścia. Nie uruchamiano urządzenia ani TalkBacka. Zmiany są lokalne i można je wycofać wraz z wersją aplikacji bez migracji danych.


## Po integracji

Późniejsza próba Scribe v2 Realtime z Cloud Run została odrzucona na etapie uwierzytelnienia. Sprawdzenie REST dało HTTP 401 z brakiem uprawnienia. Nie ma wyniku jakości ani czasu dla Scribe. Synteza ElevenLabs działa niezależnie. [Wyniki końcowe](../dowody/0.4.6/README.md).
