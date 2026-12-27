# 0030 · Prywatny krok, dostęp i kontynuacja zadania

26.12.2026 · [Serwer 0.9.6 wdrożony](../Deploy096.md). Odbiór urządzenia pozostaje osobny.

## Problem i kryteria

Osoba niewidoma chce skorzystać z działającej sesji bez powtarzania polecenia. Aplikacja zewnętrzna może jednak otworzyć formularz, ujawnić informacje poufne lub zmienić konto. Wymagamy wyciszenia przed autoryzacją, sterowania bez szukania kontrolek, możliwości zatrzymania, ograniczonego czasu, odwołania zgody i weryfikacji każdego wyniku.

## Rozstrzygnięcia

1. Zostawiamy zwykły przebieg rutynowych operacji. W aplikacji objętej prywatną pomocą zwalniamy mikrofon jeszcze przed otwarciem. Dwie zgodne próbki bezpiecznego widoku pozwalają od razu przejść do uprzednio włączonego odczytu. Nieznany widok zatrzymuje automatyczną kontynuację.
2. Android 14+ może otrzymać jedną próbę ustawienia fokusu na loginie. Dopuszczamy też rozłączną natywną parę login i hasło przy restrykcyjnych warunkach [formularza](../Forms096.md). Nie odczytujemy poświadczeń. O ofercie decydują aplikacja, Android i wybrany dostawca. [Powiązanie Credential Manager z Autofill](https://developer.android.com/identity/autofill/credential-manager-autofill) konfiguruje aplikacja docelowa. [Samsung Pass](https://www.samsung.com/pl/support/apps-services/how-to-create-and-use-a-passkey-in-samsung-pass/) pozostawia potwierdzenie użytkownikowi.
3. [Systemowa sesja asystenta](https://developer.android.com/reference/android/service/voice/VoiceInteractionSession) może zgłosić rozpoznane źródło gestu lub przycisku. Źródło i aktywna rezerwacja pozwalają skrócić nawigację. Nie nadają tożsamości. Publiczne uruchomienie, źródło mieszane lub nieznane prowadzą do chronionego panelu. Ponowne otwarcie nie omija pierwszego.
4. Szybki powrót jest odrębnym wyborem przy konkretnym parowaniu. Bez niego zachowujemy panel, komunikaty i STOP. Nie włączamy automatycznie nagrywania.
5. Lokalny tryb głosu można wybrać przed wypowiedzią. Filtr po transkrypcji nigdy nie cofnie wysłanego audio. Granica sesji obejmuje także spóźnione zdarzenia dekodera.
6. [Cel w RAM](../Goals096.md) mieści sześć wypowiedzi po 500 jednostek UTF-16. Selekcja obejmuje wyłącznie wskazane wypowiedzi użytkownika. Nie utrwalamy całej rozmowy. Zgody na przypomnienie i przekazanie celu są rozdzielone.
7. Zachowujemy daty, godziny, liczby i jednostki po kontroli formatu. Niepewna wartość blokuje automatyczne użycie całości. Wymagamy ponownego podania bezpiecznej prośby. Nie odgadujemy braków.
8. Oczekiwanie 1, 2 lub 5 minut, domyślnie 2, ogranicza również termin zadania. STOP, utrata sesji lub dostępu unieważniają kontynuację. Nie odnawiamy starych uprawnień.
9. Rozwijamy Planner61 i Resume63 w oparciu o dotychczasową adaptację ARTEMIS. Zostawiamy zależności oraz stan ukończonych i niepewnych etapów. Nie odtwarzamy gestów i decyzji. Niepewność Checkera nie wystarcza do zwolnienia blokady. Nie dodajemy zewnętrznego wykonawcy ADB.
10. Po prywatnym kroku dozwolony jest tylko nowy odczyt z jednego widoku. Rozbudowane zadania zachowują lokalne przypomnienie i stan podcelów. Automatyczne wykonanie zmian w wielu aplikacjach wymaga późniejszego odbioru.
11. [Dowody](../../app/src/main/java/pl/accessos/Access96.kt) rozdzielamy na V0 bez dowodu, V1 zgodny widok, V2 potwierdzone pola widoku i V3 świeży jednorazowy wynik dostawcy dla powiązanego konta, zadania oraz generacji. V2 nie nadaje V3. Dowód wygasa po zmianie warunków. Nie przechowujemy sekretów w planie.
12. Trwały profil właściciela reader ma dostęp do ograniczonego odczytu w osobno dozwolonych aplikacjach. Telefon i serwer stosują własne ograniczenia. Rozszerzenie czasowego profilu deweloperskiego na stałe udostępniłoby także gesty, więc zachowujemy jego termin.
13. Nowy protokół [96](../Server096.md) wymaga nowego parowania i zgodności obu stron. Stare uprawnienia nie migrują automatycznie. Zachowujemy starsze kontrakty dla starszych klientów.
14. Pakujemy lokalnie skonsolidowany serwer. [Wycofanie](../Release096.md) wymaga aktualnego rejestru, potwierdzenia odwołań i kontroli otwartych połączeń. Zachowujemy osobną wersję naprawczą.

## Ryzyka i ponowna ocena

Struktura formularza i sygnały producenta urządzenia mogą być niepełne. Filtry mogą mylić kody ze zwykłymi liczbami. Trafność wyboru kontekstu i pól nie wynika z poprawności składni. Przed kontami prywatnymi wymagamy odrębnego odbioru izolacji danych, prawdziwego dostawcy, zachowania skrótu i odwoływania dostępu. Przy rozszerzaniu integracji w 0.10.x wymagamy wiarygodnego identyfikatora konta i potwierdzenia dostawcy dla każdej integracji.
