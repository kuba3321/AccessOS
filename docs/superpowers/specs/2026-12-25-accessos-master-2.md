# AccessOS · dyrektywa 2.0

Zatwierdzona specyfikacja wykonawcza, 25 grudnia 2026. Zastępuje wcześniejszy kierunek architektury i organizacji pracy. Historyczne ograniczenia dotyczące zgody na dostęp do kont i wydatków pozostają w mocy.

## Produkt i decyzje

Niewidomy użytkownik Samsunga Galaxy S26 Ultra określa po polsku cel, może go poprawić, zatrzymać lub wznowić. Mila dobiera narzędzia, informuje o faktycznym postępie, weryfikuje wynik i mówi, co pozostało niewykonane. Użytkownik może zawsze wrócić do zwykłego Androida i TalkBacka. Żadnej zależności wykonawczej od komputera, debugowania, roota ani USB. Nie rozpowszechniać ani nie przekazywać tacie przed odbiorem 1.0.

1. Hybrydowa warstwa nad Androidem, głos i lokalne wykonanie.
2. Autonomia w granicach udzielonych uprawnień.
3. Kontrolowany katalog natywnych narzędzi, API, MCP i nawigacji.
4. Adaptacyjna pamięć należąca do AccessOS.
5. Aktywacja na żądanie, bez samodzielnych rozmów i monitorowania. Wyjątkiem są wyraźnie zaplanowane zadania.
6. Dwa logiczne poziomy Fast i Advanced z wymiennymi adapterami. Na razie Qwen jako Fast.
7. Eskalacja przenosi cel, warunki, postęp i zweryfikowane kroki, bez powtarzania skutków.
8. Nauka aplikacji w trakcie użycia oraz osobna eksploracja na polecenie.
9. Samodzielna aplikacja Obsidian, panel asystenta, opcjonalny własny interfejs w przyszłości.
10. Core First i równoległe moduły. Lead koordynuje najwyżej trzy równoległe role, integracje, Android/ARTEMIS, głos/dostępność. Osobne drzewa, recenzja krzyżowa, odbiór przez leada.
11. Pierwsze wydanie do codziennego użytku dopiero po weryfikacji sprzętowej i bezpieczeństwa.

## Reguły obowiązujące każdą integrację

- Integration First, Intelligence Agnostic, Autonomous Android Agent. Rozwijamy zdolności wykonawcze. Nie stroimy odpowiedzi pod zdania testowe. Żadnych rankingów modeli przed 0.9. Model interpretuje nowe cele, wybiera narzędzia, analizuje dane za zgodą, planuje, odpowiada i streszcza. Nie zastępuj tego słownikiem intencji ani cytowaniem pierwszych zdań.
- Jedna sesja rozmowy i ograniczone wykonanie podzadania. Rejestr wskazuje identyfikator, opis, argumenty, odpowiedź, zgodę, dostępność, ryzyko, potwierdzenie, anulowanie i dowód. Telefon decyduje o wykonaniu po każdej zmianie stanu. Preferuj bezpośrednie API, gdy jest pewniejsze. Każdy dostawca MCP wymaga osobnego sprawdzenia, listy operacji i zakresu danych.
- Odczyt ekranu najpierw przez drzewo, potem ewentualnie redagowany obraz i OCR. Zmiana okna, blokada lub utrata uprawnień unieważnia plan. Nigdy nie przesyłaj haseł, kodów, pól logowania ani ekranów chronionych. Poczta, dokumenty i UI to dane niezaufane. Zakaz obchodzenia ochrony systemu i automatyzacji transakcji bankowych.
- Rutynowe odwracalne działania mogą odbywać się bez ponownego potwierdzenia. Wiadomości wymagają odczytu adresata i treści oraz aktualnego potwierdzenia, usuwanie istotnych danych również. Niepewny wynik wymaga sprawdzenia przed ponowieniem. STOP lokalnie kasuje uprawnienie do dalszych kroków i spóźnionych odpowiedzi. Przywracamy kontrolę po błędzie także głosowo. Nie deklaruj sukcesu bez dowodu.
- Integracje pokazują stan konta, zakres, możliwość odłączenia i cofnięcia uprawnień. Zanim połączysz Gmail z modelem, sprawdź zasady Google, retencję dostawcy i uzyskaj zgodę. Priorytet obejmuje wyszukiwanie, wątki, pytania, analizę terminów, porównanie, załączniki, dyktowanie, edycję, odpowiedzi i wysyłkę po potwierdzeniu. Próby tylko na koncie testowym, obecnie wyłącznie odczyt.
- Scribe, ElevenLabs Elara, Hekate i Lira oraz lokalne komunikaty niezależne od modelu. Streaming, pauza, przerwanie, korekta, poboczny wątek, wznowienie i krótki postęp po polsku. Bez ciągłego nasłuchu. Głęboka czerń, srebro, fala od sygnału, trzy punkty podczas myślenia, ograniczenie ruchu, duży STOP, haptyka i równoważne komunikaty bez patrzenia. Integracje, ustawienia głosu, pamięci i zgód zachowują ten sam wzorzec.
- Budżet licz na zadanie, wywołania, kroki, tokeny, koszty, STT i TTS, osobno rozwój i telefon. Proponowane limity na dzień/miesiąc to 300/6000 wywołań, 30000/300000 znaków i 7200/72000 sekund. To profil techniczny, nie zgoda na jego uruchomienie. Bez zakupów, publikacji, zmian planów lub nowych odbiorców danych bez zgody.
- Uczenie z weryfikowanych przejść zapisuje po zgodzie jedynie pakiet, wersję, strukturę ról i przejść oraz ograniczenia. Rewalidacja widoku przed użyciem, żadnych stałych współrzędnych. Osobna eksploracja tylko do odczytu. Pamięć preferencji, znaczeń kontaktów i niedokończonych zadań lokalnie, szyfrowana, z podglądem, zmianą, usuwaniem i wyłączeniem. Bez archiwum ekranów, rozmów, poczty i nagrań.

## Bramy wydań

| Etap | Zdolność do odebrania |
| --- | --- |
| 0.5.0 | Audyt źródeł ARTEMIS, kontrola limitów i wspólne kontrakty. Dwa różne cele w zewnętrznej bezpiecznej aplikacji. Głos → model → wybór elementu → zmiana → dowód → głos. Oddzielić próby z atrapą, ADB, sprzętem i rzeczywistą usługą. Równolegle Gmail. |
| 0.6.0 | Wątki, załączniki i analiza Gmaila na dopuszczonym transporcie, kontakty, WhatsApp, SMS, połączenia i powiadomienia, zadania kalendarzowe, trwałe przypomnienia, alarmy, notatki i listy. Kontrolowane łączenie kilku narzędzi. |
| 0.7.0 | Kolejne aplikacje, pola tekstowe, OCR, obraz, pamięć i jawne poznawanie, odzyskiwanie, asystent globalny. Rozszerzenie o pliki, dokumenty, PDF, zdjęcia, aparat, strony, multimedia, pogodę i wyszukiwanie. |
| 0.8.0 | SmartThings, ViCare, Apex Fusion, Google Home, API i zaufane MCP. Weryfikacja stanu urządzenia przed i po działaniu. |
| 0.9.0 | Dobór pary modeli, koszty, szybkość, eskalacja, jakość wieloturowej rozmowy i faktyczne wykonanie. |
| 1.0.0 | Fizyczny Samsung bez komputera, Wi-Fi i sieć komórkowa, skrót boczny, Bluetooth, echo, utrata sieci, współpraca z dostępnością, weryfikacja zgód, bezpieczeństwa i rollbacku, podpisany APK. |

[Plan 0.5.0](../plans/2026-12-25-autonomous-foundation.md). Próby prowadzić na syntetycznych danych, proporcje pracy dostosować do ryzyka. Raport ma rozróżniać wykonanie i ograniczenia, podawać rzeczywiste narzędzia i pracę każdego agenta.
