package com.example.happywalk;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.location.Location;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Vibrator;
import android.view.MotionEvent;
import android.widget.Button;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationCallback;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationResult;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import org.osmdroid.config.Configuration;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class MainActivity extends AppCompatActivity {

    private MapView mapView;
    private FusedLocationProviderClient fusedLocationClient;
    private LocationRequest locationRequest;
    private LocationCallback locationCallback;
    private Marker currentLocationMarker;
    private Marker selectedPointMarker;
    private List<RoutePoint> routePoints;
    private GeoPoint startPoint;
    private GeoPoint finishPoint;
    private int currentPointIndex;
    private boolean routeActive;
    private float totalDistance;

    // Настройки по умолчанию
    private int nPoints = 3;
    private int radiusMeters = 500;      // R - радиус разброса промежуточных точек
    private int checkRadius = 30;         // R1 - радиус фиксации маршрутной точки

    private Vibrator vibrator;
    private boolean isFirstLocation = true;
    private boolean isSelectingFinishPoint = false;

    // Для определения долгого нажатия
    private Handler longPressHandler = new Handler();
    private Runnable longPressRunnable;

    // Для отслеживания уже поданного сигнала о близости к точке
    private boolean vibrationTriggeredForCurrentPoint = false;

    private static final int LOCATION_PERMISSION_REQUEST = 100;

    // Ключи для сохранения состояния
    private static final String KEY_ROUTE_ACTIVE = "routeActive";
    private static final String KEY_START_POINT = "startPoint";
    private static final String KEY_FINISH_POINT = "finishPoint";
    private static final String KEY_CURRENT_POINT_INDEX = "currentPointIndex";
    private static final String KEY_TOTAL_DISTANCE = "totalDistance";
    private static final String KEY_ROUTE_POINTS = "routePoints";
    private static final String KEY_N_POINTS = "nPoints";
    private static final String KEY_RADIUS = "radius";
    private static final String KEY_CHECK_RADIUS = "checkRadius";
    private static final String KEY_IS_SELECTING = "isSelecting";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Инициализация OSMDroid
        Configuration.getInstance().setUserAgentValue(getPackageName());

        setContentView(R.layout.activity_main);

        vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        routePoints = new ArrayList<>();

        initMap();
        setupButtons();

        // Инициализация Google Location Services
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this);

        // Восстанавливаем состояние при повороте экрана
        if (savedInstanceState != null) {
            restoreState(savedInstanceState);
        }

        checkPermissions();
    }

    private void initMap() {
        mapView = findViewById(R.id.mapView);
        mapView.setMultiTouchControls(true);
        mapView.setBuiltInZoomControls(true);
        mapView.getController().setZoom(18.0);
        mapView.getController().setCenter(new GeoPoint(55.751244, 37.618423));
        mapView.setTileSource(org.osmdroid.tileprovider.tilesource.TileSourceFactory.MAPNIK);

        // Добавляем обработчик касаний для долгого нажатия
        setupLongPressListener();
    }

    private void setupLongPressListener() {
        mapView.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                final GeoPoint pressedPoint = (GeoPoint) mapView.getProjection().fromPixels(
                        (int) event.getX(), (int) event.getY());

                longPressRunnable = () -> {
                    if (isSelectingFinishPoint) {
                        vibrator.vibrate(100);
                        setFinishPoint(pressedPoint);
                    }
                };
                longPressHandler.postDelayed(longPressRunnable, 800);

            } else if (event.getAction() == MotionEvent.ACTION_UP) {
                if (longPressRunnable != null) {
                    longPressHandler.removeCallbacks(longPressRunnable);
                }
            }
            return false;
        });
    }

    private void setupButtons() {
        findViewById(R.id.btnStart).setOnClickListener(v -> startRoute());
        findViewById(R.id.btnFinish).setOnClickListener(v -> finishRoute());
        findViewById(R.id.btnReset).setOnClickListener(v -> resetRoute());
        findViewById(R.id.btnSettings).setOnClickListener(v -> {
            Intent intent = new Intent(this, SettingsActivity.class);
            startActivityForResult(intent, 1);
        });
        findViewById(R.id.btnCheck).setOnClickListener(v -> checkPoint());
    }

    private void checkPermissions() {
        String[] permissions = {
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.VIBRATE
        };

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions = new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.VIBRATE,
                    Manifest.permission.POST_NOTIFICATIONS
            };
        }

        List<String> neededPermissions = new ArrayList<>();
        for (String permission : permissions) {
            if (ContextCompat.checkSelfPermission(this, permission)
                    != PackageManager.PERMISSION_GRANTED) {
                neededPermissions.add(permission);
            }
        }

        if (!neededPermissions.isEmpty()) {
            ActivityCompat.requestPermissions(this,
                    neededPermissions.toArray(new String[0]),
                    LOCATION_PERMISSION_REQUEST);
        } else {
            startLocationUpdates();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }

            if (allGranted) {
                startLocationUpdates();
            } else {
                Toast.makeText(this, "Необходимо разрешение на геолокацию", Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startLocationUpdates() {
        locationRequest = new LocationRequest.Builder(
                Priority.PRIORITY_HIGH_ACCURACY, 2000)
                .setMinUpdateIntervalMillis(1000)
                .build();

        locationCallback = new LocationCallback() {
            @Override
            public void onLocationResult(LocationResult result) {
                if (result.getLastLocation() != null) {
                    android.location.Location location = result.getLastLocation();
                    runOnUiThread(() -> updateCurrentLocation(new GeoPoint(location.getLatitude(), location.getLongitude())));
                }
            }
        };

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, null);
            Toast.makeText(this, "Поиск GPS... Включите геолокацию", Toast.LENGTH_LONG).show();
        }
    }

    private void updateCurrentLocation(GeoPoint location) {
        if (currentLocationMarker == null) {
            currentLocationMarker = new Marker(mapView);
            currentLocationMarker.setIcon(createMarkerDrawable(Color.BLUE));
            currentLocationMarker.setTitle("Вы здесь");
            currentLocationMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
            currentLocationMarker.setInfoWindow(null);
            mapView.getOverlays().add(currentLocationMarker);
            Toast.makeText(this, "Ваше местоположение определено!", Toast.LENGTH_SHORT).show();
        }

        currentLocationMarker.setPosition(location);

        if (isFirstLocation) {
            mapView.getController().animateTo(location);
            isFirstLocation = false;
        }

        mapView.invalidate();

        // Проверка близости к текущей маршрутной точке
        if (routeActive && currentPointIndex < routePoints.size()) {
            RoutePoint currentTargetPoint = routePoints.get(currentPointIndex);
            float distance = calculateDistance(location, currentTargetPoint.getPosition());

            // Если в радиусе фиксации и точка еще не посещена
            if (distance <= checkRadius && !currentTargetPoint.isVisited()) {
                // Вибрация только один раз при входе в зону
                if (!vibrationTriggeredForCurrentPoint) {
                    vibrator.vibrate(500);
                    vibrationTriggeredForCurrentPoint = true;
                    Toast.makeText(this, "Вы в радиусе " + checkRadius + " м от точки " +
                            currentTargetPoint.getId() + "! Нажмите CHECK", Toast.LENGTH_LONG).show();
                }
            } else if (distance > checkRadius) {
                // Сбрасываем флаг, если вышли из зоны
                vibrationTriggeredForCurrentPoint = false;
            }
        }
    }

    private void startRoute() {
        if (currentLocationMarker == null || currentLocationMarker.getPosition() == null) {
            Toast.makeText(this, "Дождитесь определения геолокации", Toast.LENGTH_SHORT).show();
            return;
        }

        startPoint = currentLocationMarker.getPosition();
        routeActive = true;
        finishPoint = null;
        routePoints.clear();
        currentPointIndex = 0;
        totalDistance = 0f;
        vibrationTriggeredForCurrentPoint = false;

        // Удаляем старый маркер если есть
        if (selectedPointMarker != null) {
            mapView.getOverlays().remove(selectedPointMarker);
        }

        // Создаем временный маркер для конечной точки
        selectedPointMarker = new Marker(mapView);
        selectedPointMarker.setIcon(createMarkerDrawable(Color.RED));
        selectedPointMarker.setTitle("Конечная точка (не установлена)");
        selectedPointMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
        selectedPointMarker.setPosition(startPoint);
        selectedPointMarker.setInfoWindow(null);
        mapView.getOverlays().add(selectedPointMarker);

        // Включаем режим выбора конечной точки
        isSelectingFinishPoint = true;

        Toast.makeText(this, "Сделайте ДОЛГОЕ НАЖАТИЕ (зажмите палец) на карте, чтобы выбрать конечную точку", Toast.LENGTH_LONG).show();
    }

    private void setFinishPoint(GeoPoint point) {
        finishPoint = point;
        selectedPointMarker.setPosition(point);
        selectedPointMarker.setTitle("Конечная точка");
        selectedPointMarker.setIcon(createMarkerDrawable(Color.GREEN));

        Toast.makeText(this, "Конечная точка установлена! Теперь нажмите FINISH", Toast.LENGTH_SHORT).show();
        mapView.invalidate();
    }

    private void finishRoute() {
        if (startPoint == null) {
            Toast.makeText(this, "Сначала нажмите START", Toast.LENGTH_SHORT).show();
            return;
        }

        if (finishPoint == null) {
            Toast.makeText(this, "Сделайте ДОЛГОЕ НАЖАТИЕ на карте, чтобы выбрать конечную точку", Toast.LENGTH_SHORT).show();
            return;
        }

        generateIntermediatePoints();
        drawAllPoints();
        routeActive = true;

        // Скрываем временный маркер выбора конечной точки
        if (selectedPointMarker != null) {
            selectedPointMarker.setVisible(false);
        }

        isSelectingFinishPoint = false;

        Toast.makeText(this, "Маршрут создан! " + routePoints.size() + " точек. Посетите их по порядку!", Toast.LENGTH_LONG).show();
    }

    private void generateIntermediatePoints() {
        routePoints.clear();

        // Добавляем стартовую точку (ID = 1)
        routePoints.add(new RoutePoint(1, startPoint));

        // Генерируем промежуточные точки
        for (int i = 1; i <= nPoints; i++) {
            GeoPoint randomPoint = generateRandomPoint(startPoint, finishPoint);
            routePoints.add(new RoutePoint(i + 1, randomPoint));
        }

        // Добавляем финишную точку (ID = N+2)
        routePoints.add(new RoutePoint(nPoints + 2, finishPoint));
    }

    private GeoPoint generateRandomPoint(GeoPoint start, GeoPoint finish) {
        double centerLat = (start.getLatitude() + finish.getLatitude()) / 2;
        double centerLon = (start.getLongitude() + finish.getLongitude()) / 2;

        double radiusInDegrees = radiusMeters / 111320.0;
        Random random = new Random();
        double angle = random.nextDouble() * 2 * Math.PI;
        double distance = radiusInDegrees * random.nextDouble();
        double dx = distance * Math.cos(angle);
        double dy = distance * Math.sin(angle);

        return new GeoPoint(centerLat + dy, centerLon + dx);
    }

    private void drawAllPoints() {
        // Очищаем старые маркеры маршрута
        for (RoutePoint point : routePoints) {
            if (point.getMarker() != null) {
                mapView.getOverlays().remove(point.getMarker());
            }
        }

        // Рисуем новые маркеры
        for (RoutePoint point : routePoints) {
            Marker marker = new Marker(mapView);
            marker.setPosition(point.getPosition());
            marker.setTitle("Точка " + point.getId());
            marker.setIcon(createNumberedMarkerDrawable(point.getId(), point.isVisited()));
            marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
            marker.setInfoWindow(null);

            mapView.getOverlays().add(marker);
            point.setMarker(marker);
        }
        mapView.invalidate();

        Toast.makeText(this, "Создано " + routePoints.size() + " маршрутных точек", Toast.LENGTH_SHORT).show();
    }

    private Drawable createNumberedMarkerDrawable(int number, boolean isVisited) {
        int size = 80;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);

        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(isVisited ? Color.GREEN : Color.BLUE);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 5, paint);

        paint.setColor(Color.WHITE);
        paint.setTextSize(40);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(String.valueOf(number), size / 2f, size / 2f + 15, paint);

        paint.setColor(Color.BLACK);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 5, paint);

        return new BitmapDrawable(getResources(), bitmap);
    }

    private Drawable createMarkerDrawable(int color) {
        int size = 60;
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(color);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 5, paint);

        paint.setColor(Color.WHITE);
        canvas.drawCircle(size / 2f, size / 2f, 8, paint);

        paint.setColor(Color.BLACK);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(3);
        canvas.drawCircle(size / 2f, size / 2f, size / 2f - 5, paint);

        return new BitmapDrawable(getResources(), bitmap);
    }

    private void checkPoint() {
        if (!routeActive || currentPointIndex >= routePoints.size()) {
            Toast.makeText(this, "Маршрут не активен", Toast.LENGTH_SHORT).show();
            return;
        }

        if (currentLocationMarker == null || currentLocationMarker.getPosition() == null) {
            Toast.makeText(this, "Не удалось определить ваше местоположение", Toast.LENGTH_SHORT).show();
            return;
        }

        GeoPoint currentLocation = currentLocationMarker.getPosition();
        RoutePoint targetPoint = routePoints.get(currentPointIndex);
        float distance = calculateDistance(currentLocation, targetPoint.getPosition());

        // Проверяем, находится ли пользователь в радиусе фиксации
        if (distance <= checkRadius) {
            targetPoint.setVisited(true);
            updateMarkerColor(targetPoint);
            vibrationTriggeredForCurrentPoint = false; // Сбрасываем для следующей точки

            // Подсчитываем расстояние от предыдущей точки
            if (currentPointIndex > 0) {
                RoutePoint prevPoint = routePoints.get(currentPointIndex - 1);
                float segmentDistance = calculateDistance(prevPoint.getPosition(), targetPoint.getPosition());
                totalDistance += segmentDistance;
            }

            currentPointIndex++;

            if (currentPointIndex >= routePoints.size()) {
                completeRoute();
            } else {
                Toast.makeText(this, "✓ Точка " + targetPoint.getId() + " пройдена!\n" +
                        "Следующая: точка " + routePoints.get(currentPointIndex).getId(), Toast.LENGTH_SHORT).show();
            }
        } else {
            Toast.makeText(this, "Вы слишком далеко от точки " + targetPoint.getId() + "!\n" +
                    "Нужно подойти на " + checkRadius + " м. Сейчас: " + (int) distance + " м", Toast.LENGTH_LONG).show();
        }
    }

    private void updateMarkerColor(RoutePoint point) {
        Marker marker = point.getMarker();
        if (marker != null) {
            marker.setIcon(createNumberedMarkerDrawable(point.getId(), true));
            mapView.invalidate();
        }
    }

    private void completeRoute() {
        routeActive = false;

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("🎉 Поздравляем!");
        builder.setMessage("Вы завершили маршрут!\n\n📏 Пройдено метров: " + (int) totalDistance + "\n" +
                "📍 Всего точек: " + routePoints.size());
        builder.setPositiveButton("EXIT", (dialog, which) -> finishAffinity());
        builder.setCancelable(false);
        builder.show();
    }

    private float calculateDistance(GeoPoint point1, GeoPoint point2) {
        float[] results = new float[1];
        android.location.Location.distanceBetween(
                point1.getLatitude(), point1.getLongitude(),
                point2.getLatitude(), point2.getLongitude(),
                results
        );
        return results[0];
    }

    private void resetRoute() {
        routeActive = false;
        startPoint = null;
        finishPoint = null;
        currentPointIndex = 0;
        totalDistance = 0f;
        isSelectingFinishPoint = false;
        vibrationTriggeredForCurrentPoint = false;

        // Удаляем все маркеры
        if (selectedPointMarker != null) {
            mapView.getOverlays().remove(selectedPointMarker);
            selectedPointMarker = null;
        }

        for (RoutePoint point : routePoints) {
            if (point.getMarker() != null) {
                mapView.getOverlays().remove(point.getMarker());
            }
        }
        routePoints.clear();

        Toast.makeText(this, "Маршрут сброшен", Toast.LENGTH_SHORT).show();
        mapView.invalidate();
    }

    // Сохранение состояния при повороте экрана
    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);

        outState.putBoolean(KEY_ROUTE_ACTIVE, routeActive);
        outState.putInt(KEY_CURRENT_POINT_INDEX, currentPointIndex);
        outState.putFloat(KEY_TOTAL_DISTANCE, totalDistance);
        outState.putInt(KEY_N_POINTS, nPoints);
        outState.putInt(KEY_RADIUS, radiusMeters);
        outState.putInt(KEY_CHECK_RADIUS, checkRadius);
        outState.putBoolean(KEY_IS_SELECTING, isSelectingFinishPoint);

        if (startPoint != null) {
            outState.putDouble(KEY_START_POINT + "_lat", startPoint.getLatitude());
            outState.putDouble(KEY_START_POINT + "_lon", startPoint.getLongitude());
        }

        if (finishPoint != null) {
            outState.putDouble(KEY_FINISH_POINT + "_lat", finishPoint.getLatitude());
            outState.putDouble(KEY_FINISH_POINT + "_lon", finishPoint.getLongitude());
        }

        // Сохраняем маршрутные точки
        outState.putInt(KEY_ROUTE_POINTS + "_size", routePoints.size());
        for (int i = 0; i < routePoints.size(); i++) {
            RoutePoint point = routePoints.get(i);
            outState.putDouble(KEY_ROUTE_POINTS + "_" + i + "_lat", point.getPosition().getLatitude());
            outState.putDouble(KEY_ROUTE_POINTS + "_" + i + "_lon", point.getPosition().getLongitude());
            outState.putInt(KEY_ROUTE_POINTS + "_" + i + "_id", point.getId());
            outState.putBoolean(KEY_ROUTE_POINTS + "_" + i + "_visited", point.isVisited());
        }
    }

    // Восстановление состояния
    private void restoreState(Bundle savedInstanceState) {
        routeActive = savedInstanceState.getBoolean(KEY_ROUTE_ACTIVE, false);
        currentPointIndex = savedInstanceState.getInt(KEY_CURRENT_POINT_INDEX, 0);
        totalDistance = savedInstanceState.getFloat(KEY_TOTAL_DISTANCE, 0f);
        nPoints = savedInstanceState.getInt(KEY_N_POINTS, 3);
        radiusMeters = savedInstanceState.getInt(KEY_RADIUS, 500);
        checkRadius = savedInstanceState.getInt(KEY_CHECK_RADIUS, 30);
        isSelectingFinishPoint = savedInstanceState.getBoolean(KEY_IS_SELECTING, false);

        // Восстанавливаем startPoint
        if (savedInstanceState.containsKey(KEY_START_POINT + "_lat")) {
            double lat = savedInstanceState.getDouble(KEY_START_POINT + "_lat");
            double lon = savedInstanceState.getDouble(KEY_START_POINT + "_lon");
            startPoint = new GeoPoint(lat, lon);
        }

        // Восстанавливаем finishPoint
        if (savedInstanceState.containsKey(KEY_FINISH_POINT + "_lat")) {
            double lat = savedInstanceState.getDouble(KEY_FINISH_POINT + "_lat");
            double lon = savedInstanceState.getDouble(KEY_FINISH_POINT + "_lon");
            finishPoint = new GeoPoint(lat, lon);
        }

        // Восстанавливаем маршрутные точки
        int pointsSize = savedInstanceState.getInt(KEY_ROUTE_POINTS + "_size", 0);
        for (int i = 0; i < pointsSize; i++) {
            double lat = savedInstanceState.getDouble(KEY_ROUTE_POINTS + "_" + i + "_lat");
            double lon = savedInstanceState.getDouble(KEY_ROUTE_POINTS + "_" + i + "_lon");
            int id = savedInstanceState.getInt(KEY_ROUTE_POINTS + "_" + i + "_id");
            boolean visited = savedInstanceState.getBoolean(KEY_ROUTE_POINTS + "_" + i + "_visited");

            RoutePoint point = new RoutePoint(id, new GeoPoint(lat, lon));
            point.setVisited(visited);
            routePoints.add(point);
        }

        // Если есть маршрут, восстанавливаем его отображение
        if (routeActive && !routePoints.isEmpty()) {
            mapView.post(() -> {
                drawAllPoints();

                if (isSelectingFinishPoint && finishPoint == null && selectedPointMarker != null) {
                    selectedPointMarker.setVisible(true);
                } else if (selectedPointMarker != null) {
                    selectedPointMarker.setVisible(false);
                }
            });
        } else if (isSelectingFinishPoint && startPoint != null) {
            mapView.post(() -> {
                if (selectedPointMarker == null) {
                    selectedPointMarker = new Marker(mapView);
                    selectedPointMarker.setIcon(createMarkerDrawable(Color.RED));
                    selectedPointMarker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER);
                    selectedPointMarker.setInfoWindow(null);
                    mapView.getOverlays().add(selectedPointMarker);
                }
                selectedPointMarker.setPosition(startPoint);
                selectedPointMarker.setTitle("Конечная точка (не установлена)");
                selectedPointMarker.setVisible(true);

                if (finishPoint != null) {
                    selectedPointMarker.setPosition(finishPoint);
                    selectedPointMarker.setIcon(createMarkerDrawable(Color.GREEN));
                    selectedPointMarker.setTitle("Конечная точка");
                }
            });
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 1 && resultCode == RESULT_OK && data != null) {
            nPoints = data.getIntExtra("N_POINTS", 3);
            radiusMeters = data.getIntExtra("RADIUS", 500);
            checkRadius = data.getIntExtra("CHECK_RADIUS", 30);
            Toast.makeText(this, "Настройки обновлены:\nN=" + nPoints + ", R=" + radiusMeters + " м, R1=" + checkRadius + " м",
                    Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        mapView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        mapView.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (longPressRunnable != null) {
            longPressHandler.removeCallbacks(longPressRunnable);
        }
        if (fusedLocationClient != null && locationCallback != null) {
            fusedLocationClient.removeLocationUpdates(locationCallback);
        }
    }
}