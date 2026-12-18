# OrcaSlicer engine for Android

Сборка ядра OrcaSlicer (`libslic3r`) под Android arm64 так же, как его собирает
сама Orca: зависимости — по её рецептам, исходники — по её списку, проверка —
её собственными тестами на телефоне. Gradle здесь не участвует.

## Состав

| Путь | Что делает |
| --- | --- |
| `cmake/android-arm64.toolchain.cmake` | Единая цель: NDK 28.2, arm64-v8a, API 29, `c++_static`, `-ffp-contract=off`. |
| `deps/CMakeLists.txt` | Суперсборка зависимостей. Подключает рецепты `upstream/OrcaSlicer/deps/<Name>/<Name>.cmake` без изменений. |
| `deps/cmake/AndroidAutotools.cmake` | Сборка autotools-зависимостей (GMP, MPFR) компиляторами NDK через POSIX shell. |
| `deps/recipes/` | Android-рецепты там, где desktop-рецепт неприменим. |
| `CMakeLists.txt` | Аналог верхнего `CMakeLists.txt` Orca: флаги, поиск пакетов, `deps_src`, `libslic3r`, тесты. |
| `cmake/OrcaSourceLists.cmake` | Читает списки исходников из CMake самой Orca. |
| `CMakePresets.json` | Пресет `android-arm64`: один набор настроек для `engine.ps1` и Gradle. |
| `patches/` | Заплатки к исходникам Orca: то, что без них не собирается для Android, и исправления, которые Orca сделала после версии сабмодуля; накладываются на копию в `build/`, см. отличия. |

Сюда же подключается `slicing/native/src/main/cpp`: JNI-библиотека приложения
`liborcinus_engine.so`, её тест `orca_engine_adapter_tests` и консольная
`orca_engine_slice` для сравнения с desktop OrcaSlicer
(`slicing/native/src/test/cpp`, [`docs/golden-comparison.md`](../docs/golden-comparison.md)). Gradle-задача `:slicing:native:buildOrcaEngine`
собирает `orcinus_engine` через пресет и упаковывает его в APK.

И `render/gcode/src/main/cpp`: `liborcinus_toolpaths.so`, просмотрщик G-code
Orca (`src/libvgcode`) в варианте OpenGL ES с JNI-мостом. Он работает в
процессе интерфейса и не линкует `libslic3r`; ядро пишет для него файл
траекторий. Его собирает и упаковывает `:render:gcode:buildOrcaToolpaths`.

Результаты сборки лежат в `engine/build/` (не в git): `deps-arm64/prefix`
(зависимости), `engine-arm64` (ядро и тесты), `tools/msys64`, `downloads`.

## Команды

Нужны CMake ≥ 3.25 и Ninja в `PATH`, Android SDK с NDK 28.2.13676358.

```powershell
# Зависимости (первый раз ~1 ч, дальше инкрементально) и ядро с тестами
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\engine.ps1 -Stage all -Target libslic3r_tests,fff_print_tests

# JNI-библиотека приложения и тест фасада
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\engine.ps1 -Stage engine -Target orcinus_engine,orca_engine_adapter_tests

# Тесты Orca и фасада на подключённом телефоне
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\engine-test.ps1 -Suite fff_print_tests
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\engine-test.ps1 -Suite libslic3r_tests -Filter '~*coFloatsOrPercents*'
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\engine-test.ps1 -Suite orca_engine_adapter_tests

# Сравнение G-code с официальной desktop OrcaSlicer (нужен Python 3)
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\engine.ps1 -Stage engine -Target orca_engine_slice
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\golden.ps1
```

`engine.ps1` сам скачивает портативный MSYS2 в `engine/build/tools` (архив с
закреплённым SHA256) — в систему ничего не устанавливается. `engine-test.ps1`
копирует `upstream/OrcaSlicer/tests/data` и тестовые бинарники без отладочной
информации в `/data/local/tmp/orca-engine-tests`.

## Отличия от desktop-сборки Orca

| Что | Почему |
| --- | --- |
| zlib из NDK | Стабильный API Android, как системный zlib у Orca на Linux. |
| MD5 из LibreSSL вместо OpenSSL 1.1.1w | libslic3r использует OpenSSL только для MD5; сборка OpenSSL 1.1.1 требует Perl+make с Android-обёртками. Кандидат на возврат к OpenSSL. |
| Не собирается `SLA/Hollowing.cpp` (OpenVDB) | SLA-hollowing не входит в FFF-слайсинг на Android. OpenCV собирается по рецепту Orca (`deps/OpenCV`) без Java SDK и Android-проектов: его k-means нужен `ObjColorUtils.cpp`, окну цветов OBJ. |
| Нет `fontconfig` | На Android OpenCASCADE сам находит системные шрифты. |
| `-ffp-contract=off` | Без него Clang на AArch64 объединяет `a*b+c` в FMA и последние знаки координат расходятся с x86-64. |
| PCH через `target_precompile_headers` | Тот же `pchheader.hpp`, стандартный механизм CMake вместо модуля Orca. |
| `liborcinus_engine.so` линкуется с `-Wl,--exclude-libs,ALL` | Наружу видны только JNI-функции; код, недостижимый из JNI, удаляется, как в исполняемых файлах. Например, импорт SVG, реализацию nanosvg для которого собирает desktop GUI. |
| `libvgcode` собирается в варианте OpenGL ES с заплаткой `patches/libvgcode-opengl-es.patch` | Orca собирает `libvgcode` только для desktop OpenGL. С v2.5.3 её ES-вариант компилируется (данные вершин и отрезки по индексам из восьми углов уже в Orca), но шейдеры ES без указания точности сэмплеров не проходят проверку на мобильных драйверах, а тайловые видеокарты телефонов не успевают нарисовать сотни тысяч отрезков одной командой. Заплатка задаёт `highp` сэмплерам, рисует отрезки порциями по 131072 с `glFlush` между ними и умеет рисовать каждый n-й отрезок, пока камера движется (`Viewer::set_segments_stride()`, `get_enabled_segments_count()`). Сабмодуль не меняется: CMake копирует `src/libvgcode` в `build/engine-arm64/libvgcode-patched/libvgcode` и накладывает заплатку `git apply`, как Orca накладывает патчи на зависимости; мост `:render:gcode` берёт заголовки из этой копии. Загрузчик glad берёт `eglGetProcAddress` из системного EGL (`GLAD_GLES2_USE_SYSTEM_EGL`) вместо отсутствующего `glad/egl.h`. |
| В ядро собирается `slic3r/GUI/LibVGCode/LibVGCodeWrapper.cpp` из desktop GUI | Его `libvgcode::convert()` переводит результат `GCodeProcessor` во входные данные просмотрщика. Заголовок подключает панель `GUI_Preview.hpp` (wxWidgets), которую `convert()` не использует; её include guard определяется флагом компиляции, и заголовок пропускается. |
| `adjust_color_for_rendering()` из `slic3r/GUI/3DScene.cpp` скопирована в `slicing/native/src/main/cpp/render_colors.cpp` | С v2.5.3 `LibVGCodeWrapper.cpp` пропускает цвета филаментов через неё (прозрачный цвет остаётся видимым, чёрный чуть осветляется). Остальной `3DScene.cpp` рисует через OpenGL wxWidgets и не собирается, поэтому функция и два её порога перенесены как есть; при обновлении Orca их надо сверить. |
| `SLIC3R_CAD` выключен | С v2.5.3 Orca может собирать CAD-ядро (OCCT 8 с модулями моделирования) для вкладки Design. Вкладки Design в приложении нет, импорт STEP работает и без этого ядра. |
| Assimp собирается без своей zlib (`ASSIMP_BUILD_ZLIB=OFF`) | Берёт zlib из NDK, как и остальные зависимости. |

Исходники Orca и её рецепты в сабмодуле не изменяются. Если при обновлении
Orca исчезнет исключённый файл, изменится формат списка или заплатка перестанет
накладываться, конфигурация остановится с сообщением.

## Известная ошибка в тестах Orca v2.4.2

Сценарий `Placeholder parser coFloatsOrPercents vector access`
(`tests/libslic3r/test_placeholder_parser.cpp:244`) обращается к
`small_perimeter_speed` как к вектору, а в `PrintConfig.cpp:2137` этой версии
опция скалярная. `option<>()` возвращает `nullptr`, тест падает с SIGSEGV на любой
платформе. Поэтому он исключается фильтром.
