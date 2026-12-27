# Jednorazowy odczyt po powrocie do aplikacji

Po samodzielnym zalogowaniu użytkownik może zatwierdzić ponowne użycie pierwotnego pytania. Na podstawie świeżego widoku Mila próbuje wskazać jeden pasywny tekst do lokalnego odczytu po polsku. Wynik może być niepełny, a samo wskazanie pola nie dowodzi wykonania zadania. STOP przerywa żądanie i wyklucza późniejszy wynik. Po odmowie lub błędzie można samodzielnie wrócić do aplikacji. Brak automatycznej powtórki, wznowienia mikrofonu i gestów.

## Dostępność

Tryb wymaga ponownego parowania po [poprawce serwera 0.8.1](Release090.md) z obsługą odwołania sesji 90 i dotychczasowym odbiorcą danych. Dostęp do sterowania musi być dopuszczony na serwerze. Wcześniejsze parowanie umożliwia lokalne przypomnienie. W aplikacji oddzielnie włącz asystę dla pakietu oraz kontynuację dla parowania. Każda próba przesłania wymaga wyboru w bieżącym panelu. Obecna implementacja nie rozpoznaje tożsamości zalogowanego konta.

## Zakres danych i zgoda

Integracja wymaga oddzielnego uprawnienia do asysty, aktualnego parowania deweloperskiego i jednorazowej zgody na odczyt w tej aplikacji. Do odbiorcy Qwen w Singapurze przez serwer Mili mogą trafić pierwotne pytanie, alias aplikacji i informacja, które słowa pytania wystąpiły razem w poszczególnych pasujących polach. Taka informacja może ujawnić obecność szukanej treści. Jeśli użytkownik tego nie chce, pomija odczyt.

Telefon porównuje całe słowa z co najmniej pięciu liter, z pominięciem wielkości liter i słów z nazwy aplikacji. Zapis i kolejność zachowuje z pytania. Różne formy gramatyczne mogą nie pasować. Identyczne zestawy słów dla różnych pól, brak dopasowania, podejrzenie danych logowania albo utrata zgody przerywają próbę. Pola objęte ochroną i ich nakładające się obszary pozostają wyłączone. Zgoda na odczyt nie obejmuje wysyłania tekstu pola, jego stanu, geometrii, obrazu, historii ani wyniku.

## Kontrakt i weryfikacja

[Klient](../app/src/main/java/pl/accessos/Read95.kt) tworzy nowe zadanie z jedną aplikacją. Pierwsze żądanie do `/v2/turn` ma numer 0. Tylko pojedyncze wskazanie tej aplikacji umożliwia krok 1 z tym samym identyfikatorem i celem. Kandydaci dostają numery według posortowanych etykiet z pytania. Techniczne pola roli i prostokąta mają stałe wartości. Listy operacji są puste. Klient przyjmuje wyłącznie dokładną odpowiedź `done` dla zaoferowanego numeru i zwraca lokalny identyfikator. Przed wysłaniem ciała każdego żądania i przed wypowiedzeniem tekstu integracja ponownie sprawdza uprawnienie, zgodę, stan STOP, identyczność świeżego widoku i dostępność pola. Wycofanie funkcji wymaga wyłączenia wywołania klienta. Serwer i magazyn pozostają bez zmian.

Sprawdzenie offline obejmowało [testy JVM z atrapą transportu](../app/src/test/java/pl/accessos/Read95Test.kt) oraz osobne wywołanie funkcji `validTask`, `launch60`, `screenPayload` i `screenAction` z `backend42/capabilities.mjs` w punkcie [wdrożenia 0.8.1](Deploy081.md) o skrócie `15c5397`. W syntetycznym kroku 1 dostępne były tylko `abort` i `done`. Bez próby na urządzeniu, koncie, z TalkBackiem, modelem lub działającą usługą.
