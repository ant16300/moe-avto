# Компоненты и разрешения

| Компонент | Назначение | Лицензия и источник |
| --- | --- | --- |
| AndroidX Core 1.13.1 | Системные отступы, безопасная выдача отдельных файлов отчёта | [Apache 2.0](https://developer.android.com/jetpack/androidx/releases/core) |
| AndroidX ExifInterface 1.3.7 | Поворот изображения по метаданным | [Apache 2.0](https://developer.android.com/jetpack/androidx/releases/exifinterface) |
| Tesseract4Android 4.9.0 | Нативная оболочка OCR с Tesseract 5.5.1 | [Apache 2.0 и исходники](https://github.com/adaptech-cz/Tesseract4Android/tree/4.9.0) |
| Tesseract и tessdata_fast | OCR и русская/английская модели, ревизия `87416418657359cb625c412a48b6e1d6d41c29bd` | [Apache 2.0](licenses/tessdata-fast.txt) |
| Leptonica 1.85.0, IJG libjpeg v9f и libpng 1.6.48 | Нативные зависимости Tesseract4Android для обработки изображений | Точные исходники в [Tesseract4Android 4.9.0](https://github.com/adaptech-cz/Tesseract4Android/tree/4.9.0/tesseract4android/src/main/cpp), не libjpeg-turbo |
| Kotlin runtime и kotlinx.coroutines | Транзитивные компоненты AndroidX; coroutines core/android 1.6.4 в APK | [Kotlin](https://github.com/JetBrains/kotlin), [coroutines 1.6.4](https://github.com/Kotlin/kotlinx.coroutines/tree/1.6.4) — Apache 2.0 |
| AndroidX Test | Только APK инструментальных тестов | [Apache 2.0](https://developer.android.com/jetpack/androidx/releases/test) |

Модели вшиты в APK. Контрольные суммы SHA-256:

```text
7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2  eng.traineddata
e16e5e036cce1d9ec2b00063cf8b54472625b9e14d893a169e2b0dedeb4df225  rus.traineddata
```

Разрешения приложения — `POST_NOTIFICATIONS` для локальных уведомлений, `SCHEDULE_EXACT_ALARM` только для напоминаний на явно выбранную пользователем дату и время (специальный доступ по желанию; при отказе используется приблизительное расписание), и `RECEIVE_BOOT_COMPLETED` для восстановления расписания. [Требования Android к точным напоминаниям](https://developer.android.com/develop/background-work/services/alarms). AndroidX может объявлять собственное разрешение уровня подписи для внутренних получателей. Файлы фотографий, PDF-вложений и резервных копий выбирает пользователь через системный диалог. Для просмотра PDF и отправки файлов используется ограниченный доступ на чтение через системное меню, без дополнительных разрешений. Новые функции планов, пробега, сроков и отчётов реализованы средствами Android/Java без новых сторонних библиотек. Контакты сервисов и страховщиков вводятся вручную. Манифест APK проверяется в CI на отсутствие разрешений сети, камеры и чтения общего хранилища.

Нативные библиотеки libtesseract, libleptonica, libpngx и libjpeg для arm64-v8a и x86_64 в исходном AAR имеют выравнивание сегментов ELF 16 КБ. Упаковка проверяется `zipalign -c -P 16`.

Тексты лицензий и обязательная атрибуция IJG помещены в [THIRD_PARTY_NOTICES](../app/src/main/assets/licenses/THIRD_PARTY_NOTICES.txt), доступны офлайн через «Ещё → О приложении → Лицензии сторонних компонентов». Полная ведомость разрешённых Gradle runtime-зависимостей формируется в CI отдельным артефактом. Сверка всех транзитивных лицензий с ведомостью обязательна перед выпуском; наличие файла уведомлений само по себе не закрывает аудит. Лицензия собственного кода проекта не изменена.

## Проверенная транзитивная ведомость

Получена из фактической сборки [49275185097](https://github.com/ant16300/moe-avto/actions/runs/49275185097), артефакт 16743688045. Зафиксированы 25 разрешённых координат, включая BOM и common-метаданные, в `ci/reviewed-runtime-dependencies.txt`; это не утверждение, что все они содержат исполняемые классы. AndroidX, Kotlin 1.8.22, kotlinx.coroutines 1.6.4, JetBrains Annotations 13.0, Guava ListenableFuture 1.0 и Tesseract4Android 4.9.0 декларируют Apache 2.0. Дополнительные источники: [Annotations](https://central.sonatype.com/artifact/org.jetbrains/annotations/13.0), [ListenableFuture](https://central.sonatype.com/artifact/com.google.guava/listenablefuture/1.0), [coroutines](https://central.sonatype.com/artifact/org.jetbrains.kotlinx/kotlinx-coroutines-core/1.6.4). По [ведомости Kotlin 1.8.22](https://github.com/JetBrains/kotlin/blob/v1.8.22/license/README.md) для JVM stdlib добавлены атрибуция GWT/Guava и точный текст Boost Software License 1.0. Новые/изменённые координаты блокируют проверку до повторного аудита. Это проверка задекларированных лицензий и известных уведомлений, не юридическая гарантия отсутствия иных обязательств.
