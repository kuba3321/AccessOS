# ARTEMIS 1.0 · licencje i zależności dla AccessOS 0.5.0

[Audyt techniczny](Artemis050.md) · [Google ARTEMIS, commit 351ca842](https://github.com/google/artemis/tree/351ca8422f7b5b54e80a9c1ce03a222e02415b6b)

**Zakres.** W próbie offline kod ARTEMIS czytamy z odrębnej kopii użytkownika o sprawdzonej wersji. Skrypt testowy korzysta z biblioteki standardowej Pythona. Z próby nie wynika potrzeba dodawania do APK lub usługi żadnej z poniższych bibliotek. To przegląd inżynierski źródeł i metadanych w tej rewizji. Ostateczne obowiązki zależą od zawartości faktycznie przekazywanych plików.

## Kod źródłowy

- **Google LLC** udostępnia kod na Apache-2.0. Licencja obejmuje m.in. prawo do modyfikacji i redystrybucji oraz warunkową licencję patentową. Przy przekazywaniu oryginału lub opracowania trzeba dołączyć pełną licencję, wyróżnić zmiany w zmienionych plikach, zachować właściwe informacje w źródłach i przenieść mające zastosowanie informacje z NOTICE, o ile takie są. Nie zakładać prawa do marki lub poparcia Google. [LICENSE, §2–6](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/LICENSE#L67-L142) · [oryginał ASF](https://www.apache.org/licenses/LICENSE-2.0).
- **Mobile-Use, Copyright 2025–2026 Minitap, Inc.** W jedynym podkatalogu `third_party` jest zmieniony podzbiór Mobile-Use 3.6.3. Obejmuje m.in. wykonanie zadań i klienta UIAutomator. METADATA opisuje zmianę nazw, usunięcie części kodu i rozszerzenia. Pole `license_type: NOTICE` wskazuje kategorię. Treść licencji w tym katalogu to Apache-2.0. Dodatkowa prośba o wyraźne wskazanie Minitap w dokumentacji i sekcji „O aplikacji” jest dobrowolna. Zachowanie stosownych informacji z NOTICE przy rozpowszechnianiu pozostaje odrębnym warunkiem §4(d). [METADATA](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/third_party/mobile_use/METADATA#L1-L27) · [LICENSE](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/third_party/mobile_use/LICENSE#L89-L129) · [NOTICE](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/third_party/mobile_use/NOTICE#L1-L12) · [pakowanie](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/setup.py#L137-L159).
- Przy faktycznym przenoszeniu kodu, w tym tłumaczeniu algorytmu linia po linii, zachować wykaz ścieżek źródłowych, rewizji, autorów i zmian. Sprawdzić zawartość gotowego pakietu, także zasoby, binaria i zależności. Przy niezależnej implementacji wniosków z audytu udokumentować inspirację i własne testy. Licencja repozytorium nie zastępuje warunków usług modeli, OCR, SDK Androida ani zgody na przetwarzanie danych.

## Bezpośrednie zależności wykonawcze hosta

[Manifest Pythona](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/pyproject.toml#L15-L78) podaje 41 zależności oraz Python ≥3.12. Wersje odczytano z [uv.lock](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/uv.lock) w tej samej rewizji. Plik obejmuje 196 wpisów pakietów, w tym sam projekt, narzędzia i zależności pośrednie. Sprawdzono publiczne pola `license_expression`, `license` i klasyfikatory [metadanych wydań PyPI](https://docs.pypi.org/api/json/#get-a-release) dla 40 pakietów. Pozostały klient ma własny manifest. Same ograniczenia wersji w projekcie dopuszczają inne wydania. Nie pobierano pakietów binarnych ani nie wykonano instalacji.

| Wersja i źródło | Licencja deklarowana lub uwaga |
| --- | --- |
| [artemis-client 0.1.0](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/packages/artemis-client/pyproject.toml#L5-L15) | Apache-2.0 (lokalny pakiet) |
| [langgraph 1.2.11](https://pypi.org/project/langgraph/1.2.11/) | MIT |
| [langchain 1.3.15](https://pypi.org/project/langchain/1.3.15/) | MIT |
| [langchain-core 1.5.6](https://pypi.org/project/langchain-core/1.5.6/) | MIT |
| [langchain-community 0.4.2](https://pypi.org/project/langchain-community/0.4.2/) | MIT |
| [langchain-mcp-adapters 0.3.2](https://pypi.org/project/langchain-mcp-adapters/0.3.2/) | MIT |
| [mcp 1.29.0](https://pypi.org/project/mcp/1.29.0/) | MIT |
| [google-genai 2.22.0](https://pypi.org/project/google-genai/2.22.0/) | Apache-2.0 |
| [langchain-google-genai 4.3.4](https://pypi.org/project/langchain-google-genai/4.3.4/) | MIT |
| [langchain-google-vertexai 3.2.4](https://pypi.org/project/langchain-google-vertexai/3.2.4/) | MIT |
| [langchain-openai 1.5.2](https://pypi.org/project/langchain-openai/1.5.2/) | MIT |
| [pydantic 2.13.4](https://pypi.org/project/pydantic/2.13.4/) | MIT |
| [pydantic-settings 2.15.0](https://pypi.org/project/pydantic-settings/2.15.0/) | MIT |
| [python-dotenv 1.2.3](https://pypi.org/project/python-dotenv/1.2.3/) | BSD-3-Clause |
| [jinja2 3.1.6](https://pypi.org/project/jinja2/3.1.6/) | [BSD-3-Clause](https://raw.githubusercontent.com/pallets/jinja/3.1.6/LICENSE.txt) |
| [typing-extensions 4.16.0](https://pypi.org/project/typing-extensions/4.16.0/) | PSF-2.0 |
| [adbutils 2.12.0](https://pypi.org/project/adbutils/2.12.0/) | MIT |
| [uiautomator2 3.7.0](https://pypi.org/project/uiautomator2/3.7.0/) | MIT |
| [typer 0.27.1](https://pypi.org/project/typer/0.27.1/) | MIT |
| [rich 15.0.0](https://pypi.org/project/rich/15.0.0/) | MIT |
| [inquirer 3.4.1](https://pypi.org/project/inquirer/3.4.1/) | MIT |
| [colorama 0.4.6](https://pypi.org/project/colorama/0.4.6/) | [BSD-3-Clause](https://raw.githubusercontent.com/tartley/colorama/0.4.6/LICENSE.txt) |
| [fastapi 0.141.1](https://pypi.org/project/fastapi/0.141.1/) | MIT |
| [uvicorn 0.52.3](https://pypi.org/project/uvicorn/0.52.3/) | BSD-3-Clause |
| [httpx 0.28.1](https://pypi.org/project/httpx/0.28.1/) | BSD-3-Clause |
| [requests 2.34.2](https://pypi.org/project/requests/2.34.2/) | Apache-2.0 |
| [websockets 15.0.1](https://pypi.org/project/websockets/15.0.1/) | BSD-3-Clause |
| [sseclient-py 1.9.0](https://pypi.org/project/sseclient-py/1.9.0/) | Apache-2.0 |
| [pillow 12.3.0](https://pypi.org/project/pillow/12.3.0/) | MIT-CMU |
| [opencv-python 5.0.0.93](https://pypi.org/project/opencv-python/5.0.0.93/) | Apache-2.0 dla OpenCV, dodatkowe warunki poniżej |
| [imageio-ffmpeg 0.6.0](https://pypi.org/project/imageio-ffmpeg/0.6.0/) | BSD-2-Clause dla nakładki, FFmpeg osobno |
| [matplotlib 3.11.1](https://pypi.org/project/matplotlib/3.11.1/) | własna umowa Matplotlib ≥1.3.0 |
| [numpy 2.5.2](https://pypi.org/project/numpy/2.5.2/) | BSD-3-Clause AND 0BSD AND MIT AND Zlib AND CC0-1.0 |
| [scipy 1.18.0](https://pypi.org/project/scipy/1.18.0/) | BSD i dodatkowe licencje w dystrybucjach binarnych |
| [psutil 7.2.2](https://pypi.org/project/psutil/7.2.2/) | BSD-3-Clause |
| [retry 0.9.2](https://pypi.org/project/retry/0.9.2/) | Apache-2.0 |
| [posthog 7.39.1](https://pypi.org/project/posthog/7.39.1/) | MIT |
| [uuid-utils 0.17.0](https://pypi.org/project/uuid-utils/0.17.0/) | BSD-3-Clause |
| [jupyter-client 8.9.1](https://pypi.org/project/jupyter-client/8.9.1/) | BSD-3-Clause |
| [ipykernel 7.3.0](https://pypi.org/project/ipykernel/7.3.0/) | BSD-3-Clause |
| [langchain-anthropic 1.5.6](https://pypi.org/project/langchain-anthropic/1.5.6/) | MIT |

**Szczególna ostrożność przy wideo i bibliotekach natywnych.** Autorzy [opencv-python](https://github.com/opencv/opencv-python#licensing) wyróżniają licencje skryptów MIT, OpenCV Apache-2.0 i składników dołączonych do paczek, w tym FFmpeg oraz w niektórych wydaniach Qt. [imageio-ffmpeg](https://pypi.org/project/imageio-ffmpeg/0.6.0/) może zawierać program wykonywalny. Dla każdej kompilacji [FFmpeg](https://ffmpeg.org/legal.html) ustalić wybór LGPL lub GPL i dołączone biblioteki. Nie rozciągać licencji nakładki na te pliki. To samo rozróżnienie między kodem źródłowym a faktycznie dołączonymi składnikami dotyczy m.in. NumPy, SciPy i matplotlib.

## Pozostałe moduły

- **Python do budowy i testów.** [Grupa dev i budowanie](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/pyproject.toml#L79-L99) zawiera [ruff 0.16.3](https://pypi.org/project/ruff/0.16.3/) (MIT), [pytest 9.1.1](https://pypi.org/project/pytest/9.1.1/) (MIT), [pytest-asyncio 1.4.0](https://pypi.org/project/pytest-asyncio/1.4.0/) (Apache-2.0), [pytest-cov 7.1.0](https://pypi.org/project/pytest-cov/7.1.0/) (MIT), [syrupy 5.5.3](https://pypi.org/project/syrupy/5.5.3/) (MIT), [pyright 1.1.411](https://pypi.org/project/pyright/1.1.411/) (MIT), [pre-commit 4.6.2](https://pypi.org/project/pre-commit/4.6.2/) (MIT). Główny pakiet używa [setuptools 61.0.0](https://pypi.org/project/setuptools/61.0.0/) lub nowszego, klient [setuptools 68.0.0](https://pypi.org/project/setuptools/68.0.0/) lub nowszego (oba MIT). Dla Cython brak przypiętej wersji w sekcji budowania, przykładowo [cython 3.2.4](https://pypi.org/project/cython/3.2.4/) ma Apache-2.0.
- **Klient zdalny.** [artemis-client](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/packages/artemis-client/pyproject.toml#L1-L16) działa od Pythona 3.10 i ma pustą listę bibliotek wykonawczych. Host uruchamiający zadanie ma własne wymagania z tabeli.
- **Helper Androida.** [Konfiguracja projektu](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/packages/artemis-accessibility-helper/build.gradle.kts#L1-L3) podaje AGP 8.5.0. [Moduł](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/packages/artemis-accessibility-helper/app/build.gradle.kts#L5-L35) ma minSdk 24, target i compile 35 oraz pusty blok zależności wykonawczych. W repozytorium upstream są gotowy APK i materiały debugowania. Nie dołączać ich do AccessOS. Sprawdzenie SHA-256 APK opisano w audycie. Nie sprawdzano zawartości magazynu podpisu.
- **Showcase UI.** [package.json](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/apps/showcase_ui/package.json#L12-L39) i [package-lock.json](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/apps/showcase_ui/package-lock.json#L1-L37) wskazują 11 bezpośrednich zależności i 12 deweloperskich. Z pola `license` danego wpisu w pliku blokady wynika MIT dla @angular/cdk 22.1.5, @angular/{common, compiler, core, forms, platform-browser, platform-browser-dynamic, router} 22.1.4 i zone.js 0.15.1. Pozostałe to rxjs 7.8.2 (Apache-2.0) i tslib 2.8.1 (0BSD). Do budowy i testów występują na MIT @angular/{build, cli} 22.1.6, @angular/compiler-cli 22.1.4, @types/jasmine 5.1.15, jasmine-core 5.6.0, karma 6.4.4, karma-chrome-launcher 3.2.0, karma-coverage 2.2.1, karma-jasmine 5.1.0 i karma-jasmine-html-reporter 2.1.0. Dodatkowo istanbul-lib-instrument 6.0.3 (BSD-3-Clause) i typescript 6.0.3 (Apache-2.0). Archiwum Pythona może zawierać zbudowany interfejs.
- **Osobny serwer demonstracji.** [Playground](https://github.com/google/artemis/blob/351ca8422f7b5b54e80a9c1ce03a222e02415b6b/playground/backend_manager/requirements.txt#L1-L11) określa dolne granice. Dla tych minimalnych wydań PyPI wskazuje MIT dla [fastapi 0.115.0](https://pypi.org/project/fastapi/0.115.0/), [pydantic 2.9.0](https://pypi.org/project/pydantic/2.9.0/), [pydantic-settings 2.5.0](https://pypi.org/project/pydantic-settings/2.5.0/), [python-jose 3.3.0](https://pypi.org/project/python-jose/3.3.0/), BSD dla [uvicorn 0.32.0](https://pypi.org/project/uvicorn/0.32.0/), [passlib 1.7.4](https://pypi.org/project/passlib/1.7.4/), [httpx 0.27.2](https://pypi.org/project/httpx/0.27.2/) i Apache dla [docker 7.1.0](https://pypi.org/project/docker/7.1.0/), [google-cloud-bigquery 3.26.0](https://pypi.org/project/google-cloud-bigquery/3.26.0/), [python-multipart 0.0.12](https://pypi.org/project/python-multipart/0.0.12/), [aiofiles 24.1.0](https://pypi.org/project/aiofiles/24.1.0/). Nie ustalono wersji, które faktycznie zostałyby dobrane przy instalacji z opcjami standard, cryptography i bcrypt.
- **Granica sprawdzenia.** Zestawienie obejmuje bezpośrednie zależności. Nie potwierdza wszystkich licencji przechodnich, zawartości gotowych obrazów, sterowników, narzędzi systemowych z instalatora ani warunków konkretnych kompilacji na różnych systemach. Przed ewentualną dystrybucją trzeba sprawdzić właśnie te artefakty i zawrzeć stosowne informacje licencyjne.
