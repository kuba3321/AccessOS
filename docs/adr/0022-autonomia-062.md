# ADR 0022 • autonomia poza aplikacjami systemowymi

## Problem

W 0.6.1 samo zadeklarowanie dostępu do sieci odrzucało wszystkie nowe aplikacje, również z publicznym interfejsem. Stała kolejność celów blokowała inne odczyty po utknięciu. Podczas pytań o zgodę mikrofon zadania był wyciszony. Czekanie na przejściowy panel bywało z góry ustawione na 6,5 sekundy.

## Kryteria i dowody

Zachować jeden kontroler, bieżące budżety, głos, decyzje w telefonie oraz brak zależności wykonawczej od komputera. Podstawą są [wyniki 0.6.1](../../dowody/0.6.1/README.md), kod w `refs/accessos/base062`, [wcześniejsza adaptacja](../Artemis061.md) i lokalny SDK 36. Deklaracja uprawnienia nie przesądza o jego przyznaniu. Tutaj celowo służy do wstępnej kwalifikacji ryzyka. [Dokumentacja PackageInfo](https://developer.android.com/reference/android/content/pm/PackageInfo#requestedPermissions).

## Decyzja dla pilota

1. Utrzymać dotychczasowy profil aplikacji i dodać w [PublicAccess62](../../app/src/main/java/pl/accessos/PublicAccess62.kt) osobną ścieżkę dla kwalifikujących się programów z INTERNET. Sprawdzać także wrażliwe uprawnienia i deklaracje usług. Każdy wybór wiązać z konkretną instalacją, podpisem, wersją i zakresem. Cofnięcie zgody zatrzymuje zadanie. Nie nadawać zgody na obraz ani wpisywanie w nowym profilu. Profil nie izoluje połączeń sieciowych samego programu.
2. Automatyczna zmiana kart zewnętrznych wymaga odrębnego wyboru przy nadaniu zakresu oraz jednoznacznego, w pełni widocznego paska rozpoznanego przez Androida. Nieznany przycisk nie uzyskuje prawa do automatycznego kliknięcia przez samą etykietę. Wykryte ryzykowne akcje są wykluczone. Przyciski z niepewnym opisem zdjęcia wymagają lokalnej zgody i ponownej identycznej obserwacji.
3. W [istniejącym kontrolerze](../../app/src/main/java/pl/accessos/Control60.kt) powiązać decyzje z bieżącą ofertą telefonu. Wykorzystać [mechanizmy ARTEMIS](../Artemis062.md) w tej samej pętli. Lokalny harmonogram zezwala odłożyć jeden podcel, nie zwalniając zależności. Protokół 62 jest opcjonalny. Nie wymuszać przełączenia ruchu na nowy serwer. Utrzymać obecny model.
4. Podczas zapowiedzi dopuszczać przerwanie lokalne, bez zgody na podstawie nakładającej się mowy. Odseparować chwilowy komunikat od stanu pauzy. Zgoda dotyczy pytania odsłuchanego w całości. Po pauzie odrzucać wcześniejsze obrazy i odpowiedzi. Nierozliczony gest kończy próbę.
5. Oddzielić [Secure Identity](../SecureIdentity062.md) od modelu. Teraz odmowa. W przyszłości osobna autoryzacja lokalna.

## Odrzucone opcje i warunki powrotu

Lista konkretnych nowych pakietów wymuszałaby kolejne kompilacje. Pełny dostęp dla każdej aplikacji sieciowej i wysyłka obrazów niosą nieakceptowalne ryzyko odczytu treści prywatnej. Sama nazwa kontrolki nie gwarantuje jej efektu. Osobna usługa Python nie rozwiązywałaby potwierdzeń, kontroli obrazu ani cofania uprawnień w Androidzie. Zwiększyłaby liczbę stanów wymagających synchronizacji.

Status decyzji to implementacja lokalna. Pozostają ryzyka mylnych odmów, błędnie opisanych kart, ukrytej grafiki, zawodnej akustyki, dynamicznych ekranów i braku znajomości faktycznego kroku suwaka. Wrócić do oceny po kontrolowanej próbie na realnych programach, przed działaniem z kontami, po wdrożeniu protokołu 62 lub gdy dostępne dane o układzie nie wystarczą do bezpiecznego rozpoznania działania.