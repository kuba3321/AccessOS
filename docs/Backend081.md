# Serwer AccessOS 0.8.1 · przygotowanie i warunki

**Aktualizacja.** [Wdrożenie i weryfikacja w Warszawie](Deploy081.md) zakończone. Poniższe założenia i szacunki pochodzą z czasu przed zgodą. Bieżące źródła serwera zawierają również lokalne zmiany 82. Aby odtworzyć wdrożony serwer, użyj punktu `refs/accessos/control081`.

Kod i paczka są lokalne. Ostatnie potwierdzenie wdrożenia w dokumentacji dotyczy [0.6.1](../dowody/0.6.1/README.md). Aktywnej rewizji, uprawnień, zużycia konta i cen na fakturze nie odczytywano. W trakcie tego etapu nie wysłano paczki, poleceń, nagrań ani pamięci do usługi AccessOS.

## Zakres techniczny

Wdrożenie od 0.6.1 objęłoby także pośrednie zmiany 0.6.2–0.7.1, w tym protokół sterowania, [rejestr](../backend42/registry70.mjs), kontekst, obsługę dostawców, walidację, [limity zadań](Budget071.md) i licznik. Bez nowej usługi bazy danych, zewnętrznego indeksu, nowych kluczy, zmiany modelu czy zwiększania limitów. Nowy zakres autoryzacji protokołu w liczniku to powiązanie obsługi 81 z bieżącym skrótem tokenu telefonu lub ważnym profilem deweloperskim. Nie zawiera danych pamięci.

1. Przy /v1/pair nowe APK zgłasza X-Mila-Memory-Client o wartości 81. Serwer odsyła X-Mila-Memory o wartości 81 przy zaakceptowanym parowaniu i zapamiętuje obsługę dla tej autoryzacji. Starszy profil pozostaje bez uprawnienia. To uzgodnienie techniczne. Każde użycie wymaga wyboru trybu przez użytkownika na odblokowanym telefonie i nowej zgody przy starcie mikrofonu.
2. Przy /v2/turn rozszerzenie wymaga nagłówków 70, 71 i 81, znacznika memory81 w treści oraz nowego zadania. Stare serwery z zamkniętym schematem odrzucą rozszerzone ciało. Klient wymaga również odpowiedzi w uzgodnionym protokole. Brak automatycznej ponownej próby w innym trybie.
3. Tryb single ma jedną wypowiedź, puste historię i katalog aplikacji, lektora lokalnego. Narzędzia to recall_local, propose_local i odmowa. Tryb lookup dodatkowo udostępnia wyłącznie recall_local w normalnej ofercie rozmowy z jej dotychczasowym kontekstem. Rozszerzenie nie wchodzi do analizy ekranu ani do kontynuacji planu. W turach 81 wyłączono eskalację. Nie przesyła się danych zasilających lokalny indeks. Słowa wypowiedziane przez użytkownika mogą zawierać te same dane. Po wyborze Scribe dźwięk i tło trafiają tam przed filtrem tekstowym.
4. [Dekoder](../backend42/memory81.mjs) dopuszcza jeden wynik z aktualnej oferty. Zmiana lub usunięcie wymaga dosłownej nazwy i odpowiednich granic słów. [Telefon](../app/src/main/java/pl/accessos/Request81.kt) weryfikuje to ponownie i dopasowuje jeden cel. Model nie podaje lokalnego identyfikatora, uprawnienia ani ważności wpisu. Do interfejsu przechodzi losowy, jednorazowy identyfikator ważny do 30 sekund. Telefon odrzuca inną rewizję i nie odtwarza spóźnionego wyniku po STOP. Wynik pamięci i zgoda nie wracają do historii modelu.
5. Domyślna oferta dla starszych klientów pozostaje bez pamięci. Wycofanie serwera może wymagać ponownego parowania po przywróceniu obsługi. Nie usuwać pamięci ani stanu licznika w celu przywrócenia starszego protokołu.

## Szacunek do decyzji

Dane liczbowe dla AI są założeniami wynikającymi z [obecnego przelicznika](../backend42/providers.mjs) i [licznika](../backend42/ledger.mjs). To nie aktualna faktura ani obietnica ceny. Rezerwacja może być wyższa od późniejszego rozliczenia. Bez udokumentowanego zużycia nie zwalniać jej ręcznie.

| Scenariusz | Jedno polecenie | 100 takich poleceń |
| --- | ---: | ---: |
| Panel prywatny, lokalny głos i wyszukiwanie | 0 USD usług | 0 USD usług |
| Przykładowe 2000 tokenów wejścia i 100 wyjścia, tylko model | 0,000347 USD | 0,0347 USD |
| Jak wyżej i Scribe z 20 sekundami rezerwacji | 0,00156924 USD | 0,156924 USD |

Założenia to 150 i 470 nanoUSD za token, 61 112 nanoUSD za zarezerwowaną sekundę. Scribe rezerwuje [bloki po 10 sekund](../backend42/asr.mjs). Zwykła dłuższa rozmowa może zużyć więcej. Odczyt wpisu nie obciąża zdalnej syntezy. Zwykłe wypowiedzi ElevenLabs i dłuższy kontekst mają własny koszt. Pozostawić dotychczasowe pułapy techniczne i finansowe. Ostatnio udokumentowano 0,60 USD miesięcznie dla modelu oraz 0,4600032 USD dla głosu w liczniku serwera. To ograniczenia wewnętrzne, bez usług Google i bez gwarancji rzeczywistej ceny usług zewnętrznych.

Przykład budowy przez 5 minut na e2-standard-2 w domyślnej puli kosztuje 0 USD przy dostępnej puli bezpłatnej lub 0,03 USD po jej wyczerpaniu przy 0,006 USD/min. [Cloud Build](https://cloud.google.com/build/pricing). Dochodzą zasoby, żądania, transfer i przechowywanie obrazów. Dodatkowe 0,5 GiB ponad pulę przez 730 godzin to ok. 0,05 USD przy stawce 0,000136986 USD/GiB-godz. To przykład, rozmiaru nowego obrazu nie zmierzono. [Cloud Run](https://cloud.google.com/run/pricing) · [Artifact Registry](https://cloud.google.com/artifact-registry/pricing).

## Po odrębnej akceptacji

- Najpierw porównać aktywną rewizję i konfigurację z paczką, sprawdzić dostępne pule i limity, stan nierozliczonych rezerwacji, region oraz zachowanie licznika. Nie wypisywać sekretów. Gdy stan odbiega od założeń kosztowych lub przepływu danych, zatrzymać wdrożenie.
- Zachować dawny obraz i rewizję. Zbudować nową rewizję w obecnej usłudze w Warszawie, bez przełączania ruchu. Zachować konto serwisowe, odbiorcę, zasady ruchu, skalowanie, sekrety i pułapy, pozostawić Advanced wyłączony. Upewnić się, że brak dotychczasowych zgód i parowań nie nadaje dodatkowych praw. Nie zastępować telefonu właściciela podczas kontroli.
- Minimalny odbiór po zgodzie obejmuje stary profil, odrzucenie nieuzgodnionego zapytania i oddzielny profil deweloperski. Prawdziwy model i Scribe tylko po uzgodnieniu celu i zakresu prób. Rewizja bez ruchu nie aktywuje funkcji na domyślnym adresie APK.
- Przed przełączeniem zakończyć zadania i sprawdzić rozliczenia. Przy problemie wycofać ruch na zachowaną sprawną rewizję bez manipulacji licznikiem. Nie uruchamiać obu wersji równolegle dla tego samego aktywnego zadania. Nie zakładać możliwości instalacji starszego APK bez utraty danych.
