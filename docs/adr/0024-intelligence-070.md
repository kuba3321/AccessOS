# ADR 0024 · Jedno zadanie, wymienne modele i narzędzia

Status decyzji dla 0.7.0 — zastosowana w lokalnym pilocie. Odbiór użytkowy i wdrożenie pozostają otwarte.

## Problem i kryteria

Mila musi móc zmienić sposób wykonania zadania, także po przerwaniu lub braku postępu. Kolejny model musi znać etap i dowody bez ponawiania skutków, bez otrzymywania dodatkowych uprawnień i bez zmiany odbiorcy danych. Wymagamy pracy telefonu bez ADB, lokalnego STOP, zgodności ze starszymi klientami, przewidywalnego kosztu i możliwości zmiany dostawcy po stronie serwera.

## Rozważane warianty

| Wariant | Korzyść | Koszt lub ryzyko |
| --- | --- | --- |
| Osobny pełny wykonawca ARTEMIS na serwerze | Dostęp do gotowych mechanizmów operatora i planisty | Dwa miejsca przechowujące etap zadania, dodatkowy transport do telefonu i synchronizacja cofnięcia uprawnień. Powielałby działanie istniejącego wykonawcy Androida. |
| Stałe przełączenie po wybranym numerze kroku | Prosta konfiguracja | Liczba kroków nie mówi, czy zadanie jest trudne. Nie uwzględnia brakującej modalności, blokady ani budżetu. |
| Wspólne zadanie na telefonie, wymienna decyzja na serwerze | Jedna kontrola wykonania i ograniczony koszt drugiej opinii | Wymaga negocjacji kontraktu, kontroli odbiorcy, limitów i odrzucania niezgodnych planów. |

## Decyzja

Trzeci wariant. [Task50](../../app/src/main/java/pl/accessos/Task50.kt) i [Runtime60](../../app/src/main/java/pl/accessos/Runtime60.kt) pozostają właścicielami kolejności, bieżącej obserwacji i stanu wykonania. Telefon rozstrzyga o dowodach, zgodach i STOP. Zachowujemy plan podcelów, kontrolę powtórzeń i ścieżki odzyskiwania z 0.6.x. Serwer przyjmuje tylko ograniczony sygnał postępu. Nie stanowi on dowodu sukcesu.

1. [Rejestr](../../backend42/registry70.mjs) buduje listę dla aktualnej obserwacji. Preferencja dla bezpośredniego źródła, drzewa albo dopuszczonego obrazu wpływa na wskazówki i kolejność. Telefon wciąż niezależnie sprawdza ofertę, zgodę i wynik.
2. [Router](../../backend42/runtime70.mjs) sprawdza zgodność wejścia z profilem Fast. Przy braku możliwości, utknięciu lub sygnale złożoności może od razu skierować tę decyzję do zgodnego Advanced. W razie braku rezerwacji przed wysłaniem opcjonalnej eskalacji dopuszczalny jest tylko profil obsługujący całe wejście.
3. Na wniosek Fast lub przy nieprawidłowych zależnościach planu możliwa jest jedna dodatkowa ocena przed akcją. Do kolejnego modelu trafiają pierwotne dopuszczone dane z kontrolowaną wskazówką. Pomijamy odrzucony projekt planu. Sterowanie głosowe aktywnym zadaniem nie czeka na taką konsultację.
4. [Licznik](../../backend42/ledger.mjs) rozdziela zadanie, krok ekranu, wywołanie i dodatkową ocenę. Rezerwacja obejmuje koszt każdego wywołania. [Serwer](../../backend42/server.mjs) zatrzymuje decyzję zadania do kontroli rozliczenia i aktualności. Nie powtarza operacji przy niepewnym skutku.
5. [Kontekst rozmowy](../Context070.md) i stan wykonania są oddzielne. Poprzedni wynik, zgoda lub punkt wznowienia pozostają przy zadaniu. Po pauzie obowiązuje świeża obserwacja i kontrola uprawnień. Po zakończeniu sesji nie odtwarzamy jej z dysku.

Fast i Advanced wybierają profil modelu. Flash i Pro określają przebieg zadania. Nie wiążemy tych decyzji. Zachowujemy [adaptacje ARTEMIS](../Artemis063.md) i uwzględniamy krótkie okno ostatnich kroków oraz selektywny powrót do wcześniejszego stanu. Kotlin i Node korzystają z obecnej infrastruktury. Nie dołączamy nowej usługi Python.

## Dowody i ograniczenia

[Próby kontraktu](../../backend42/runtime70.test.mjs) dokumentują zmianę profilu z zachowaniem dowodu, naprawę zależności, brak dodatkowego uprawnienia, cofnięcie dostępu i utratę potwierdzenia zapisu rachunku. [Wyniki](../../dowody/0.7.0/README.md) dotyczą danych syntetycznych. Nie potwierdzają jakości decyzji modelu, kosztu rzeczywistej tokenizacji ani zachowania telefonu w obcych aplikacjach.

Wracamy do decyzji przy potrzebie wieloetapowej pracy między sesjami, nowym rodzaju danych lub dostawcy, innym sposobie rozliczeń, niezgodności z docelowym urządzeniem albo obserwacji powtórzenia działania. Podłączenie zewnętrznego MCP wymaga osobnego adaptera i określenia zakresu danych. Wersja 0.7.0 nie udziela takich uprawnień.
