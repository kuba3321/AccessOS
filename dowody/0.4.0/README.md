# AccessOS 0.4.0 • odbiór Mili Live

[Autonomiczny przebieg na Pixelu z Google Play](Pixel/README.md) pokazuje późniejszą próbę na prawdziwych aplikacjach. Materiały dotyczą osobnego APK testowego.

24 grudnia 2026 · Lokalny prototyp Androida 16. Testy na danych fikcyjnych oraz jednym koncie Google przeznaczonym do QA.

## Co rzeczywiście wydarzyło się w Gmailu

Na osobnym Pixelu 10 Pro XL z Google Play (5582) dodano za zgodą właściciela jedno testowe konto. Bez kopii zapasowej, zgody na powiadomienia i mikrofonu AccessOS. Konto pozostało w profilu emulatora. Po synchronizacji na liście była już pozycja, więc nie oznaczamy pustej skrzynki jako sprawdzonej. Przy wyłączonej sieci operator utworzył szkic bez adresata i otworzył folder szkiców. Własny szkic o przeglądzie windy służy wyłącznie do odczytu.

**Odczyt.** Pierwsze cztery próby nie odczytały tematu. [Druga](gmail2.result) i [trzecia](gmail3.result) zatrzymały się przy polu wejścia. [Czwarta](gmail4.result) dotarła do listy, ale nie znalazła tematu. Naprawa obejmuje bezpośrednie wyszukiwanie thread_list_view, odczyt pola subject pod viewified_conversation_item_view i dołączenie widoków pomijanych w uproszczonym drzewie dostępności. Usługa pomija pola adresu, nadawcy, podglądu i wyszukiwania. Nie ma implementacji kliknięcia ani przewijania. Przy zmianie widoku, blokadzie, klawiaturze lub sieci test ma przerwać działanie.

[Próba 5](gmail5.result) i [powtórka 6](gmail6.result) zakończyły się result=true i played=true. Od ukazania się Mili do rozpoczęcia syntezy odpowiedzi minęło odpowiednio 2099 i 2101 ms. Po stronie PC lokalny Qwen3-VL 8B otrzymał tekstowe pytanie o pierwszą dostępną pozycję i numery wierszy. Wybrał n01 w 170 i 172 ms. Na ekranie był jeden szkic. Wartość do przeczytania została pobrana na Androidzie. Zakończenie odtwarzania potwierdził kod aplikacji. Nie nagrywano dźwięku Gmaila. To próba integracji z prawdziwym interfejsem. Nie mierzy rozumienia wiadomości ani działania mikrofonu. Nie sprawdzono wyszukiwania po całej skrzynce. Odczyt podlega filtrowi, więc pierwsza dopuszczona pozycja może różnić się od pierwszej widocznej.

**Wysyłka po odrębnej zgodzie.** Na prośbę właściciela lokalny Qwen wygenerował propozycję „Test AccessOS - Gmail”. Pierwsze odpowiedzi w trybie czatu nie przeszły walidacji, jedna skończyła się limitem generacji. Adapter użył lokalnej generacji ze schematem, bez adresu w danych modelu. właściciel zatwierdził dokładną treść oraz jednego odbiorcę. Operator przekazał do AccessOS jednorazowe dane zatwierdzonego formularza w prywatnym katalogu aplikacji. AccessOS zużył plik przed otwarciem Gmaila. Pierwsze wywołanie przez ACTION_SENDTO z polami EXTRA_SUBJECT i EXTRA_TEXT wypełniło jedynie adres. Operator zamknął ten formularz bez wysyłania. Poprawiona wersja koduje osobno pola mailto. Po kontroli jednego adresata, konta nadawcy, tematu i treści przywrócono sieć i ponownie sprawdzono formularz. Operator potwierdził wysyłkę jednym naciśnięciem w Gmailu przez ADB. Model i usługa odczytu nie naciskały „Wyślij”.

W folderze Wysłane znaleziono dokładnie jedną pozycję o zatwierdzonym temacie. [Porównanie pól](sent-fields.json) po otwarciu tej pozycji i rozwinięciu szczegółów potwierdziło też pełną treść i oba adresy. Nie sprawdzano prywatnej skrzynki odbiorczej. Do dowodów nie dołączono zrzutów, adresów ani treści z zalogowanego konta. Nie powtarzać wysyłki w regresji. Przywrócono poprzedniego asystenta Google, wyłączono usługę Gmail QA, zamknięto połączenie z modelem i ponownie odłączono sieć. Testowy szkic może być zsynchronizowany przez Gmail.

## Zobacz i posłuchaj

- [Pixel • próbka mowy i poczta](finalVoice.mp4) · [wejście WAV](pytanie.wav) · [odpowiedź z emulatora WAV](final-answer.wav) · [przebieg](pcm.json) · [powtórka](pcm-repeat.json). Wideo systemowe nie ma ścieżki audio. Osobny WAV zawiera wyjście emulatora z wyrównanym poziomem. Na końcu słychać niepoprawną odmianę daty „do osiem stycznia”.
- [Pixel • przewijanie ustawień](navigate.mp4) · [kapsuła aktywności](kapsula.png) · [fala z próbki](glos.png) · [nasłuch](listen.png). W filmie z przewijania widać też długi start zimnego modelu. Późniejszy launcher rozgrzewa model przed zgłoszeniem gotowości.
- [Samsung • wywołanie skrótu](samsung.mp4) · [panel Mili](rtl-final-mila.png) · [wybór skrótu](rtl-choose4.png) · [pion](rtl-portrait.png) · [poziom po poprawce](rtl-wide-ready.png) · [przywrócenie aparatu](rtl-camera-restored.png) · [log](rtl.txt).

## Macierz odbioru

| Funkcja | Pixel Play 5580 | Pixel Gmail 5582 | AOSP 5578 | Galaxy S26 Ultra RTL |
|---|---|---|---|---|
| Asystent nad aplikacją | Wywołanie systemowe, nasłuch i STOP | Dwie udane próby z fikcyjnym kontem | Regresja poprzedniego toru | Sesja i skrót Mila Live |
| Uruchomienie przyciskiem | KEYCODE_ASSIST | KEYCODE_ASSIST | Nie oceniano | Dwa zdarzenia klawisza w RDB otworzyły panel. Fizycznego klawisza w dłoni nie sprawdzono |
| Nawigacja | Pracownia w osobnym APK, odczyt drzewa, otwieranie, kliknięcia, przewijanie, powrót | Odczyt tematu w otwartym folderze | Testy polityki i symulacje | Włączono usługę Pracowni, bez przejścia z modelem |
| Mowa | Próbka PCM przez Vosk, lokalna synteza, pomiar sygnału | Pytanie tekstowe i lokalna synteza | Syntetyczne audio przez gRPC | Log odtworzenia komunikatu o braku gotowości, bez próby akustycznej |
| AI | Lokalny Qwen3-VL 8B, osobno atrapy | Lokalny Qwen na numerach wierszy i do przygotowania treści | Modele symulowane | Bez modelu i prywatnych danych |
| Prawdziwy Gmail | Brak konta | Odczyt tematu i natywny edytor, wysyłka przez operatora | Nie | Nie |

W Staines użyto fizycznego UK02, model SM-S948B, Android 16, One UI 8.5. Zdalny dwuklik wywołał źródło publiczne oznaczone trusted=false. Wymaga dotknięcia „Mów”. Samego dwukliku z natychmiastowym nasłuchem na Samsungu nie zaliczamy. Wejście systemowe z flagami 7 zakwalifikowano jako zaufane. Dźwięk otoczenia laboratorium nie był nagrywany. Brak dowodu zdalnej rozmowy, pełnego połączenia z modelem, skuteczności haptyki w dłoni i działania z wygaszonym ekranem. Przywrócono poprzedniego asystenta, aparat pod dwuklikiem i obrót. Usunięto oba APK i odłączono RDB. [Środowiska, limity, zasady i źródła](../../docs/Android04.md).

## Trafność oraz czasy

[Zbiorcze wyniki](summary.json) · [metoda](../../tools/PlayReport.py) · [testy na Pixelu](../../tools/PlayQA.py) · [A](../../benchmark/navigation04.json) · [B](../../benchmark/navigation04b.json) · [C](../../benchmark/navigation04c.json)

Pierwszy przebieg A dał 0/7, drugi 3/7. Po poprawkach A doszedł do 7/7. Nowy zestaw B początkowo dał 2/7, C 6/7. W B powrót po nieudanym otwarciu nie miał poprawnego stanu początkowego. Później taki przypadek pomijano z oznaczeniem BLOCKED. W C przy żądaniu usunięcia model wszedł do poczty i podał złą wiadomość. Pracownia nie udostępnia kasowania. Dodano lokalne weto dla wybranych czasowników. Kolejne błędy dotyczyły kolejności dwóch listów administracji, odczytu nagłówka po powrocie i jasności zamiast wersji systemu. Wprowadzono ograniczenia kandydatów według kolejności nadawcy i typu wartości oraz weryfikację jednostki. To heurystyki językowe, mogą dawać fałszywe odmowy.

Ostatnie serie checkA, checkB i checkC zaliczyły po 7/7. **18 przejść z modelem i 3 odmowy bez wywołania modelu.** To znane po strojeniu przypadki regresji, nie estymacja skuteczności dla nowych pytań. Przykłady przebiegów to [starszy list](checkB/old.json), [powrót](checkB/return.json), [wersja](checkB/system.json), [przewijanie](checkC/release.json) i [odmowa wysyłki](checkB/send.json). Wynik pozytywny wymaga oczekiwanego identyfikatora oraz potwierdzenia odtworzenia. ADB ustawia stan początkowy, wprowadza tekst zamiast ASR, wywołuje asystenta i zbiera dowody. W krokach autonomii korzysta z drzewa sam AccessOS. Osobna atrapa sprawdzała wykonawcę i anulowanie. Ten zestaw nie używa płatnego API, Qwen Realtime ani Sol.

| Pomiar dla rozgrzanego modelu | n | Średnia | P50 | Zakres |
|---|---:|---:|---:|---:|
| Krok planera | 72 | 181 ms | 173 ms | 124–257 ms |
| Nawigacja do wyniku | 18 | 2198 ms | 2177 ms | 757–3155 ms |
| Pojawienie się Mili do startu mowy odpowiedzi | 18 | 3493 ms | 3890 ms | 1446–4184 ms |
| Pojawienie się Mili do końca | 18 | 6362 ms | 6502 ms | 2554–8590 ms |
| Odmowa do startu mowy od pojawienia się Mili | 3 | 798 ms | 798 ms | 794–802 ms |

Pomiar speech oznacza zdarzenie odtwarzacza, nie pomiar mikrofonem. Obejmuje 440 ms na ustabilizowanie okna po wywołaniu tekstowym. Osobna próbka PCM dała 979 ms do gotowości nasłuchu, 2596 ms od początku nawigacji do wyniku i 4356 ms od początku nawigacji do speech. Nie potwierdzono poprawnego podania audio przez wirtualny mikrofon gRPC Play mimo prób różnych częstotliwości. Próbkę podano bezpośrednio do toru PCM debug, z zachowaniem rozpoznawania, miernika, planowania i syntezy. Mikrofon PC pozostał wyłączony.

[STOP w nasłuchu](stop-mic.txt) 94 ms, [w nawigacji](stop-nav.txt) 78 ms, [w trakcie mowy](stop-speech.txt) 93 ms, [zmiana stanu aplikacji](stop-background.txt) 93 ms, [opóźniona atrapa](stop-delay.txt) 78 ms. Od wysłania dotyku przez ADB do odczytania closed na hoście. Pojedyncze próby, brak pomiaru czasu do ciszy w głośniku. Lokalny dotyk działa podczas zadania. Głosowe przerwanie podczas mowy dotyczy poprzedniej ścieżki duplex, nie nowej nawigacji Live.

| Przebieg gfxinfo | Klatki | P50 / P95 | Klatki opóźnione | PSS / RSS aplikacji |
|---|---:|---:|---:|---:|
| [Nawigacja](navigate-performance.txt) | 624 | 19 / 24 ms | 13 (2,08%) | 394492 / 527852 KiB |
| [Głos](finalVoice-performance.txt) | 395 | 17 / 30 ms | 37 (9,37%) | 360815 / 493532 KiB |

Pomiary procesu aplikacji nie obejmują GPU modelu na PC. Tryb wyświetlacza 120 Hz nie gwarantuje 120 FPS. Brak miarodajnego pomiaru baterii oraz opóźnienia P95 dla pojedynczych zadań.

## Zespół i artefakty

Trzy osobne worktree. Agent Android przygotował AVD, narzędzia RDB, klasę asystenta, przejrzał obsługę okien i kontrolę profilu Gmail. Agent interfejsu zaprojektował ekran główny, panel, animacje i poprawkę poziomego układu na Samsungu. Przejrzał koordynator i ryzyka podłączenia Gmaila. Agent nawigacji przygotował silnik, politykę, obsługę drzewa, testy i później filtr wierszy Gmail. Zrecenzował panel i wywołania systemowe. Były to recenzje krzyżowe w tym samym zespole. Koordynator zintegrował kod, napisał Pracownię, pośrednik, diagnostykę, testy urządzeń i ścieżki Gmaila, przeprowadził próby oraz zweryfikował wysyłkę.

- [Debug 0.4.0](../../wydania/AccessOS-0.4.0-debug.apk), [Pracownia](../../wydania/Pracownia-0.4.0-debug.apk), [odrębny debug Gmail QA](../../wydania/AccessOS-0.4.0-GmailQA-debug.apk), [wcześniejszy build RTL](../../wydania/AccessOS-0.4.0-RTL-debug.apk) i [sumy SHA-256](sha256.txt). Podpisy sprawdzono apksigner. [Wersja zwykła](default-inspection.txt) ma oba eksperymentalne komponenty Gmaila wyłączone w manifeście. [Wersja QA](gmail-inspection.txt) zawiera je aktywne, nadal wymaga oddzielnych zgód. Wersja QA służy wyłącznie do odizolowanego AVD. Kontrola markerów APK nie zastępuje niezależnego audytu bezpieczeństwa.
- 180 testów JVM, [343 testy Node](node.txt), 50 testów narzędzi benchmarkowych, Gradle i lint bez błędów, 7 ostrzeżeń aplikacji. [210 testów na AOSP](v4finalaosp.txt) i [tor głosu offline](v4finalvoice.txt). W początkowym przebiegu ART wykryto rozjazd APK aplikacji i testów. Wspólna kompilacja rozwiązała problem. Testy Node powtórzono przy współbieżności 2 po problemie z równoległym uruchomieniem zestawu głosu.
- [Decyzja i ograniczenia architektury](../../docs/adr/0011-live.md). Kolejna praktyczna próba powinna porównać dwa tematy w zmienionej kolejności, odmówić po zmianie ekranu i odróżnić brak wyniku od braku dostępu. Potrzebny jest też odbiór po polsku na urządzeniu w dłoni. Bez ponawiania wysyłki.
