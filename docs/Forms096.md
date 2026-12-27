# AccessOS 0.9.6 · Kursor i powrót do Mili

## Jak wrócić bez dyktowania danych

Po zapowiedzi o wyłączeniu mikrofonu wykonaj prywatny krok w aplikacji. Jeśli potrzebujesz pomocy, otwórz panel Mili. Przycisk **Ustaw kursor w polu loginu** pozwala raz spróbować ustawić kursor. Android może wtedy pokazać zapisane konta. Sam wybierasz konto lub klucz dostępu i potwierdzasz w systemie. Nie dyktuj haseł ani kodów.

W panelu możesz powtórzyć instrukcję na telefonie. **STOP. Anuluj** pozostaje u dołu ekranu podczas przewijania. Wstecz też kończy oczekiwanie. Jeżeli Mila nie rozpozna formularza, skorzystaj z czytnika ekranu i metod logowania aplikacji. Jeśli trzeba doprecyzować cel, po zakończeniu prywatnego kroku podaj nowe polecenie bez prywatnych danych.

## Kiedy można ustawić kursor

[Hands60](../app/src/main/java/pl/accessos/Hands60.kt) od Androida 14 sprawdza blokadę nagrywania, zgodę i rewizję oraz porównuje dwa odczyty struktury jednego aktywnego okna. [Reguły formularza](../app/src/main/java/pl/accessos/ReturnProbe95.kt) wymagają natywnych, widocznych, rozłącznych i aktywnych pól `EditText` z identyfikatorami należącymi do wskazanego pakietu.

- Pojedyncze pole `username` zachowuje dotychczasowe ograniczenie do zwykłego tekstu.
- W parze z polem `password` możliwe jest `username` lub `login` typu tekstowego albo e-mail. Pole `email` wymaga typu e-mail. Hasło musi mieć zarówno typ hasła tekstowego, jak i flagę hasła. Oba pola muszą zgłaszać [wyświetlanie podpowiedzi](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#isShowingHintText()). To techniczna wskazówka pustego pola zależna od implementacji aplikacji. Brak wskazówki, fokus na haśle, kolejny edytor, klawiatura na ekranie, nakładka lub niejasna rola wykluczają działanie.
- W takim formularzu można pominąć jeden zwykły przycisk `login_button`, `login` lub `sign_in`. Jego położenie nadal wyklucza ustawienie kursora w zasłoniętym polu. Mila nigdy go nie naciska.

Do akcji można zachować na czas wywołania tylko węzeł kandydujący do roli loginu. Kod sprawdza metadane. Nie pobiera wartości, długości, treści podpowiedzi, opisów, błędów, tytułów ani obrazu. Android sam może umieścić dane w dostarczonym obiekcie węzła. Jedyna akcja to [ACTION_FOCUS](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo.AccessibilityAction#ACTION_FOCUS) po ponownej kontroli. Jeżeli pole ma już fokus wejściowy, wystarcza zgodność obu próbek. Niepewny wynik po akcji kończy próbę. Fokus wejściowy nie dowodzi zmiany fokusu czytnika ani dostępności konta. Na Androidzie 15 i nowszych [sama aplikacja może powiązać pole z żądaniem Credential Managera](https://developer.android.com/identity/autofill/credential-manager-autofill).

## Co wolno wywnioskować po powrocie

`gate96` nie przechowuje uchwytu do akcji i nie ustawia kursora. `LOGIN` oznacza wyłącznie formularz spełniający powyższe kryteria. `CLEAR` wymaga wcześniejszych reguł `PUBLIC`. Niezgodność próbek, utrata dostępu i pozostałe przypadki dają `UNKNOWN`. Wybór odczytu ma osobną kontrolę struktury, która odrzuca formularze, oraz oddzielne warunki zgody. Żaden wynik nie potwierdza zalogowania. [Android może ukryć wrażliwe elementy](https://developer.android.com/reference/androidx/core/view/accessibility/AccessibilityNodeInfoCompat#setAccessibilityDataSensitive(boolean)) przed usługą. Nie poszerzono jej uprawnień.

W [sesji systemowej](../app/src/main/java/pl/accessos/SystemAssistant.kt) tylko [gest asystenta lub przycisk fizyczny](https://developer.android.com/reference/android/service/voice/VoiceInteractionSession#SHOW_SOURCE_ASSIST_GESTURE) rozpoznany przez Androida może przekazać powrót gotowemu właścicielowi zadania. To on sprawdza warunki kontynuacji. Źródło aplikacyjne, łączone, nieznane lub publiczna aktywność prowadzą do [panelu](../app/src/main/java/pl/accessos/Handoff91Activity.kt). Treść intencji publicznej nie służy do ustalania źródła. [Rezerwacja panelu](../app/src/main/java/pl/accessos/Handoff91.kt) poprzedza uruchomienie aktywności. Kolejny gest nie pomija otwieranego ani już otwartego panelu. Losowy [identyfikator intencji](https://developer.android.com/reference/android/content/Intent#setIdentifier(java.lang.String)) wiąże tylko to jedno otwarcie. Jeżeli aktywność nie przejmie rezerwacji w ciągu trzech sekund, Mila anuluje oczekiwanie.

## Zakres sprawdzenia

[Formularze](../app/src/test/java/pl/accessos/Forms96Test.kt) oraz [źródła powrotu](../app/src/test/java/pl/accessos/Return96Test.kt) sprawdzają decyzje JVM na syntetycznych danych. SDK kompilacji 36. Context7 zwrócił bieżącą dokumentację bez gwarancji zgodności wersji indeksu z SDK.

Do późniejszego odbioru po osobnym uzgodnieniu pozostają rzeczywista kolejność zdarzeń Androida, odsłuch, gesty, widoczność STOP przy powiększeniu oraz zachowanie kursora. W próbie na odizolowanym urządzeniu bez kont porównaj pojedyncze pole, parę pól i niejednoznaczny ekran. Sprawdź odmowę po zmianie okna, pojedynczy powrót i drugi gest podczas otwierania panelu, STOP przed gotowością oraz brak wznowienia nasłuchu po anulowaniu. Przy wycofaniu wyłącz rozszerzone rozpoznawanie i skrót powrotu, pozostawiając [ograniczenia 0.9.5](Probe095.md).
