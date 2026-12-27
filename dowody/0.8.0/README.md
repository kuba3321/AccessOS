# AccessOS 0.8.0 · pamięć lokalna

Źródła w refs/accessos/control080. [Plan](../../docs/superpowers/plans/2026-12-25-memory-080-081.md) i [magazyn](../../docs/MemoryDisk080.md). Ten etap działa niezależnie od aktualizacji serwera. Instalator przewidziany po integracji 0.8.1.

Ustawienia → Pamięć Mili. Domyślnie obie opcje wyłączone. Włączenie pamięci pozwala wybrać tempo lokalnego odczytu, podyktować na telefonie lub wpisać fakt, odsłuchać, poprawić i usunąć. Wstępny wybór uczenia nie uruchamia obserwacji. Rozmowa bez pamięci omija trwałe preferencje. Jej osobne zgody na rozmowę online pozostają w mocy. Pamięć należy do odblokowanego profilu Androida. Nie korzystać na współdzielonym profilu.

Kompilacja Androida oraz testy JVM obejmują cykl życia, usuwanie relacji, ochronę pliku i odrzucenie zapisu po anulowaniu. Przegląd wykazał potrzebę ponownej kontroli przed podmianą pliku, walidacji przed odczytem i rozdzielenia mikrofonu. Dodano te kontrole i odrzucanie dat wcześniejszych od modyfikacji wpisu. Po niepewnym zapisie trzeba ponownie sprawdzić stan. STOP nie odwraca zatwierdzonej podmiany. Wygasłe dane są wycinane przy kolejnym otwarciu, bez usługi w tle. Zegar systemowy nie daje niezależnego dowodu upływu czasu po restarcie.

Bez testu Keystore, restartu, słyszalności, dyktowania, dostępności sprzętowej i kopii na urządzeniu. Filtr treści ogranicza ryzyko, lecz nie gwarantuje wykrycia każdego sekretu. Nie wpisywać danych logowania.
