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

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class BackupController {
    private static final int CREATE = 301;
    private static final int OPEN = 302;
    private static final String MIME = "application/octet-stream";
    private final MainActivity activity;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    BackupController(MainActivity activity) {
        this.activity = activity;
    }

    void choose() {
        new AlertDialog.Builder(activity).setTitle("Резервная копия")
                .setItems(new String[]{"Сохранить копию", "Восстановить из файла"},
                        (dialog, position) -> launch(position == 0))
                .show();
    }

    private void launch(boolean export) {
        Intent picker = new Intent(export ? Intent.ACTION_CREATE_DOCUMENT : Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(export ? MIME : "*/*");
        if (export) {
            picker.putExtra(Intent.EXTRA_TITLE, "moe-avto.moeavto");
        }
        try {
            activity.startActivityForResult(picker, export ? CREATE : OPEN);
        } catch (android.content.ActivityNotFoundException error) {
            toast("Системный выбор файла недоступен");
        }
    }

    void onResult(int request, int result, Intent data) {
        if ((request == CREATE || request == OPEN) && result == Activity.RESULT_OK
                && data != null && data.getData() != null) {
            askPassword(data.getData(), request == CREATE);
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

    private void askPassword(Uri uri, boolean export) {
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
                    transfer(uri, export, value);
                }));
        dialog.show();
    }

    private void transfer(Uri uri, boolean export, char[] password) {
        String payload;
        try {
            payload = export ? BackupSnapshot.encode(new GarageStore.Snapshot(
                    activity.cars, activity.events, activity.selected, activity.theme, activity.notebook)) : null;
        } catch (org.json.JSONException error) {
            Arrays.fill(password, '\0');
            toast("Не удалось подготовить копию");
            return;
        }
        worker.execute(() -> {
            try {
                if (export) {
                    try (OutputStream output = activity.getContentResolver().openOutputStream(uri, "wt")) {
                        if (output == null) {
                            throw new IOException("No output stream");
                        }
                        EncryptedBackup.write(output, payload, password);
                    }
                    onScreen(() -> toast("Резервная копия сохранена"));
                } else {
                    GarageStore.Snapshot snapshot;
                    try (InputStream input = activity.getContentResolver().openInputStream(uri)) {
                        if (input == null) {
                            throw new IOException("No input stream");
                        }
                        snapshot = BackupSnapshot.decode(EncryptedBackup.read(input, password));
                    }
                    onScreen(() -> confirm(snapshot));
                }
            } catch (IOException | java.security.GeneralSecurityException | org.json.JSONException
                    | SecurityException error) {
                onScreen(() -> toast(export ? "Не удалось записать копию"
                        : "Проверьте пароль и целостность файла"));
            } finally {
                Arrays.fill(password, '\0');
            }
        });
    }

    private void confirm(GarageStore.Snapshot snapshot) {
        new AlertDialog.Builder(activity).setTitle("Заменить текущие данные?")
                .setMessage("Автомобилей в копии: " + snapshot.cars.length()
                        + "\nЗаписей в копии: " + snapshot.events.length()
                        + "\nДополнительных записей: " + snapshot.notebook.length()
                        + "\nТекущий гараж и история будут заменены.")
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
