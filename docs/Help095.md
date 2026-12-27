# 0.9.5 · Prywatny krok i powrót do Mili

## Przygotowanie

Wybierz **Moje sprawy → Integracje i sterowanie → Prywatny krok i powrót do Mili**. Przycisk **Jak wykonać prywatny krok?** odtwarza instrukcję na telefonie. Pilot służy wyłącznie do pracy na fikcyjnych danych bez kont.

- Od Androida 14 możesz wybrać **Ustaw dostawcę haseł i kluczy w Androidzie**. Poczekaj na informację o wyłączeniu mikrofonu i naciśnij **Otwórz ustawienia dostawcy**. Dostawcę wybierasz w systemie. AccessOS nie odbiera wyniku. Jeśli skrót nie działa, w ustawieniach telefonu wyszukaj hasła lub autouzupełnianie.
- W **Integracje i sterowanie → Sterowanie aplikacjami i obraz → Pomoc w logowaniu do wybranej aplikacji** zatwierdź konkretną aplikację. To zastępuje zwykłe sterowanie tą aplikacją. Cofnięcie dostępu pozostaje w tym samym menu. Używaj wyłącznie izolowanego urządzenia testowego. Po włączeniu asysty polecenie i nazwa dozwolonej aplikacji mogą trafić do wskazanego odbiorcy już w rozmowie rozpoczynającej zadanie.
- Po sparowaniu możesz wybrać minutę, dwie minuty (domyślnie) lub pięć minut oczekiwania. Dłuższe oczekiwanie nie przedłuża autoryzacji. Przy przekazaniu ze zwykłej nawigacji nadal obowiązuje wcześniejszy termin i maksymalnie dwie minuty.
- **Tylko lokalne przypomnienie celu** pozwala odtworzyć krótkie polecenie bez kolejnego połączenia z modelem. Domyślnie wyłączone. Polecenia dłuższe niż 160 znaków, z cyframi lub nieprzechodzące filtrów nie są przyjmowane do przypomnienia. Nie mów Mili sekretów nawet w pierwotnym pytaniu.
- **Kontynuacja odczytu** jest domyślnie wyłączona. Wysłuchaj zasad i zdecyduj, czy włączyć ją dla tego parowania. Mila może tymczasowo zachować polecenie odczytu w pamięci roboczej. Dopiero po osobnym wyborze kontynuacji może przesłać temu samemu odbiorcy przez Warszawę polecenie, nazwę aplikacji i grupy pasujących słów z polecenia. Przy kontynuacji powstają maksymalnie dwa dodatkowe zapytania. Drugie ujawnia występowanie szukanej treści. Ta opcja wymaga zgodnego parowania z obsługą odwołania sesji 90. Na ostatnim potwierdzonym wdrożeniu 0.8.1 pozostaje niedostępna. Wybrany wiersz odczyta lokalnie. Cofnięcie zgody jest dostępne w tym samym menu.

## Powrót

Po informacji o wyłączeniu mikrofonu Mili samodzielnie wybierz metodę obsługiwaną przez dostawcę. Gdy nie ma propozycji, skorzystaj z czytnika ekranu lub pomocy dostawcy. Nie dyktuj haseł ani kodów. Otwórz AccessOS lub użyj skrótu asystenta. W trakcie oczekiwania skrót prowadzi do panelu bez włączania nasłuchiwania.

Pierwszy przycisk **STOP** i gest Wstecz anulują oczekiwanie. Po nagłówku i instrukcji pojawią się dostępne działania. Krótka wibracja zależy od ustawień telefonu.

1. **Kontynuuj odczyt** jest dostępne tylko dla uprawnionego odczytu. Przycisk zleca świeże sprawdzenie okna i zgodnie z podanymi zasadami pozwala ponownie wysłać polecenie. Nie przywraca wcześniejszej autoryzacji.
2. **Sprawdź okno na telefonie** działa lokalnie i nie potwierdza logowania. Jeśli Mila nie może potwierdzić okna, obsłuż aplikację samodzielnie. W trybie asysty możesz wrócić skrótem w granicach czasu. W zwykłej nawigacji potrzebne będzie nowe zadanie.
3. **Przygotuj autouzupełnianie** służy wyłącznie do ustawienia fokusu, gdy zezwalają na to warunki aplikacji. Propozycję wybierasz samodzielnie.
4. **Przypomnij moje polecenie na głos** odczytuje dostępne polecenie na telefonie. Użyj w prywatnym otoczeniu. **Powtórz instrukcję** odtwarza ogólną pomoc.

## Weryfikacja i ograniczenia

[Testy JVM](../app/src/test/java/pl/accessos/Assistance95Test.kt) sprawdzają wybór ścieżki skrótu, granice czasu, zmianę parowania i kolejność dozwolonych działań po zwolnieniu nagrywarek. Wersja 0.9.5 rozszerza mechanizm [prywatnego kroku](Handoff091.md). Do odbioru na urządzeniu pozostają odsłuch, wibracje, fokus, gesty, otwarcie i opuszczenie ustawień systemowych oraz powrót z warstwy asystenta. Wcześniej skrót otwierał zwykłą ścieżkę rozmowy. W próbie po zmianie należy sprawdzić osobno skrót przed zwolnieniem nagrywarek i po nim, brak nasłuchiwania, STOP, Wstecz, utratę okna i brak reakcji po upływie czasu. Próby na urządzeniu wymagają osobnego uzgodnienia.

Kompilacja z Android SDK 36. [Uruchamianie panelu asystenta](https://developer.android.com/reference/android/service/voice/VoiceInteractionSession#startAssistantActivity(android.content.Intent)) i [wybór dostawcy od API 34](https://developer.android.com/reference/kotlin/androidx/credentials/CredentialManager#createSettingsPendingIntent()) zgodnie z dokumentacją Androida. Żądanie ustawień odpowiada [implementacji AndroidX](https://github.com/androidx/androidx/blob/androidx-main/credentials/credentials/src/main/java/androidx/credentials/CredentialManagerImpl.kt). Wymagany jest jeden dostępny systemowy odbiorca. Context7 zwrócił ogólną dokumentację bez potwierdzenia wersji API. Nie dodano biblioteki ani uprawnienia.
