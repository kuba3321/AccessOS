# ADR 0016 · Rozmowa, autoryzacja i koszt

Przyjęte dla prywatnego pilota 0.4.6. [Wyniki](../../dowody/0.4.6/README.md).

## Problem i wybór

Osoba niewidoma powinna wrócić do tematu po przerwaniu głosu i odróżnić poradę od odczytu. Wybraliśmy plan z Qwen3.8 Flash, lokalną walidację operacji i podawanie rzeczywistych wartości przez telefon. Przerwany tekst i lokalne wyniki nie wracają do modelu. Najbliższa tura może dostać temat pytania oznaczonego jako przerwane. STOP czyści sesję. Przed przekazaniem pierwszego zdania syntezie serwer sprawdza całą odpowiedź, także ostatni krok porady, kompletność strumienia i rozliczenie. To kosztuje czas. Natychmiastowe czytanie tokenów grozi wypowiedzeniem niesprawdzonej porady. Żądania danych uwierzytelniających są blokowane heurystycznie. Krok SYSTEM_PROMPT rozwija się w ustalone wskazanie na ustawienia telefonu.

Mikrofon pozostaje lokalny. Lepsza trafność chmurowego ASR w [próbie](../Speech046.md) nie rozstrzyga jakości w domu. Migracja wymaga zgody, kontroli kosztu i pomiarów na sprzęcie.

## Parowanie i licznik

Zamiast przepisywania długiego sekretu właściciel wystawia kod ważny pięć minut. Pomyślna wymiana zastępuje uprawnienie poprzedniego sparowanego telefonu. Uprawnienie właściciela jest oddzielne. Długotrwały token telefonu chroni Android Keystore. Licznik w pamięci samej instancji gubiłby stan po skalowaniu do zera. Prywatny pojedynczy obiekt w Warszawie wystarcza dla jednego urządzenia. Warunek zgodności generacji chroni równoległe zmiany. Konto wykonawcze ma uprawnienia obiektowe ograniczone warunkiem do state.json. Rezerwujemy koszt przed wywołaniem, przy braku możliwości zapisu odmawiamy. Stan zawiera skróty, okresy ważności i liczniki, bez treści rozmowy. [Warunki zapisu Cloud Storage](https://docs.cloud.google.com/storage/docs/request-preconditions).

## Ryzyka i wycofanie

Wspólny limit, opóźnienie magazynu, utracony kod po zerwaniu połączenia, fałszywe odmowy i błędy merytoryczne pozostają ryzykiem. Wrócić do decyzji przy wielu urządzeniach, po ocenie kosztu i czasu na Galaxy lub po zmianie zakresu zgód. W razie regresji wrócić do rewizji mila-00006-kez z parowaniem lub do pilotowej mila-00003-phh i wcześniejszej aplikacji z długim kodem. Starsze rewizje nie mają ostatnich poprawek ochrony porad. Nie kasować stanu ani sekretów.