# AccessOS 0.4.2 · prywatny pilot Mili

Stan na 24 grudnia 2026. **Częściowy odbiór.** Działa rozmowa lokalna bez komputera. Rzeczywiste próby QwenCloud i ElevenLabs wykonano oddzielnie. Brakuje odbioru całej drogi telefon → chmura → głos na Samsungu.

[APK pilota](../../wydania/0.4.2/AccessOS-0.4.2-pilot.apk) · [Odsłuch 15 próbek](Glosy.html) · [Dwie odpowiedzi na AVD](pilot.wav) · [Test modułów z atrapą](mobile.wav) · [Przerwana lektura](stop.wav) · [Decyzja architektoniczna](../../docs/adr/0013-mila-live.md)

## Co jest dostępne

- Wersja pilot ma wejście Mila Live z ekranu domowego. Po uzyskaniu dostępu do mikrofonu jedno świadome uruchomienie wystarcza do kolejnych pytań. Po „Słucham” należy poczekać na podwójną wibrację gotowości. Dotknięcie środka ekranu kończy rozmowę. Dostępne są STOP, anulowanie, wygaszenie nieaktywnej rozmowy i bezpieczne zakończenie po utracie okna. Ćwiczenia z fikcyjną pocztą są w osobnej sekcji.
- Bez profilu działają lokalna Justyna, polskie rozpoznawanie i siedem odczytów. Obejmują baterię, ładowanie, wolną przestrzeń, godzinę, datę, model i wersję Androida. To ograniczony zakres offline. Po odsłuchu informacji o odbiorcach i nowym naciśnięciu „Mów” skonfigurowany profil umożliwia przesłanie całego pytania i do sześciu ukończonych par rozmowy. Po błędzie brak automatycznego ponowienia.
- Głos zewnętrzny jest opcjonalny. Wybór do rozmowy wymaga pliku próbki oraz zatwierdzonego katalogu serwera. Dostępność wybranego głosu jest sprawdzana przed zapowiedzią nasłuchu. W [ustawieniach](../../docs/Voices042.md) można zatrzymać odtwarzanie. Brak wybranych wariantów i próbek w APK oznacza obecnie tylko lokalną Justynę.
- W tym pilocie nie sprawdzano obsługi kont, nawigacji po aplikacjach, wysyłania wiadomości, fizycznego mikrofonu, działania z TalkBackiem ani skrótów na One UI. Eksperymenty 0.4.1 pozostają w oddzielnym środowisku testowym.

## Odbiór lokalny

| Próba | Wynik |
| --- | --- |
| JVM | 267 testów bez błędów i pominięć |
| Android ART na izolowanym AOSP 36, 5574 | 297 testów, 0 błędów, 0 pominięć. Sprawdzono także opóźniony STOP |
| Dodatkowy wariant mobileQa | 16 kontroli PASS. Keystore, odczyt katalogu przed „Słucham”, walidacja HTTP, odpowiedzi, utrata sieci, przerwanie, lokalna zapowiedź i STOP podczas łączenia. Po poprawce 0 wysłanych bajtów w teście zatrzymania w momencie otwarcia strumienia, wcześniej 49 |
| Node i Python | 404 testy Node oraz 5 testów importera. Bez usług zewnętrznych |
| Lint debug i release | Po 0 błędów i 8 ostrzeżeń. Obejmują zależności, widoki i treści interfejsu |
| Instalacyjny pilot | Kod wersji 13, Android min. 28, arm64-v8a i x86_64. Lokalny podpis testowy v2, debugowanie wyłączone. Kontrola archiwum i DEX nie znalazła sprawdzanych śladów kluczy i bezpośrednich adresów dostawców. To kontrola wzorców, bez audytu penetracyjnego |

Suma SHA-256 pilota `F6843CB3D578C7F6671D8A627E1EA314C810FF6BDEBD13460DD04E0088735E37`. Brak dystrybucji. APK, prywatne nagrania i podglądy pozostają na komputerze.

[Próba interfejsu](../../tools/Front042.py) na emulatorze 5574 w trybie samolotowym, bez profilu, przekierowania portów, usługi dostępności i mikrofonu PC. Operator uruchomił ekran, nacisnął start, dostarczył istniejące syntetyczne wypowiedzi „Ile mam procent baterii?” i „Która jest godzina?” do wirtualnego mikrofonu i dotknął STOP. Mila rozpoznała je lokalnie, bez kolejnego naciśnięcia, i odpowiedziała głosem Justyny. W zachowanym nagraniu pilota 100 procent i 16:26 zgodnie z poziomem baterii i czasem AVD. Podobne wyniki o 16:18 i 16:25. Końcowa próba potwierdziła powrót z rozmowy na [ekran główny](stop.png) i brak słyszalnego wyjścia po 0,5 s od STOP. Podczas tej próby STOP nastąpił w trakcie nasłuchu. Wcześniejsza asercja wymagająca pakietów ciszy przez pełną sekundę okazała się zawodna. Teraz sprawdzamy aktywność przechwytywania przez przynajmniej dwie sekundy, stan okna i poziom odebranych pakietów. Maksymalna przerwa wejścia wyniosła 47 ms. Nagranie zbiera wyjście emulatora. Nie zawiera pytań i może pomijać okresy ciszy, więc czasu ściennego nie odczytujemy z długości pliku.

[Próba integracyjna](../../tools/Mobile042.py) wykorzystywała komputer wyłącznie do symulacji serwera. Usłyszeliśmy „Bateria ma sto procent”, potwierdzenie ładowania, dwa zdania osobno, „Już sprawdzam”, dokończenie wolnej odpowiedzi i komunikat o braku internetu. W odrębnych krokach podawano surowe próbki, zdarzenia i teksty. Test przerwania odtworzył nakładające się w czasie wejście PCM, bez fizycznego echa głośnika. Pierwsze zdarzenie odtwarzacza dla baterii 404 ms od końcowego tekstu w ostatnim przebiegu z atrapą. Vosk zwrócił cztery częściowe wyniki. AEC i redukcja szumów były niedostępne w AVD. Pełne przerywanie podczas mowy zależy od izolacji dźwięku. Bez niej zachowujemy ostrożniejszą obsługę i niezależny STOP. [Opis](../../docs/Dialog042.md).

**Nieudane próby też się liczą.** W części przebiegów gRPC odebrano tylko „Słucham”, ciszę lub nierozpoznane pytanie. Próba z dłuższym strumieniem zakończyła się błędem czasu. Dodaliśmy podawanie 20 ms ramek z kontrolą odstępów i osobny odbiór zamknięcia ekranu. Nie ustalono jednoznacznej przyczyny każdej utraty sygnału. Stary [test ćwiczeń](../../tools/AudioCheck.py) po korekcie sposobu podawania audio zaliczył przerwanie lektury i odpowiedź 16:24, ostatni słyszalny pakiet +172 ms od komendy ADB. To pojedynczy wynik, nie pomiar sprzętowy. Zmienione czasy ciszy w próbkach ograniczają porównywalność. Odbioru nie opieramy na samym wykryciu dźwięku.

## Rzeczywiste usługi

[Zamrożone pytania](../../backend42/probe.mjs) i [wyniki techniczne](qwen.jsonl) obejmują 10 zatwierdzonych zapytań tekstowych do qwen3.8-flash z PC, przez punkt w Singapurze, bez danych urządzenia. Wszystkie HTTP 200. Zgodne decyzje dla siedmiu odczytów, zmiany głosu i odmowy wysłania wiadomości. Wymaganie samego wyniku mnożenia 3 × 4 nie przeszło kontroli. Zapisano jedynie kategorię say/other, więc nie da się ustalić, czy model pomylił wartość, czy formę. Sam brak kropki nie tłumaczy tej klasyfikacji, bo poprzedzający parser odrzuca takie zdania wcześniej. Poprawkę klasyfikatora zweryfikowano offline, bez zmiany wyniku 9/10. Zgoda wyczerpana, żadnych powtórek.

- Pierwsze kompletne zdarzenie od 787 do 1466 ms, mediana 862 ms, średnia 959,7 ms. To czas widziany przez skrypt, bez mowy i Cloud Run. Nie obliczamy p95 z 10 obserwacji.
- 4440 tokenów wejścia i 133 wyjścia. Według założonych [stawek International](../../docs/Backend042.md) koszt katalogowy 0,00072851 USD. Rachunek, darmowy limit i faktyczny zakres konta nie zostały potwierdzone.
- Pięć generacji ElevenLabs Voice Design dało 15 oryginalnych próbek. Proponujemy Adę 3, Ewę 3, Igę 3, Olę 2 i Zosię 2. W 14 przypadkach zabrakło słowa „złote”. Serwer rozwija typowe kwoty do słów przed naliczeniem budżetu znaków. Poprawkę sprawdziliśmy na tekście. Nie wykonaliśmy ponownej syntezy.
- Google Cloud czeka na uwierzytelnienie właściciela i sprawdzenie rozliczeń. Brak działającego wdrożenia i transferu kluczy. Sprawdzono lokalnie listę wysyłki, skrót obrazu bazowego i działanie zabezpieczeń na atrapach. [Procedura i ograniczenia](../../docs/Backend042.md).

## Podział i dalszy odbiór

Trzy osobne kopie robocze. Zespół głosu dostarczył katalog i ustawienia, odtwarzacz, importer, adapter ElevenLabs, odsłuch i konwersję kwot. Zespół serwera przygotował obsługę Qwena i autoryzacji, limity, metryki, atrapę i przegląd anulowania. Zespół rozmowy przygotował przetwarzanie mowy, wykrywanie korekt i echa oraz kontrolę kolejności zapowiedzi. Koordynator zintegrował Androida i serwer, skonfigurował warianty, klienta, bezpieczny profil i historię, wykonał próby płatne, odsłuchy i odbiór APK. Recenzje były krzyżowe.

Dalszy odbiór wymaga wyboru pięciu głosów, autoryzacji Google, sprawdzenia odrzucenia obcego kodu i katalogu po poprawnym uwierzytelnieniu. Dopiero po uzgodnieniu kolejnych zapytań sprawdzamy rozmowę z wyłączonym PC i aktywnymi danymi komórkowymi, utratę sieci i zmianę głosu. Na fizycznym Galaxy potrzebna jest osobna próba z echem, przerwaniem, oszczędzaniem energii i wyjściem awaryjnym. Nie uznajemy sukcesu na AOSP za wynik na Samsungu.
