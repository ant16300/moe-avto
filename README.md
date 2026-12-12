# Моё авто

Автономный автомобильный органайзер для Android. Разработчик — Антон Ильинов.

[![Последний релиз](https://img.shields.io/github/v/release/ant16300/moe-avto?label=Релиз)](https://github.com/ant16300/moe-avto/releases/latest)
[![Android build](https://github.com/ant16300/moe-avto/actions/workflows/build.yml/badge.svg)](https://github.com/ant16300/moe-avto/actions/workflows/build.yml)

## Скачать приложение

**Текущая версия — на странице последнего опубликованного релиза.** Поддерживается Android 8 (API 26) и новее.

- [Скачать подписанный APK](https://github.com/ant16300/moe-avto/releases/latest/download/moe-avto.apk)
- [Все версии и контрольные суммы](https://github.com/ant16300/moe-avto/releases)
- [История изменений](CHANGELOG.md)

Для обновления устанавливайте подписанный APK поверх предыдущей версии. Не удаляйте приложение перед обновлением; предварительно сохраните резервную копию.

## Возможности

- Гараж, пробег, журнал обслуживания с фотографиями, расходы, топливо и зарядка.
- Шины, запчасти, список покупок, документы, контакты и напоминания по дате, пробегу и моточасам.
- Офлайн-распознавание текста на фотографиях, справочник OBD-II и рекомендации на основе записей.
- Экспорт и отправка PDF/CSV, зашифрованные резервные копии, светлая и тёмная темы.

Для ведения журнала не нужны регистрация, интернет или Google Play Services.

## Разработка

- [План следующего обновления 1.1.1](https://github.com/ant16300/moe-avto/issues/2) — требования и ход проверки.
- [Сообщить об ошибке или предложить улучшение](https://github.com/ant16300/moe-avto/issues/new/choose).
- [Правила разработки и выпуска](CONTRIBUTING.md).
- [GitHub Actions](https://github.com/ant16300/moe-avto/actions) — сборки и проверки.

## Сборка

Java 17, Android SDK 35 и Gradle 8.9. Application ID: `ru.ant16300.moeavto`.

```sh
gradle :app:assembleDebug :app:lintDebug
gradle :app:connectedDebugAndroidTest
```

GitHub Actions собирает APK и проверяет приложение на системных образах Android без Google Play Services. Артефакты `MoeAvto-debug` предназначены только для разработки.

## Документация

- [Подпись и обновления](docs/signing.md)
- [Карточка RuStore и исследование](docs/rustore.md)
- [Политика конфиденциальности](docs/privacy.md)
- [Библиотеки и разрешения](docs/dependencies.md)
