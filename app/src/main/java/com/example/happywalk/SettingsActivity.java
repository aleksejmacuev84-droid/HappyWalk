package com.example.happywalk;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class SettingsActivity extends AppCompatActivity {

    private EditText etNPoints;
    private EditText etRadius;
    private EditText etCheckRadius;
    private Button btnSave;
    private Button btnBack;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        etNPoints = findViewById(R.id.etNPoints);
        etRadius = findViewById(R.id.etRadius);
        etCheckRadius = findViewById(R.id.etCheckRadius);
        btnSave = findViewById(R.id.btnSave);
        btnBack = findViewById(R.id.btnBack);

        btnSave.setOnClickListener(v -> {
            String nStr = etNPoints.getText().toString();
            String rStr = etRadius.getText().toString();
            String r1Str = etCheckRadius.getText().toString();

            if (nStr.isEmpty() || rStr.isEmpty() || r1Str.isEmpty()) {
                Toast.makeText(this, "Заполните все поля", Toast.LENGTH_SHORT).show();
                return;
            }

            try {
                int n = Integer.parseInt(nStr);
                int r = Integer.parseInt(rStr);
                int r1 = Integer.parseInt(r1Str);

                if (n < 1 || n > 20) {
                    Toast.makeText(this, "N должно быть от 1 до 20", Toast.LENGTH_SHORT).show();
                } else if (r < 100 || r > 5000) {
                    Toast.makeText(this, "R должно быть от 100 до 5000 метров", Toast.LENGTH_SHORT).show();
                } else if (r1 < 5 || r1 > 100) {
                    Toast.makeText(this, "Радиус фиксации должен быть от 5 до 100 метров", Toast.LENGTH_SHORT).show();
                } else {
                    Intent resultIntent = new Intent();
                    resultIntent.putExtra("N_POINTS", n);
                    resultIntent.putExtra("RADIUS", r);
                    resultIntent.putExtra("CHECK_RADIUS", r1);
                    setResult(RESULT_OK, resultIntent);
                    finish();
                }
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Введите корректные числа", Toast.LENGTH_SHORT).show();
            }
        });

        btnBack.setOnClickListener(v -> finish());
    }
}