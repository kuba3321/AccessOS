# ADR 0028 · Secure Identity · 0.9.0–0.9.4

## Problem

W wersji 0.8.3 usunięcie kodu telefonu nie odbierało poświadczenia serwera. W trakcie zmiany okna głos mógł nadal płynąć do Scribe. Wynik autoryzacji pamiętał flagę aktywności, a część zgód dzieliły różne parowania tego samego odbiorcy.

## Decyzja

Zostaje jeden właściciel. W [Identity90](../../app/src/main/java/pl/accessos/Identity90.kt) generacja bieżącego procesu oddziela zadania od trwałego parowania. Odłączenie, ponowne powiązanie i wygaszenie ekranu przerywają pracę. Wygaszenie ekranu nie usuwa parowania ani danych. Zgody na sterowanie i odczyty są rozdzielone losową przestrzenią parowania. Po aktualizacji właściciel ponownie wybiera uprawnienia. Samo przełączenie Scribe zachowuje przestrzeń. Serwer odwołuje konkretną generację. Osobno kończy się lokalny dostęp do poczty i osobno użytkownik zarządza zgodami konta Google.

1. [Odłączenie i serwer](../Session090.md). Niezależna poprawka dla 0.8.1 w lokalnym refs/accessos/revoke081. Przed wysyłką trzeba ponownie sprawdzić aktywną rewizję i pakiet. Nie odtwarzać starej kopii rejestru przy powrocie.
2. [Zamknięcie głosu](../Handoff091.md). Przy parowaniu, przed wywołaniem Google i przed potwierdzeniem Androida aplikacja odcina dźwięk. Po przerwaniu nawigacji użytkownik może zlecić świeże sprawdzenie okna. Nie udziela ono zgody na dalsze operacje. Zachowujemy weryfikację skutku oraz odrzucanie powtórek z Runtime60 i kontroli ARTEMIS. Nie przekazujemy do zewnętrznego operatora widoku autoryzacji ani wcześniejszej trasy.
3. [Google](../Google092.md). Użytkownik samodzielnie wybiera konto i zatwierdza w interfejsie Google. Pilot pozostaje przy jednej testowej skrzynce. Nie tworzymy poświadczeń logowania do odrębnego konta AccessOS.
4. [Polityka ryzyka](../../app/src/main/java/pl/accessos/Policy93.kt). [Kontekst jednego pytania](../Context093.md) po odrębnej zgodzie. Rozszerzenie wymaga obu końców protokołu, również przy zmianie modelu. Nie dajemy dostawcy pamięci trwałej.
5. [Migracja formatu](../Storage094.md) i [publiczne widoki aplikacji](../Paths094.md). Właściciel może zrezygnować z uczenia aplikacji. Kontroler nie potrafi dowieść, że dowolna aplikacja nie ma aktywnego konta. Stąd wymóg izolowanego pilota.

## Zakres ryzyka

| Poziom | Przykład | Warunek |
|---|---|---|
| R0 | Informacja o funkcjach i ograniczeniach | Bez pozyskiwania prywatnego wyniku |
| R1 | Dozwolony lokalny odczyt | Odblokowany telefon, bieżące uprawnienie, właściwy profil i termin |
| R2 | Nawigacja lub odwracalna zmiana | Bezpieczna zakładka i przewijanie zgodnie z Guard60. Pozostałe dozwolone działania zachowują wcześniejsze wymagania potwierdzeń |
| R3 | Usunięcie wpisu, sprawy, wszystkich dróg albo wyczyszczenie pamięci | Pełna zapowiedź, świadoma decyzja i świeże uwierzytelnienie systemowe. Jednorazowe użycie dla tej operacji i rewizji |
| R4 | Logowanie, płatność, nieznane lub zabronione działanie | Odmowa automatyzacji. Autoryzację prowadzi użytkownik w systemie lub u dostawcy |

Mapa dotyczy wdrożonych ścieżek. Nie nadaje R3 dowolnemu narzędziu, które mogłoby w przyszłości wysyłać wiadomości. Wycofanie dostępu jest możliwe bez autoryzacji podwyższonej. Usunięcie zgody na poznawanie jednej aplikacji usuwa jej drogi i wspólne procedury. Aktualizacja postępu nie może usuwać aktywnych spraw ani zmieniać ich opisów, zakresu i czasu powstania.

W [NativeApproval93](../../app/src/main/java/pl/accessos/NativeApproval93.kt) warunkiem wykonania R3 jest użycie klucza Android Keystore po każdorazowej autoryzacji. Android 11 lub nowszy, silna biometria albo kod blokady w systemowym oknie. Głos i sam odblokowany ekran nie wystarczą. Zmiana rewizji lub utrata ekranu zamyka próbę. Starsze systemy odmawiają tej ścieżki. Osoba znająca kod blokady może potwierdzić operację. Nie jest to dowód tożsamości prawnej. Zobacz [BiometricPrompt](https://developer.android.com/identity/sign-in/biometric-auth) i [Android Keystore](https://developer.android.com/privacy-and-security/keystore).

## Alternatywy i granice

Nie przechowujemy haseł ani drugiego kompletu poświadczeń dostawcy. Credential Manager i passkeys pozostają właściwą ścieżką, gdy AccessOS będzie potrzebował samodzielnego logowania do własnej usługi z serwerową weryfikacją. Obecny pilot korzysta z istniejącego parowania właściciela. Nie zastępujemy zgody OAuth kodem blokady.

Nie gwarantujemy cofnięcia pakietów już przekazanych do sieci ani natychmiastowej detekcji wylogowania w obcej aplikacji. Należy ponownie ocenić rozwiązanie przed obsługą rzeczywistych kont, logowaniem wielu osób, uruchomieniem nowego odbiorcy, zmianą wymogów Google i publikacją poza pilotem. Przed próbami z kontami wymagany odbiór odwołania, przerwania i dostępności bez wzroku.
