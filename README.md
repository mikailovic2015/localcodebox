# LocalCodeBox

LocalCodeBox — Android-приложение для автономного сканирования и генерации кодов и раздачи локальных файлов через HTTP в локальной сети. В приложении нет аналитики, рекламы, Firebase, Google Mobile Services и сетевых SDK для обращения к внешним сервисам. Внешняя сеть используется только Gradle при сборке; runtime-сеть используется встроенным HTTP-сервером NanoHTTPD.

## Состав

- Kotlin, Jetpack Compose Material 3, Navigation Compose, StateFlow/ViewModel.
- CameraX + ZXing для сканирования QR и поддерживаемых штрихкодов, ZXing для генерации.
- Room для истории и Preferences DataStore для настроек.
- NanoHTTPD с листингом, inline/download, Range и canonical-path проверкой.
- Встроенный адаптивный веб-интерфейс в `app/src/main/assets`.

## Сборка

Требуются JDK 17, Android SDK Platform 35 и Build Tools. Wrapper `./gradlew` скачивает официальный Gradle 8.10.2 в каталог Gradle пользователя, если дистрибутив ещё отсутствует.

```sh
./gradlew assembleDebug
./gradlew test
./gradlew lintDebug
./gradlew assembleRelease
```

Для полной CI-проверки: `./gradlew lintDebug testDebugUnitTest assembleDebug assembleRelease`. Workflow `.github/workflows/build.yml` устанавливает JDK 17, использует Gradle setup action и сохраняет APK и отчёты. Для подписанного release задайте GitHub Secrets `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`; без них release APK собирается неподписанным.

## Ограничения и решения

Сервер обслуживает только доступные приложению локальные файлы. На Android 11+ пользователю нужно явно разрешить доступ ко всем файлам; системные ограничения и права файловой системы сохраняются. Автопоиск адреса ограничен LAN интерфейсами `wlan`, `ap`, `rndis`, `eth`; VPN и мобильные интерфейсы намеренно не выбираются. Сервер слушает все локальные интерфейсы, но приложение показывает LAN IPv4. HTTP в локальной сети не шифруется и не имеет аутентификации, поэтому запускайте его только в доверенной сети и останавливайте после использования.

Текущая версия не включает облачную синхронизацию, удалённый доступ и передачу данных третьим сторонам. Android версии 8.0+ поддерживаются; target SDK 35.
