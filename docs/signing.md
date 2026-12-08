# Подпись «Моё авто»

При первой настройке создайте отдельный ключ на своём компьютере и сохраните файл и пароль в защищённых резервных копиях. Для PKCS12 пароль контейнера и ключа обычно совпадает.

```sh
umask 077
keytool -genkeypair -storetype PKCS12 -keystore moe-avto.p12 -alias moe-avto -keyalg RSA -keysize 3072 -validity 12000
keytool -list -v -keystore moe-avto.p12 -alias moe-avto
```

В репозитории откройте **Settings → Secrets and variables → Actions**. Добавьте секреты `MOE_AVTO_KEYSTORE_BASE64`, `MOE_AVTO_STORE_PASSWORD`, `MOE_AVTO_KEY_ALIAS` и `MOE_AVTO_KEY_PASSWORD`. Для первого секрета используйте содержимое файла в Base64 в одну строку. Передать значение напрямую с помощью GitHub CLI можно так:

```sh
base64 < moe-avto.p12 | tr -d '\r\n' | gh secret set MOE_AVTO_KEYSTORE_BASE64 --repo ant16300/moe-avto
```

В разделе **Variables** добавьте `MOE_AVTO_CERT_SHA256` со значением SHA-256 сертификата из вывода `keytool`. Запускайте **Actions → Signed Android APK → Run workflow** для проверенной ревизии в `main`. Артефакт содержит подписанный APK и SHA-256 файла. Публичную ссылку создавайте после проверки версии и загрузки APK в RuStore или GitHub Releases.

Для каждого нового выпуска увеличивайте `versionCode` в `app/build.gradle` и используйте тот же ключ. При запуске **Signed Android APK** укажите в `previous_release_tag` тег предыдущего опубликованного выпуска. Автоматическая проверка установит два подписанных APK по очереди и убедится, что автомобиль и запись сохранились после установки поверх предыдущей версии.

Для публикации подготовьте черновик GitHub Release с тегом, соответствующим версии APK, и запустите **Publish verified Android release**, передав номера успешных запусков проверки приложения и подписанной сборки. Затем workflow **Attach RuStore materials** добавит ZIP с материалами для магазина.
