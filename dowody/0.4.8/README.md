# AccessOS 0.4.8 · Moje sprawy

**Prywatny pilot.** Plik lokalny `wydania/AccessOS-0.4.8.apk`, pakiet pl.accessos.pilot, wersja 21. Podpis APK v2 zweryfikowany. SHA-256 instalatora i kopii na Androidzie to `0FF39012F5DC766F33EDCE758CC01FEE1299BC7DE9BDD2DFE2F8635016E9522E`. [Ekran startowy](Start.png) zawiera bezpośrednie wejście do Moich spraw. Wrażliwe widoki chroni FLAG_SECURE. Poniższe teksty pochodzą z interfejsu testowego bez kont. Pliki WAV są dostępne lokalnie, poza Git.

## Jak skorzystać

Otwórz **Moje sprawy**. Wybierz powiadomienia, plan dnia, przypomnienie lub testowy Gmail. Dostępy włączaj oddzielnie. Aby zadawać pytania w rozmowie online, odsłuchaj informację w „Sprawy w rozmowie z Milą” i wybierz „Włącz sprawy w rozmowie”. Nigdy nie dyktuj tajnych informacji. W trakcie lokalnego odczytu użyj pauzy, przycisku wznawiania lub STOP. Zapis wymaga oddzielnego potwierdzenia. Anuluj, jeśli nie zgadzają się tytuł, dzień lub godzina.

## Co rzeczywiście zadziałało

Na Androidzie 36, AccessOS_Cloud047, emulator-5576 bez kont, operator wybrał funkcje w interfejsie. Testowa [Pracownia](../../fixture/src/debug/java/pl/accessos/fixture/DailyFixture.kt) wprowadziła fikcyjne dane do systemowego kalendarza i wystawiła powiadomienia. Mila wykonała odczyty przez Androida i wypowiedziała wyniki lokalnie. To nie były rozmowy z mikrofonem.

| Próba | Obserwacja |
| --- | --- |
| [Podsumowanie](Ominelo.txt) | Cztery powiadomienia, w tym trzy z Pracowni i jedno systemowe. Jedno oznaczone jako [nieodebrane połączenie](polaczenia.txt). Bez rzeczywistego telefonu od rozmówcy. Odsłuch Ominelo.wav na końcowym APK. Wcześniejsza wersja komunikatu w Co-mnie-ominelo.wav. |
| [Publiczne treści](publiczne.txt) | Odczytano „Paczka czeka w punkcie”. Powiadomienie z kodem pominięto. Po [cofnięciu dostępu](cofniecie.txt) Mila wskazała, gdzie go przywrócić. Nie powtórzyła starego wyniku. |
| [Plan dnia](plan-final.txt) | O 10:30 spotkanie w bibliotece, o 11:30 ukryty tytuł, [następnego dnia](plan-jutro.txt) odbiór paczki o 12:30. W czasie czytania po pauzie stan „Wstrzymano”, po wznowieniu „Odczytuję lokalnie”. STOP wrócił do ekranu głównego. |
| [Zapis po decyzji](lokalne-potwierdzenie.txt) | Systemowy edytor AOSP uległ awarii po przekazaniu propozycji, brak klasy EditEventActivity. Dodano oddzielny zapis do własnego lokalnego kalendarza. [Potwierdzenie po odczycie wpisu](zapis.txt), ponowny [odczyt „Wycieczki”](Kalendarz.txt) i nagranie Kalendarz.wav na poprzednim buildzie tej wersji. Na końcowym APK ten wpis pozostał, a [anulowana propozycja](po-anulowaniu.txt) nie pojawiła się. |
| [Przypomnienie](przypomnienie.txt) | W pierwszym buildzie ustawiono „Spacer” na [00:52](przed-zgoda.txt). Android zarejestrował powiadomienie ok. 00:52:57. Pojedyncza obserwacja. Alarm jest niedokładny i znika przy restarcie. |
| [Prawdziwy Qwen](Qwen.json) | Jedno pytanie tekstowe skierowane do Cloud Run. Flash zaproponował notice/all po 2847 ms. Osobna próba od wykonania w Androidzie. Pomiar nie obejmuje usłyszenia odpowiedzi. |
| Gmail | Włączono API, skonfigurowano Google Auth Platform w trybie testowym i klienta Android dla podpisanego pakietu. Pixel 5582 otworzył autoryzację Google. Nie potwierdzono odczytu ze skrzynki. Przetwarzanie treści sprawdzono na danych fikcyjnych. |

## Zespół i eksploatacja

Trzy osobne drzewa pracy. Agent poczty ee0e17c opracował żądania Gmail API i operacje na wiadomościach, recenzował planowanie. Agent Androida 80ec60f przygotował odczyty i alarmy, sprawdził pocztę. Agent głosu 4d87db4 zmienił wyciszanie, ciszę końcową i sygnalizację lokalnej lektury, sprawdził reguły Androida. Koordynator połączył interfejs, autoryzację, rozmowę i narzędzia, dodał potwierdzany zapis, przeprowadził wdrożenie i próby. Wykorzystano procedury Superpowers oraz Context7 dla dokumentacji. Nie korzystano z prywatnej skrzynki przez wtyczkę Gmail.

Testy JVM debug 425/425, Node 266/266, lint debug 0 błędów i 32 ostrzeżenia. Usługa mila w Warszawie kieruje 100% ruchu do mila-00012-qcl. Brak autoryzacji zakończył się HTTP 401. [Decyzje i wycofanie](../../docs/adr/0018-sprawy.md).

Wywołanie Qwen3.8 Flash zużyło 3209 tokenów wejścia i 25 wyjścia, szacunkowo 0,0004931 USD bez infrastruktury. Stan po próbie 120/120 tur dziennie i 240/600 miesięcznie. Nie zwiększono limitów. Nowych syntez ani rozpoznań ElevenLabs w tej próbie nie było. Nie potwierdzono na żywo przerywania Scribe ani pełnej ścieżki od pytania przez model do głosowego odczytu narzędzia. Nie testowano Samsunga i TalkBacka.

Dalszy odbiór obejmuje autoryzowany odczyt skrzynki testowej, przerwanie i wznowienie prawdziwej lektury, próbę głosową po odnowieniu puli oraz zachowanie alarmów na Samsungu. Szczegóły w [Gmail](../../docs/Gmail048.md), [planie dnia](../../docs/Day048.md) i [głosie](../../docs/Voice048.md).
