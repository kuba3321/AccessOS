# Odbiór kontaktów i przekazania na Androidzie

Próby uruchamia operator na odblokowanym AOSP z nietrwałą nakładką, bez kont, w trybie samolotowym i bez aktywnej sieci. Potrzebne są aktualne APK debug i APK instrumentacji z tego samego buildu. Domyślne aplikacje do próby to AOSP Dialer (`com.android.dialer`) i AOSP Messaging (`com.android.messaging`). Nie wykonuj tej procedury na prywatnym telefonie ani na urządzeniu z prywatną historią.

## Sprawdzenie ekranów Telefonu i Wiadomości

1. Sprawdź serial wyznaczonego AVD, brak kont, brak połączenia, ustawione domyślne aplikacje i brak uprawnienia do mikrofonu w AccessOS Debug. Instrumentacja odmawia uruchomienia przy aktywnej sieci lub przy dostępie debug do internetu, mikrofonu, połączeń albo wysyłania SMS.
2. Na tej samej wersji aplikacji i testów uruchom osobno dwa przypadki. Zastąp `SERIAL_QA` wcześniej zweryfikowanym serialem.

   ```powershell
   adb -s SERIAL_QA shell am instrument -w -e suites Contact101DialerTest pl.accessos.test/pl.accessos.PilotChecks
   adb -s SERIAL_QA shell am instrument -w -e suites Contact101SmsTest pl.accessos.test/pl.accessos.PilotChecks
   ```

3. Oczekuj `contact101Handoff=PASS PHONE AOSP foreground view, synthetic readback, no final action` i analogicznego wyniku dla `SMS`. Próba przedstawia fikcyjny numer z zakresu 555, sprawdza jego widoczność w rzeczywistej klawiaturze Telefonu oraz widoczność numeru i fikcyjnego tekstu w rzeczywistym edytorze Wiadomości. Zakończenie odsłuchu jest podane sztucznie. Próba nie naciska przycisku połączenia ani wysyłki i nie nagrywa dźwięku.
4. Jeśli aplikacja zewnętrzna pokaże wprowadzenie lub wybór aplikacji domyślnej, zapisz brak dowodu z tej próby. To operator przygotowuje aplikacje w izolowanym AVD. Po sprawdzeniu porzuć nakładkę testową, w której Wiadomości mogą zachować fikcyjny szkic.

## Sprawdzenie uprawnień, korekty i czasu

- Uruchom `Contact101PermissionDeniedTest` bez `READ_CONTACTS` i `Contact101ProviderTest` na pustej książce z przyznanym `READ_CONTACTS`. Druga próba wymaga testowej możliwości utworzenia i usunięcia fikcyjnych rekordów przez systemowy provider. Sprawdza imienników, początek przydomka, kilka numerów, odświeżenie numeru, anulowanie i usunięcie wpisów. Zastąp wartość `-e suites` w jednym z poleceń powyżej.
- W edytorze wpisz kilka fikcyjnych zdań, wybierz lokalny odsłuch i przejdź do „Popraw treść”. Zmień zdanie. Przycisk otwarcia w aplikacji ma być dostępny dopiero po nowym ukończonym odsłuchu. W drugiej próbie użyj STOP podczas odsłuchu. Ekran ma wrócić bez otwierania aplikacji zewnętrznej. Bez mikrofonu próba sprawdza edycję i unieważnienie zgody, a kolejne fragmenty dyktowania sprawdzają testy z tekstem zastępującym rozpoznaną mowę.
- Zgłoszenie z ostatniej godziny jest liczone według czasu opublikowania przez Androida. Publiczny odczyt zachowuje dotychczasowe ograniczenia poufności. „Dzisiaj” rozpoczyna się o północy w strefie urządzenia. „Ostatnie 24 godziny” oznaczają ruchome okno. Przypadki graniczne mają pokrycie w `NoticeWindow101Test`.

Próba AOSP obejmuje Telefon i Wiadomości. WhatsApp wymaga oddzielnej próby z zainstalowaną aplikacją, numerem międzynarodowym i osobno uzgodnionym zakresem. Wynik tej procedury nie potwierdza rozpoczęcia rozmowy, dostarczenia wiadomości ani odbioru z TalkBackiem.

## Podpis aplikacji WhatsApp

Przed odsłuchem potwierdzenia Mila sprawdza pakiet `com.whatsapp`, bieżący podpis APK zwrócony przez Androida i konkretny komponent. Ponawia sprawdzenie przed zwróceniem jawnej intencji z numerem i szkicem. Zmiana podpisu lub komponentu po odsłuchu wymaga ponownego przygotowania. Lista dwóch zatwierdzonych odcisków SHA-256 pochodzi z deklaracji Digital Asset Links dla tej aplikacji i domeny użytej przez intencję. [Deklaracja wa.me](https://wa.me/.well-known/assetlinks.json) · [Deklaracja WhatsApp](https://www.whatsapp.com/.well-known/assetlinks.json) · [Opis podpisu APK w Androidzie](https://developer.android.com/reference/android/content/pm/SigningInfo#getApkContentsSigners())

Sprawdzenie jest lokalne i wymaga dopasowania jednego bieżącego podpisu do listy zapisanej w aplikacji. Jeśli WhatsApp zmieni certyfikat, jego nowy odcisk wymaga sprawdzenia w oficjalnej deklaracji i aktualizacji AccessOS przed przekazaniem. Przy braku potwierdzenia odbiorcy można wrócić do szkicu i odsłuchać go lokalnie. Zakres obejmuje zwykły WhatsApp, pakiet `com.whatsapp`. WhatsApp Business korzysta z osobnego pakietu i ma osobny zakres odbioru.

`ContactWhatsApp101Test` sprawdza oba opublikowane odciski, odrzucenie innego pakietu, brak podpisu, podstawienie certyfikatu oraz wielokrotny podpis. W próbie na odizolowanym AOSP można dodatkowo potwierdzić, że próba z fikcyjnym numerem nie otwiera przeglądarki ani zawartości zastępczej, gdy pakiet jest nieobecny lub ma inny certyfikat. Odbiór rzeczywistej instalacji WhatsAppa pozostaje do osobnej próby.
