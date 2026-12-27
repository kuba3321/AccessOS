# 0029 · Pomoc przy logowaniu w cudzej aplikacji

Decyzja dla lokalnego pilota 0.9.5. Użytkownik ma móc wrócić do celu bez powtarzania polecenia po prywatnym kroku. Wcześniejsza nawigacja nie dowodzi wyboru właściwego konta i nie może wznowić starej czynności.

## Decyzje

1. Korzystamy z metod obsługiwanych przez aplikację i wybranego dostawcę Androida. Nie tworzymy magazynu haseł ani usługi Autofill. Nie pozyskujemy kodów z SMS, powiadomień lub schowka. Wybór konta, potwierdzenie biometryczne i odzyskanie dostępu należą do użytkownika i dostawcy.
2. Asysta jest osobnym uprawnieniem dla wybranej aplikacji testowej od Androida 14. Zastępuje zwykły dostęp. Polityka wyklucza m.in. aplikacje bankowe i menedżery haseł. Zezwolenie na korzystanie przez aplikację z biometrii nie dopuszcza do automatycznego sterowania nią. Filtr uprawnień sam nie dowodzi bezpieczeństwa.
3. Po wskazaniu jednej zatwierdzonej aplikacji kończymy bieżącą pracę, w tym rejestrację dźwięku. Brak potwierdzenia zwolnienia nagrywarek zamyka próbę. Otwarcie nie powoduje obserwacji procesu logowania. Blokada nagrywania obejmuje też powrót i odczyt.
4. Powrót przez skrót asystenta lub jawne otwarcie programu prowadzi do panelu. Sam skrót nie udziela zgody. Powrót aktywności bazowej po zamknięciu rozmowy nie jest żądaniem pokazania panelu. Polecenia dostępne są przyciskami z opisami. Pomoc głosową w prywatnym kroku zapewnia synteza na urządzeniu. Nasłuchiwanie poleceń podczas logowania wykluczamy.
5. Po osobnym wyborze dopuszczamy jedną próbę ustawienia kursora w jednoznacznym pustym polu. Ograniczenia i ryzyko niepoprawnych metadanych opisuje [kontrola struktury](../Probe095.md). Nie wywołujemy autouzupełniania w imieniu cudzej aplikacji i nie klikamy podpowiedzi.
6. Czas na odrębny prywatny krok to 1, 2 lub 5 minut według czasu monotonicznego. Domyślnie dwie. Wcześniejszy budżet, sesja rozmowy i potwierdzenia nie przechodzą do kolejnej operacji. Stary tryb przerwania nawigacji pozostaje ograniczony pierwotnym terminem i limitem dwóch minut.
7. Opcjonalne tymczasowe przypomnienie przechowuje tylko dopuszczone pytanie w RAM. Nie zapisuje go w intencji, doświadczeniach ani historii spraw. Odrzucenie sekretów na podstawie formatu jest dodatkowym filtrem. Nie dyktować sekretów w otwartej rozmowie. Nie gwarantujemy fizycznego wymazania obiektów zarządzanych przez JVM.
8. Opcjonalna [kontynuacja](../Read095.md) wymaga osobnego zakresu przy zgodnym parowaniu i wyboru w bieżącym panelu. To nowy odczyt jednego biernego elementu. Nie wykona gestu, zmiany danych ani zatwierdzenia. Rozpoznanie układu nie stanowi dowodu zalogowania, tożsamości konta ani wykonania pierwotnego zadania. Przy wielu kontach potrzebne będzie potwierdzenie dostawcy przez konkretną integrację.
9. STOP, wyłączenie ekranu, odłączenie usługi, utrata bieżącej zgody lub procesu kończą oczekiwanie. Porównujemy uprawnienia także z momentem zaoferowania aplikacji modelowi. Po rozpoczęciu odczytu sprawdzamy świeży widok i obecność STOP przed transmisją i wynikiem. Kontrola i zewnętrzne zdarzenia nie są atomowe. Nie można cofnąć wysłanych informacji.

## Alternatywy i konsekwencje

Pozostawienie wyłącznie powrotu do nowej rozmowy wymagałoby od użytkownika powtórzenia celu. Automatyczne wznowienie planu po zniknięciu pola hasła grozi działaniem na niewłaściwym koncie. Ograniczamy kontynuację do odczytu, bez nadawania modelowi uprawnień w oknie autoryzacji. Ponownie wykorzystujemy rozdzielenie obserwacji, wykonania i weryfikacji z istniejącej adaptacji ARTEMIS. Nie dołączamy operatora obrazu ani nowego transportu.

Odbiór fizycznego skrótu, przechodzenia między zadaniami Androida i sugestii dostawców wymaga odrębnej próby. Do wycofania asysty wystarczy odpiąć aplikację oraz wyłączyć zapamiętywanie celu. [Zasady wydania](../../dowody/0.9.5/README.md).
