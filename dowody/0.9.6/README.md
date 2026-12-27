# AccessOS 0.9.6 · Secure Login & Accessibility Refinement

> Aktualizacja z 26.12.2026 · [Wdrożono 0.9.6, 100% ruchu](../../docs/Deploy096.md). Poniższe informacje opisują stan z etapu przygotowania. Obowiązuje aktualna procedura wycofania ze wskazanego raportu. Odbiór urządzenia i kont pozostaje otwarty.

**Prywatny pilot lokalny, 26 grudnia 2026.** Zakończono implementację 0.9.x. Odbiór sprzętowy, dostęp do prywatnych kont i wdrożenie pozostają otwarte. Ostatnie potwierdzone wdrożenie to [0.8.1](../../docs/Deploy081.md). APK sam nie aktywuje funkcji wymagających nowego backendu.

## Jak korzystać po odbiorze

1. **Przed mówieniem** można wybrać na ekranie głównym „Prywatnie na telefonie”. Aby wybór dotyczył również skrótu, przejdź do „Moje sprawy” → „Integracje i sterowanie” → „Rozmawiaj tylko na telefonie, również ze skrótu” i włącz tryb prywatny. Lokalny Vosk i głos urządzenia obsługują ograniczone funkcje. Zdalna inteligencja jest wtedy niedostępna. Nie dyktuj haseł ani kodów. Filtr tekstu nie wycofa nagrania z rozpoczętej wcześniej sesji online.
2. **Po wdrożeniu i osobnym parowaniu** profil właściciela reader pozwoli dopuścić odczyt wybranej aplikacji testowej bez godzinnego profilu deweloperskiego. W „Integracje i sterowanie” → „Sterowanie aplikacjami i obraz” wybierz „Pomoc w logowaniu do wybranej aplikacji”. W „Prywatny krok i powrót do Mili” wybierz przypomnienie lub zgodny odczyt. „Szybki powrót skrótem i odczyt” jest dobrowolny. Zapis dotyczy bieżącego parowania. Odłączenie lub wycofanie dostępu odbiera możliwość kontynuacji.
3. **Przy dostępnym widoku** zwykłe dozwolone zadania zachowują poprzedni przebieg. W aplikacji objętej pomocą Mila najpierw zwalnia mikrofon na wypadek logowania. Po włączeniu szybkiego powrotu może od razu przejść do weryfikowanego odczytu bez oddawania kontroli do logowania. Brak rozpoznania ekranu wstrzymuje automatyczną próbę.
4. **Przy formularzu** lokalny komunikat i haptyka prowadzą do osobistego kroku. W obsługiwanym formularzu Mila może ustawić kursor w pustym loginie. Android może zaproponować zapisane konto. Wybór, odcisk palca, ewentualne dodatkowe uwierzytelnienie i wysłanie formularza należą do użytkownika i aplikacji. Jeśli brak zapisanego konta, użyj innej oficjalnej metody lub odzyskiwania u dostawcy.
5. **Po powrocie** użyj tego samego skrótu asystenta. Jeżeli system nie potwierdzi źródła albo nie włączono szybkiego powrotu, pozostaje panel Mili z dużymi kontrolkami. STOP lub Wstecz w panelu anuluje oczekiwanie. Mikrofon nie uruchamia się automatycznie. Czas na powrót wynosi domyślnie dwie minuty, do wyboru jedna lub pięć, z zachowaniem terminu zadania. Wygaśnięcie wymaga nowej prośby.

## Granice odczytu i danych

- [Formularze i skrót](../../docs/Forms096.md) działają na podstawie metadanych. Można odmówić pomocy również przy poprawnym formularzu. Nie przewidziano uniwersalnej obsługi WebView, arbitralnych identyfikatorów, nakładek, logowania bankowego ani samodzielnego zatwierdzania kont.
- [Cel zadania](../../docs/Goals096.md) żyje w RAM. Do sześciu wypowiedzi po 500 jednostek UTF-16 i do sześciu podcelów. Obejmuje doprecyzowania, poprawki oraz zależności w granicach udostępnionego kontekstu. Brak wartości lub podejrzenie sekretu oznacza prośbę o bezpieczne ponowienie celu. Filtry bywają nadmiernie ostrożne, np. przy długiej liczbie bez jednostki. Nie wznawia się czynności o niepewnym skutku.
- [Profil i protokół](../../docs/Server096.md) rozdzielają zakres właściciela i godzinne sterowanie deweloperskie. Wybór aplikacji może korzystać z dozwolonej historii rozmowy. Nowy odczyt przesyła wskazane wypowiedzi, alias aplikacji i ograniczone grupy wyrazów z pytania, które występują razem w polach. Takie dopasowania też przekazują informację. Obraz, treść pól i wartości wyniku pozostają na telefonie. Model może wskazać do sześciu pasywnych pól jednego widoku. Wynik czyta lokalny głos. Brak odpowiedniego pola może uniemożliwić odczyt.
- V0 oznacza brak podstaw do działania. V1 potwierdza stabilny dozwolony widok. V2 pozwala zweryfikować wskazane pola. Dopiero V3 wymaga oficjalnego wyniku dostawcy dla powiązanego konta, zadania i generacji. Mechanizm wykorzystuje dotychczasową granicę [testowego Google](../../docs/Google092.md). Nie potwierdzono go z prawdziwym kontem. V3 nie upoważnia do innych operacji.
- Zachowanie planu po przerwie nie oznacza samodzielnej realizacji całego złożonego zadania. W pilocie kontynuacja sieciowa obejmuje nowy odczyt. Inne scenariusze mogą wymagać przypomnienia lub nowego polecenia. Po przerwaniu procesu telefonu cel przepada.

## Co sprawdzono

| Zakres | Dowód i wynik |
| --- | --- |
| Kotlin i Java | Zintegrowane 106/106 wybranych kontroli JVM, w tym [formularz](../../app/src/test/java/pl/accessos/Forms96Test.kt), [powrót](../../app/src/test/java/pl/accessos/Return96Test.kt), [dowody](../../app/src/test/java/pl/accessos/Access96Test.kt) i [cel](../../app/src/test/java/pl/accessos/Capsule96Test.kt). |
| Dane głosu | [Privacy96Test](../../app/src/test/java/pl/accessos/Privacy96Test.kt) odrzucił spóźnione zdarzenia i syntetyczne sekrety. Sprawdzono zamknięcie drogi do klienta HTTP przed jego otwarciem, historii, kwalifikacji do pamięci i zewnętrznego TTS. Pierwsza próba ujawniła przyjęcie markera Bearer do historii. [Values96Test](../../app/src/test/java/pl/accessos/Values96Test.kt) ujawnił rozdzielony zapis znacznika. Po poprawkach oba przypadki przeszły. |
| Serwer | 47/47 wybranych kontroli Node na pętli lokalnej i w pamięci, z zastępczym dostawcą. [Testy 96](../../backend42/resume96.test.mjs) potwierdzają odrzucenie spreparowanych żądań przed obciążeniem i brak znacznika w wywołaniach dostawcy, przechwyconych logach i rejestrze. Zbadano także sesje, orkiestrację 71 i rozliczenia. |
| Cofnięcie | Agent serwera sprawdził na syntetycznym rejestrze starszy kod 15c5397, 65040c1 i 30d9439. Nowe poświadczenia 96 zostały odrzucone przez HTTP i WebSocket. Nieodwołane stare sesje wymagają odrębnej obsługi. |
| Dystrybucja | Prywatny build pilot zakończony. apksigner potwierdził v2 i zgodność certyfikatu z APK 0.9.5. aapt potwierdził pl.accessos.pilot, wersję 0.9.6 i kod 39. Archiwum serwera przeszło kontrolę CRC, listy i zgodności bajtowej 18 plików. |

Kontrole logowania i telemetrii obejmują przegląd ścieżek aplikacji i syntetyczny odbiornik serwera. Nie wykonano przechwytywania ruchu telefonu, badania buforów systemu, Logcat ani usług zewnętrznych. Nie uruchomiono tej wersji na emulatorze, fizycznym Samsungu, kontach ani z prawdziwym dostawcą AI. Dostępność skrótu, haptyka, praca Autofill, trafność odczytu i pełna izolacja na urządzeniu czekają na osobny odbiór. Bez płatnych wywołań, publikacji, zmiany chmury, modeli i limitów.

## Materiały lokalne

- wydania/AccessOS-0.9.6.apk · 169 588 360 bajtów · SHA-256 `B9B83216B1E02039A27E8B9C7E9CAE6479EAB932F82B44AC238A9DD6894585B2`
- wydania/AccessOS-backend-0.9.6.zip · SHA-256 `FDB7C977284AC7576026EC4F02FD0E313D81666137CA509BCF35BC1F7B699BE6`
- Lokalne punkty źródeł refs/accessos/control096 i refs/accessos/control095. Poprzedni APK zachowany. Poprawka 65040c1 nadal pod refs/accessos/revoke081. [Procedura wydania i wycofania](../../docs/Release096.md).
- [Decyzje](../../docs/adr/0030-refinement-096.md) · [Plan i odbiór](../../docs/superpowers/plans/2026-12-26-refinement-096.md) · [Dalsze prace](../../ROADMAP.md).

## Zespół

forms96 przygotował formularze, źródła powrotu i panel. continuity96 przygotował kapsułę zadania, walidację wartości i zależności. backend96 przygotował profil reader, zgodność protokołu, odwołania i kontrolę wycofania. Dwaj pierwsi sprawdzili również integrację. Koordynator połączył zmiany z głosem, nawigacją, zgodami i weryfikacją dostępu, ograniczył wybór historii i wykonał odbiór lokalny. Superpowers wspierało podział prac, testy i recenzję. Context7 i oficjalna dokumentacja Androida posłużyły do sprawdzenia sygnałów sesji i pól. Analiza kodu ARTEMIS dotyczyła planowania i rozróżnienia wyniku niepewnego. Nie uruchamiano ARTEMIS przez ADB.
