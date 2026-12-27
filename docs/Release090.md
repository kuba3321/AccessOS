# Oddzielna poprawka sesji dla serwera 0.8.1

> Aktualizacja z 26.12.2026 · [Wdrożono 0.9.6, 100% ruchu](Deploy096.md). Poniższe informacje opisują stan z etapu przygotowania. Obowiązuje aktualna procedura wycofania ze wskazanego raportu. Odbiór urządzenia i kont pozostaje otwarty.

**Stan lokalny.** Po analizie 0.9.1 zalecam wdrożenie tej poprawki przed odnowieniem prób z kontami. Pozwala odciąć stare połączenie bez jednoczesnego udostępniania wskazówek z pamięci aplikacji (82) ani pojedynczego kontekstu (93). Wymaga odrębnej zgody. Nie publikować bieżącego katalogu roboczego.

- Punkt bazowy 15c5397. Ostatnie potwierdzone wdrożenie w [Deploy081](Deploy081.md). Przed jakąkolwiek aktualizacją sprawdź stan bieżący, także ruch, konfigurację, IAM i wersje sekretów bez odczytu ich wartości.
- Lokalny punkt refs/accessos/revoke081, commit 65040c14f483304afeac2ac5a990746191496792. Względem wdrożonych źródeł zmieniono tylko backend42/asr.mjs, ledger.mjs, server.mjs i dodano session90.test.mjs. Kod testów nie wchodzi do obrazu. Lista produkcyjna ma pochodzić z pakietu 081. Nie zmieniaj limitów, kont usług, kluczy, odbiorców ani modeli.
- Kontrole w oddzielnym katalogu z zależnością ws 8.23.4. Lokalnie 41/41 przypadków server.test.mjs i session90.test.mjs. Sprawdzone ograniczenia roli, cofnięcie podczas transmisji, odrzucenie starej generacji, rozliczenie po rozłączeniu, brak negocjacji 82. Brak potwierdzenia działania na Cloud Run.
- Starszy klient nie ma polecenia zdalnego. Nowy klient rozpoznaje dostępność 90 przy świeżym parowaniu. Serwer po poprawce pozwala właścicielowi unieważnić istniejącą generację. Nie używać hasła właściciela na telefonie. [Kontrakt](Session090.md).

## Koszt i niezawodność

W procesie obsługującym odwołanie funkcja przerwania uruchamia się po zapisie zmiany. Inna instancja czyta trwały stan przed kolejną porcją danych i przy bezczynności co około sekundę. Odczyt i transmisja nie są jedną transakcją. Nie da się wycofać wysłanego dźwięku. W przypadku utraty połączenia z magazynem serwer przerywa strumień. Potrzebny krótki odbiór opóźnień i liczby odczytów w chmurze.

Szacunek wyłącznie dla operacji odczytu. Przy standardowym magazynie z płaską przestrzenią nazw i stawce 0,0004 USD za 1000 operacji klasy B 25 odczytów na sekundę przez 20 godzin daje 1 800 000 odczytów i 0,72 USD. To ilustracja oparta na 40 ms na ramkę, a nie limit kosztu. Kolejka może łączyć ramki. Odpowiedzi dostawcy, oczekiwanie i ponowne kontrole to dodatkowe odczyty. Stawka zależy od konfiguracji. Dochodzą budowa, przechowywanie, transfer i czas usługi. Nie potwierdzono kosztów konta. [Cennik Google Cloud Storage](https://cloud.google.com/storage/pricing).

## Po uzyskaniu zgody

Wydziel czystą listę plików z powyższego punktu. Zbuduj rewizję bez ruchu, sprawdź odrzucenie żądań bez autoryzacji, poprzedni protokół, adresata oraz konfigurację. Nie wymieniaj rzeczywistego parowania dla testu. Przy niezgodności zostaw pełny ruch na dotychczasowej rewizji. Przełącz dopiero gdy koszt i zabezpieczenia są potwierdzone. Obserwuj zagregowane statusy, bez treści żądań. Przy regresji zakończ otwarte sesje, przywróć ruch na rewizję zapisaną przed zmianą, sprawdź stan i usuń adres kontrolny. Zachowaj najnowszy rejestr, odwołania i rozliczenia. Starszy serwer traci ochronę transmisji 90. Wstrzymaj wtedy próby z kontami.
