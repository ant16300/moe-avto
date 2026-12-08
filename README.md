# Моё авто

Твой автомобиль под контролем. Автономный автомобильный органайзер Android от Антона Ильинова.

- Гараж, пробег, журнал обслуживания с фотографиями, расходы, топливо и зарядка.
- Шины, запчасти, список покупок, документы, контакты и напоминания по дате, пробегу и моточасам.
- Офлайн-распознавание текста на фотографиях, справочник OBD-II и рекомендации на основе записей.
- Экспорт и отправка PDF/CSV, зашифрованные резервные копии, светлая и тёмная темы.

## Сборка

Java 17, Android SDK 35 и Gradle 8.9. Минимальная версия системы — Android 8.

```sh
gradle :app:assembleDebug :app:lintDebug
gradle :app:connectedDebugAndroidTest
```

[GitHub Actions](https://github.com/ant16300/moe-avto/actions) собирает APK и проверяет приложение на системных образах Android без Google Play Services. Артефакты `MoeAvto-debug` предназначены для разработки.

- [Подпись и обновления](docs/signing.md)
- [Карточка RuStore и исследование](docs/rustore.md)
- [Политика конфиденциальности](docs/privacy.md)
- [Библиотеки и разрешения](docs/dependencies.md)

Application ID — `ru.ant16300.moeavto`. Подписанные APK доступны в [GitHub Releases](https://github.com/ant16300/moe-avto/releases).
