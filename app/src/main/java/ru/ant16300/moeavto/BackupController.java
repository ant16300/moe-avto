package ru.ant16300.moeavto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class BackupController {
    private static final String MIME = "application/octet-stream";
    private static final String PREFS = "backup_status";
    private static final String LAST_SAVED = "last_saved";
    private static final java.time.format.DateTimeFormatter FILE_DATE =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss", java.util.Locale.ROOT);
    private static final java.time.format.DateTimeFormatter DISPLAY_DATE =
            java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", java.util.Locale.ROOT);

    static String backupName(java.time.LocalDateTime time) {
        return "Моё авто — " + FILE_DATE.format(time) + ".moeavto";
    }

    static Intent shareIntent(Uri uri) {
        if (!"content".equals(uri.getScheme())) throw new IllegalArgumentException("Expected document URI");
        Intent intent = new Intent(Intent.ACTION_SEND).setType(MIME)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(android.content.ClipData.newRawUri("Резервная копия", uri));
        return intent;
    }

    private String lastSaved() {
        long saved = activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE).getLong(LAST_SAVED, 0);
        return saved == 0 ? "Копия ещё не сохранена"
                : "Последнее сохранение: " + DISPLAY_DATE.format(java.time.Instant.ofEpochMilli(saved)
                        .atZone(java.time.ZoneId.systemDefault()));
    }

    private enum Operation {
        SAVE(301, "Сохранить копию без пароля"),
        SAVE_PROTECTED(304, "Сохранить с паролем"),
        RESTORE(302, "Восстановить из файла"),
        VERIFY(303, "Проверить копию");

        boolean exporting() { return this == SAVE || this == SAVE_PROTECTED; }

        final int request;
        final String label;

        Operation(int request, String label) {
            this.request = request;
            this.label = label;
        }
    }
    private final MainActivity activity;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    BackupController(MainActivity activity) {
        this.activity = activity;
    }

    void choose() {
        Operation[] operations = Operation.values();
        String[] labels = Arrays.stream(operations).map(operation -> operation.label).toArray(String[]::new);
        new AlertDialog.Builder(activity).setTitle("Резервная копия\n" + lastSaved()
                + "\nКопия без пароля не зашифрована")
                .setItems(labels, (dialog, position) -> launch(operations[position]))
                .show();
    }

    private void launch(Operation operation) {
        boolean export = operation.exporting();
        Intent picker = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(export ? MIME : "*/*");
        if (export) {
            picker.putExtra(Intent.EXTRA_TITLE, backupName(java.time.LocalDateTime.now()));
            // The system picker may choose a different initial location.
            picker.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    android.provider.DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents", "primary:Download"));
        }
        try {
            activity.startActivityForResult(picker, operation.request);
        } catch (android.content.ActivityNotFoundException error) {
            toast("Системный выбор файла недоступен");
        }
    }

    void onResult(int request, int result, Intent data) {
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return;
        for (Operation operation : Operation.values()) {
            if (operation.request == request) {
                Uri uri = data.getData();
                if (operation == Operation.SAVE) {
                    transfer(uri, operation, null);
                } else if (operation == Operation.SAVE_PROTECTED) {
                    askPassword(uri, operation);
                } else {
                    inspectFormat(uri, operation);
                }
                return;
            }
        }
    }

    private void inspectFormat(Uri uri, Operation operation) {
        worker.execute(() -> {
            try (InputStream input = activity.getContentResolver().openInputStream(uri)) {
                if (input == null) throw new IOException("No input stream");
                boolean protectedCopy = BackupArchive.requiresPassword(input);
                onScreen(() -> {
                    if (protectedCopy) askPassword(uri, operation);
                    else transfer(uri, operation, null);
                });
            } catch (IOException | RuntimeException error) {
                onScreen(() -> toast("Не удалось открыть резервную копию. Проверьте файл."));
            }
        });
    }

    private EditText passwordField(LinearLayout fields, String hint) {
        EditText password = new EditText(activity);
        password.setHint(hint);
        password.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setSaveEnabled(false);
        password.setImportantForAutofill(EditText.IMPORTANT_FOR_AUTOFILL_NO);
        fields.addView(password);
        return password;
    }

    private void askPassword(Uri uri, Operation operation) {
        boolean export = operation.exporting();
        LinearLayout fields = activity.fields();
        EditText password = passwordField(fields, export ? "Пароль, от 10 символов" : "Пароль копии");
        EditText confirmation = export ? passwordField(fields, "Повторите пароль") : null;
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(export ? "Защитить резервную копию" : "Открыть резервную копию")
                .setView(fields).setNegativeButton("Отмена", null)
                .setPositiveButton(export ? "Сохранить" : "Проверить", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(DialogInterface.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    if (password.length() == 0 || (export && password.length() < 10)) {
                        password.setError(export ? "Введите минимум 10 символов" : "Введите пароль");
                        return;
                    }
                    if (export && !android.text.TextUtils.equals(password.getText(), confirmation.getText())) {
                        confirmation.setError("Пароли различаются");
                        return;
                    }
                    char[] value = new char[password.length()];
                    password.getText().getChars(0, value.length, value, 0);
                    password.getText().clear();
                    if (confirmation != null) {
                        confirmation.getText().clear();
                    }
                    dialog.dismiss();
                    transfer(uri, operation, value);
                }));
        dialog.show();
    }

    private void transfer(Uri uri, Operation operation, char[] password) {
        worker.execute(() -> {
            try {
                if (operation.exporting()) {
                    exportArchive(uri, password);
                    activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE).edit()
                            .putLong(LAST_SAVED, System.currentTimeMillis()).apply();
                    onScreen(() -> showSaved(uri, operation == Operation.SAVE_PROTECTED));
                } else {
                    GarageStore.Snapshot snapshot;
                    try (InputStream input = activity.getContentResolver().openInputStream(uri)) {
                        if (input == null) throw new IOException("No input stream");
                        snapshot = BackupArchive.read(input, password);
                    }
                    if (operation == Operation.VERIFY) {
                        onScreen(() -> new AlertDialog.Builder(activity).setTitle("Копия проверена")
                                .setMessage(summary(snapshot)).setPositiveButton("Закрыть", null).show());
                    } else {
                        onScreen(() -> confirm(snapshot));
                    }
                }
            } catch (BackupArchive.ArchiveTooLargeException error) {
                onScreen(() -> toast("На этом устройстве копия такого размера не помещается в лимит восстановления"));
            } catch (IOException | java.security.GeneralSecurityException | org.json.JSONException
                    | RuntimeException error) {
                onScreen(() -> toast(operation.exporting()
                        ? "Не удалось записать или проверить копию"
                        : password == null ? "Файл повреждён или не поддерживается"
                        : "Проверьте пароль и целостность файла"));
            } finally {
                if (password != null) Arrays.fill(password, '\0');
            }
        });
    }

    private void exportArchive(Uri uri, char[] password)
            throws IOException, java.security.GeneralSecurityException, org.json.JSONException {
        GarageStore.Snapshot source;
        try (GarageStore store = new GarageStore(activity.getApplicationContext())) {
            source = store.load();
        }
        // Finish the archive in the app-private cache before writing the selected document.
        // Plain copies are not encrypted; remove the private temporary file on every exit.
        File staged = File.createTempFile("garage-backup-", ".moeavto", activity.getCacheDir());
        try {
            try (OutputStream output = new FileOutputStream(staged)) {
                BackupArchive.write(output, source, password);
            }
            try (InputStream input = new FileInputStream(staged);
                    OutputStream output = activity.getContentResolver().openOutputStream(uri, "wt")) {
                if (output == null) throw new IOException("No output stream");
                byte[] buffer = new byte[32 * 1024];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            // Only report successful saving when the selected document is readable
            // and contains the exact bytes that were exported.
            byte[] written;
            try (InputStream input = new FileInputStream(staged)) {
                written = checkedDigest(input, staged.length());
            }
            try (InputStream input = activity.getContentResolver().openInputStream(uri)) {
                if (input == null || !java.security.MessageDigest.isEqual(
                        written, checkedDigest(input, staged.length()))) {
                    throw new IOException("Saved document differs from staged backup");
                }
            }
        } finally {
            if (!staged.delete()) android.util.Log.w("MoeAvto", "Could not remove temporary backup");
        }
    }

    private static byte[] checkedDigest(InputStream input, long expectedLength)
            throws IOException, java.security.GeneralSecurityException {
        java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
        byte[] buffer = new byte[32 * 1024];
        int count;
        long total = 0;
        while ((count = input.read(buffer)) != -1) {
            total += count;
            if (total > expectedLength) throw new IOException("Unexpected backup size");
            digest.update(buffer, 0, count);
        }
        if (total != expectedLength) throw new IOException("Incomplete backup");
        return digest.digest();
    }

    private void showSaved(Uri uri, boolean protectedCopy) {
        new AlertDialog.Builder(activity).setTitle("Копия сохранена и проверена")
                .setMessage("Сохраните копию вне смартфона — на компьютере, в облаке или отправьте себе в мессенджере. "
                        + (protectedCopy ? "Для восстановления понадобится пароль."
                        : "Копия без пароля не зашифрована: храните файл в надёжном месте."))
                .setNegativeButton("Закрыть", null)
                .setPositiveButton("Поделиться копией", (dialog, which) -> {
                    try {
                        activity.startActivity(Intent.createChooser(shareIntent(uri), "Поделиться копией"));
                    } catch (RuntimeException error) {
                        toast("Не удалось открыть отправку. Копия сохранена: поделитесь файлом через проводник.");
                    }
                }).show();
    }

    private static String summary(GarageStore.Snapshot snapshot) {
        int additional = 0;
        java.util.Set<String> pdfs = new java.util.HashSet<>();
        for (int i = 0; i < snapshot.notebook.length(); i++) {
            org.json.JSONObject entry = snapshot.notebook.optJSONObject(i);
            if (PdfAttachments.isChunk(entry)) pdfs.add(entry.optString("attachmentId"));
            else additional++;
        }
        return "Автомобилей в копии: " + snapshot.cars.length()
                + "\nЗаписей журнала: " + snapshot.events.length()
                + "\nДополнительных записей: " + additional
                + "\nPDF-вложений: " + pdfs.size();
    }

    private void confirm(GarageStore.Snapshot snapshot) {
        new AlertDialog.Builder(activity).setTitle("Заменить текущие данные?")
                .setMessage(summary(snapshot) + "\nТекущий гараж и история будут заменены.")
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Восстановить", (dialog, which) -> {
                    try {
                        activity.restore(snapshot);
                        toast("Данные восстановлены");
                    } catch (RuntimeException error) {
                        toast("Не удалось восстановить данные");
                    }
                }).show();
    }

    private void onScreen(Runnable action) {
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                action.run();
            }
        });
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }

    void close() {
        worker.shutdown();
    }
}
