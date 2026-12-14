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
        SAVE(301, "Сохранить копию"),
        RESTORE(302, "Восстановить из файла"),
        VERIFY(303, "Проверить копию");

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
        new AlertDialog.Builder(activity).setTitle("Резервная копия\n" + lastSaved())
                .setItems(labels, (dialog, position) -> launch(operations[position]))
                .show();
    }

    private void launch(Operation operation) {
        boolean export = operation == Operation.SAVE;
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
                askPassword(data.getData(), operation);
                return;
            }
        }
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
        boolean export = operation == Operation.SAVE;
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
                if (operation == Operation.SAVE) {
                    exportArchive(uri, password);
                    activity.getSharedPreferences(PREFS, Activity.MODE_PRIVATE).edit()
                            .putLong(LAST_SAVED, System.currentTimeMillis()).apply();
                    onScreen(() -> showSaved(uri));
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
                onScreen(() -> toast(operation == Operation.SAVE ? "Не удалось записать копию"
                        : "Проверьте пароль и целостность файла"));
            } finally {
                Arrays.fill(password, '\0');
            }
        });
    }

    private void exportArchive(Uri uri, char[] password)
            throws IOException, java.security.GeneralSecurityException, org.json.JSONException {
        GarageStore.Snapshot source;
        try (GarageStore store = new GarageStore(activity.getApplicationContext())) {
            source = store.load();
        }
        // Finish the encrypted archive before writing anything to the selected document.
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
        } finally {
            if (!staged.delete()) android.util.Log.w("MoeAvto", "Could not remove temporary encrypted backup");
        }
    }

    private void showSaved(Uri uri) {
        new AlertDialog.Builder(activity).setTitle("Резервная копия сохранена")
                .setMessage("Чтобы не потерять данные при поломке или потере телефона, сохраните копию вне смартфона — например, на компьютере, в облаке или отправьте себе в мессенджере. Для восстановления понадобится пароль.")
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
        return "Автомобилей в копии: " + snapshot.cars.length()
                + "\nЗаписей в копии: " + snapshot.events.length()
                + "\nДополнительных записей: " + snapshot.notebook.length();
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
