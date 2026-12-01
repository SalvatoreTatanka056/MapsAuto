package it.mapsauto.prototype;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import org.maplibre.android.MapLibre;
import org.maplibre.android.camera.CameraPosition;
import org.maplibre.android.geometry.LatLng;
import org.maplibre.android.maps.MapLibreMap;
import org.maplibre.android.maps.MapView;
import org.maplibre.android.maps.Style;
import org.maplibre.android.style.layers.CircleLayer;
import org.maplibre.android.style.layers.LineLayer;
import org.maplibre.android.style.layers.Property;
import org.maplibre.android.style.layers.PropertyFactory;
import org.maplibre.android.style.layers.SymbolLayer;
import org.maplibre.android.style.sources.GeoJsonSource;
import org.maplibre.geojson.Feature;
import org.maplibre.geojson.FeatureCollection;
import org.maplibre.geojson.LineString;
import org.maplibre.geojson.Point;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends android.app.Activity implements LocationListener {
    private static final int LOCATION_PERMISSION_REQUEST = 7;
    private static final double SIMULATION_SPEED_METERS_PER_SECOND = 35.0;
    private static final long SIMULATION_FRAME_INTERVAL_MS = 50;
    private static final long MAX_REAL_FIX_AGE_NANOS = 30_000_000_000L;
    private static final String MAP_STYLE_URI = "https://tiles.openfreemap.org/styles/liberty";
    private static final String VEHICLE_SOURCE_ID = "mapsauto-navigation-source";
    private static final String DESTINATION_SOURCE_ID = "mapsauto-destination-source";
    private static final String ROUTE_SOURCE_ID = "mapsauto-route-source";
    private static final String VEHICLE_LAYER_ID = "mapsauto-navigation-layer";
    private static final String DESTINATION_LAYER_ID = "mapsauto-destination-layer";
    private static final String ROUTE_LAYER_ID = "mapsauto-route-layer";
    private static final String VEHICLE_IMAGE_ID = "mapsauto-navigation-triangle";
    private final ExecutorService routeExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService suggestionExecutor = Executors.newSingleThreadExecutor();
    private final Handler autocompleteHandler = new Handler(Looper.getMainLooper());
    private final Handler simulationHandler = new Handler(Looper.getMainLooper());
    private final Runnable simulationTick = this::advanceSimulation;
    private MapView mapView;
    private MapLibreMap mapLibreMap;
    private GeoJsonSource vehicleSource;
    private GeoJsonSource destinationSource;
    private GeoJsonSource routeSource;
    private TextView statusView;
    private TextView turnAlertView;
    private Button routeButton;
    private Button addressRouteButton;
    private Button simulationButton;
    private Button realNavigationButton;
    private Button finishSimulationButton;
    private Button locationButton;
    private LinearLayout planningPanel;
    private View planningContainer;
    private View simulationControlsPanel;
    private EditText originInput;
    private EditText destinationInput;
    private LinearLayout originSuggestions;
    private LinearLayout destinationSuggestions;
    private AddressAutocomplete originAutocomplete;
    private AddressAutocomplete destinationAutocomplete;
    private LocationManager locationManager;
    private LatLng gpsPosition;
    private LatLng currentPosition;
    private LatLng destination;
    private List<LatLng> routePoints = Collections.emptyList();
    private List<RouteManeuver> routeManeuvers = Collections.emptyList();
    private TurnAlertTracker turnAlertTracker = new TurnAlertTracker(routeManeuvers);
    private double routeLengthMeters;
    private double simulationDistanceMeters;
    private double realRouteProgressMeters;
    private long lastSimulationFrameTime;
    private float vehicleHeadingDegrees;
    private boolean hasVehicleHeading;
    private boolean locationUpdatesStarted;
    private boolean manualRouteActive;
    private boolean simulationRunning;
    private boolean simulationOverrideActive;
    private boolean realNavigationRequested;
    private boolean realNavigationActive;
    private boolean realNavigationWaitingForFix;
    private boolean realRouteRequestInProgress;
    private boolean routeRequestInProgress;
    private boolean originUpdatePending;
    private CameraPosition cameraBeforeConfigurationChange;
    private long routeRequestGeneration;
    private long originAddressRequestGeneration;
    private long pendingOriginFieldGeneration;
    private long lastGpsFixElapsedRealtimeNanos;
    private String pendingOriginText = "";
    private ToneGenerator turnAlertTone;
    private Runnable pendingTurnBeeps;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        MapLibre.getInstance(this);
        turnAlertTone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80);
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        setContentView(createContentView());
        mapView.onCreate(savedInstanceState);
        mapView.getMapAsync(this::onMapReady);
        showStatus("Tieni premuto sulla mappa per scegliere una destinazione.");
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        String origin = originInput == null ? "" : originInput.getText().toString();
        String target = destinationInput == null ? "" : destinationInput.getText().toString();
        if (originAutocomplete != null) {
            originAutocomplete.dispose();
        }
        if (destinationAutocomplete != null) {
            destinationAutocomplete.dispose();
        }
        if (mapView != null) {
            if (mapLibreMap != null) {
                cameraBeforeConfigurationChange = mapLibreMap.getCameraPosition();
            }
            mapView.onPause();
            mapView.onStop();
            mapView.onDestroy();
        }
        mapLibreMap = null;
        setContentView(createContentView());
        originInput.setText(origin);
        destinationInput.setText(target);
        mapView.onCreate(null);
        mapView.onStart();
        mapView.onResume();
        mapView.getMapAsync(this::onMapReady);
        updateNavigationPresentation();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (mapView != null) {
            mapView.onStart();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mapView != null) {
            mapView.onResume();
        }
        if (hasLocationPermission()) {
            startLocationUpdates();
            if (realNavigationActive) {
                realNavigationWaitingForFix = !hasRecentGpsFix();
                showStatus(realNavigationWaitingForFix
                        ? "Navigazione reale in attesa di un fix GPS/rete recente."
                        : "Navigazione reale attiva: tracking GPS in primo piano. "
                                + "Non è previsto il tracking in background.");
            }
        } else if (realNavigationRequested) {
            stopRealNavigation(false);
            showStatus("Navigazione reale interrotta: permesso posizione non disponibile.");
        }
        updateNavigationPresentation();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (mapView != null) {
            mapView.onSaveInstanceState(outState);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onLowMemory() {
        super.onLowMemory();
        if (mapView != null) {
            mapView.onLowMemory();
        }
    }

    @Override
    protected void onPause() {
        cancelPendingTurnBeeps();
        if (simulationRunning) {
            pauseSimulation(true);
        }
        stopLocationUpdates();
        if (realNavigationActive) {
            showStatus("Tracking reale sospeso in background; riprenderà quando riapri l'app.");
        }
        if (mapView != null) {
            mapView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onStop() {
        if (mapView != null) {
            mapView.onStop();
        }
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        simulationHandler.removeCallbacks(simulationTick);
        cancelPendingTurnBeeps();
        if (originAutocomplete != null) {
            originAutocomplete.dispose();
        }
        if (destinationAutocomplete != null) {
            destinationAutocomplete.dispose();
        }
        suggestionExecutor.shutdownNow();
        routeExecutor.shutdownNow();
        if (mapView != null) {
            mapView.onDestroy();
        }
        if (turnAlertTone != null) {
            turnAlertTone.release();
            turnAlertTone = null;
        }
        super.onDestroy();
    }

    private View createContentView() {
        LinearLayout root = new LinearLayout(this);
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        root.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFFF1F3F4);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            androidx.core.graphics.Insets insets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(insets.left, insets.top, insets.right, insets.bottom);
            return windowInsets;
        });

        planningPanel = new LinearLayout(this);
        planningPanel.setOrientation(LinearLayout.VERTICAL);
        if (landscape) {
            ScrollView planningScroll = new ScrollView(this);
            planningScroll.setFillViewport(true);
            planningScroll.addView(planningPanel, new ScrollView.LayoutParams(
                    ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
            root.addView(planningScroll, new LinearLayout.LayoutParams(
                    dp(320), LinearLayout.LayoutParams.MATCH_PARENT));
            planningContainer = planningScroll;
        } else {
            root.addView(planningPanel, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT));
            planningContainer = planningPanel;
        }

        TextView title = new TextView(this);
        title.setText(R.string.screen_title);
        title.setTextSize(18);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(0xFF202124);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(dp(16), dp(4), dp(16), dp(4));
        planningPanel.addView(title, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(42)
        ));

        LinearLayout directionsPanel = new LinearLayout(this);
        directionsPanel.setOrientation(LinearLayout.VERTICAL);
        directionsPanel.setPadding(dp(12), dp(8), dp(12), dp(8));
        directionsPanel.setBackground(roundedBackground(Color.WHITE, dp(16)));
        directionsPanel.setElevation(dp(3));
        LinearLayout.LayoutParams directionsParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        directionsParams.setMargins(dp(8), 0, dp(8), dp(4));
        planningPanel.addView(directionsPanel, directionsParams);

        originInput = createAddressInput(R.string.origin_hint);
        directionsPanel.addView(createAddressRow("Da", originInput),
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));
        originSuggestions = createAddressSuggestions();
        directionsPanel.addView(originSuggestions, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        View divider = new View(this);
        divider.setBackgroundColor(0xFFE5E8EB);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        dividerParams.setMargins(dp(38), 0, 0, 0);
        directionsPanel.addView(divider, dividerParams);
        destinationInput = createAddressInput(R.string.destination_hint);
        directionsPanel.addView(createAddressRow("A", destinationInput),
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));
        destinationSuggestions = createAddressSuggestions();
        directionsPanel.addView(destinationSuggestions, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        originAutocomplete = new AddressAutocomplete(originInput, originSuggestions);
        destinationAutocomplete = new AddressAutocomplete(
                destinationInput, destinationSuggestions);

        addressRouteButton = new Button(this);
        addressRouteButton.setText(R.string.calculate_address_route);
        addressRouteButton.setOnClickListener(view -> calculateRouteFromAddresses());
        stylePrimaryButton(addressRouteButton);
        LinearLayout.LayoutParams primaryRouteParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        primaryRouteParams.setMargins(0, dp(6), 0, dp(4));
        directionsPanel.addView(addressRouteButton, primaryRouteParams);

        routeButton = new Button(this);
        routeButton.setText(R.string.calculate_route);
        routeButton.setOnClickListener(view -> calculateRoute());
        styleSecondaryButton(routeButton);
        directionsPanel.addView(routeButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ));

        TextView serviceNotice = new TextView(this);
        serviceNotice.setText(R.string.route_service_notice);
        serviceNotice.setTextSize(11);
        serviceNotice.setTextColor(0xFF5F6368);
        serviceNotice.setSingleLine(true);
        serviceNotice.setEllipsize(android.text.TextUtils.TruncateAt.END);
        serviceNotice.setPadding(dp(12), 0, dp(12), dp(4));
        planningPanel.addView(serviceNotice);

        FrameLayout mapContainer = new FrameLayout(this);
        mapView = new MapView(this);
        mapContainer.addView(mapView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
        ));

        statusView = new TextView(this);
        statusView.setTextSize(14);
        statusView.setTextColor(0xFF202124);
        statusView.setMaxLines(3);
        statusView.setPadding(dp(12), dp(8), dp(12), dp(8));
        statusView.setBackground(roundedBackground(0xF7FFFFFF, dp(12)));
        statusView.setElevation(dp(3));
        statusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        FrameLayout.LayoutParams statusParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START
        );
        statusParams.setMargins(dp(12), dp(12), dp(84), 0);
        mapContainer.addView(statusView, statusParams);

        turnAlertView = new TextView(this);
        turnAlertView.setTextSize(18);
        turnAlertView.setTypeface(null, android.graphics.Typeface.BOLD);
        turnAlertView.setTextColor(Color.WHITE);
        turnAlertView.setMaxLines(2);
        turnAlertView.setPadding(dp(16), dp(12), dp(16), dp(12));
        turnAlertView.setBackground(roundedBackground(0x9917202A, dp(14)));
        turnAlertView.setShadowLayer(dp(2), 0, dp(1), 0xCC000000);
        turnAlertView.setElevation(dp(8));
        turnAlertView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_ASSERTIVE);
        turnAlertView.setVisibility(View.GONE);
        FrameLayout.LayoutParams turnAlertParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL
        );
        turnAlertParams.setMargins(dp(12), dp(12), dp(84), 0);
        mapContainer.addView(turnAlertView, turnAlertParams);

        locationButton = new Button(this);
        locationButton.setText("◎");
        locationButton.setTextSize(24);
        locationButton.setTextColor(0xFF27313A);
        locationButton.setContentDescription(getString(R.string.recenter_map_description));
        locationButton.setMinWidth(dp(56));
        locationButton.setMinimumWidth(dp(56));
        locationButton.setMinHeight(dp(56));
        locationButton.setMinimumHeight(dp(56));
        locationButton.setPadding(0, 0, 0, 0);
        locationButton.setBackground(statefulButtonBackground(
                Color.WHITE, 0xFFE8EDF1, 0xFFF4F5F6, dp(28)));
        locationButton.setElevation(dp(5));
        locationButton.setOnClickListener(view -> onLocationButtonClicked());
        FrameLayout.LayoutParams locationParams = new FrameLayout.LayoutParams(
                dp(56), dp(56), Gravity.BOTTOM | Gravity.END
        );
        locationParams.setMargins(0, 0, dp(12), dp(68));
        mapContainer.addView(locationButton, locationParams);

        LinearLayout simulationControls = new LinearLayout(this);
        simulationControls.setOrientation(LinearLayout.VERTICAL);
        simulationControls.setPadding(dp(4), dp(4), dp(4), dp(4));
        simulationControls.setBackground(roundedBackground(0xF7FFFFFF, dp(14)));
        simulationControls.setElevation(dp(4));
        LinearLayout navigationActions = new LinearLayout(this);
        navigationActions.setOrientation(LinearLayout.HORIZONTAL);
        navigationActions.setGravity(Gravity.CENTER_VERTICAL);
        simulationButton = new Button(this);
        simulationButton.setText(R.string.start_simulation);
        simulationButton.setEnabled(false);
        simulationButton.setOnClickListener(view -> toggleSimulation());
        stylePrimaryButton(simulationButton);
        simulationButton.setTextSize(12);
        simulationButton.setContentDescription(getString(R.string.start_simulation));
        LinearLayout.LayoutParams actionButtonParams =
                new LinearLayout.LayoutParams(0, dp(48), 1);
        actionButtonParams.setMargins(0, 0, dp(4), 0);
        navigationActions.addView(simulationButton, actionButtonParams);
        realNavigationButton = new Button(this);
        realNavigationButton.setText(R.string.start_real_navigation);
        realNavigationButton.setEnabled(false);
        realNavigationButton.setOnClickListener(view -> toggleRealNavigation());
        stylePrimaryButton(realNavigationButton);
        realNavigationButton.setTextSize(12);
        navigationActions.addView(realNavigationButton,
                new LinearLayout.LayoutParams(0, dp(48), 1));
        simulationControls.addView(navigationActions, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)));
        finishSimulationButton = new Button(this);
        finishSimulationButton.setText(R.string.finish_simulation);
        finishSimulationButton.setEnabled(false);
        finishSimulationButton.setOnClickListener(view -> finishTrip());
        styleSecondaryButton(finishSimulationButton);
        finishSimulationButton.setContentDescription(getString(R.string.finish_simulation));
        LinearLayout.LayoutParams finishButtonParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48));
        finishButtonParams.setMargins(0, dp(3), 0, 0);
        simulationControls.addView(finishSimulationButton, finishButtonParams);
        simulationControlsPanel = simulationControls;
        simulationControlsPanel.setVisibility(View.GONE);
        FrameLayout.LayoutParams simulationParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.START
        );
        simulationParams.setMargins(dp(8), 0, dp(80), dp(16));
        mapContainer.addView(simulationControls, simulationParams);

        TextView attribution = new TextView(this);
        attribution.setText(R.string.map_attribution);
        attribution.setTextColor(Color.BLACK);
        attribution.setTextSize(12);
        attribution.setPadding(dp(8), dp(5), dp(8), dp(5));
        attribution.setBackgroundColor(0xDDFFFFFF);
        attribution.setClickable(true);
        attribution.setContentDescription(getString(R.string.osm_credits_content_description));
        attribution.setOnClickListener(view -> openOsmCredits());
        FrameLayout.LayoutParams attributionParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END
        );
        attributionParams.setMargins(dp(8), dp(8), dp(8), dp(8));
        mapContainer.addView(attribution, attributionParams);
        mapContainer.bringChildToFront(statusView);
        mapContainer.bringChildToFront(turnAlertView);
        mapContainer.bringChildToFront(locationButton);
        mapContainer.bringChildToFront(simulationControlsPanel);
        mapContainer.bringChildToFront(attribution);
        root.addView(mapContainer, new LinearLayout.LayoutParams(
                landscape ? 0 : LinearLayout.LayoutParams.MATCH_PARENT,
                landscape ? LinearLayout.LayoutParams.MATCH_PARENT : 0, 1
        ));
        updateNavigationControlState();
        return root;
    }

    private LinearLayout createAddressRow(String label, EditText input) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView rowLabel = new TextView(this);
        rowLabel.setText(label);
        rowLabel.setTextSize(14);
        rowLabel.setTextColor(0xFF5F6368);
        rowLabel.setGravity(Gravity.CENTER);
        row.addView(rowLabel, new LinearLayout.LayoutParams(dp(32), dp(48)));
        input.setTextSize(15);
        input.setPadding(dp(4), 0, dp(4), 0);
        row.addView(input, new LinearLayout.LayoutParams(0, dp(48), 1));
        return row;
    }

    private LinearLayout createAddressSuggestions() {
        LinearLayout suggestions = new LinearLayout(this);
        suggestions.setOrientation(LinearLayout.VERTICAL);
        suggestions.setVisibility(View.GONE);
        return suggestions;
    }

    private final class AddressAutocomplete {
        private static final long DEBOUNCE_MS = 550L;
        private static final int MIN_QUERY_LENGTH = 3;

        private final EditText input;
        private final LinearLayout suggestionsPanel;
        private long generation;
        private Runnable pendingSearch;
        private Future<?> runningSearch;
        private CancellationSignal cancellationSignal;
        private PhotonClient.Suggestion selectedSuggestion;
        private boolean applyingSelection;

        AddressAutocomplete(EditText input, LinearLayout suggestionsPanel) {
            this.input = input;
            this.suggestionsPanel = suggestionsPanel;
            input.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence text, int start, int count,
                                              int after) {
                }

                @Override
                public void onTextChanged(CharSequence text, int start, int before, int count) {
                    if (!applyingSelection) {
                        scheduleSearch(text.toString());
                    }
                }

                @Override
                public void afterTextChanged(Editable text) {
                }
            });
        }

        private void scheduleSearch(String text) {
            generation++;
            selectedSuggestion = null;
            cancelPendingSearch();
            String query = text.trim();
            if (query.isEmpty()) {
                suggestionsPanel.removeAllViews();
                suggestionsPanel.setVisibility(View.GONE);
                return;
            }
            if (query.length() < MIN_QUERY_LENGTH) {
                showMessage("Digita almeno 3 caratteri per cercare città e vie.");
                return;
            }
            showMessage("Cerco città e vie…");
            long requestGeneration = generation;
            pendingSearch = () -> {
                pendingSearch = null;
                if (requestGeneration != generation || isFinishing() || isDestroyed()) {
                    return;
                }
                CancellationSignal requestCancellation = new CancellationSignal();
                cancellationSignal = requestCancellation;
                String userAgent = getPackageName() + "/" + BuildConfig.VERSION_NAME;
                runningSearch = suggestionExecutor.submit(() -> {
                    List<PhotonClient.Suggestion> results = Collections.emptyList();
                    String error = null;
                    try {
                        results = PhotonClient.fetchSuggestions(
                                query, userAgent, requestCancellation);
                    } catch (IOException exception) {
                        error = exception.getMessage();
                    }
                    List<PhotonClient.Suggestion> finalResults = results;
                    String finalError = error;
                    runOnUiThread(() -> {
                        if (requestGeneration != generation || isFinishing() || isDestroyed()) {
                            return;
                        }
                        runningSearch = null;
                        cancellationSignal = null;
                        if (finalError != null) {
                            showMessage("Suggerimenti non disponibili. Puoi comunque inserire "
                                    + "l'indirizzo e calcolare il percorso.");
                        } else if (finalResults.isEmpty()) {
                            showMessage("Nessun risultato. Puoi mantenere l'indirizzo manuale.");
                        } else {
                            showSuggestions(finalResults);
                        }
                    });
                });
            };
            autocompleteHandler.postDelayed(pendingSearch, DEBOUNCE_MS);
        }

        private void showMessage(String message) {
            suggestionsPanel.removeAllViews();
            TextView messageView = new TextView(MainActivity.this);
            messageView.setText(message);
            messageView.setTextSize(12);
            messageView.setTextColor(0xFF5F6368);
            messageView.setGravity(Gravity.CENTER_VERTICAL);
            messageView.setPadding(dp(12), dp(6), dp(12), dp(6));
            messageView.setMinHeight(dp(40));
            suggestionsPanel.addView(messageView);
            suggestionsPanel.setVisibility(View.VISIBLE);
        }

        private void showSuggestions(List<PhotonClient.Suggestion> suggestions) {
            suggestionsPanel.removeAllViews();
            for (PhotonClient.Suggestion suggestion : suggestions) {
                TextView suggestionView = new TextView(MainActivity.this);
                suggestionView.setText(suggestion.label);
                suggestionView.setTextSize(14);
                suggestionView.setTextColor(0xFF202124);
                suggestionView.setGravity(Gravity.CENTER_VERTICAL);
                suggestionView.setPadding(dp(12), dp(4), dp(12), dp(4));
                suggestionView.setMinHeight(dp(48));
                suggestionView.setMaxLines(2);
                suggestionView.setBackgroundColor(0xFFF7F9FA);
                suggestionView.setClickable(true);
                suggestionView.setFocusable(true);
                suggestionView.setContentDescription(
                        "Seleziona " + suggestion.label);
                suggestionView.setOnClickListener(view -> selectSuggestion(suggestion));
                suggestionsPanel.addView(suggestionView);
            }
            TextView attribution = new TextView(MainActivity.this);
            attribution.setText(R.string.address_suggestion_attribution);
            attribution.setTextSize(10);
            attribution.setTextColor(0xFF5F6368);
            attribution.setPadding(dp(12), dp(4), dp(12), dp(6));
            suggestionsPanel.addView(attribution);
            suggestionsPanel.setVisibility(View.VISIBLE);
        }

        private void selectSuggestion(PhotonClient.Suggestion suggestion) {
            generation++;
            cancelPendingSearch();
            selectedSuggestion = suggestion;
            applyingSelection = true;
            input.setText(suggestion.label);
            input.setSelection(input.length());
            applyingSelection = false;
            suggestionsPanel.removeAllViews();
            suggestionsPanel.setVisibility(View.GONE);
            showStatus("Selezionato: " + suggestion.label);
        }

        void setResolvedLocation(String label, LatLng location) {
            generation++;
            cancelPendingSearch();
            selectedSuggestion = new PhotonClient.Suggestion(label, location);
            applyingSelection = true;
            input.setText(label);
            input.setSelection(input.length());
            applyingSelection = false;
            suggestionsPanel.removeAllViews();
            suggestionsPanel.setVisibility(View.GONE);
        }

        LatLng selectedLocation(String query) {
            if (selectedSuggestion != null
                    && selectedSuggestion.label.equals(query.trim())) {
                return selectedSuggestion.location;
            }
            return null;
        }

        private void cancelPendingSearch() {
            if (pendingSearch != null) {
                autocompleteHandler.removeCallbacks(pendingSearch);
                pendingSearch = null;
            }
            if (cancellationSignal != null) {
                cancellationSignal.cancel();
                cancellationSignal = null;
            }
            if (runningSearch != null) {
                runningSearch.cancel(true);
                runningSearch = null;
            }
        }

        void dispose() {
            generation++;
            cancelPendingSearch();
            suggestionsPanel.removeAllViews();
            suggestionsPanel.setVisibility(View.GONE);
        }
    }

    private void stylePrimaryButton(Button button) {
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(buttonTextColors(Color.WHITE, 0xFF5F6E79));
        button.setBackground(statefulButtonBackground(
                0xFF1967A8, 0xFF145488, 0xFFB8C8D5, dp(12)));
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
    }

    private void styleSecondaryButton(Button button) {
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTextColor(buttonTextColors(0xFF23445F, 0xFF7C858C));
        button.setBackground(statefulButtonBackground(
                0xFFEAF0F5, 0xFFDCE6ED, 0xFFE7E9EB, dp(12)));
        button.setMinHeight(dp(48));
        button.setMinimumHeight(dp(48));
    }

    private StateListDrawable statefulButtonBackground(int normalColor, int pressedColor,
            int disabledColor, int radius) {
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{-android.R.attr.state_enabled},
                roundedBackground(disabledColor, radius));
        background.addState(new int[]{android.R.attr.state_pressed},
                roundedBackground(pressedColor, radius));
        background.addState(new int[]{android.R.attr.state_focused},
                roundedBackground(pressedColor, radius));
        background.addState(new int[0], roundedBackground(normalColor, radius));
        return background;
    }

    private StateListDrawable tripOverlayButtonBackground(int normalColor, int pressedColor) {
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_pressed},
                outlinedBackground(pressedColor, 0xFFFFFFFF, dp(1), dp(12)));
        background.addState(new int[]{android.R.attr.state_focused},
                outlinedBackground(pressedColor, 0xFFFFFFFF, dp(1), dp(12)));
        background.addState(new int[0],
                outlinedBackground(normalColor, 0xCCFFFFFF, dp(1), dp(12)));
        return background;
    }

    private GradientDrawable outlinedBackground(int color, int strokeColor, int strokeWidth,
            int radius) {
        GradientDrawable background = roundedBackground(color, radius);
        background.setStroke(strokeWidth, strokeColor);
        return background;
    }

    private void updateNavigationPresentation() {
        if (planningContainer == null) {
            return;
        }
        boolean tripActive = simulationRunning || realNavigationActive;
        planningContainer.setVisibility(tripActive ? View.GONE : View.VISIBLE);
        if (statusView != null) {
            statusView.setVisibility(tripActive ? View.GONE : View.VISIBLE);
        }
        if (locationButton != null) {
            locationButton.setVisibility(tripActive ? View.GONE : View.VISIBLE);
        }
        if (turnAlertView != null) {
            turnAlertView.setVisibility(tripActive
                    && !turnAlertView.getText().toString().isEmpty()
                            ? View.VISIBLE : View.GONE);
        }
        if (simulationControlsPanel != null) {
            boolean hasRouteOrDestination = routeLengthMeters > 0.0 || destination != null;
            simulationControlsPanel.setVisibility(
                    tripActive || hasRouteOrDestination || realNavigationRequested
                            ? View.VISIBLE : View.GONE);
            simulationControlsPanel.setBackground(tripActive
                    ? new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
                    : roundedBackground(0xF7FFFFFF, dp(14)));
            simulationControlsPanel.setElevation(tripActive ? 0 : dp(4));
        }
        if (simulationButton != null) {
            simulationButton.setVisibility(realNavigationActive ? View.GONE : View.VISIBLE);
            if (tripActive) {
                simulationButton.setTextColor(Color.WHITE);
                simulationButton.setBackground(tripOverlayButtonBackground(
                        0xDD174F83, 0xEE123D63));
                simulationButton.setElevation(dp(4));
                simulationButton.setContentDescription(getString(simulationRunning
                        ? R.string.pause_simulation : R.string.start_simulation));
            } else {
                stylePrimaryButton(simulationButton);
                simulationButton.setTextSize(12);
                simulationButton.setElevation(0);
                simulationButton.setContentDescription(getString(R.string.start_simulation));
            }
        }
        if (realNavigationButton != null) {
            realNavigationButton.setVisibility(tripActive ? View.GONE : View.VISIBLE);
        }
        if (finishSimulationButton != null) {
            finishSimulationButton.setTextColor(tripActive ? Color.WHITE : 0xFF23445F);
            finishSimulationButton.setBackground(tripActive
                    ? tripOverlayButtonBackground(0xDD303840, 0xEE1F252B)
                    : statefulButtonBackground(0xFFEAF0F5, 0xFFDCE6ED,
                            0xFFE7E9EB, dp(12)));
            finishSimulationButton.setElevation(tripActive ? dp(4) : 0);
        }

        WindowInsetsControllerCompat controller = new WindowInsetsControllerCompat(
                getWindow(), getWindow().getDecorView());
        if (tripActive) {
            controller.setSystemBarsBehavior(
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            controller.hide(WindowInsetsCompat.Type.systemBars());
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars());
        }
    }

    private ColorStateList buttonTextColors(int enabledColor, int disabledColor) {
        return new ColorStateList(
                new int[][]{
                        new int[]{-android.R.attr.state_enabled},
                        new int[0]
                },
                new int[]{disabledColor, enabledColor}
        );
    }

    private GradientDrawable roundedBackground(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(radius);
        return background;
    }

    private void onMapReady(MapLibreMap readyMap) {
        mapLibreMap = readyMap;
        readyMap.setStyle(new Style.Builder().fromUri(MAP_STYLE_URI), style -> {
            initializeMapLayers(style);
            readyMap.addOnMapLongClickListener(point -> {
                setDestination(point);
                showStatus("Destinazione impostata. Premi «Percorso da GPS o mappa».");
                return true;
            });
            CameraPosition initialCamera = cameraBeforeConfigurationChange != null
                    ? cameraBeforeConfigurationChange
                    : new CameraPosition.Builder()
                            .target(new LatLng(42.5, 12.5))
                            .zoom(5.0)
                            .tilt(0.0)
                            .bearing(0.0)
                            .build();
            if (simulationRunning && currentPosition != null) {
                initialCamera = NavigationCamera.following(currentPosition,
                        vehicleHeadingDegrees);
            } else if (realNavigationActive && gpsPosition != null) {
                initialCamera = NavigationCamera.following(gpsPosition, vehicleHeadingDegrees);
            }
            readyMap.setCameraPosition(initialCamera);
            if (currentPosition != null) {
                updateVehicleMarker(currentPosition, vehicleHeadingDegrees);
            }
            if (destination != null) {
                updateDestinationMarker(destination);
            }
            if (!routePoints.isEmpty()) {
                updateRouteLine();
            }
            cameraBeforeConfigurationChange = null;
            updateNavigationControlState();
        });
        mapView.addOnDidFailLoadingMapListener(error ->
                runOnUiThread(() -> showStatus("Mappa non disponibile: " + error)));
    }

    private void initializeMapLayers(Style style) {
        style.addImage(VEHICLE_IMAGE_ID,
                ContextCompat.getDrawable(this, R.drawable.ic_navigation_triangle));
        vehicleSource = new GeoJsonSource(VEHICLE_SOURCE_ID,
                FeatureCollection.fromFeatures(new Feature[0]));
        destinationSource = new GeoJsonSource(DESTINATION_SOURCE_ID,
                FeatureCollection.fromFeatures(new Feature[0]));
        routeSource = new GeoJsonSource(ROUTE_SOURCE_ID,
                FeatureCollection.fromFeatures(new Feature[0]));
        style.addSource(vehicleSource);
        style.addSource(destinationSource);
        style.addSource(routeSource);

        style.addLayer(new LineLayer(ROUTE_LAYER_ID, ROUTE_SOURCE_ID)
                .withProperties(
                        PropertyFactory.lineColor("#1969D2"),
                        PropertyFactory.lineWidth(5.0f)
                ));
        style.addLayer(new CircleLayer(DESTINATION_LAYER_ID, DESTINATION_SOURCE_ID)
                .withProperties(
                        PropertyFactory.circleRadius(8.0f),
                        PropertyFactory.circleColor("#D32F2F"),
                        PropertyFactory.circleStrokeColor("#FFFFFF"),
                        PropertyFactory.circleStrokeWidth(2.0f)
                ));
        style.addLayer(new SymbolLayer(VEHICLE_LAYER_ID, VEHICLE_SOURCE_ID)
                .withProperties(
                        PropertyFactory.iconImage(VEHICLE_IMAGE_ID),
                        PropertyFactory.iconSize(0.88f),
                        PropertyFactory.iconRotate(
                                org.maplibre.android.style.expressions.Expression.get("bearing")),
                        PropertyFactory.iconRotationAlignment(
                                Property.ICON_ROTATION_ALIGNMENT_MAP),
                        PropertyFactory.iconAllowOverlap(true),
                        PropertyFactory.iconIgnorePlacement(true)
                ));
    }

    private EditText createAddressInput(int hintResource) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS);
        input.setHint(hintResource);
        input.setPadding(dp(16), 0, dp(16), 0);
        return input;
    }

    private void onLocationButtonClicked() {
        originAddressRequestGeneration++;
        originUpdatePending = true;
        pendingOriginFieldGeneration = originAutocomplete.generation;
        pendingOriginText = originInput.getText().toString();
        if (!hasLocationPermission()) {
            showStatus("Concedi il permesso di posizione per aggiornare la partenza.");
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
            }, LOCATION_PERMISSION_REQUEST);
            return;
        }
        if (!hasRecentGpsFix()) {
            startLocationUpdates();
            if (locationUpdatesStarted) {
                showStatus("Attendo un fix GPS/rete recente; la partenza non cambierà finché "
                        + "la posizione non sarà disponibile.");
            } else {
                showStatus("Fix GPS/rete non disponibile. Attiva la posizione; la partenza "
                        + "è rimasta invariata.");
            }
            return;
        }
        beginOriginUpdateFromGps();
    }

    private void beginOriginUpdateFromGps() {
        if (!originUpdatePending || !hasRecentGpsFix()) {
            return;
        }
        if (originAutocomplete.generation != pendingOriginFieldGeneration
                || !originInput.getText().toString().equals(pendingOriginText)) {
            originUpdatePending = false;
            showStatus("Partenza modificata manualmente; non la sovrascrivo.");
            return;
        }

        originUpdatePending = false;
        long requestId = originAddressRequestGeneration;
        long fieldGeneration = originAutocomplete.generation;
        String inputBeforeLookup = originInput.getText().toString();
        LatLng currentGpsPosition = gpsPosition;
        if (mapLibreMap != null) {
            if (realNavigationActive) {
                updateNavigationCamera(currentGpsPosition, vehicleHeadingDegrees, true);
            } else {
                mapLibreMap.animateCamera(org.maplibre.android.camera.CameraUpdateFactory
                        .newCameraPosition(planningCamera(currentGpsPosition, 15.0)), 400);
            }
        }
        showStatus("Posizione corrente acquisita; cerco l'indirizzo per la partenza…");
        routeExecutor.execute(() -> {
            try {
                String address = NominatimClient.fetchAddress(
                        currentGpsPosition, getPackageName() + "/" + BuildConfig.VERSION_NAME);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()
                            || requestId != originAddressRequestGeneration) {
                        return;
                    }
                    if (!hasLocationPermission() || !hasRecentGpsFix()) {
                        showStatus("Il fix GPS non è più recente o il permesso è stato revocato; "
                                + "la partenza è rimasta invariata.");
                        return;
                    }
                    if (fieldGeneration != originAutocomplete.generation
                            || !originInput.getText().toString().equals(inputBeforeLookup)) {
                        return;
                    }
                    originAutocomplete.setResolvedLocation(address, currentGpsPosition);
                    showStatus("Partenza aggiornata con la posizione GPS corrente.");
                });
            } catch (IOException exception) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()
                            || requestId != originAddressRequestGeneration) {
                        return;
                    }
                    if (fieldGeneration != originAutocomplete.generation
                            || !originInput.getText().toString().equals(inputBeforeLookup)) {
                        return;
                    }
                    showStatus("Impossibile trovare l'indirizzo della posizione GPS; "
                            + "la partenza è rimasta invariata.");
                });
            }
        });
    }

    private void startLocationUpdates() {
        if (locationUpdatesStarted || !hasLocationPermission()) {
            return;
        }
        boolean fineLocation = ContextCompat.checkSelfPermission(
                this, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED;
        List<String> providers = new ArrayList<>();
        if (fineLocation) {
            providers.add(LocationManager.GPS_PROVIDER);
        }
        providers.add(LocationManager.NETWORK_PROVIDER);

        boolean started = false;
        try {
            for (String provider : providers) {
                if (!locationManager.isProviderEnabled(provider)) {
                    continue;
                }
                Location lastKnown = locationManager.getLastKnownLocation(provider);
                if (lastKnown != null) {
                    onLocationChanged(lastKnown);
                }
                long intervalMillis = realNavigationRequested ? 1_000L : 2_000L;
                float minimumDistanceMeters = realNavigationRequested ? 0.0f : 10.0f;
                locationManager.requestLocationUpdates(provider, intervalMillis,
                        minimumDistanceMeters,
                        this, Looper.getMainLooper());
                started = true;
            }
        } catch (SecurityException exception) {
            showStatus("Permesso posizione non disponibile. Riabilitalo nelle impostazioni.");
            return;
        } catch (IllegalArgumentException exception) {
            showStatus("Il provider di posizione richiesto non è disponibile.");
            return;
        }
        locationUpdatesStarted = started;
        if (!started) {
            showStatus("Posizione non disponibile: attiva GPS o rete. L'auto apparirà "
                    + "quando il dispositivo fornirà una posizione.");
        }
    }

    private void stopLocationUpdates() {
        if (locationUpdatesStarted) {
            locationManager.removeUpdates(this);
            locationUpdatesStarted = false;
        }
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this,
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != LOCATION_PERMISSION_REQUEST) {
            return;
        }
        if (hasLocationPermission()) {
            boolean originUpdateWasPending = originUpdatePending;
            startLocationUpdates();
            if (originUpdatePending) {
                if (hasRecentGpsFix()) {
                    beginOriginUpdateFromGps();
                } else if (locationUpdatesStarted) {
                    showStatus("Permesso concesso. Attendo un fix GPS/rete recente; "
                            + "la partenza non cambierà prima della correzione.");
                }
            }
            if (realNavigationRequested) {
                if (!hasRecentGpsFix()) {
                    showStatus("Permesso concesso. Attendo un fix GPS per avviare "
                            + "la navigazione reale.");
                } else {
                    startRealNavigationFromFix();
                }
            } else if (!originUpdateWasPending) {
                showStatus("Permesso concesso. Attendo la posizione per mostrare l'auto.");
            }
        } else {
            boolean originUpdateWasPending = originUpdatePending;
            originAddressRequestGeneration++;
            originUpdatePending = false;
            if (realNavigationRequested) {
                stopRealNavigation(false);
                showStatus(originUpdateWasPending
                        ? "Permesso negato: navigazione reale non avviata e partenza invariata."
                        : "Navigazione reale non avviata: concedi il permesso posizione.");
            } else if (originUpdateWasPending) {
                showStatus("Permesso negato; la partenza è rimasta invariata.");
            } else {
                showStatus("Posizione negata: l'auto non può essere posizionata e il percorso "
                        + "non è disponibile senza una posizione di partenza.");
            }
        }
    }

    @Override
    public void onLocationChanged(Location location) {
        gpsPosition = new LatLng(location.getLatitude(), location.getLongitude());
        updateGpsFixTimestamp(location);
        boolean hasCurrentHeading = VehicleHeading.hasUsableBearing(
                location.hasBearing(), location.getBearing()
        );
        vehicleHeadingDegrees = VehicleHeading.resolve(
                hasCurrentHeading, location.getBearing(), vehicleHeadingDegrees
        );
        hasVehicleHeading = hasVehicleHeading || hasCurrentHeading;
        if (simulationOverrideActive) {
            if (originUpdatePending && hasRecentGpsFix()) {
                beginOriginUpdateFromGps();
            }
            return;
        }
        if (realNavigationRequested) {
            if (!hasRecentGpsFix()) {
                realNavigationWaitingForFix = true;
                if (!locationUpdatesStarted) {
                    showStatus("Fix GPS/rete non disponibile o troppo vecchio. Attiva "
                            + "la posizione e attendi una correzione recente.");
                }
                return;
            }
            currentPosition = gpsPosition;
            updateVehicleMarker(currentPosition, vehicleHeadingDegrees);
            if (realNavigationActive) {
                if (realNavigationWaitingForFix) {
                    realNavigationWaitingForFix = false;
                    showStatus("Fix GPS recente ricevuto; navigazione reale ripresa.");
                }
                updateNavigationCamera(currentPosition, vehicleHeadingDegrees, true);
                realRouteProgressMeters = Math.max(realRouteProgressMeters,
                        RouteProgress.nearestDistanceMeters(routePoints, currentPosition));
                announceTurnAlerts(realRouteProgressMeters);
            } else {
                startRealNavigationFromFix();
            }
            if (originUpdatePending) {
                beginOriginUpdateFromGps();
            }
            return;
        }
        if (manualRouteActive) {
            if (originUpdatePending && hasRecentGpsFix()) {
                beginOriginUpdateFromGps();
            }
            return;
        }
        currentPosition = gpsPosition;
        updateVehicleMarker(currentPosition, vehicleHeadingDegrees);
        if (hasCurrentHeading) {
            showStatus("Posizione GPS rilevata; triangolo orientato secondo la direzione.");
        } else if (hasVehicleHeading) {
            showStatus("Posizione GPS rilevata; direzione momentaneamente assente, "
                    + "mantengo l'ultimo orientamento valido.");
        } else {
            showStatus("Posizione GPS rilevata; direzione non disponibile, "
                    + "triangolo orientato a nord finché il dispositivo non rileva una direzione.");
        }
        if (originUpdatePending && hasRecentGpsFix()) {
            beginOriginUpdateFromGps();
        }
    }

    private void updateVehicleMarker(LatLng position, float headingDegrees) {
        if (vehicleSource == null) {
            return;
        }
        if (position == null) {
            vehicleSource.setGeoJson(FeatureCollection.fromFeatures(new Feature[0]));
            return;
        }
        Feature vehicle = Feature.fromGeometry(
                Point.fromLngLat(position.getLongitude(), position.getLatitude())
        );
        vehicle.addNumberProperty("bearing", headingDegrees);
        vehicleSource.setGeoJson(vehicle);
    }

    private void updateGpsFixTimestamp(Location location) {
        long elapsedRealtimeNanos = location.getElapsedRealtimeNanos();
        if (elapsedRealtimeNanos > 0) {
            lastGpsFixElapsedRealtimeNanos = elapsedRealtimeNanos;
            return;
        }
        long ageMillis = System.currentTimeMillis() - location.getTime();
        if (ageMillis < 0 || ageMillis > 60_000L) {
            lastGpsFixElapsedRealtimeNanos = 0L;
            return;
        }
        lastGpsFixElapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                - ageMillis * 1_000_000L;
    }

    private boolean hasRecentGpsFix() {
        return gpsPosition != null && GpsFixFreshness.isRecent(
                lastGpsFixElapsedRealtimeNanos,
                SystemClock.elapsedRealtimeNanos(),
                MAX_REAL_FIX_AGE_NANOS
        );
    }

    private void restartLocationUpdates() {
        stopLocationUpdates();
        if (hasLocationPermission()) {
            startLocationUpdates();
        }
    }

    private void setDestination(LatLng point) {
        if (realNavigationRequested) {
            stopRealNavigation(false);
        }
        stopSimulationForNewRoute();
        manualRouteActive = false;
        destination = point;
        updateDestinationMarker(destination);
        routePoints = Collections.emptyList();
        routeLengthMeters = 0.0;
        updateRouteLine();
        if (gpsPosition != null) {
            currentPosition = gpsPosition;
            updateVehicleMarker(currentPosition, vehicleHeadingDegrees);
        } else {
            updateVehicleMarker(null, vehicleHeadingDegrees);
            currentPosition = null;
        }
        updateNavigationControlState();
    }

    private void updateDestinationMarker(LatLng position) {
        if (destinationSource == null) {
            return;
        }
        if (position == null) {
            destinationSource.setGeoJson(FeatureCollection.fromFeatures(new Feature[0]));
            return;
        }
        destinationSource.setGeoJson(Feature.fromGeometry(
                Point.fromLngLat(position.getLongitude(), position.getLatitude())
        ));
    }

    private void calculateRoute() {
        if (gpsPosition == null) {
            showStatus("Prima acquisisci la posizione con «Usa la mia posizione».");
            return;
        }
        if (destination == null) {
            showStatus("Tieni premuto sulla mappa per scegliere la destinazione.");
            return;
        }

        requestRoute(gpsPosition, destination);
    }

    private void calculateRouteFromAddresses() {
        String originQuery = originInput.getText().toString().trim();
        String targetQuery = destinationInput.getText().toString().trim();
        if (originQuery.isEmpty() || targetQuery.isEmpty()) {
            showStatus("Inserisci sia il luogo di partenza sia quello di arrivo.");
            return;
        }

        LatLng selectedOrigin = originAutocomplete.selectedLocation(originQuery);
        LatLng selectedTarget = destinationAutocomplete.selectedLocation(targetQuery);
        setRouteRequestInProgress(true);
        showStatus("Calcolo il percorso per gli indirizzi inseriti…");
        routeExecutor.execute(() -> {
            try {
                String userAgent = getPackageName() + "/" + BuildConfig.VERSION_NAME;
                LatLng origin = selectedOrigin == null
                        ? NominatimClient.fetchPlace(originQuery, userAgent) : selectedOrigin;
                LatLng target = selectedTarget == null
                        ? NominatimClient.fetchPlace(targetQuery, userAgent) : selectedTarget;
                RouteClient.RouteData route = RouteClient.fetchRoute(
                        origin, target, userAgent
                );
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    boolean hasSimulationRoute = displayRoute(
                            origin, target, route, true);
                    setRouteRequestInProgress(false);
                    showStatus(hasSimulationRoute
                            ? "Percorso da indirizzi pronto. Servizi pubblici senza garanzia "
                                    + "di disponibilità."
                            : "Il percorso trovato non contiene una tratta percorribile.");
                });
            } catch (IOException exception) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    setRouteRequestInProgress(false);
                    showStatus(exception.getMessage() == null
                            ? "Ricerca indirizzi o calcolo percorso non riusciti."
                            : exception.getMessage());
                });
            }
        });
    }

    private void requestRoute(LatLng origin, LatLng target) {
        requestRoute(origin, target, false);
    }

    private void requestRoute(LatLng origin, LatLng target, boolean startRealOnSuccess) {
        long requestGeneration = ++routeRequestGeneration;
        if (startRealOnSuccess) {
            realRouteRequestInProgress = true;
        }
        setRouteRequestInProgress(true);
        showStatus(startRealOnSuccess
                ? "Calcolo il percorso dalla posizione GPS alla destinazione…"
                : "Calcolo percorso con il servizio OSRM pubblico…");
        routeExecutor.execute(() -> {
            try {
                RouteClient.RouteData route = RouteClient.fetchRoute(
                        origin, target, getPackageName() + "/" + BuildConfig.VERSION_NAME
                );
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()
                            || requestGeneration != routeRequestGeneration) {
                        return;
                    }
                    boolean hasSimulationRoute = displayRoute(
                            origin, target, route, false);
                    setRouteRequestInProgress(false);
                    if (startRealOnSuccess && realNavigationRequested) {
                        realRouteRequestInProgress = false;
                        if (hasSimulationRoute) {
                            startRealNavigationOnCurrentRoute();
                        } else {
                            stopRealNavigation(false);
                            showStatus("Navigazione reale non avviata: il servizio non ha "
                                    + "trovato una tratta percorribile.");
                        }
                        return;
                    }
                    showStatus(hasSimulationRoute
                            ? "Percorso visualizzato. Il servizio pubblico può essere "
                                    + "temporaneamente indisponibile."
                            : "Il percorso trovato non contiene una tratta percorribile.");
                });
            } catch (IOException exception) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()
                            || requestGeneration != routeRequestGeneration) {
                        return;
                    }
                    setRouteRequestInProgress(false);
                    if (startRealOnSuccess && realNavigationRequested) {
                        realRouteRequestInProgress = false;
                        stopRealNavigation(false);
                        showStatus("Navigazione reale non avviata: impossibile ricalcolare "
                                + "il percorso. Verifica rete e destinazione.");
                        return;
                    }
                    showStatus(exception.getMessage() == null
                            ? "Errore durante il calcolo del percorso."
                            : exception.getMessage());
                });
            }
        });
    }

    private boolean displayRoute(LatLng origin, LatLng target, RouteClient.RouteData route,
            boolean fromAddresses) {
        stopSimulationForNewRoute();
        manualRouteActive = fromAddresses;
        currentPosition = origin;
        destination = target;
        routePoints = new ArrayList<>(route.points);
        routeManeuvers = new ArrayList<>(route.maneuvers);
        turnAlertTracker = new TurnAlertTracker(routeManeuvers);
        cancelPendingTurnBeeps();
        routeLengthMeters = RouteSimulation.totalDistanceMeters(routePoints);
        simulationDistanceMeters = 0.0;
        realRouteProgressMeters = 0.0;
        if (turnAlertView != null) {
            turnAlertView.setText("");
            turnAlertView.setVisibility(View.GONE);
        }
        simulationControlsPanel.setVisibility(
                routeLengthMeters > 0.0 ? View.VISIBLE : View.GONE);
        updateRouteLine();
        updateDestinationMarker(target);
        if (routeLengthMeters > 0) {
            RouteSimulation.Sample start = RouteSimulation.sample(routePoints, 0.0);
            vehicleHeadingDegrees = start.bearingDegrees;
            hasVehicleHeading = true;
            updateVehicleMarker(start.point, start.bearingDegrees);
            simulationButton.setEnabled(true);
            finishSimulationButton.setEnabled(true);
        } else {
            simulationButton.setEnabled(false);
            finishSimulationButton.setEnabled(false);
            updateVehicleMarker(origin, vehicleHeadingDegrees);
        }
        if (mapLibreMap != null && routeLengthMeters > 0.0) {
            List<Point> routeCoordinates = new ArrayList<>(routePoints.size());
            for (LatLng point : routePoints) {
                routeCoordinates.add(Point.fromLngLat(point.getLongitude(), point.getLatitude()));
            }
            CameraPosition overview = mapLibreMap.getCameraForGeometry(
                    LineString.fromLngLats(routeCoordinates)
            );
            mapLibreMap.setCameraPosition(new CameraPosition.Builder(overview)
                    .tilt(0.0)
                    .bearing(0.0)
                    .build());
        } else if (mapLibreMap != null) {
            mapLibreMap.setCameraPosition(planningCamera(origin, 14.0));
        }
        updateNavigationControlState();
        return routeLengthMeters > 0.0;
    }

    private void updateRouteLine() {
        if (routeSource == null) {
            return;
        }
        if (routePoints.size() < 2) {
            routeSource.setGeoJson(FeatureCollection.fromFeatures(new Feature[0]));
            return;
        }
        List<Point> routeCoordinates = new ArrayList<>(routePoints.size());
        for (LatLng point : routePoints) {
            routeCoordinates.add(Point.fromLngLat(point.getLongitude(), point.getLatitude()));
        }
        routeSource.setGeoJson(Feature.fromGeometry(LineString.fromLngLats(routeCoordinates)));
    }

    private CameraPosition planningCamera(LatLng target, double zoom) {
        return NavigationCamera.overview(target, zoom);
    }

    private void updateNavigationCamera(LatLng target, float bearing, boolean animate) {
        if (mapLibreMap == null) {
            return;
        }
        CameraPosition camera = NavigationCamera.following(target, bearing);
        if (animate) {
            mapLibreMap.animateCamera(
                    org.maplibre.android.camera.CameraUpdateFactory.newCameraPosition(camera), 450
            );
        } else {
            mapLibreMap.setCameraPosition(camera);
        }
    }

    private void restorePlanningCamera(LatLng target, boolean animate) {
        if (mapLibreMap == null || target == null) {
            return;
        }
        CameraPosition camera = planningCamera(target, 15.5);
        if (animate) {
            mapLibreMap.animateCamera(
                    org.maplibre.android.camera.CameraUpdateFactory.newCameraPosition(camera), 450
            );
        } else {
            mapLibreMap.setCameraPosition(camera);
        }
    }

    private void setRouteRequestInProgress(boolean inProgress) {
        routeRequestInProgress = inProgress;
        if (inProgress) {
            if (simulationRunning) {
                pauseSimulation(false);
            }
        }
        updateNavigationControlState();
    }

    private void updateNavigationControlState() {
        if (simulationButton == null) {
            return;
        }
        boolean hasRoute = routeLengthMeters > 0.0 && routePoints.size() >= 2;
        boolean hasDestination = destination != null;
        boolean canCancelRealNavigation = realNavigationRequested;
        boolean canStartRealNavigation = hasDestination && !routeRequestInProgress
                && !realNavigationActive;
        routeButton.setEnabled(!routeRequestInProgress && !realNavigationRequested);
        addressRouteButton.setEnabled(!routeRequestInProgress && !realNavigationRequested);
        simulationButton.setEnabled(hasRoute && !routeRequestInProgress
                && !realNavigationRequested);
        realNavigationButton.setEnabled(canCancelRealNavigation || canStartRealNavigation);
        realNavigationButton.setText(realNavigationActive
                ? R.string.stop_real_navigation
                : realNavigationRequested ? R.string.cancel_real_navigation
                        : R.string.start_real_navigation);
        finishSimulationButton.setEnabled(
                (hasRoute && !routeRequestInProgress) || canCancelRealNavigation);
        simulationControlsPanel.setVisibility(
                hasRoute || hasDestination || realNavigationRequested
                        ? View.VISIBLE : View.GONE);
        updateNavigationPresentation();
    }

    private void toggleSimulation() {
        if (realNavigationRequested) {
            showStatus("Termina prima la navigazione reale per avviare la simulazione.");
            return;
        }
        if (routePoints.size() < 2 || routeLengthMeters <= 0.0) {
            showStatus("Calcola prima un percorso da GPS e mappa oppure dagli indirizzi.");
            return;
        }
        if (simulationRunning) {
            pauseSimulation(true);
            return;
        }
        if (simulationDistanceMeters >= routeLengthMeters) {
            simulationDistanceMeters = 0.0;
            turnAlertTracker = new TurnAlertTracker(routeManeuvers);
        }
        simulationOverrideActive = true;
        simulationRunning = true;
        prepareTurnAlertMode();
        lastSimulationFrameTime = SystemClock.elapsedRealtime();
        RouteSimulation.Sample sample = RouteSimulation.sample(
                routePoints, simulationDistanceMeters
        );
        currentPosition = sample.point;
        vehicleHeadingDegrees = sample.bearingDegrees;
        hasVehicleHeading = true;
        updateVehicleMarker(sample.point, sample.bearingDegrees);
        updateNavigationCamera(sample.point, sample.bearingDegrees, true);
        announceTurnAlerts(simulationDistanceMeters);
        simulationButton.setText(R.string.pause_simulation);
        finishSimulationButton.setEnabled(true);
        updateNavigationControlState();
        showStatus("Simulazione avviata a velocità costante; premi Pausa o Termina viaggio.");
        simulationHandler.postDelayed(simulationTick, SIMULATION_FRAME_INTERVAL_MS);
    }

    private void toggleRealNavigation() {
        if (realNavigationRequested) {
            stopRealNavigation(true);
            return;
        }
        if (destination == null) {
            showStatus("Seleziona prima una destinazione sulla mappa o calcola un percorso.");
            return;
        }
        if (simulationRunning) {
            pauseSimulation(false);
        }
        simulationOverrideActive = false;
        simulationDistanceMeters = 0.0;
        simulationButton.setText(R.string.start_simulation);
        realNavigationRequested = true;
        updateNavigationControlState();

        if (!hasLocationPermission()) {
            showStatus("Concedi il permesso di posizione per avviare la navigazione reale.");
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
            }, LOCATION_PERMISSION_REQUEST);
            return;
        }
        restartLocationUpdates();
        if (!hasRecentGpsFix()) {
            if (locationUpdatesStarted) {
                showStatus("Attendo un fix GPS/rete recente; la navigazione reale partirà "
                        + "quando la posizione sarà disponibile.");
            }
            return;
        }
        startRealNavigationFromFix();
    }

    private void startRealNavigationFromFix() {
        if (!realNavigationRequested || realNavigationActive || realRouteRequestInProgress) {
            return;
        }
        if (!hasLocationPermission()) {
            stopRealNavigation(false);
            showStatus("Navigazione reale non avviata: concedi il permesso posizione.");
            return;
        }
        if (!hasRecentGpsFix()) {
            if (locationUpdatesStarted) {
                showStatus("Attendo un fix GPS/rete recente per avviare la navigazione reale.");
            } else {
                showStatus("Fix GPS/rete non disponibile. Attiva la posizione e riprova.");
            }
            return;
        }
        if (destination == null) {
            stopRealNavigation(false);
            showStatus("Seleziona una destinazione prima di avviare la navigazione reale.");
            return;
        }

        currentPosition = gpsPosition;
        updateVehicleMarker(gpsPosition, vehicleHeadingDegrees);
        boolean hasRoute = routeLengthMeters > 0.0 && routePoints.size() >= 2;
        if (LiveNavigationRoutePolicy.shouldCalculateFromGps(hasRoute, manualRouteActive)) {
            showStatus(manualRouteActive
                    ? "La partenza del percorso era manuale: ricalcolo dalla posizione GPS "
                            + "reale alla destinazione selezionata…"
                    : "Calcolo il percorso dalla posizione GPS reale alla destinazione…");
            requestRoute(gpsPosition, destination, true);
            return;
        }
        startRealNavigationOnCurrentRoute();
    }

    private void startRealNavigationOnCurrentRoute() {
        if (!realNavigationRequested) {
            return;
        }
        if (!hasRecentGpsFix()) {
            realNavigationActive = false;
            realNavigationWaitingForFix = true;
            updateNavigationControlState();
            showStatus("Percorso pronto; attendo un fix GPS/rete recente per avviare "
                    + "la navigazione reale.");
            return;
        }
        realNavigationActive = true;
        realNavigationWaitingForFix = false;
        currentPosition = gpsPosition;
        realRouteProgressMeters = RouteProgress.nearestDistanceMeters(routePoints, gpsPosition);
        turnAlertTracker = new TurnAlertTracker(routeManeuvers);
        prepareTurnAlertMode();
        updateVehicleMarker(gpsPosition, vehicleHeadingDegrees);
        updateNavigationControlState();
        updateNavigationCamera(gpsPosition, vehicleHeadingDegrees, true);
        announceTurnAlerts(realRouteProgressMeters);
        showStatus("Navigazione reale attiva: posizione e direzione GPS in tempo reale. "
                + "Nessun ricalcolo automatico del percorso.");
    }

    private void stopRealNavigation(boolean showMessage) {
        if (!realNavigationRequested) {
            return;
        }
        boolean wasActive = realNavigationActive;
        boolean hadPendingRoute = realRouteRequestInProgress;
        realNavigationRequested = false;
        realNavigationActive = false;
        realNavigationWaitingForFix = false;
        realRouteRequestInProgress = false;
        routeRequestGeneration++;
        if (hadPendingRoute) {
            setRouteRequestInProgress(false);
        } else {
            updateNavigationControlState();
        }
        restartLocationUpdates();
        if (wasActive && gpsPosition != null) {
            currentPosition = gpsPosition;
            updateVehicleMarker(gpsPosition, vehicleHeadingDegrees);
            restorePlanningCamera(gpsPosition, true);
        }
        if (turnAlertView != null) {
            turnAlertView.setText("");
        }
        updateNavigationPresentation();
        if (showMessage) {
            showStatus("Navigazione reale terminata. Il GPS resta disponibile sulla mappa.");
        }
    }

    private void finishTrip() {
        if (realNavigationRequested) {
            stopRealNavigation(true);
        } else {
            finishSimulation();
        }
    }

    private void advanceSimulation() {
        if (!simulationRunning || isFinishing() || isDestroyed()) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        double elapsedSeconds = Math.max(0L, now - lastSimulationFrameTime) / 1000.0;
        lastSimulationFrameTime = now;
        simulationDistanceMeters += elapsedSeconds * SIMULATION_SPEED_METERS_PER_SECOND;

        if (simulationDistanceMeters >= routeLengthMeters) {
            simulationDistanceMeters = routeLengthMeters;
            simulationRunning = false;
            RouteSimulation.Sample arrival = RouteSimulation.sample(
                    routePoints, simulationDistanceMeters
            );
            currentPosition = arrival.point;
            vehicleHeadingDegrees = arrival.bearingDegrees;
            updateVehicleMarker(arrival.point, arrival.bearingDegrees);
            restorePlanningCamera(arrival.point, true);
            simulationButton.setText(R.string.restart_simulation);
            updateNavigationControlState();
            showStatus("Arrivo raggiunto. Puoi riavviare o terminare la simulazione.");
            return;
        }

        RouteSimulation.Sample sample = RouteSimulation.sample(
                routePoints, simulationDistanceMeters
        );
        announceTurnAlerts(simulationDistanceMeters);
        currentPosition = sample.point;
        vehicleHeadingDegrees = sample.bearingDegrees;
        updateVehicleMarker(sample.point, sample.bearingDegrees);
        updateNavigationCamera(sample.point, sample.bearingDegrees, false);
        simulationHandler.postDelayed(simulationTick, SIMULATION_FRAME_INTERVAL_MS);
    }

    private void pauseSimulation(boolean showMessage) {
        simulationHandler.removeCallbacks(simulationTick);
        simulationRunning = false;
        updateVehicleMarker(currentPosition, vehicleHeadingDegrees);
        restorePlanningCamera(currentPosition, true);
        simulationButton.setText(R.string.start_simulation);
        if (turnAlertView != null) {
            turnAlertView.setText("");
        }
        updateNavigationControlState();
        if (showMessage) {
            showStatus("Simulazione in pausa. Premi Avvia per riprendere da qui.");
        }
    }

    private void finishSimulation() {
        simulationHandler.removeCallbacks(simulationTick);
        simulationRunning = false;
        simulationOverrideActive = false;
        updateVehicleMarker(currentPosition, vehicleHeadingDegrees);
        restorePlanningCamera(currentPosition, true);
        simulationButton.setText(R.string.start_simulation);
        if (turnAlertView != null) {
            turnAlertView.setText("");
        }
        updateNavigationControlState();
        showStatus("Simulazione terminata. Il percorso resta disponibile.");
    }

    private void stopSimulationForNewRoute() {
        simulationHandler.removeCallbacks(simulationTick);
        simulationRunning = false;
        simulationOverrideActive = false;
        simulationDistanceMeters = 0.0;
        routeLengthMeters = 0.0;
        simulationButton.setText(R.string.start_simulation);
        simulationButton.setEnabled(false);
        finishSimulationButton.setEnabled(false);
        if (simulationControlsPanel != null) {
            simulationControlsPanel.setVisibility(View.GONE);
        }
    }

    private void openOsmCredits() {
        Intent intent = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://www.openstreetmap.org/copyright"));
        startActivity(intent);
    }

    private void prepareTurnAlertMode() {
        if (turnAlertView == null) {
            return;
        }
        turnAlertView.setText(routeManeuvers.isEmpty()
                ? "Nessuna istruzione di svolta disponibile per questo percorso."
                : "Avvisi di svolta attivi.");
        updateNavigationPresentation();
    }

    private void announceTurnAlerts(double progressMeters) {
        if (turnAlertTracker == null || turnAlertView == null) {
            return;
        }
        List<String> alerts = turnAlertTracker.update(progressMeters);
        if (alerts.isEmpty()) {
            return;
        }
        StringBuilder message = new StringBuilder();
        for (String alert : alerts) {
            if (message.length() > 0) {
                message.append('\n');
            }
            message.append(alert);
        }
        turnAlertView.setText(message);
        turnAlertView.setVisibility(View.VISIBLE);
        playTurnAlertBeeps(alerts.size());
    }

    private void playTurnAlertBeeps(int count) {
        cancelPendingTurnBeeps();
        if (turnAlertTone == null || count <= 0) {
            return;
        }
        int[] remaining = {count};
        pendingTurnBeeps = new Runnable() {
            @Override
            public void run() {
                if (turnAlertTone == null) {
                    pendingTurnBeeps = null;
                    return;
                }
                turnAlertTone.startTone(ToneGenerator.TONE_PROP_BEEP, 220);
                remaining[0]--;
                if (remaining[0] > 0) {
                    simulationHandler.postDelayed(this, 350);
                } else {
                    pendingTurnBeeps = null;
                }
            }
        };
        simulationHandler.post(pendingTurnBeeps);
    }

    private void cancelPendingTurnBeeps() {
        if (pendingTurnBeeps != null) {
            simulationHandler.removeCallbacks(pendingTurnBeeps);
            pendingTurnBeeps = null;
        }
    }

    private void showStatus(String message) {
        if (statusView != null) {
            statusView.setText(message);
        } else {
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
