# Компоненты и разрешения

| Компонент | Назначение | Лицензия и источник |
| --- | --- | --- |
| AndroidX Core 1.13.1 | Системные отступы, безопасная выдача отдельных файлов отчёта | [Apache 2.0](https://developer.android.com/jetpack/androidx/releases/core) |
| AndroidX ExifInterface 1.3.7 | Поворот изображения по метаданным | [Apache 2.0](https://developer.android.com/jetpack/androidx/releases/exifinterface) |
| Tesseract4Android 4.9.0 | Нативная оболочка OCR с Tesseract 5.5.1 | [Apache 2.0 и исходники](https://github.com/adaptech-cz/Tesseract4Android/tree/4.9.0) |
| Tesseract и tessdata_fast | OCR и русская/английская модели, ревизия `87416418657359cb625c412a48b6e1d6d41c29bd` | [Apache 2.0](licenses/tessdata-fast.txt) |
| Leptonica, libjpeg и libpng | Нативные зависимости Tesseract4Android для обработки изображений | [Leptonica](https://github.com/DanBloomberg/leptonica/blob/master/leptonica-license.txt) · [libjpeg-turbo](https://github.com/libjpeg-turbo/libjpeg-turbo/blob/main/LICENSE.md) · [libpng](https://github.com/pnggroup/libpng/blob/libpng16/LICENSE) |
| AndroidX Test | Только APK инструментальных тестов | [Apache 2.0](https://developer.android.com/jetpack/androidx/releases/test) |

Модели вшиты в APK. Контрольные суммы SHA-256:

```text
7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2  eng.traineddata
e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225  rus.traineddata
```

Разрешения приложения — `POST_NOTIFICATIONS` для локальных уведомлений и `RECEIVE_BOOT_COMPLETED` для восстановления расписания. AndroidX может объявлять собственное разрешение уровня подписи для внутренних получателей. Файлы фотографий, PDF-вложений и резервных копий выбирает пользователь через системный диалог. Для просмотра PDF и отправки файлов используется ограниченный доступ на чтение через системное меню, без дополнительных разрешений. Новые функции планов, пробега, сроков и отчётов реализованы средствами Android/Java без новых сторонних библиотек. Контакты сервисов и страховщиков вводятся вручную. Манифест APK проверяется в CI на отсутствие разрешений сети, камеры и чтения общего хранилища.

Нативные библиотеки libtesseract, libleptonica, libpngx и libjpeg для arm64-v8a и x86_64 в исходном AAR имеют выравнивание сегментов ELF 16 КБ. Упаковка проверяется `zipalign -c -P 16`.
