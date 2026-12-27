# ADR 0025 · Zależne narzędzia w jednym zadaniu

**Stan** · Zastosowano w kodzie lokalnego pilota 0.7.1. Wdrożenie i odbiór użytkowy pozostają otwarte.

## Problem i kryteria

W 0.7.0 `read_sequence` łączy niezależne odczyty. Użytkownik może jednak oczekiwać obliczenia na podstawie dwóch pomiarów albo poprawić wcześniejszą prośbę. Chcemy przekazać modelowi wybór sposobu, zachować prywatność wyników i pozwolić użytkownikowi przerwać pracę w dowolnym momencie. Wznowienie nie może rozszerzyć celu, uprawnień ani kosztów.

## Rozważane warianty

| Rozwiązanie | Ocena |
| --- | --- |
| Przekazywanie dowolnego wyniku do następnej funkcji modelu | Może ujawnić treść prywatną, zmienić tekst dokumentu w polecenie albo użyć niepewnego wyniku jako zgody. Za duży zakres bez kontraktów poszczególnych operacji. |
| Osobny serwer grafów i trzy tryby rozumowania | Dubluje stan telefonu, limity i obsługę STOP. Zwykła odpowiedź już pomija planowanie. Flash i Pro wystarczają do sterowania telefonem. |
| Istniejący wykonawca z ograniczonym planem lokalnym | Wybrany. Model opisuje zależności. Android sprawdza ofertę, typy, źródła i dowody. Serwer wiąże tylko dopuszczalne kontynuacje z aktualnym zadaniem. |

## Sposób działania

1. [Rejestr](../../backend42/registry70.mjs) i [oferta bieżącej decyzji](../../backend42/orchestration71.mjs) udostępniają trzy funkcje dopiero po uzgodnieniu wersji 71. Zwykła rozmowa i niezależne odczyty mogą zakończyć się w jednym wywołaniu. Nie dodano modelu klasyfikującego złożoność.
2. Model może użyć `answer_link` do wskazania konkretnej wcześniejszej pary wypowiedzi. [Kontekst](../Topics071.md) wymaga obu końców relacji w aktualnie udostępnionym wyborze. Powiązanie staje się dostępne po odtworzeniu. Sam dobór wypowiedzi nadal wykorzystuje świeżość i częściowe podobieństwo słów. Interpretacja należy do modelu.
3. Jeżeli ważnej informacji brakuje, `ask_detail` otwiera miejsce na jedną odpowiedź. Telefon sprawdza termin, profil, blokadę i ofertę dostępu. [Serwer](../../backend42/server.mjs) sprawdza kolejność, zakres i skrót poprzedniego pytania. Nie przyjmuje nowej historii przy kontynuacji. Odpowiedź może doprowadzić do obliczenia, odczytu lub propozycji w dotychczasowym panelu zatwierdzenia. Nie uprawnia do zapisu, sterowania ekranem ani potwierdzania czynności. To celowe ograniczenie.
4. `derive_local` przyjmuje [mały plan](../Flow071.md) operacji wskazujących źródła albo wcześniejsze wyniki. W tej wersji źródłem są pomiary Androida. [Kontrakt źródła](../../app/src/main/java/pl/accessos/Evidence71.kt) odróżnia informację pomocniczą od danych używanych do obliczeń, określa pochodzenie, rewizję, konsumenta i ważność. Brak danych, konflikt lub przeterminowanie wyklucza zwrot wartości. Nie dodano wyszukiwarki ani dostępu do nowych usług.
5. [Telefon](../../app/src/main/java/pl/accessos/MilaConversation.kt) może raz poprosić o korektę po stwierdzonym braku pomiaru. Przekazuje pierwotny cel, ten sam zakres narzędzi, plan i identyfikatory nieudanych odczytów. Wartości pozostają lokalne. Niedopuszczalna zmiana lub brak sieci pozostawia aktualną część wyniku. STOP i przekroczenie czasu unieważniają możliwość publikacji pomiarów. Nowy plan nie może użyć potwierdzonego odczytu po raz drugi do ponownego pobrania danych.
6. [Budżet](../Budget071.md) jest wspólny dla bezpośredniego wyboru Advanced i prośby Fast o dodatkową ocenę. Każda nowa decyzja rozpoczyna dobór profilu od aktualnych wymagań. Powrót do Fast nie tworzy nowego zadania. Zmiana modelu nie włącza żadnej integracji. Advanced pozostaje wyłączony.

## ARTEMIS i granice ponownego użycia

Zachowano [istniejące adaptacje](../Artemis063.md) i planer sterowania Androidem. Z rewizji `351ca842` wykorzystano zasady kontroli [zmian planu](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/graph/graph.py#L515-L575) oraz przypisywania [wyniku do nadal aktywnego punktu](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/artemis/graph/checkpoints.py#L901-L945). W AccessOS kontrola dotyczy identyfikatorów, źródeł i kolejności operacji oraz jednorazowego prawa do kontynuacji. Nie importowano nowego kodu Python, ADB ani zewnętrznego wykonawcy. [Pochodzenie wcześniejszych adaptacji](../../app/src/main/assets/licenses/ARTEMIS061-NOTICE.txt).

## Ryzyka i warunki rewizji

Poprawność struktury nie dowodzi zgodności wybranego obliczenia z intencją. Filtry prywatności są heurystyczne. Mogą odrzucić prawidłowe pytanie lub liczbową odpowiedź, także sam rok. Nie należy dyktować sekretów. Głosowe STT ma odrębną zgodę i może otrzymać dźwięk przed kontrolą tekstu. Utrata kontekstu lub zmiana uprawnień może wymagać powtórzenia pełnego celu.

W 0.8.x źródła trwałe powinny mieć kontrolę usuwania, jawny zakres i niezależne sprawdzenie świeżości. Wrócić do decyzji przed dodaniem planów z efektem ubocznym, przetwarzania prywatnego dokumentu w chmurze albo przekazywania wyników pomiędzy odbiorcami. Każde takie rozszerzenie wymaga osobnego zakresu zgody i weryfikacji skutku. [Zakres lokalnego sprawdzenia](../../dowody/0.7.1/README.md).
