# Mila na Galaxy · pierwsza rozmowa online

Prywatny pakiet `AccessOS-0.4.5-voice.2.apk` korzysta z usługi Mila w Warszawie. Na emulatorze sprawdzono zapis połączenia i wybór Elary. Obsługa na Galaxy i z TalkBackiem czeka na sprawdzenie.

**STOP w środku ekranu rozmowy kończy sesję i wyłącza mikrofon.** Możesz też wybrać systemowe **Wstecz**. Po rozpoznaniu „poczekaj” Mila przerywa odpowiedź i nadal słucha. STOP nie cofnie wysłanego pytania ani kosztu.

## Połącz telefon

1. Po uzgodnieniu kosztów i przetwarzania danych otwórz **AccessOS** na odblokowanym telefonie. Zachowaj swoje skróty i asystenta systemowego. Użyj słuchawek i zaufanej klawiatury.
2. Wybierz **Ustawienia i połączenie** → **Połączenie Mili**. Jeśli brakuje pola kodu albo wbudowany adres HTTPS różni się od adresu Twojej usługi Cloud Run, przerwij konfigurację. Potrzebujesz wydania z właściwym adresem.
3. Na tym koncie Windows uruchom [Kod telefonu Mili](../Kod-telefonu-Mili.cmd) i wybierz **Pokaż kod telefonu**. Okno ukrywa kod przy utracie aktywności i po 90 sekundach. Wpisz 43-znakowy **Kod telefonu**. Nie podawaj go głosowo ani na czacie. Klucze dostawców zostają na serwerze.
4. Przeczytaj zgody. Serwer otrzyma kod. Do Qwena przez punkt w Singapurze trafi tekst pytania i do sześciu wcześniejszych tur, w tym nazwy odczytów. Przetwarzanie może odbywać się także w innych krajach. Nagranie i odczytane wartości pozostają w telefonie. Unikaj danych prywatnych w pytaniach. Opcjonalna zgoda na ElevenLabs obejmuje tekst odpowiedzi modelu, odmów i potwierdzeń zmiany głosu przy głosie zewnętrznym. Używamy globalnego punktu ElevenLabs ze standardową retencją. Żaden klucz dostawcy nie jest potrzebny na telefonie.
5. Wybierz **Sprawdź połączenie i zapisz**. Odczytaj komunikat u góry. Aplikacja sama go nie wypowiada. Po „Połączenie zapisane” wróć do menu. Tryb kontroli nie zapisuje nowego kodu. **STOP** przerywa sprawdzanie.

## Wybierz głos i porozmawiaj

1. Po zgodzie na ElevenLabs wybierz **Głos Mili** → **Sprawdź głosy na serwerze**. Wybierz dostępne imię **Elara**, **Hekate** lub **Lira**. Gdy zacznie się próbka, wybierz **Wybierz do rozmowy** z tym imieniem. Potwierdź przez **Odczytaj głosy i moje wybory**. **Zapamiętaj głos** zapisuje tylko ulubioną próbkę.
2. Na ekranie głównym wybierz **Mów**. Po ewentualnej zgodzie na mikrofon naciśnij **Mów** ponownie. Wysłuchaj całej informacji o odbiorcach. Teraz wybierz **Mów** poniżej środkowego przycisku **STOP**.
3. Po „Słucham” i dwóch krótkich wibracjach zapytaj „Dlaczego niebo jest niebieskie?”. Tak sprawdzisz głos odpowiedzi online. „Słucham” i stan baterii czyta lokalnie Justyna. Mila słucha także podczas odpowiedzi. Po próbie wybierz **STOP**.

## Gdy coś nie działa

- W razie ciszy zamknij rozmowę i sprawdź słuchawki oraz głośność multimediów. W **Głos Mili** możesz wybrać **Wybierz do rozmowy. Justyna**. Pytania online nadal trafiają do Qwena.
- Aby pominąć serwer przy zapisanym połączeniu, wybierz **Rozmawiaj bez internetu**. Bez mikrofonu użyj **Sprawdź telefon** i wybierz odczyt.
- Aby odłączyć telefon, wybierz **Połączenie Mili** → **Odłącz i usuń kod z telefonu**. Sprawdź komunikat. [Unieważnij kod również na serwerze](Backend042.md#odwołanie-i-wycofanie).
