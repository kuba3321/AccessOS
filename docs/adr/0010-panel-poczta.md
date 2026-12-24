# ADR 0010 · Odczyty testowe, przerwanie i lokalne zapowiedzi

Status przyjęty dla pilota 0.3.0-device.3. [Wyniki odbioru](../../dowody/0.3.0-device.3/README.md).

## Problem i kryteria

Mila musi odpowiedzieć na pytanie o bieżący ekran, rozróżnić datę wizyty od terminu odpowiedzi, zachować list po przerwaniu i zamilknąć po anulowaniu. Koszt oczekiwania ponosi użytkownik słuchający telefonu. Priorytety to brak samodzielnych czynności na telefonie, prawidłowe źródło, brak kolizji głosów, krótka cisza i możliwość badania osobno Androida i dostawcy.

## Decyzja

1. **Android**. [Usługa debug](../../app/src/main/java/pl/accessos/LabScreenService.kt) na API 33+ odczytuje na żądanie wyłącznie mały widoczny panel demonstracyjny AccessOS. Ograniczenie zdarzeń do pakietu uzupełniają kontrola okna i typu węzłów, identyfikatory, zakaz pól edytowalnych i weryfikacja całej kombinacji etykiet. Pamięć podręczna węzłów jest wyłączona. Pobrane dwukrotnie wyniki muszą się zgadzać. Pusty panel, zmiana podczas próbkowania i odmowa mają osobne statusy. Po odczycie znacznik strony i usługi zabezpiecza kolejkę dźwięku także po powrocie do tego samego widoku. Utrata aktualności wycofuje głos i kończy połączenie z lokalnym komunikatem. Brak gestów, zrzutów i przycisku zatwierdzającego działanie. Zdjęcie ekranu do oceny wykonuje oddzielnie narzędzie QA na PC.
2. **Pośrednik**. [Fikcyjna poczta](../../bridge/mailbox.mjs) wyszukuje nadawcę i temat po słowach. Sortuje według czasu odebrania. Przekazuje modelowi podsumowanie, bez identyfikatora. Odczyt starszej wiadomości wybiera starszy termin, porównanie i wyszukanie wracają do najnowszej. Po zatwierdzeniu transkryptu i rozpoczęciu przekazywania dźwięku można dopytać o wybrany list. To wcześniejszy moment od fizycznego odtworzenia. Dopiero potwierdzenie odtworzenia zatwierdza szkic. Nowe puste wyszukanie usuwa wybór przy przekazaniu wyniku, sesja kończy się bez zapisu. Brak odbiorców do wysyłki i dostępu do Gmaila.
3. **Zaufanie**. Model wybiera operację na podstawie mowy. Po wywołaniu screen lub mailbox tylko transkrypt wierny podsumowaniu może odblokować PCM. Raz można ponowić samo wypowiedzenie wyniku. [Kontrola](../../bridge/device-voice.mjs) odrzuca też dosłowne powtórzenie wcześniejszego wyniku lub znanej daty bez ponownego odczytu. Nie wykryje każdej parafrazy, błędnej intencji ani różnicy między głosem a transkryptem. Dlatego obowiązuje odsłuch.
4. **Czas i przerwanie**. Zadanie rusza bez oczekiwania na licznik. Ramka processing po wykryciu końca wypowiedzi uzbraja na Androidzie jedną zapowiedź po 2000 ms. Ramka stage zmienia treść bez resetowania czasu. Compare dopiero kiedy mailbox zwróci parę. Zadanie Sol w tle, które trwa po odtworzeniu wstępu, może uzbroić ten sam mechanizm na dłuższe oczekiwanie. Pierwsze audio odpowiedzi usuwa nieuruchomiony licznik. Wspólna kolejka i bariera odtworzenia rozdzielają zapowiedź i wynik. Nowa mowa przerywa strumień i unieważnia poprzednią turę. STOP działa lokalnie. Spóźnione operacje pośrednika są sprawdzane przed wysłaniem wyniku.

## Rozważone alternatywy

- Pełen zrzut do modelu oraz dostęp do wszystkich aplikacji zwiększyłyby obszar danych i ryzyko niezamierzonego ujawnienia. Ograniczony panel pozwala sprawdzić rzeczywiste drzewo, zmianę i brak dostępu. Rozszerzenie wymaga osobnego zakresu i testów.
- Sama historia modelu nie daje kontroli nad źródłem terminu. Wybór listu i poprawne daty utrzymuje pośrednik. Ręczne powtarzanie nadawcy przy każdym pytaniu obciążałoby rozmówcę.
- Zapowiedzi z API wprowadziłyby drugie oczekiwanie. Zestaw pięciu fraz powstaje wcześniej w telefonie z wbudowanego polskiego głosu. Odtwarzanie przez niezależny głośnik mogłoby mieszać mowę. Wybrano wspólny odtwarzacz i bezpieczną granicę.
- Płynne przesyłanie pierwszych słów bez kontroli obniżyłoby czas, ale nie pozwoliłoby zatrzymać złego terminu przed odsłuchem. Na etapie próby buforujemy krótkie wyniki. Wariant do sprawdzenia to lokalne czytanie już zweryfikowanego tekstu z pominięciem powtórnej generacji.

## Ryzyka i warunki rewizji

Przy ponownych pomyłkach w wyborze operacji, częstych poprawkach, opóźnieniu, zmianie głosu lub utracie kontekstu porównać obie ścieżki na nowych pytaniach. Sprawdzić również przypadki echa i cichych wypowiedzi. Na urządzeniu docelowym zmierzyć działanie z TalkBackiem, na różnych wyjściach audio i przy utracie widoczności. Zgoda na pilota obejmuje tylko dane syntetyczne. Inne aplikacje, rzeczywistą skrzynkę, wykonanie akcji i ewentualny dostęp Sol ocenić osobno.
