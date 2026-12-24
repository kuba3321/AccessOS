# Mila 0.4.6 • rozmowa na Androidzie

[Projekt w Figmie](https://www.figma.com/design/KClG2mAp0M75JKFvE6uxqn?node-id=3-26) · [poprzedni ekran główny](../dowody/0.4.5-voice.2/Online.png) · [odpowiedź](../dowody/0.4.5-voice.2/Odpowiadam.png) · [głosy](../dowody/0.4.5-voice.2/Wybor.png)

## Cel i decyzje

Osoba niewidoma może rozpocząć rozmowę po polsku, odróżnić oczekiwanie na zgodę od otwartego mikrofonu, zakończyć rozmowę dotknięciem środka i wrócić do lokalnych odczytów telefonu. Po awarii zależy nam na samodzielnym powrocie bez domyślnego wznowienia nasłuchu.

| W 0.4.5-voice.2 | Zmiana w Androidzie 0.4.6 | Jak sprawdzić |
| --- | --- | --- |
| Osobne kafle pod przykładowym pytaniem | Jedna grupa skrótów z pomocą „Co potrafi Mila?” | „Odczytaj krótką instrukcję” korzysta z lokalnej mowy. Podczas odczytu środkowy STOP ma przerwać głos. |
| Kontury obracają się przy zmianie fazy | Kontury i wskaźnik poziomu przyjmują też bieżącą amplitudę. W ustawieniach można ograniczyć ruch. | W ciszy ruch powinien wygasnąć. Po zmianie preferencji oraz przy wyłączonych animacjach Androida sprawdzić, czy pozostają tekst i przyciski. |
| Piętnaście próbek w pięciu grupach | Elara, Hekate i Lira na początku, Justyna na telefonie, pozostałych 12 wyłącznie do odsłuchu. Warianty bez plików pokazują tylko zainstalowane głosy. | Po zgodzie sprawdzić głosy na serwerze, odsłuchać i wybrać. Po ponownym wejściu ma pozostać wybór, dostępność trzeba potwierdzić ponownie. |
| Diagnostyka deweloperska widoczna w pilocie | Ustawienia prywatnego wydania zawierają wybór głosu, połączenie, ograniczenie ruchu, dostęp i ćwiczenia. | Porównać ustawienia i pomoc. Wyjść przez Wróć. Sprawdzić po odmowie mikrofonu. |

### Obsługa i bezpieczeństwo

- Na ekranie startowym Mów pozostaje na środku. Przy połączeniu online trzeba po informacji o odbiorcach ponownie wybrać Mów. Podczas oczekiwania na zgodę przycisk Mów leży pod STOP. Nie zamieniaj akcji w istniejącym przycisku.
- W rozmowie STOP poprzedza w kolejności dostępności nagłówek stanu, a nagłówek poprzedza oznaczenie trybu. Stop działa od początku dotknięcia. Dotknięcie wolnej części panelu także przerywa rozmowę. Nagłówek nie wymusza odczytu równolegle z głosem Mili. Komunikat błędu wskazuje sprawdzenie połączenia i drogę bez internetu.
- Przy odsłuchu głosów wracanie i STOP pozostają w stałym nagłówku. Odczyt wyborów działa lokalnie. Podczas eksploracji dotykiem system może odczytywać zmianę statusu, a aplikacja pomija powtórne wypowiadanie imienia próbki. Ulubiona próbka z danej grupy i wybrany głos rozmowy to dwie różne preferencje. STOP podczas zapowiedzi próbki nie może dać prawa do wyboru jej do rozmowy.
- Interfejs używa systemowej czcionki bezszeryfowej i średniej grubości nagłówków. Mięta wskazuje Mów, brzoskwinia STOP, tekst i osobne przyciski zachowują znaczenie bez koloru. Tło przechodzi od granatu do ciemnego atramentu. Przy dużych literach grafika ustępuje miejsca nagłówkowi. Nie zapisujemy poziomu dźwięku. W pamięci preferencji wyświetlania zapisuje się jedynie przełącznik ograniczenia ruchu.

## Trzy warianty ekranu rozmowy

W publicznej [Kombai Gallery, Audio & Video Recorder](https://kombai.com/gallery/mobile/audio-and-video-recorder/) porównaliśmy trzy podglądy mobilne. Poniższe propozycje dotyczą natywnych widoków Androida. Podglądy iOS pozwalają ocenić kompozycję. Nie potwierdzają działania gestów, mowy ani kolejności fokusu.

| Przykład z galerii | Wariant dla Mili | Decyzja |
| --- | --- | --- |
| [Solen](https://kombai.com/gallery/inspirations/audio-video-recorder-ios-2/) oddziela świetlistą kulę od przycisku zatrzymania. | Nad środkiem ekranu widać kontury i pełny opis stanu. W środku pozostaje duży przycisk z ikoną i napisem. | Zachowujemy ten układ przy standardowym piśmie. Stałe położenie STOP pozwala przerwać rozmowę bez szukania ikony. |
| [Larkwell](https://kombai.com/gallery/inspirations/audio-video-recorder-ios-1/) pokazuje prosty przebieg audio i niewiele elementów sterujących. | Przy dużych literach pierwszeństwo ma nagłówek. Po ukryciu dekoracji cały odzyskany obszar służy tekstowi. | Wybieramy ten wariant dla małych ekranów i powiększonego pisma. Ograniczenie ruchu nadal działa niezależnie od rozmiaru tekstu. |
| [Marlowe](https://kombai.com/gallery/inspirations/audio-video-recorder-ios-3/) umieszcza propozycje pytań nad dolnym paskiem nagrywania. | Na starcie można by wyświetlać kilka gotowych pytań pod przyciskiem Mów. | Zostawiamy jeden skrót „Co potrafi Mila?”. Dodatkowe propozycje wydłużyłyby listę elementów do przejścia. |

### Próba z powiększonym pismem

Na ekranie głównym porównaj ten sam widok przy skali pisma 1,0 i 1,5 na ekranie pionowym o wysokości co najmniej 690 dp, z krótką podpowiedzią. Gdy widać grafikę, odstęp pod nią ma wynosić 12 dp. Przy skali 1,5 grafika i jej margines mają zniknąć razem. Sprawdź możliwość przewinięcia długiego tekstu oraz położenie i działanie STOP po rozpoczęciu operacji.

W wersji `b872efb` kontrola kodu wykazała, że oddzielny element `Space` zajmował 12 dp również po ukryciu grafiki. W [HomeView.kt](../app/src/main/java/pl/accessos/HomeView.kt) odstęp jest teraz dolnym marginesem grafiki. Powtórzona kontrola struktury potwierdziła usunięcie osobnej przerwy i obecność STOP w obu orientacjach. Po zmianie przeszło 117 testów JVM z klas `Mila*` i `SessionTest` bez kontroli plików modeli. Sama kontrola kodu i testy JVM nie mierzą położenia na urządzeniu.

## Źródła i granice dowodów

Agent 3 utworzył plik przez Figma, sprawdził jego biblioteki i style, a następnie zapisał 12 edytowalnych widoków z paletą Ice, tekstami Roboto i komponentami. Kontrola struktury i podglądu po poprawce wykazała 100 warstw tekstu, 22 instancje, zero bitmap oraz środek akcji na wysokości 418 z 836 jednostek w siedmiu widokach. Makiety mają skrócone treści, statyczne przebiegi i przykładowy wariant parowania. Nie użyto prywatnych danych ani nagrań. Zapytanie Mobbin o ekran słuchania odrzucono z powodu wymogu płatnego planu. Punktem odniesienia były powyższe obrazy i kod Androida.

Agent 3 użył instrukcji TDD Superpowers. Testy stanu ruchu, rozdziału głosów, częściowej instalacji i krótkiej pomocy zawiodły na szkielecie, następnie przeszły. Łącznie 117 testów JVM z klas Mila* i SessionTest w wydzielonej kopii roboczej. W tej kopii pominięto kontrolę obecności modeli mowy na dysku, nie budowano APK. Testy obejmują kontrast tekstu względem skrajnych kolorów tła. Nie potwierdzają fizycznego odtwarzania, reakcji na głos, integracji sygnału wyjściowego, gestów TalkBacka ani zachowania Samsunga.

W próbie zintegrowanej utrwal osobno ekran startowy, oczekiwanie na zgodę, nasłuch, odpowiedź, pomoc i obie części listy głosów. Historyczny Display045.py oczekuje w jednej grupie Luny, Seleny i Elary. Od 0.4.6 Elara występuje w osobnej sekcji powyżej. Przy powiększeniu pisma sprawdź każdy zestaw osobno oraz stałe położenie STOP. Nie włączaj TalkBacka bez zlecenia.
