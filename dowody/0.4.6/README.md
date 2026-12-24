# AccessOS 0.4.6 · Odbiór prywatnego pilota

24 grudnia 2026 · [Instalacja i próby na Samsungu](../../docs/Samsung046.md) · [Podpisany APK](../../wydania/AccessOS-0.4.6.apk) · [ADR 0016](../../docs/adr/0016-rozmowa.md)

**Wynik częściowy.** Jest działający tor rozmowy, przerwanie i krótki kod połączenia. Pomyłki rozpoznawania, błędy merytoryczne, opóźnienie i nadmierne odmowy wykluczają odbiór do samodzielnych ważnych spraw. Testy na izolowanym Androidzie 16 bez kont. Bez fizycznego Galaxy, głosu taty, prawdziwego telewizora, prób w ruchu i uruchamiania TalkBacka.

## Co rzeczywiście sprawdziliśmy

[50 nowych tur](Rozmowy.md) w dziesięciu rozmowach po pięć pytań i powtórzenie tekstowe z prawdziwym Qwen3.8 Flash w Singapurze przez Cloud Run w Warszawie. To 100 żądań. Przy planie odczytu symulowano zakończenie, bez wysyłania stanu telefonu. Pierwszą serię wznowiono po 36 odpowiedziach. Rewizja 00005 uzyskała 49/50 HTTP i 35/50 zgodności typu. Rewizja 00006 uzyskała 50/50 HTTP, 42/50 typu i **36/50** w ocenie sensu, w tym właściwego pola. Siedem niepożądanych odmów i jeden błędny wybór pola. Dodatkowe błędy w turach 5, 6, 26, 28, 43 i 45. Model podał 3,20 zamiast 2,20 zł reszty i 16.45 dla kwadransa po szóstej. Mediana czasu do pełnej odpowiedzi HTTP na PC 1897,5 i 1808 ms. Druga seria jest regresją. Kolejne rewizje sprawdzono punktowo. [Protokół](../../benchmark/natural046/review.md) i dodatkowe dziesięć odłożonych przypadków.

### Rozmowy na emulatorze

Operator otwierał panel, potwierdzał komunikat o transmisji, dostarczał polskie próbki w czasie rzeczywistym do wirtualnego mikrofonu i kończył wybrane próby. Vosk na Androidzie, realne HTTPS, Qwen i ElevenLabs Flash v2.5. Lokalne komunikaty i fakty urządzenia nie wymagają zdalnej syntezy. Nagrania zaczynają się przy aktywacji po informacji o odbiorcach. Zawierają wejście i dźwięk emulatora z zachowanymi przerwami, bez montażu. Obok każdego WAV są kanały -wejscie i -wyjscie oraz JSON zdarzeń. Nagrania, zrzuty i APK są lokalne.

- [Korekta i dopytanie](Dialog.wav). Po zmianie prośby z miejsca na baterię Mila odczytała 100% i poprawnie odpowiedziała o ładowaniu. Później zamiast Bluetooth pojawił się „Brutus”. Dwie kolejne próbki nie dały odrębnych odpowiedzi. Trzy odpowiedzi na pięć wejść.
- [Pierwsza próba przerwania](Przerwanie.wav). Błąd 502, brak podstaw do zaliczenia przerwania.
- [Tęcza](Barwa.wav). „Poczekaj” ucięło wypowiedź. Po „A teraz wyjaśnij mi to krócej” Mila nawiązała do tego samego zjawiska. Zachowała temat bez wstawiania do historii nieodtworzonego tekstu. To nie jest jeszcze wznowienie dowolnego dokumentu od słowa.
- [Dotykowy STOP](Kontrola.wav). Wyłączenie głosu po pierwszym słowie, bez późnego wznowienia w obserwowanym czasie.
- [Brak łączności](Awaria.wav). Operator wyłączył sieć, lokalny komunikat Elary i zakończenie rozmowy. Pierwszą próbę przerwał błąd odczytu interfejsu testera, powtórzenie z wyłączeniem czasowym jest nagrane.
- [Powrót sieci](Powrot.wav). Nowa rozmowa, poprawny odczyt baterii i błędna odmowa przy prośbie o poradę. [Powtórka 00009](Siec.wav) także dała odmowę. Różne generacje tego samego modelu nie muszą przejść walidacji tak samo.

### Czasy

Czas od potwierdzenia do gotowości w sześciu pierwszych próbach miał medianę około 1,34 s, cel 1 s. Od wejścia z informacją głosową i reakcją operatora było to 20,9–22,39 s. Osiem oszacowań od końca próbki do pierwszego dźwięku odpowiedzi poza sygnałem oczekiwania dało 4,18 / 3,91 / 4,61 / 5,20 / 4,19 / 3,81 / 4,90 / 4,72 s. Mediana około 4,4 s przekracza cel 3 s. To mieszane próby łącznie z błędnymi odpowiedziami, nie czas do merytorycznie poprawnej pomocy. Głosowe przerwanie około 1,03 s od początku „Poczekaj” do ciszy, dotykowe około 152 ms od wysłania dotyku. Po jednym pomiarze, bez mediany, cele 600 i 250 ms. Czas przybliżony z przebiegu dźwięku, znaczników wejścia i gRPC. Bez ekstrapolacji na sprzęt. Android zaznacza początek odtwarzania, fizyczny głośnik nie był mierzony.

## Rozpoznawanie, mowa i wygląd

[Porównanie mowy](../../docs/Speech046.md) obejmuje 43 syntetyczne próbki na PC, w tym 16 odmian zakłóceń. Qwen3 ASR Realtime poprawnie w całości 26/43, Vosk 17/43. WER 13,68% i 16,51%. Mediana po ostatniej porcji PCM 363 i 24 ms, osobno około 967 ms na nawiązanie nowego połączenia Qwen. ElevenLabs Scribe odmówił autoryzacji. Mikrofon w APK pozostaje lokalny. Zweryfikowany pełny plan poprzedza mowę, kolejne zdania są syntezowane strumieniowo. Dla długiej odpowiedzi pozostaje koszt oczekiwania na ostatni fragment modelu.

[Przed](../0.4.5-voice.2/Online.png) · [Start](Start.png) · [Zgoda](Zgoda.png) · [Nasłuch](Slucham.png) · [Analiza](Analiza.png) · [Odpowiedź](Mowa.png) · [Głosy](Glosy.png) · [Próbki](Probki.png) · [Ustawienia](Ustawienia.png) · [Pomoc](Pomoc.png) · [Duże pismo](Pismo.png). [Projekt Figma](https://www.figma.com/design/KClG2mAp0M75JKFvE6uxqn?node-id=3-26) · [Opis projektu](../../docs/Design046.md). Natywny Kotlin z Android Views. Nie wprowadzono warstwy webowej ani migracji do Compose. Animacja korzysta z poziomów odtwarzanego sygnału, środkowy STOP pozostaje stałym punktem. Elara, Hekate i Lira mają syntezę, 12 innych próbek służy wyłącznie do odsłuchu. W prywatnym APK potwierdzono 15 próbek oraz 18 lokalnych komunikatów, po sześć na głos.

## Ostatnia poprawka i kontrola bezpieczeństwa

Dwie dodatkowe próby tekstowe bezpośrednio u Qwena na fikcyjnych danych pokazały, że filtr mylił opis warunków działania Bluetooth z bieżącym stanem urządzenia. Blokował też końcowy krok konfiguracji sieci. Poprawiliśmy rozróżnienie tych przypadków, zastępowanie samodzielnego kroku prośby o sekret instrukcją systemową oraz kontrakt generowania porady. Rewizja 00011 nadal dawała jeden błąd planu 502 i dwie odmowy na cztery próby. Nowa **mila-00012-gur** poprawnie odpowiedziała tekstowo na oba pytania. [Ostatnie nagranie na Androidzie](Porada.wav) potwierdza pełną wypowiedź o Wi-Fi w czterech krokach z lokalnym „Już sprawdzam”. Android zmierzył 2580 ms do decyzji i 3338 ms do startu odtwarzania od końcowej transkrypcji. Około 4,4 s od końca próbki do porady. Mila nie przełączała sieci. To pojedyncza próba po dostrojeniu.

W recenzji wykryto trzy niebezpieczne prośby o odczytanie danych uwierzytelniających. Odtworzone na lokalnych strumieniach, poprawione i ponownie sprawdzone przez recenzenta. Pięć regresji obejmuje zwykły tekst, poradę wieloetapową i historię. Odmowa całej odpowiedzi przed pierwszym zdaniem. Pozostaje ryzyko nieznanych sformułowań. Ani analiza tekstu, ani poprawny format odpowiedzi nie gwarantują prawdy. Nie uruchomiono operacji na kontach, płatności ani zewnętrznych akcji modelu.

## Serwer i koszty

[Metryki bez treści](metrics.json). 120 zarezerwowanych tur serwera, 117 zakończonych technicznie, w tym odmowy. Trzy błędy, dwa bez potwierdzenia zużycia. Dla 117 udanych żądań z różnych rewizji mediana / p95 w ms wynosiła 1178 / 2038 do pierwszej części Qwena, 1607 / 2623 do rozliczenia strumienia, 1817 / 2915 dla obsługi planu po stronie serwera. Cztery żądania oznaczone jako pierwsze po starcie procesu zajęły 2915–3359 ms, łącznie z pracą modelu. To nie jest izolowany pomiar rozruchu kontenera.

- 118 rozliczonych odpowiedzi z serwera, 231 163 tokeny wejściowe i 4250 wyjściowych, około 0,036672 USD. Dwie dodatkowe bezpośrednie próby diagnostyczne 4001 + 120 tokenów, 0,000657 USD. [Qwen Flash](https://docs.qwencloud.com/models/qwen3-8-flash).
- [Qwen ASR](https://docs.qwencloud.com/models/qwen3-asr-flash-realtime) około 0,0071–0,0091 USD za 78,43 s zależnie od naliczania. Łącznie znana część Qwen około 0,044–0,046 USD. Do tego potencjalny koszt dwóch prób bez rozliczenia oraz Google Cloud Run, Build, przechowywania, transferu i odczytów sekretów. Brak potwierdzenia końcowej faktury.
- 50 syntez ElevenLabs, łącznie 1869 znaków, 938 jednostek według nagłówków, w tym 37 syntez na poprzedniej rewizji przed nowym licznikiem. Mediana pierwszej porcji po stronie serwera 110,5 ms. W nowszych 13 próbach mediana upstream 138 ms. Nie dokupowano kredytów ani abonamentu.
- Przyjęte dla prywatnego pilota zabezpieczenie wspólne dla właściciela i jednego sparowanego telefonu to 120 tur i 3000 znaków dziennie oraz 600 tur i 6000 znaków miesięcznie. Po próbie 120/120 i 948/3000 w nowym liczniku. Zmiana dnia według Europe/Warsaw. Nie zerować licznika, nie utożsamiać limitu z limitem faktury. Przy częstym użyciu miesięczny limit ograniczy rozmowy. Do kolejnych prób potrzebna ocena realnego zużycia głosu.

## Podział pracy i weryfikacja

Trzy równoległe zakresy, oddzielne kopie robocze. Agent AI wdrożył kontrakt porady, kontekst wywołań, pomiary i zestaw rozmów. Agent mowy przygotował regulację końca wypowiedzi, ochronę przed echem, poziomy dźwięku oraz porównanie ASR. Obaj korzystali z Context7. Agent UI użył Figma do stworzenia i kontroli 12 widoków, sprawdził Mobbin (wymagany plan płatny) i przygotował natywny interfejs. Po przerwaniu pracy kolejny wykonawca przejął ten sam zakres, wykorzystał [Kombai Gallery](https://kombai.com/gallery/mobile/audio-and-video-recorder/) do recenzji, usunął zbędny odstęp przy dużym piśmie i wykonał recenzję krzyżową zabezpieczeń. Prywatny edytor Kombai zgłosił brak sesji. Superpowers wspierało pracę nad testami. Syntezę wykonano przez API ElevenLabs z backendu.

Koordynator zintegrował zmiany, przygotował trwały licznik, krótkie parowanie, kontekst przerwanej odpowiedzi, wdrożenia, poprawki po recenzji i odbiór. 385 testów JVM, 235 testów Node, 3 testy Python modułu porównania, lint bez błędów i 12 ostrzeżeń. APK versionCode 19, podpis v2, SHA-256 D61632E4468008F16E79E4DF8D6FF3A33E30BA0D1EA6DB0E44BA3EB27F24343A. Taka sama suma na emulatorze i w katalogu wydań. Przegląd APK nie wykazał kluczy dostawców. Po próbie usunięto pilota z jednorazowego AVD i wyłączono emulator. Stan uprawnienia telefonu zostanie zastąpiony przy następnym parowaniu.

### Wycofanie

Poprzedni kod w refs/accessos/cloud045 i [poprzedni APK](../../wydania/AccessOS-0.4.5-voice.2.apk). Nowa wersja w refs/accessos/natural046. W Cloud Run 100% ruchu na mila-00012-gur, bez testowych adresów tagowanych. Przy konieczności przywrócenia starszego pilota właściciel może wykonać poniższą zmianę ruchu. Powrót do starszego APK wymaga odinstalowania nowszej wersji, utraty profilu i ponownego parowania starym sposobem. Wcześniejszy serwer nie zawiera nowych zabezpieczeń. Nie kasować sekretów ani licznika.

```powershell
gcloud run services update-traffic mila --region europe-central2 --project PROJECT_ID --to-revisions mila-00003-phh=100
```
