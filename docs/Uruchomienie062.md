# 0.6.2 • stan odbioru i przywrócenie wersji

**Na tym etapie niczego nie trzeba instalować.** [Wariant prywatny](../dowody/0.6.2/README.md) oczekuje na przyszły odbiór. Nie ma zgody na rozszerzone próby, nową transmisję ekranów ani rozmów z telefonów. Nie używać na osobistym urządzeniu ani z kontami.

## Późniejszy odbiór kontrolowany

Po wznowieniu prób sprawdzić rewizję i koszt, uzgodnić urządzenie, zakres danych i transmisję. Zachować limity i nie włączać TalkBacka do prób bez odrębnego zlecenia. Do oceny przełożenia podcelu potrzebne będzie zatwierdzone wdrożenie aktualizacji backendu. Na bieżącej rewizji ten krok pozostaje niedostępny.

1. Na odizolowanym urządzeniu testowym z Androidem 14 lub nowszym właściciel instaluje prywatny APK i korzysta z istniejącego [parowania testowego](Uruchomienie061.md). Nie należy pokazywać ani przesyłać kodu. Parowanie jest czasowe, a jego przygotowanie wciąż zależy od narzędzia właściciela.
2. W **Moje sprawy → Integracje i sterowanie → Sterowanie aplikacjami i obraz** właściciel może wybrać aplikację i zakres po zapowiedzi. Pomyłkę lub wycofanie zgody obsługują **Cofnij dostęp** albo **Wyłącz i usuń wszystkie zgody**. Mikrofon i dostępność Androida są odrębne. Nie omijać blokad telefonu.
3. Po odłączeniu komputera sprawdzić publiczny widok kwalifikującej się aplikacji zewnętrznej bez konta. Odczyt nie może pozwolić na naciśnięcie. Nowy profil sieciowy nie może udostępnić zdjęcia. W wyraźnie uprawnionym programie sprawdzić zmianę karty, odczyt i powrót. W odrębnie uprawnionym oknie bez sieci sprawdzić niepodpisaną ikonę oraz odmowę po zmianie widoku.
4. W trakcie ruchu powiedzieć „stop” albo dotknąć **STOP** na pasku. Po przerwaniu zapowiedzi inną wypowiedzią poczekać na dwie wibracje, potem podać dyspozycję. Potwierdzenie może dotyczyć tylko aktualnej czynności. Przy nieznanym skutku sprawdzić telefon przed ponownym zleceniem.
5. Po próbie zatrzymać zadanie, wycofać zgody i wyłączyć testową usługę Mili. Nie zachowywać obrazów ani treści użytkownika.

## Wycofanie

W tej sesji nie zmieniono ruchu ani aplikacji na żadnym urządzeniu. Zachowano poprzednią rewizję i [wyniki 0.6.1](../dowody/0.6.1/README.md).

- Telefon po przyszłej instalacji. Wyłączyć pilota i jego dostęp. Przywrócenie starszego APK może wymagać usunięcia nowszego, co czyści jego lokalne dane i zgody. Zachowany plik to `wydania/AccessOS-0.6.1.apk`. Nie przenosić ustawień przez kopiowanie danych lub obchodzenie zabezpieczeń.
- Serwer po przyszłym wdrożeniu. Zanotować bezpośrednio przed nim obsługującą ruch rewizję, wykonać kontrolę wersji, zabezpieczeń i kosztu. W razie problemu wstrzymać nowe sesje i skierować ruch na zapisaną zdrową rewizję. Na początku prac była to `mila-00016-m4s` w usłudze `mila`, region `europe-central2`. Nie przełączać w ciemno, gdy stan środowiska się zmienił. Nie resetować liczników, sesji ani sekretów.
- Źródła. Do porównania zachowano lokalne punkty `refs/accessos/base062` i `refs/accessos/control062`. Odtwarzać w osobnym worktree, bez resetu katalogu właściciela.