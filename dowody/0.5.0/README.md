# AccessOS 0.5.0 · odbiór prywatnego pilota

25 grudnia 2026 · [AccessOS](../../wydania/AccessOS-0.5.0.apk) · [Pracownia](../../wydania/Pracownia-0.5.0.apk) · [Instalacja i wycofanie](../../docs/Uruchomienie050.md) · [Sumy SHA-256](SHA256SUMS.txt)

**Na emulatorze Mila przyjęła polskie polecenie głosowe, otworzyła drugą aplikację, samodzielnie wybrała kolejne elementy i przeczytała zweryfikowany wynik.** Autonomia dotyczy wyłącznie podpisanej Pracowni z fikcyjnymi danymi. Osobną drogą sprawdziliśmy prawdziwy Gmail API w trybie odczytu. Wersja dla właściciela do prób, bez odbioru na Samsungu.

## Co usłyszeliśmy na końcowym APK

| Cel | Rzeczywisty przebieg | Wynik z ekranu i odsłuchu | Od końca pytania do pierwszych słów wyniku |
| --- | --- | --- | --- |
| [Autobus do Płocka](Autobus-odsluch.wav) | [Dwa kliknięcia i wybór etykiety](Autobus-przebieg.txt) | 12:45, stanowisko 8 | ok. 10,9 s |
| [Nowy termin przeglądu](Przeglad-odsluch.wav) | [Dwa kliknięcia i wybór etykiety](Przeglad-przebieg.txt) | Przegląd 12 stycznia, odpowiedź do 8 stycznia. Mila odczytała nowsze ogłoszenie. Liczebniki brzmią nienaturalnie. | ok. 10,1 s |
| [STOP przy szukaniu](Przerwanie-2-przebieg.txt) | Dotknięcie dolnego paska podczas oczekiwania na decyzję | Po zatrzymaniu brak następnego kliknięcia i spóźnionej odpowiedzi w obserwowanej próbie | Bez pomiaru czasu akustycznego STOP |

Obie końcowe próby wykonano na wersji 22. Przed odpowiedzią słychać lokalną zapowiedź „Szukam”. Pomiar pomija zapowiedź, kliknięcia i sygnały. Czasy przybliżone na podstawie końca mowy wejściowej oraz początku właściwej odpowiedzi w odsłuchach, odpowiednio 6,4 → 17,3 s i 7,6 → 17,7 s. Cel 3 s pozostaje otwarty. Pole ready_ms w śladach obejmuje oczekiwanie na zgodę.

Pliki WAV i APK są tylko lokalne. Odsłuch łączy oryginalne pytanie z wyjściem emulatora według czasu rozpoczęcia wprowadzania dźwięku, z wyrównaniem głośności. Zachowano przerwy, z dokładnością do dostarczonych ramek emulatora. Osobno zachowano [wejście autobusu](Autobus-pytanie.wav), [wyjście autobusu](Autobus-wyjscie.wav), [wejście przeglądu](Przeglad-pytanie.wav), [wyjście przeglądu](Przeglad-wyjscie.wav) oraz ślady i pliki wcześniejszych prób, także nieudanych. To dwa osobne zadania.

### Co zrobił operator i co zrobiła Mila

Operator przygotował emulator 5576 bez kont, instalację, parowanie i zgody. Wprowadził mowę syntetyczną Pauliny przez wirtualny mikrofon, w osobnej próbie nacisnął STOP i sprawdził końcowe widoki. Rzeczywisty ElevenLabs Scribe rozpoznał mowę. Qwen3.8 Flash wybrał narzędzie i wskazywał identyfikatory dopuszczonych elementów. Model otrzymywał cel i etykiety, bez trasy, odpowiedzi wzorcowej i zrzutów. Telefon wykonał operacje przez usługę dostępności, potwierdził zmianę po dwóch stabilnych odczytach i odczytał wynik lokalnym głosem. Weryfikacja potwierdza obecność wyniku na ekranie. Trafność obu odpowiedzi sprawdziliśmy także ręcznie.

Serwer działa w Cloud Run. W zadaniu nie było pośrednika na PC, przekierowania ADB ani skryptu klikającego elementy za Milę. Komputer uruchamiał emulator i aparaturę testową. Podczas przejścia do Pracowni mikrofon zostaje zamknięty. Pozostaje dotykowy STOP. Po zakończeniu użytkownik wraca do Mili sam. Wyłączono usługę, potwierdzono pustą listę aktywnych usług, odinstalowano oba APK z 5576 i wyłączono emulator.

## Poczta na osobnym emulatorze

Na 5582 w panelu pilota z autoryzowanym kontem testowym sprawdzono prawdziwe zapytania Google. Po doprecyzowaniu pól odpowiedzi pusta lista dawała „Brak wyników”. Wyszukanie frazy testowej zwróciło listę. Po wyborze wątku aplikacja przeszła przez zapowiedź do „Koniec odczytu”. Weryfikowano jedynie stany aplikacji. Bez zapisu poczty, zrzutów, odsłuchu prywatnej treści, przekazania wiadomości do AI i wysyłki. Przywrócono tryb samolotowy. Próba dotyczyła pośredniego APK z tym samym kodem pocztowym. Wielowiadomościowy wątek sprawdzono na danych zastępczych. Sterowanie głosem rzeczywistą skrzynką oraz streszczenia AI pozostają bez odbioru.

[Zakres i zasady Gmaila](../../docs/Gmail050.md) · [Centrum integracji i STOP](../../docs/Voice050.md). W pilocie dopuszczamy jedynie testowe konto i tematy ze znacznikiem AccessOS. Do dalszej integracji wymagane jest sprawdzenie zasad Google, w tym przejścia na dozwoloną ścieżkę narzędzi AI. Ochrona czasowa wyłącza wybór Gmaila przez model od 1 lutego 2027 czasu warszawskiego. Ręczny panel odczytu pozostaje osobny.

## Wykryte problemy

- [Pierwsza kuchnia](Kuchnia-przebieg.txt) zakończyła się przed pierwszym kliknięciem. Po poprawce stabilizacji okna [druga próba](Kuchnia-2-przebieg.txt) odczytała 19°C. [Pociąg](Pociag-przebieg.txt) potwierdził drogę do rozkładu. Słyszalne urwanie zapowiedzi przy przekazaniu zadania doprowadziło do poprawki sterowania startem i STOP.
- [Powrót do menu](Wersja-przebieg.txt) początkowo był błędnie traktowany jako zapętlenie. Teraz z tego samego widoku usuwamy już wykorzystane działanie. [Druga próba](Wersja-2-przebieg.txt) po błędnym wyborze, powrocie i przewinięciu zakończyła się wynikiem 16.2 po pięciu ruchach.
- Wygasła godzinna sesja testowa. Próba bez wejścia nie była zadaniem modelu. Po ponownym sparowaniu [pierwszy dotyk](Przerwanie-przebieg.txt) trafił 29 pikseli nad paskiem i zadanie doszło do odmowy w ósmym kroku. Właściwy STOP sprawdzono po ustaleniu obszaru dotyku panelu.
- Wczesne wejścia syntetyczne miały uszkodzone znaki diakrytyczne w generatorze Windows. To próby diagnostyczne. Wymuszono poprawny odczyt UTF-8 w generatorze, odsłuchano dwa nowe pytania i dopiero wtedy przeprowadzono końcowe zadania. Nie zmieniano pod nie logiki Mili.

## Serwer i koszty

W Warszawie rewizja mila-00013-x42 obsługuje 100% ruchu. Cloud Build 0341fbd3-2264-4500-9f0c-d313b25ad589. Obraz sha256:34d33d942576e7350554ff19de7816ee4f322016bfb19a41046a5cad55fb6ffe. Sprawdzono gotowość, odpowiedź 401 bez poświadczenia oraz zgodność 13 plików wdrożenia ze źródłami. Rewizja powrotu mila-00012-qcl pozostaje dostępna. Nie przełączano ruchu w ramach testu powrotu.

| Zasób | Dziennie | Miesięcznie | Próby deweloperskie 0.5.0 |
| --- | ---: | ---: | ---: |
| Model | 300 | 6 000 | 9 zadań, 40 wywołań łącznie, w tym 31 decyzji ekranowych |
| ElevenLabs TTS | 30 000 znaków | 300 000 znaków | 0 znaków |
| ElevenLabs STT | 120 min | 20 godz. | 180 s zarezerwowanego czasu |

Licznik deweloperski uwzględnia niepowodzenia. 45 422 tokeny wejścia i 826 wyjścia dają 0,00720152 USD według taryfy serwera. Brak nierozliczonych wywołań deweloperskich. Dla czasu głosu przelicznik rezerwacji daje ok. 0,011 USD. Łącznie ok. 0,0182 USD w tym przeliczeniu, bez budowy, hostingu, magazynu i sieci. To szacunek. Nie odczytywano faktury ani salda abonamentu. Globalny licznik miesiąca nadal wykazuje dwa wcześniejsze braki rozliczenia. Nie zerowano liczników.

Jedno polecenie jak w dwóch końcowych próbach wymagało czterech wywołań. Przy takiej długości zadań sam limit techniczny to 75 zadań dziennie i 1500 miesięcznie. Wspólna pula, koszt, rezerwacje i limity usług mogą zatrzymać ruch wcześniej. Wdrożono do ośmiu decyzji ekranowych po wyborze narzędzia i limit szacowanego kosztu modelu 0,04 USD na zadanie. Zachowawcze miesięczne progi serwera wynoszą 0,60 USD dla modelu i 0,4600032 USD równowartości głosu. Nie kupowano kredytów ani nie zmieniano abonamentu.

## ARTEMIS i prace zespołu

[Audyt kodu](../../docs/Artemis050.md) · [licencje](../../docs/ArtemisLicenses050.md) · [porównanie A/B/C](../../docs/adr/0019-autonomia.md) · [plan](../../docs/superpowers/plans/2026-12-25-autonomous-foundation.md)

- Agent integracji, 307b66b, przygotował obsługę wątku, walidację, cofanie dostępu i testy klienta. Sprawdził także serwer. Użył Context7 do dokumentacji Gmail REST.
- Agent Androida, eaa515f, przeanalizował źródła, licencje i zależności ARTEMIS. Uruchomił wybrane oryginalne funkcje Pythona na danych testowych i sprawdził ryzyka nawigacji. Pełny host i MCP pozostały wyłączone.
- Agent głosu, 5b9f345, przygotował dostępny pasek STOP, komunikaty postępu i centrum integracji. Użył Context7 do sprawdzenia Android WindowManager. Przejrzał obsługę przerwania.
- Lead połączył prace z trzech osobnych kopii, rozbudował istniejący mechanizm zadań, rejestr narzędzi, wymienne konfiguracje dostawców, limity, kontrolę okien i przejście od rozmowy do działania. Wdrożył serwer i przeprowadził odbiór. Użył Superpowers do planu, podziału, diagnozy i weryfikacji. Scribe i Qwen działały przez API aplikacji. Bez użycia wtyczek ElevenLabs, Figma i Kombai.

Wybrano C. Do Kotlina przeniesiono z ARTEMIS kontrolę zachowania warunków planu wraz z informacją licencyjną. Zamiast sterownika wymagającego hosta wykorzystano własny NavService. Ogranicza to ilość przekazywanych danych i pozwala zachować lokalny STOP. Funkcje zaawansowanego modelu pozostają domyślnie wyłączone.

## Powtarzalność i granice

- Dwa APK podpisano tym samym certyfikatem co pilot 0.4.8. Sprawdzono podpisy, sumy z instalacji i wersje. Źródła przed zmianą są pod refs/accessos/base050, po zmianie pod refs/accessos/autonomy050. Pliki prywatne pozostają poza historią źródeł.
- Testy pomocnicze przeszły bez błędów. 476 JVM, 274 Node, 71 w środowisku wykonawczym Androida. Lint debug zgłosił 32 ostrzeżenia w AccessOS i 2 w Pracowni, bez błędów. Symulacje służyły sprawdzaniu granic, przerwań i odmów.
- Do sprawdzenia na Galaxy pozostają m.in. mikrofon, echo, Bluetooth, sprzętowy skrót, działanie przy wyłączonym komputerze, współpraca z TalkBackiem i rzeczywista dostępność obsługi bez wzroku. Pierwsze parowanie wymaga narzędzia właściciela. Nie przeprowadzano prób na fizycznym telefonie.
- Kolejny krok produktu to powrót z zadania do rozmowy, bezpieczne przerwanie głosem w trakcie pracy w drugiej aplikacji oraz użyteczna komunikacja przez dozwolone integracje. Sterowanie dowolnym pakietem, rozpoznawanie obrazu, samodzielna wysyłka i zapamiętywanie ścieżek pozostają poza zakresem tej wersji.
