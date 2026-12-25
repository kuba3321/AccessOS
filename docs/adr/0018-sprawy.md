# 0018 · Moje sprawy na Androidzie

Status · wdrożony pilot 0.4.8. Odbiór Gmaila wymaga działania właściciela. [Wyniki prób](../../dowody/0.4.8/README.md).

## Problem i wybór

Tata ma zapytać o przeoczone informacje i plan dnia, zatrzymać odczyt i sam zatwierdzić zapis. Liczy się aktualny stan, ograniczenie ujawniania danych, dostęp bez wzroku oraz możliwość powrotu po błędzie.

- Qwen3.8 Flash w istniejącym Cloud Run proponuje jeden krok w odpowiedzi na pytanie. Zachowujemy budżet i wymienność modelu. Nie wdrażamy Max bez pewnego pokrycia zwiększonego kosztu. Limity są wspólne z rozmową.
- Telefon po odblokowaniu sprawdza zamknięty format zadania, uprawnienia i ważność tury. Oddzielny przełącznik pozwala rozumieć pytania o sprawy w rozmowie. W menu można korzystać z funkcji bez planowania w chmurze. Pytanie online i historia są danymi wysyłanymi, także gdy użytkownik sam cytuje prywatną treść. Wynik narzędzia ma zostać na telefonie. Lokalna synteza obniża naturalność głosu, ale ogranicza transmisję. W czasie czytania danych nie wysyłamy dźwięku do Scribe. Dostępne są przyciski pauzy i STOP.
- [Gmail](../Gmail048.md) korzysta z OAuth Android i GET bez pośredniczenia backendu. Oficjalny MCP wymagałby dodatkowej kontroli dozwolonych narzędzi i przepływu tokenu. W pilocie nie potrzeba zapisu do skrzynki ani przekazywania korespondencji do modelu. Zgoda Google na odczyt obejmuje całą skrzynkę. Ograniczenia testowej skrzynki i tematu egzekwuje aplikacja. Treść jest niezaufanym tekstem do odczytu.
- [Powiadomienia i kalendarz](../Day048.md) korzystają z lokalnych mechanizmów Androida. Odczyt i zapis mają osobne zgody. Tworzenie wydarzenia wymaga potwierdzenia po odsłuchu propozycji. Systemowy edytor na AOSP uległ awarii, więc dodano możliwość bezpośredniego zapisu do własnego lokalnego kalendarza i ponowne odczytanie wpisu. Samo otwarcie edytora nie dowodzi zapisu. Brak automatycznej powtórki po niepewnym skutku.
- Powiadomienia są chwilowym obrazem. Filtry mogą popełniać błędy. Alarm jest niedokładny i nie przetrwa restartu. Do decyzji po próbie na Samsungu pozostają trwałość przypomnień i wygoda obsługi bez dotyku.

## Wycofanie

W aplikacji wyłącz sprawy w rozmowie, odłącz konto i w razie potrzeby cofnij zgody w Google oraz w Androidzie. Wyłączenie funkcji nie usuwa już dodanego wydarzenia. W Cloud Run zachowano poprzednią rewizję. W razie regresji skieruj ruch z mila-00012-qcl na mila-00017-quh w projekcie PROJECT_ID i regionie europe-central2. Potwierdź stan ruchu i odmowę bez autoryzacji. Starszy serwer może odrzucać nowy parametr daily. Kod sprzed zmian jest w refs/accessos/topic047. Przy powrocie mobilnym sprawdź wersję i podpis, nie odinstalowuj w ciemno z urządzenia użytkownika.
