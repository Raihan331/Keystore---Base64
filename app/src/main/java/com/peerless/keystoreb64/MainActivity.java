package com.peerless.keystoreb64;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends AppCompatActivity {

    private EditText etBase64;
    private TextView tvFileInfo;
    private String currentBase64 = "";
    private String selectedFileName = "keystore";

    private final ActivityResultLauncher<Intent> filePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri uri = result.getData().getData();
                    if (uri != null) {
                        convertKeystoreToBase64(uri);
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        etBase64 = findViewById(R.id.etBase64);
        tvFileInfo = findViewById(R.id.tvFileInfo);

        Button btnPickKeystore = findViewById(R.id.btnPickKeystore);
        Button btnRestoreKeystore = findViewById(R.id.btnRestoreKeystore);
        Button btnCopy = findViewById(R.id.btnCopy);
        Button btnSaveTxt = findViewById(R.id.btnSaveTxt);
        Button btnClear = findViewById(R.id.btnClear);

        btnPickKeystore.setOnClickListener(v -> openFilePicker());
        btnRestoreKeystore.setOnClickListener(v -> restoreBase64ToKeystore());
        btnCopy.setOnClickListener(v -> copyBase64());
        btnSaveTxt.setOnClickListener(v -> saveBase64AsTxt());
        btnClear.setOnClickListener(v -> {
            currentBase64 = "";
            etBase64.setText("");
            tvFileInfo.setText("Cleared");
        });
    }

    private void openFilePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        filePickerLauncher.launch(intent);
    }

    private void convertKeystoreToBase64(Uri uri) {
        try {
            selectedFileName = getFileName(uri);
            InputStream inputStream = getContentResolver().openInputStream(uri);
            if (inputStream == null) return;

            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] data = new byte[8192];
            int nRead;
            while ((nRead = inputStream.read(data, 0, data.length)) != -1) {
                buffer.write(data, 0, nRead);
            }
            inputStream.close();

            byte[] fileBytes = buffer.toByteArray();
            currentBase64 = Base64.encodeToString(fileBytes, Base64.NO_WRAP);

            tvFileInfo.setText("File: " + selectedFileName + " | Size: " + fileBytes.length + " bytes | Base64 len: " + currentBase64.length());

            if (currentBase64.length() > 15000) {
                etBase64.setText(currentBase64.substring(0, 15000) + "\n\n... [Truncated in preview to prevent UI lag. Full string is stored in memory for Copy & Save .txt]");
            } else {
                etBase64.setText(currentBase64);
            }
            Toast.makeText(this, "Converted successfully!", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void copyBase64() {
        String textToCopy = !currentBase64.isEmpty() ? currentBase64 : etBase64.getText().toString().trim();
        if (textToCopy.isEmpty()) {
            Toast.makeText(this, "Nothing to copy", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("Keystore Base64", textToCopy);
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Copied full Base64 (" + textToCopy.length() + " chars)", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Too large for clipboard! Use 'Save .txt'", Toast.LENGTH_LONG).show();
        }
    }

    private void saveBase64AsTxt() {
        String textToSave = !currentBase64.isEmpty() ? currentBase64 : etBase64.getText().toString().trim();
        if (textToSave.isEmpty()) {
            Toast.makeText(this, "Nothing to save", Toast.LENGTH_SHORT).show();
            return;
        }
        String outName = selectedFileName + "_base64.txt";
        saveBytesToDocuments(outName, "text/plain", textToSave.getBytes(StandardCharsets.UTF_8));
    }

    private void restoreBase64ToKeystore() {
        String input = !currentBase64.isEmpty() && etBase64.getText().toString().contains("[Truncated")
                ? currentBase64
                : etBase64.getText().toString().replaceAll("\\s+", "");

        if (input.isEmpty()) {
            Toast.makeText(this, "Paste Base64 string first", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            byte[] decoded = Base64.decode(input, Base64.DEFAULT);
            String outName = "restored_" + System.currentTimeMillis() + ".keystore";
            saveBytesToDocuments(outName, "application/octet-stream", decoded);
        } catch (Exception e) {
            Toast.makeText(this, "Invalid Base64: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void saveBytesToDocuments(String fileName, String mimeType, byte[] data) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/KeystoreBase64");

                Uri uri = getContentResolver().insert(MediaStore.Files.getContentUri("external"), values);
                if (uri != null) {
                    OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os != null) {
                        os.write(data);
                        os.close();
                        Toast.makeText(this, "Saved: Documents/KeystoreBase64/" + fileName, Toast.LENGTH_LONG).show();
                    }
                }
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "KeystoreBase64");
                if (!dir.exists()) dir.mkdirs();
                File file = new File(dir, fileName);
                FileOutputStream fos = new FileOutputStream(file);
                fos.write(data);
                fos.close();
                Toast.makeText(this, "Saved: " + file.getAbsolutePath(), Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Save failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String getFileName(Uri uri) {
        String result = "keystore";
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0) result = cursor.getString(idx);
                }
            }
        }
        return result;
    }
}
