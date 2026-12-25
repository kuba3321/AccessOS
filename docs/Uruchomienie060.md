# 0.6.0 · prywatny test bez danych osobistych

Test jest przeznaczony wyłącznie dla właściciela na odizolowanym urządzeniu. Nowe sterowanie wymaga Androida 14 lub nowszego, testowego parowania w istniejącej usłudze i włączonej przez właściciela usługi dostępności Mili. Zwykłe parowanie nie udostępnia nowych operacji serwerowych. Nie instalować na prywatnym telefonie z kontem ani udostępniać tacie przed 1.0.

1. Zweryfikuj podpis i [sumę prywatnego APK](../dowody/0.6.0/README.md). Używaj urządzenia bez kont, korespondencji, prywatnych plików i mikrofonu PC. Syntetyczny głos testowy, brak przekierowań. Dostęp do obrazu i do rozpoznawania mowy wymaga oddzielnych zgód.
2. Po uruchomieniu i [połączeniu pilota](Uruchomienie050.md) przejdź do **Moje sprawy → Integracje i sterowanie → Sterowanie aplikacjami i obraz**. Odsłuchaj informację o odbiorcach. Zgoda obejmuje wyłącznie systemowe pakiety pilota. Systemowa Muzyka może oferować wyłącznie wybór utworu. Bez zgody lub przy blokadzie systemu nie kontynuuj.
3. Na ekranie głównym wybierz **Mów**. Po komunikacie potwierdź mikrofon. Poproś po polsku o odczyt informacji w dopuszczonej aplikacji. Gdy Mila otwiera okno, wyłącza mikrofon. Głosowe przerwanie podczas nawigowania jest niedostępne. Prawa część dolnego paska przerywa operację. Przed zgłoszeniem prośby o zgodę także dotknięcie pozostałej części paska anuluje. Po pytaniu trzeba poczekać do końca zapowiedzi i użyć lewego pola, aby zatwierdzić dokładnie zapowiedziany ruch. Zmiana widoku może unieważnić zgodę.
4. Po ukończeniu zadania wróć do rozmowy przyciskiem **Mów**. Po STOP lub utracie okna użyj systemowego powrotu do Mili. Anulowanie nie cofa działań już wykonanych. W razie wątpliwości sprawdź stan w aplikacji.
5. Na koniec wyłącz dostęp w ustawieniach dostępności i zgodę w aplikacji. W przypadku utraty kontroli przerwij zadanie wygaszając ekran. Wyloguj urządzenie testowe, usuwając pilota z tego profilu.

## Wycofanie

W projekcie PROJECT_ID, w usłudze mila w europe-central2 skieruj 100% ruchu z mila-00015-zb5 do mila-00013-x42 (0.5.0). Samą poprawkę opisu obrazu można cofnąć do mila-00014-ncm. Sprawdź skierowanie ruchu, wymagane uwierzytelnianie i dostępność poprzedniego pilota. Zachowaj stan licznika i sekrety. Wersja 0.5.0 nie obsługuje oferty nowych aplikacji. Na odizolowanym profilu wyłącz usługę dostępności, usuń nowszy pilot i przywróć [0.5.0](Uruchomienie050.md) z ponownym parowaniem. Odinstalowanie usuwa lokalne ustawienia. Kod bazowy jest w refs/accessos/base060. Operacji cofnięcia ruchu produkcyjnego nie wykonywano w trakcie prób.
