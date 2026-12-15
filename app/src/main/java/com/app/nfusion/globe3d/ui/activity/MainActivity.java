package com.app.nfusion.globe3d.ui.activity;

import com.app.nfusion.globe3d.R;
import com.app.nfusion.globe3d.data.EclipseData;
import com.app.nfusion.globe3d.data.PlanetData;
import com.app.nfusion.globe3d.data.SolarSystemData;
import com.app.nfusion.globe3d.render.Renderer;
import com.app.nfusion.globe3d.ui.view.ContactTicksView;
import com.app.nfusion.globe3d.ui.view.MarkerView;
import com.app.nfusion.globe3d.ui.view.ParticleView;
import com.app.nfusion.globe3d.ui.view.SurfaceView;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.transition.ChangeBounds;
import android.transition.Fade;
import android.transition.TransitionManager;
import android.transition.TransitionSet;
import android.view.animation.Animation;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.Transformation;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.os.Debug;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.appcompat.widget.TooltipCompat;
import androidx.core.widget.TextViewCompat;
import androidx.core.graphics.Insets;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.ar.core.ArCoreApk;
import com.google.android.material.slider.Slider;

import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.Objects;
import java.util.function.Consumer;

public class MainActivity extends ComponentActivity {

    // Static constants
    private static final String PREFS_NAME = "data"; // SharedPreferences name
    private static final String KEY_LAUNCH_COUNT = "launchCount"; // Key for launch count
    private static final int MAX_HINT_SHOWS = 3; // Maximum times to show hint
    private static final int MENU_ANIM_DURATION = 150; // Duration of each menu item fade and slide in milliseconds
    private static final int MENU_ANIM_STAGGER = 20; // Delay between consecutive menu items in milliseconds
    private static final int MENU_SLIDE_DP = 8; // Distance each menu item slides in density-independent pixels
    private static final double[] TIME_RATES = {-100000.0, -10000.0, -1000.0, 1.0, 1000.0, 10000.0, 100000.0}; // Rates the rewind and fast-forward buttons step through
    private static final double LIVE_TOLERANCE_DAYS = 5.0 / 86400.0; // How close to the device clock the simulation must be to count as live
    private static final int QUIZ_LENGTH = 10; // Questions in one round of the quiz
    private static final int QUIZ_POINTS = 10; // Points for a correct answer
    private static final String KEY_QUIZ_BEST = "quizBest"; // Key for the best quiz score
    private static final String KEY_LAYER_ORBITS = "layerOrbits"; // Key for the orbits layer
    private static final String KEY_LAYER_BELT = "layerBelt"; // Key for the asteroid belt layer
    private static final String KEY_LAYER_COMETS = "layerComets"; // Key for the comets layer
    private static final String KEY_LAYER_MOONS = "layerMoons"; // Key for the moons layer
    private static final String KEY_LAYER_LABELS = "layerLabels"; // Key for the labels layer
    private static final String KEY_LAYER_ATMOSPHERE = "layerAtmosphere"; // Key for Earth's atmosphere glow layer
    private static final String KEY_LAYER_CLOUDS = "layerClouds"; // Key for Earth's clouds layer
    private static final String KEY_LAYER_CITY_LIGHTS = "layerCityLights"; // Key for Earth's city lights layer
    private static final String KEY_VENUS_CLOUDS = "venusClouds"; // Key for showing Venus's cloud layer instead of its surface

    // Final instance variables
    private final Handler handler = new Handler(Looper.getMainLooper()); // Updates UI on main thread
    private final Map<ImageView, Drawable> originalImageDrawables = new HashMap<>(); // Store original ImageView drawables

    // Private instance variables - UI components
    private View loadingScreen; // Loading screen overlay
    private ParticleView particleView; // Particle animation view
    private SurfaceView glSurfaceView; // OpenGL surface for 3D rendering
    private Renderer renderer; // Manages the 3D scene and rendering
    private TextView tvPlanetName; // Displays current planet name at top center
    private ImageButton btnMenu; // Menu button that expands and collapses the icon menu
    private LinearLayout menuContainer; // Container holding the icon-only menu buttons
    private final List<ImageButton> menuItems = new ArrayList<>(); // Menu buttons in display order
    private ImageButton btnInfo; // Planet info button at the top left
    private LinearLayout layersPanel; // Panel holding the layer toggles
    private TextView tvPlanetSubtitle; // Subtitle under the planet name
    private LinearLayout skyPanel; // Date panel of the Solar System view
    private TextView tvSkyDate; // Simulated date in the date panel
    private TextView tvSkyOffset; // Days from today in the date panel
    private TextView tvSliderToday; // Label of the start of the date slider
    private Slider skySlider; // Slider that sets the simulated date
    private LinearLayout quizPanel; // Card of the quiz
    private LinearLayout quizAnswers; // Holds the four answer rows of the quiz
    private TextView tvQuizProgress; // Question number of the quiz
    private TextView tvQuizScore; // Score and streak of the quiz
    private TextView tvQuizQuestion; // Text of the current question
    private TextView tvQuizExplanation; // Explanation shown after answering
    private TextView btnQuizNext; // Button that moves to the next question
    private final List<LinearLayout> quizRows = new ArrayList<>(); // Answer rows of the current question
    private final List<QuizQuestion> quizBank = new ArrayList<>(); // All bundled questions
    private List<Integer> quizRound = new ArrayList<>(); // Indexes of the questions of the current round
    private boolean quizActive = false; // Whether the quiz is open
    private boolean quizAnswered = false; // Whether the current question is answered
    private boolean quizFinished = false; // Whether the round is over and the result is shown
    private int quizIndex = 0; // Position of the current question in the round
    private int quizScore = 0; // Points of the current round
    private int quizStreak = 0; // Correct answers in a row
    private int quizTarget = SolarSystemData.EARTH; // Camera target of the planet the current question is about
    private LinearLayout planetCard; // Card with the quick facts of the focused body that expands into all its details
    private ScrollView cardScroll; // Scrolling area of the card
    private int infoExtraStart = 0; // Index of the first row in the card that only shows when the card is expanded
    private View cardButtons; // Row with the details and Show moons buttons
    private ValueAnimator infoAnimator; // Animation that expands the card
    private boolean infoOpen = false; // Whether the planet info card is open
    private boolean infoExpanded = false; // Whether the card is expanded into all the details
    private int infoTarget = Renderer.NO_BODY; // Camera target the info card is about
    private LinearLayout eclipsePanel; // Panel with the controls of the eclipse replay
    private TextView tvEclipseTitle; // Title of the eclipse panel
    private TextView tvEclipseTime; // Local time at the observer in the eclipse panel
    private TextView segmentEclipseSpace; // Segment that shows the eclipse from space
    private TextView segmentEclipseGround; // Segment that shows the eclipse from the ground
    private Slider eclipseSlider; // Scrubber of the eclipse replay
    private ContactTicksView contactTicks; // Labels of the contacts under the scrubber
    private ImageButton btnEclipsePlay; // Play and pause button of the eclipse replay
    private List<EclipseData> eclipses = new ArrayList<>(); // Total eclipses bundled with the app, in date order
    private final List<Integer> eclipseYears = new ArrayList<>(); // Distinct years that have a total eclipse, in order
    private final List<Integer> eclipseYearStart = new ArrayList<>(); // Index of the first eclipse of each year in the list
    private boolean eclipseLoading = false; // Whether the eclipses are being read in the background
    private boolean eclipseYearUpdating = false; // Whether the code, not the user, is moving the year slider
    private LinearLayout eclipseTimeline; // Timeline above the eclipse panel to move through the years
    private TextView tvEclipseYear; // Year of the eclipse being replayed
    private TextView tvEclipseYearDetail; // Countries of the total eclipses of that year
    private Slider eclipseYearSlider; // Slider that moves through the years
    private Boolean lastPaused = null; // Pause state at the last check, null before the first check
    private boolean eclipseActive = false; // Whether the eclipse replay is open
    private boolean eclipseSliderTouched = false; // Whether the user is dragging the eclipse scrubber
    private int eclipseIndex = 0; // Index of the eclipse being replayed
    private double eclipseStartHours; // Start of the replay in hours UT on the eclipse day
    private double eclipseEndHours; // End of the replay in hours UT on the eclipse day
    private double savedJulianDate; // Simulated date to restore when the replay ends
    private double savedTimeRate; // Rate to restore when the replay ends
    private boolean savedPaused; // Pause state to restore when the replay ends
    private LinearLayout timePanel; // Panel with the clock and the time controls
    private TextView tvTime; // UTC time of the simulated date
    private TextView tvTimeStatus; // Date and speed of the simulation
    private ImageButton btnTimePlay; // Play and pause button of the time controls
    private TextView segmentSpeed1000; // Segment that sets the speed to 1,000x
    private TextView segmentSpeed10000; // Segment that sets the speed to 10,000x
    private TextView segmentSpeed100000; // Segment that sets the speed to 100,000x
    private TextView segmentLive; // Segment that sets the simulation to the device clock
    private final DateFormat utcTimeFormat = new SimpleDateFormat("HH:mm:ss", Locale.US); // Format of the UTC time
    private final DateFormat utcDateFormat = new SimpleDateFormat("d MMM yyyy", Locale.getDefault()); // Format of the UTC date
    private LinearLayout moonsPanel; // Panel of the moons view with one chip per moon
    private LinearLayout moonChips; // Row holding the moon chips
    private final List<TextView> moonChipViews = new ArrayList<>(); // Chip of each moon of the framed planet
    private int moonsShownPlanet = Renderer.NO_BODY; // Planet whose moons panel is shown
    private int layersTarget = Renderer.NO_BODY; // Camera target the layers panel was built for
    private final DateFormat dateFormat = new SimpleDateFormat("d MMM yyyy", Locale.getDefault()); // Format of the dates shown in the UI
    private TextView tvPerformanceInfo; // Shows FPS, triangle count, and memory usage
    private LinearLayout swipeHintContainer; // Container for swipe hint message
    private TextView tvSwipeHint; // Text view for swipe hint
    private ImageView icArrowLeftHint; // Left arrow icon
    private ImageView icArrowRightHint; // Right arrow icon

    // Private instance variables - state
    private boolean performanceInfoVisible = false; // Tracks if performance info is shown
    private boolean hintShownThisSession = false; // Whether hint has been shown in this session
    private boolean menuExpanded = false; // Tracks if the icon menu is expanded
    private boolean skyShown = false; // Tracks if the Solar System view UI is shown
    private static final long DATE_STEP_REPEAT_MILLIS = 60; // Time between day steps while a date button is held
    private int skySliderMinDays; // Start of the date slider in days from today (1 January 1990)
    private int skySliderMaxDays; // End of the date slider in days from today (31 December 2040)
    private boolean skySliderTouched = false; // Whether the user is dragging the date slider

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        setupEdgeToEdge();

        // Increment launch count
        incrementLaunchCount();

        // Initialize loading screen
        loadingScreen = findViewById(R.id.loading_screen_container);
        particleView = findViewById(R.id.particle_view);
        if (particleView != null) {
            particleView.startAnimation();
        }

        // Initialize OpenGL surface view and renderer
        glSurfaceView = findViewById(R.id.gl_surface_view);

        // Set swipe listener to hide hint when user swipes
        glSurfaceView.setSwipeListener(this::hideSwipeHint);

        // Set loading callback after view is fully initialized
        // Post to ensure renderer is ready
        glSurfaceView.post(() -> {
            renderer = (Renderer) glSurfaceView.getRenderer();
            if (renderer != null) {
                applyLayerPreferences();
                renderer.setEclipseSwipeListener(this::cycleEclipse);
                renderer.setLoadingCallback(() -> {
                    // Hide loading screen with fade animation
                    if (loadingScreen != null) {
                        loadingScreen.animate()
                                .alpha(0.0f)
                                .setDuration(500)
                                .withEndAction(() -> {
                                    loadingScreen.setVisibility(View.GONE);
                                    if (particleView != null) {
                                        particleView.stopAnimation();
                                    }
                                    // Start drawing the body markers and names
                                    MarkerView markerView = findViewById(R.id.marker_view);
                                    markerView.setRenderer(renderer);
                                    // Show UI elements after loading completes
                                    if (tvPlanetName != null) {
                                        tvPlanetName.setVisibility(View.VISIBLE);
                                    }
                                    if (btnMenu != null) {
                                        btnMenu.setVisibility(View.VISIBLE);
                                    }
                                    if (btnInfo != null) {
                                        btnInfo.setVisibility(View.VISIBLE);
                                    }
                                    // Check if we should show hint after loading completes
                                    checkAndShowHint();
                                })
                                .start();
                    }
                });
            }
        });

        // Initialize UI components
        tvPlanetName = findViewById(R.id.tv_planet_name);
        btnMenu = findViewById(R.id.btn_menu);
        menuContainer = findViewById(R.id.menu_container);
        btnInfo = findViewById(R.id.btn_info);
        layersPanel = findViewById(R.id.layers_panel);
        tvPlanetSubtitle = findViewById(R.id.tv_planet_subtitle);

        // The title takes the height of its text, whatever its size, and is centered on the top buttons
        View titleContainer = findViewById(R.id.title_container);
        Runnable centerTitle = () -> titleContainer.setTranslationY((btnInfo.getHeight() - titleContainer.getHeight()) / 2.0f);
        titleContainer.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> centerTitle.run());
        btnInfo.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> centerTitle.run());
        skyPanel = findViewById(R.id.sky_panel);
        tvSkyDate = findViewById(R.id.tv_sky_date);
        tvSkyOffset = findViewById(R.id.tv_sky_offset);
        tvSliderToday = findViewById(R.id.tv_slider_today);
        skySlider = findViewById(R.id.slider_sky);
        planetCard = findViewById(R.id.planet_card);
        timePanel = findViewById(R.id.time_panel);
        eclipsePanel = findViewById(R.id.eclipse_panel);
        moonsPanel = findViewById(R.id.moons_panel);
        moonChips = findViewById(R.id.moon_chips);
        ((TextView) findViewById(R.id.tv_moons_hint)).setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_touch, 0, 0, 0);
        tvPerformanceInfo = findViewById(R.id.tv_performance_info);
        swipeHintContainer = findViewById(R.id.swipe_hint_container);
        tvSwipeHint = findViewById(R.id.tv_swipe_hint);
        icArrowLeftHint = findViewById(R.id.ic_arrow_left_hint);
        icArrowRightHint = findViewById(R.id.ic_arrow_right_hint);

        // Hide UI elements during loading
        tvPlanetName.setVisibility(View.GONE);
        btnMenu.setVisibility(View.GONE);
        btnInfo.setVisibility(View.GONE);

        // Update planet name periodically
        handler.post(updatePlanetNameRunnable);

        // Set up the date panel of the Solar System view, the time controls and the planet card
        setupSkyPanel();
        setupTimePanel();
        setupEclipsePanel();
        setupPlanetCard();
        setupQuiz();

        // Set up the icon menu and collapse it when the 3D view is tapped
        setupMenu();
        glSurfaceView.setTapListener(this::onViewTapped);

        // Handle the back gesture to close the menu or dialog before leaving
        setupBackHandling();

        // Info button opens the planet info card, or closes it when it is open
        btnInfo.setOnClickListener(v -> {
            collapseMenu();
            if (infoOpen) {
                closePanels();
            } else {
                openInfo();
            }
        });
    }

    // Set up the menu button, the icon-only menu items, their tooltips and their click listeners
    private void setupMenu() {
        menuItems.add(findViewById(R.id.btn_menu_solar_system));
        menuItems.add(findViewById(R.id.btn_menu_time));
        menuItems.add(findViewById(R.id.btn_menu_layers));
        menuItems.add(findViewById(R.id.btn_menu_eclipse));
        menuItems.add(findViewById(R.id.btn_menu_ar));
        menuItems.add(findViewById(R.id.btn_menu_quiz));

        // Icons are black on a selected (white) button and white otherwise
        btnMenu.setImageTintList(getColorStateList(R.color.tint_on_selected));
        TooltipCompat.setTooltipText(btnMenu, getString(R.string.menu_open));
        for (ImageButton item : menuItems) {
            item.setImageTintList(getColorStateList(R.color.tint_on_selected));
            TooltipCompat.setTooltipText(item, item.getContentDescription());
        }

        // The AR item stays hidden until ARCore is known to be supported
        menuItems.get(4).setVisibility(View.GONE);
        checkArAvailability();

        // Menu button click listener
        btnMenu.setOnClickListener(v -> {
            if (menuExpanded) {
                collapseMenu();
            } else {
                expandMenu();
            }
        });

        // Solar System menu item flies the camera out to the view of the whole system
        menuItems.get(0).setOnClickListener(v -> {
            collapseMenu();
            closePanels();
            glSurfaceView.queueEvent(() -> renderer.flyTo(SolarSystemData.SOLAR_SYSTEM));
        });

        // Time menu item click listener
        menuItems.get(1).setOnClickListener(v -> {
            collapseMenu();
            if (timePanel.getVisibility() == View.VISIBLE) {
                timePanel.setVisibility(View.GONE);
            } else {
                closePanels();
                hideSwipeHint(); // The hint would overlap the bottom panel
                timePanel.setVisibility(View.VISIBLE);
            }
        });

        // Layers menu item click listener
        menuItems.get(2).setOnClickListener(v -> {
            collapseMenu();
            if (layersPanel.getVisibility() == View.VISIBLE) {
                layersPanel.setVisibility(View.GONE);
            } else {
                closePanels();
                hideSwipeHint(); // The hint would overlap the bottom panel
                rebuildLayersPanel();
                layersPanel.setVisibility(View.VISIBLE);
            }
        });

        // Eclipse menu item click listener
        menuItems.get(3).setOnClickListener(v -> {
            collapseMenu();
            if (eclipseActive) {
                stopEclipse();
            } else {
                startEclipse();
            }
        });

        // AR menu item opens the AR view, which offers the ARCore install prompt when ARCore is missing
        menuItems.get(4).setOnClickListener(v -> {
            collapseMenu();
            startActivity(new Intent(this, ArActivity.class));
        });

        // Quiz menu item starts the quiz, or ends it when it is running
        menuItems.get(5).setOnClickListener(v -> {
            collapseMenu();
            if (quizActive) {
                closePanels();
            } else {
                startQuiz();
            }
        });
    }

    // Set up the Now chip and the slider that sets the simulated date
    private void setupSkyPanel() {
        // The slider covers 1990 to 2040, as days before and after today
        double todayJulianDate = SolarSystemData.julianDateFromMillis(System.currentTimeMillis());
        skySliderMinDays = (int) Math.ceil(SolarSystemData.julianDateFromMillis(SolarSystemData.MIN_MILLIS) - todayJulianDate);
        skySliderMaxDays = (int) Math.floor(SolarSystemData.julianDateFromMillis(SolarSystemData.MAX_MILLIS) - todayJulianDate);
        skySlider.setValueFrom(skySliderMinDays);
        skySlider.setValueTo(skySliderMaxDays);

        // Now chip resets the simulated date to the device clock
        findViewById(R.id.chip_now).setOnClickListener(v -> {
            if (renderer != null) {
                renderer.animateToNow();
                handler.post(dateGlideRunnable);
            }
        });

        // The minus and plus buttons step the date by a day, holding one keeps stepping
        setupDateStepButton(findViewById(R.id.btn_date_minus), -1.0);
        setupDateStepButton(findViewById(R.id.btn_date_plus), 1.0);

        // Dragging the slider sets the simulated date to today plus the chosen days
        skySlider.addOnChangeListener((slider, value, fromUser) -> {
            if (fromUser && renderer != null) {
                renderer.setJulianDate(SolarSystemData.julianDateFromMillis(System.currentTimeMillis()) + value);
            }
        });
        skySlider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
                skySliderTouched = true;
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                skySliderTouched = false;
            }
        });
    }

    // Make a button move the simulated date by the given days, once on a tap and repeatedly while it is held
    @SuppressLint("ClickableViewAccessibility") // The touch listener only stops the repeating, taps still go through
    private void setupDateStepButton(View button, double days) {
        Runnable[] repeat = new Runnable[1];
        repeat[0] = () -> {
            stepDate(days);
            handler.postDelayed(repeat[0], DATE_STEP_REPEAT_MILLIS);
        };
        button.setOnClickListener(v -> stepDate(days));
        button.setOnLongClickListener(v -> {
            handler.post(repeat[0]);
            return true;
        });
        button.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                handler.removeCallbacks(repeat[0]);
            }
            return false;
        });
    }

    // Move the simulated date by days, a running glide to the current time is cancelled
    private void stepDate(double days) {
        if (renderer != null) {
            renderer.setJulianDate(renderer.getJulianDate() + days);
        }
    }

    // Set up the transport buttons and the speed segments of the time controls
    private void setupTimePanel() {
        ImageButton rewind = findViewById(R.id.btn_time_rewind);
        ImageButton forward = findViewById(R.id.btn_time_forward);
        btnTimePlay = findViewById(R.id.btn_time_play);
        segmentSpeed1000 = findViewById(R.id.seg_speed_1000);
        segmentSpeed10000 = findViewById(R.id.seg_speed_10000);
        segmentSpeed100000 = findViewById(R.id.seg_speed_100000);
        segmentLive = findViewById(R.id.seg_speed_live);
        tvTime = findViewById(R.id.tv_time);
        tvTimeStatus = findViewById(R.id.tv_time_status);
        utcTimeFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
        utcDateFormat.setTimeZone(TimeZone.getTimeZone("UTC"));

        // Icons are black on a selected (white) button and white otherwise
        for (ImageButton button : new ImageButton[]{rewind, forward, btnTimePlay}) {
            button.setImageTintList(getColorStateList(R.color.tint_on_selected));
        }

        // Rewind and fast-forward step through the rates, rewind can go negative
        rewind.setOnClickListener(v -> stepTimeRate(-1));
        forward.setOnClickListener(v -> stepTimeRate(1));
        btnTimePlay.setOnClickListener(v -> renderer.setPaused(!renderer.isPaused()));
        segmentSpeed1000.setOnClickListener(v -> setTimeRate(1000.0));
        segmentSpeed10000.setOnClickListener(v -> setTimeRate(10000.0));
        segmentSpeed100000.setOnClickListener(v -> setTimeRate(100000.0));

        segmentLive.setOnClickListener(v -> goLive());
    }

    // Live sets the rate to 1 and the date to now, it is the 1x step of the rate list
    private void goLive() {
        renderer.animateToNow();
        handler.post(dateGlideRunnable);
        setTimeRate(1.0);
    }

    // Set up the view choice, the scrubber and the replay and play buttons of the eclipse replay
    private void setupEclipsePanel() {
        tvEclipseTitle = findViewById(R.id.tv_eclipse_title);
        tvEclipseTime = findViewById(R.id.tv_eclipse_time);
        segmentEclipseSpace = findViewById(R.id.seg_eclipse_space);
        segmentEclipseGround = findViewById(R.id.seg_eclipse_ground);
        eclipseSlider = findViewById(R.id.slider_eclipse);
        contactTicks = findViewById(R.id.contact_ticks);
        btnEclipsePlay = findViewById(R.id.btn_eclipse_play);
        ImageButton replay = findViewById(R.id.btn_eclipse_replay);
        replay.setImageTintList(getColorStateList(R.color.tint_on_selected));
        btnEclipsePlay.setImageTintList(getColorStateList(R.color.tint_on_selected));

        // Timeline of the years above the panel
        eclipseTimeline = findViewById(R.id.eclipse_timeline);
        tvEclipseYear = findViewById(R.id.tv_eclipse_year);
        tvEclipseYearDetail = findViewById(R.id.tv_eclipse_year_detail);
        eclipseYearSlider = findViewById(R.id.slider_eclipse_year);
        ImageButton previous = findViewById(R.id.btn_eclipse_prev);
        ImageButton next = findViewById(R.id.btn_eclipse_next);
        previous.setImageTintList(getColorStateList(R.color.tint_on_selected));
        next.setImageTintList(getColorStateList(R.color.tint_on_selected));
        previous.setOnClickListener(v -> cycleEclipse(false));
        next.setOnClickListener(v -> cycleEclipse(true));
        eclipseYearSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (!fromUser || eclipseYearUpdating || !eclipseActive || eclipseYears.isEmpty()) return;
            int position = Math.clamp(Math.round(value), 0, eclipseYears.size() - 1);
            // Stay on the eclipse when it already is in the year
            if (eclipses.get(eclipseIndex).utYear != eclipseYears.get(position)) {
                eclipseIndex = eclipseYearStart.get(position);
                configureEclipse(eclipseIndex);
            }
        });

        segmentEclipseSpace.setOnClickListener(v -> renderer.setEclipse(eclipses.get(eclipseIndex), false));
        segmentEclipseGround.setOnClickListener(v -> renderer.setEclipse(eclipses.get(eclipseIndex), true));
        replay.setOnClickListener(v -> replayEclipse());
        btnEclipsePlay.setOnClickListener(v -> {
            if (eclipseIsAtEnd()) {
                replayEclipse();
            } else {
                renderer.setPaused(!renderer.isPaused());
            }
        });

        // Scrubbing pauses the replay and sets the simulated time
        eclipseSlider.addOnChangeListener((slider, value, fromUser) -> {
            if (fromUser && eclipseActive) {
                renderer.setPaused(true);
                double hours = eclipseStartHours + (eclipseEndHours - eclipseStartHours) * value / 1000.0;
                renderer.setJulianDate(eclipses.get(eclipseIndex).julianDateOfHours(hours));
            }
        });
        eclipseSlider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
            @Override
            public void onStartTrackingTouch(@NonNull Slider slider) {
                eclipseSliderTouched = true;
            }

            @Override
            public void onStopTrackingTouch(@NonNull Slider slider) {
                eclipseSliderTouched = false;
            }
        });
    }

    // Read every total eclipse in the background, then open the replay, the list has about 3,700 eclipses
    private void loadEclipses() {
        if (eclipseLoading) return;
        eclipseLoading = true;
        new Thread(() -> {
            List<EclipseData> loaded = EclipseData.loadAll(this);
            loaded.sort(Comparator.comparingDouble(EclipseData::getGreatestJulianDate));
            runOnUiThread(() -> {
                eclipseLoading = false;
                if (loaded.isEmpty()) return;
                eclipses = loaded;
                eclipseYears.clear();
                eclipseYearStart.clear();
                for (int i = 0; i < eclipses.size(); i++) {
                    int year = eclipses.get(i).utYear;
                    if (i == 0 || eclipses.get(i - 1).utYear != year) {
                        eclipseYears.add(year);
                        eclipseYearStart.add(i);
                    }
                }
                eclipseYearSlider.setValueFrom(0.0f);
                eclipseYearSlider.setValueTo(Math.max(1, eclipseYears.size() - 1));
                startEclipse();
            });
        }).start();
    }

    // Open the replay with the eclipse nearest to the simulated date, the simulated time is restored when it ends
    private void startEclipse() {
        if (renderer == null) return;
        if (eclipses.isEmpty()) {
            loadEclipses();
            return;
        }
        closePanels();
        hideSwipeHint(); // The hint would overlap the bottom panel
        savedJulianDate = renderer.getJulianDate();
        savedTimeRate = renderer.getTimeRate();
        savedPaused = renderer.isPaused();
        eclipseActive = true;

        // Start with the eclipse nearest to the simulated date
        eclipseIndex = 0;
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < eclipses.size(); i++) {
            double distance = Math.abs(eclipses.get(i).getGreatestJulianDate() - savedJulianDate);
            if (distance < nearest) {
                nearest = distance;
                eclipseIndex = i;
            }
        }
        eclipsePanel.setVisibility(View.VISIBLE);
        eclipseTimeline.setVisibility(View.VISIBLE);
        configureEclipse(eclipseIndex);
    }

    // Close the eclipse replay and put the simulated time back
    private void stopEclipse() {
        if (!eclipseActive) return;
        eclipseActive = false;
        eclipsePanel.setVisibility(View.GONE);
        eclipseTimeline.setVisibility(View.GONE);
        renderer.setEclipse(null, false);
        renderer.setEclipseSites(new double[0]);
        renderer.setJulianDate(savedJulianDate);
        renderer.setTimeRate(savedTimeRate);
        renderer.setPaused(savedPaused);
        ((MarkerView) findViewById(R.id.marker_view)).setSiteLabels(new String[0], "");
    }

    // Show another eclipse when the user swipes while the replay is open
    private void cycleEclipse(boolean forward) {
        if (!eclipseActive) return;
        eclipseIndex = (eclipseIndex + (forward ? 1 : eclipses.size() - 1)) % eclipses.size();
        configureEclipse(eclipseIndex);
    }

    // Set up the replay of an eclipse: the range of the scrubber, the contact labels and the texts
    private void configureEclipse(int index) {
        EclipseData data = eclipses.get(index);
        double first = data.getFirstContact();
        double fourth = data.getFourthContact();
        if (first == 0.0 || fourth == 0.0) {
            first = data.getMaximum() - 1.5;
            fourth = data.getMaximum() + 1.5;
        }
        double padding = (fourth - first) * 0.12;
        eclipseStartHours = first - padding;
        eclipseEndHours = fourth + padding;

        // Labels C1 to C4 at the positions of the contacts
        double[] contacts = {data.getFirstContact(), data.getSecondContact(), data.getThirdContact(), data.getFourthContact()};
        List<Float> fractions = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < contacts.length; i++) {
            if (contacts[i] != 0.0) {
                fractions.add((float) ((contacts[i] - eclipseStartHours) / (eclipseEndHours - eclipseStartHours)));
                labels.add("C" + (i + 1));
            }
        }
        float[] fractionArray = new float[fractions.size()];
        for (int i = 0; i < fractionArray.length; i++) {
            fractionArray[i] = fractions.get(i);
        }
        contactTicks.setTicks(fractionArray, labels.toArray(new String[0]));

        tvEclipseTitle.setText(getString(R.string.totality_over, data.observerName));
        segmentEclipseGround.setText(getString(R.string.from_place, data.observerName));

        // The country of this eclipse and the countries of the other eclipses of the same year get a dot on Earth
        List<String> names = new ArrayList<>();
        double[] sites = new double[Renderer.MARKER_SITE_COUNT * 2];
        names.add(data.observerName);
        sites[0] = data.observerLatitude;
        sites[1] = data.observerLongitude;
        for (int i = 0; i < eclipses.size() && names.size() < Renderer.MARKER_SITE_COUNT; i++) {
            EclipseData other = eclipses.get(i);
            if (i != index && other.utYear == data.utYear) {
                sites[names.size() * 2] = other.observerLatitude;
                sites[names.size() * 2 + 1] = other.observerLongitude;
                names.add(other.observerName);
            }
        }
        renderer.setEclipseSites(Arrays.copyOf(sites, names.size() * 2));
        ((MarkerView) findViewById(R.id.marker_view)).setSiteLabels(names.toArray(new String[0]), getString(R.string.path_of_totality));

        // The timeline shows the year and where the eclipses of that year are total
        int yearPosition = Math.max(0, eclipseYears.indexOf(data.utYear));
        eclipseYearUpdating = true;
        eclipseYearSlider.setValue(yearPosition);
        eclipseYearUpdating = false;
        tvEclipseYear.setText(EclipseData.formatYear(this, data.utYear));
        int yearEnd = yearPosition + 1 < eclipseYearStart.size() ? eclipseYearStart.get(yearPosition + 1) : eclipses.size();
        int yearCount = yearEnd - eclipseYearStart.get(yearPosition);
        tvEclipseYearDetail.setText(yearCount > 1
                ? getString(R.string.eclipse_year_count, yearCount, String.join(getString(R.string.list_separator), names))
                : getString(R.string.eclipse_year_detail, data.observerName));
        renderer.setEclipse(data, false);
        replayEclipse();
    }

    // Restart the replay from the beginning, taking about 30 seconds to play
    private void replayEclipse() {
        EclipseData data = eclipses.get(eclipseIndex);
        renderer.setJulianDate(data.julianDateOfHours(eclipseStartHours));
        renderer.setTimeRate((eclipseEndHours - eclipseStartHours) * 3600.0 / 30.0);
        renderer.setPaused(false);
    }

    // Whether the replay has reached its end
    private boolean eclipseIsAtEnd() {
        return eclipses.get(eclipseIndex).hoursOfJulianDate(renderer.getJulianDate()) >= eclipseEndHours - 0.0001;
    }

    // Keep the scrubber, the local time and the selected controls of the eclipse panel in sync
    private void updateEclipseUi() {
        if (!eclipseActive) return;
        EclipseData data = eclipses.get(eclipseIndex);
        double hours = data.hoursOfJulianDate(renderer.getJulianDate());

        // The replay stops at its end
        if (hours >= eclipseEndHours) {
            renderer.setPaused(true);
            renderer.setJulianDate(data.julianDateOfHours(eclipseEndHours));
            hours = eclipseEndHours;
        }
        if (!eclipseSliderTouched) {
            eclipseSlider.setValue(Math.clamp(Math.round((hours - eclipseStartHours) / (eclipseEndHours - eclipseStartHours) * 1000.0), 0, 1000));
        }

        // Local time at the observer
        long localMillis = SolarSystemData.millisFromJulianDate(data.julianDateOfHours(hours)) + data.timeZoneOffsetHours * 3600000L;
        tvEclipseTime.setText(getString(R.string.eclipse_local_time, utcTimeFormat.format(new Date(localMillis)), data.timeZoneLabel(this)));

        boolean paused = renderer.isPaused();
        btnEclipsePlay.setSelected(!paused);
        btnEclipsePlay.setImageResource(paused ? R.drawable.ic_play : R.drawable.ic_pause);
        segmentEclipseSpace.setSelected(!renderer.isEclipseGround());
        segmentEclipseGround.setSelected(renderer.isEclipseGround());
    }

    // Get the type and date of the eclipse being replayed as text such as Total solar eclipse · 12 Aug 2026
    private String getEclipseSubtitle() {
        EclipseData data = eclipses.get(eclipseIndex);
        return getString(R.string.eclipse_type_date, data.typeName(this), data.displayDate(this));
    }

    // Set the rate of the simulation clock and make sure it is running
    private void setTimeRate(double rate) {
        renderer.setTimeRate(rate);
        renderer.setPaused(false);
    }

    // Move the rate of the simulation clock one step up or down the rate list
    private void stepTimeRate(int direction) {
        double current = renderer.getTimeRate();
        int nearest = 0;
        for (int i = 1; i < TIME_RATES.length; i++) {
            if (Math.abs(TIME_RATES[i] - current) < Math.abs(TIME_RATES[nearest] - current)) {
                nearest = i;
            }
        }
        // A rate between two steps first moves to the step in the pressed direction
        int step = Math.clamp(nearest + direction, 0, TIME_RATES.length - 1);
        if (TIME_RATES[step] == 1.0) {
            goLive();
        } else {
            setTimeRate(TIME_RATES[step]);
        }
    }

    // Get a rate as text such as 100×, 10,000× or –100×
    private String formatRate(double rate) {
        String number = String.format(Locale.getDefault(), "%,.0f", Math.abs(rate));
        return getString(rate < 0 ? R.string.time_rate_backward : R.string.time_rate_forward, number);
    }

    // Keep the clock, the status text and the selected controls of the time panel in sync with the simulation
    private void updateTimeUi() {
        if (timePanel.getVisibility() != View.VISIBLE) return;

        double julianDate = renderer.getJulianDate();
        Date date = new Date(SolarSystemData.millisFromJulianDate(julianDate));
        boolean paused = renderer.isPaused();
        double rate = renderer.getTimeRate();
        tvTime.setText(utcTimeFormat.format(date));
        String dateText = utcDateFormat.format(date);
        tvTimeStatus.setText(paused ? getString(R.string.time_status_paused, dateText, getString(R.string.paused))
                : getString(R.string.time_status, dateText, formatRate(rate)));

        // The play button is white while time runs
        btnTimePlay.setSelected(!paused);
        btnTimePlay.setImageResource(paused ? R.drawable.ic_play : R.drawable.ic_pause);

        // One segment shows the current rate, Live when the simulation follows the device clock
        boolean live = rate == 1.0 && !paused
                && Math.abs(julianDate - SolarSystemData.julianDateFromMillis(System.currentTimeMillis())) < LIVE_TOLERANCE_DAYS;
        segmentLive.setSelected(live);
        // Running backwards highlights the same segment as running forwards at that speed
        segmentSpeed1000.setSelected(Math.abs(rate) == 1000.0);
        segmentSpeed10000.setSelected(Math.abs(rate) == 10000.0);
        segmentSpeed100000.setSelected(Math.abs(rate) == 100000.0);
    }

    // Whether a bottom feature panel is open, which takes the place of the panels tied to a view
    private boolean isFeaturePanelOpen() {
        return layersPanel.getVisibility() == View.VISIBLE || timePanel.getVisibility() == View.VISIBLE || infoOpen;
    }

    // Apply the saved layer toggles to the renderer
    private void applyLayerPreferences() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        renderer.setLayerOrbits(prefs.getBoolean(KEY_LAYER_ORBITS, true));
        renderer.setLayerBelt(prefs.getBoolean(KEY_LAYER_BELT, true));
        renderer.setLayerComets(prefs.getBoolean(KEY_LAYER_COMETS, true));
        renderer.setLayerMoons(prefs.getBoolean(KEY_LAYER_MOONS, true));
        renderer.setLayerLabels(prefs.getBoolean(KEY_LAYER_LABELS, true));
        renderer.setLayerAtmosphere(prefs.getBoolean(KEY_LAYER_ATMOSPHERE, true));
        renderer.setLayerClouds(prefs.getBoolean(KEY_LAYER_CLOUDS, true));
        renderer.setLayerCityLights(prefs.getBoolean(KEY_LAYER_CITY_LIGHTS, true));
        renderer.setVenusCloudsVisible(prefs.getBoolean(KEY_VENUS_CLOUDS, true));
    }

    // Rebuild the layers panel for the focused body: Earth, Venus and everything else have different toggles
    private void rebuildLayersPanel() {
        LinearLayout list = findViewById(R.id.layers_list);
        list.removeAllViews();
        int target = renderer.getCameraTarget();
        layersTarget = target;
        if (target == SolarSystemData.EARTH) {
            addLayerSwitch(list, R.string.layer_atmosphere_glow, KEY_LAYER_ATMOSPHERE, renderer::setLayerAtmosphere);
            addLayerSwitch(list, R.string.layer_clouds, KEY_LAYER_CLOUDS, renderer::setLayerClouds);
            addLayerSwitch(list, R.string.layer_city_lights, KEY_LAYER_CITY_LIGHTS, renderer::setLayerCityLights);
        } else if (target == SolarSystemData.VENUS) {
            addVenusLayers(list);
        } else {
            addLayerSwitch(list, R.string.layer_orbits, KEY_LAYER_ORBITS, renderer::setLayerOrbits);
            addLayerSwitch(list, R.string.layer_asteroid_belt, KEY_LAYER_BELT, renderer::setLayerBelt);
            addLayerSwitch(list, R.string.layer_comets, KEY_LAYER_COMETS, renderer::setLayerComets);
            addLayerSwitch(list, R.string.layer_moons, KEY_LAYER_MOONS, renderer::setLayerMoons);
            addLayerSwitch(list, R.string.layer_labels, KEY_LAYER_LABELS, renderer::setLayerLabels);
        }

        // The performance info is toggled here too, it is not saved
        MaterialSwitch performance = createSwitch(R.string.layer_performance);
        performance.setChecked(performanceInfoVisible);
        performance.setOnCheckedChangeListener((button, checked) -> setPerformanceVisible(checked));
        list.addView(performance);
    }

    // Create a white styled switch row with a bold label
    private MaterialSwitch createSwitch(int labelResource) {
        MaterialSwitch toggle = new MaterialSwitch(this);
        toggle.setText(labelResource);
        toggle.setTextColor(0xFFFFFFFF);
        toggle.setTextSize(16);
        toggle.setTypeface(null, android.graphics.Typeface.BOLD);
        toggle.setMinHeight((int) (48 * getResources().getDisplayMetrics().density));
        toggle.setThumbTintList(getColorStateList(R.color.switch_thumb));
        toggle.setTrackTintList(getColorStateList(R.color.switch_track));
        toggle.setTrackDecorationTintList(ColorStateList.valueOf(0x00000000));
        toggle.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return toggle;
    }

    // Add a saved layer toggle that applies its value to the renderer
    private void addLayerSwitch(LinearLayout parent, int labelResource, String key, Consumer<Boolean> apply) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        MaterialSwitch toggle = createSwitch(labelResource);
        toggle.setChecked(prefs.getBoolean(key, true));
        toggle.setOnCheckedChangeListener((button, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            apply.accept(checked);
        });
        parent.addView(toggle);
    }

    // Add the Venus layers: a Surface or Atmosphere segmented control and two info rows
    private void addVenusLayers(LinearLayout parent) {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        float density = getResources().getDisplayMetrics().density;

        LinearLayout segments = new LinearLayout(this);
        segments.setOrientation(LinearLayout.HORIZONTAL);
        TextView surface = createSegment(R.string.surface);
        TextView atmosphere = createSegment(R.string.atmosphere);
        boolean clouds = prefs.getBoolean(KEY_VENUS_CLOUDS, true);
        surface.setSelected(!clouds);
        atmosphere.setSelected(clouds);
        ((LinearLayout.LayoutParams) surface.getLayoutParams()).setMarginEnd((int) (4 * density));
        ((LinearLayout.LayoutParams) atmosphere.getLayoutParams()).setMarginStart((int) (4 * density));
        View.OnClickListener choose = v -> {
            boolean showClouds = v == atmosphere;
            surface.setSelected(!showClouds);
            atmosphere.setSelected(showClouds);
            prefs.edit().putBoolean(KEY_VENUS_CLOUDS, showClouds).apply();
            renderer.setVenusCloudsVisible(showClouds);
        };
        surface.setOnClickListener(choose);
        atmosphere.setOnClickListener(choose);
        segments.addView(surface);
        segments.addView(atmosphere);
        parent.addView(segments);

        // Atmospheric composition and surface pressure of Venus
        PlanetData venus = PlanetData.getVenus(this);
        Drawable boxBackground = Objects.requireNonNull(AppCompatResources.getDrawable(this, R.drawable.bg_info_box));
        addInfoRow(getString(R.string.label_atmospheric_composition), venus.atmosphericComposition, parent, boxBackground);
        addInfoRow(getString(R.string.label_surface_pressure), venus.surfacePressure, parent, boxBackground);
    }

    // Create one segment of a segmented control: white with black text when selected
    private TextView createSegment(int labelResource) {
        TextView segment = new TextView(this);
        segment.setText(labelResource);
        segment.setTextSize(16);
        segment.setTypeface(null, android.graphics.Typeface.BOLD);
        segment.setGravity(android.view.Gravity.CENTER);
        segment.setTextColor(getColorStateList(R.color.tint_on_selected));
        segment.setBackgroundResource(R.drawable.bg_chip_state);
        segment.setClickable(true);
        segment.setFocusable(true);
        segment.setLayoutParams(new LinearLayout.LayoutParams(0, (int) (48 * getResources().getDisplayMetrics().density), 1.0f));
        return segment;
    }

    // Show or hide the performance info and start or stop its updates
    private void setPerformanceVisible(boolean visible) {
        performanceInfoVisible = visible;
        tvPerformanceInfo.setVisibility(performanceInfoVisible ? View.VISIBLE : View.GONE);
        handler.removeCallbacks(updatePerformanceInfoRunnable); // Never run two update chains at once
        if (performanceInfoVisible) {
            handler.post(updatePerformanceInfoRunnable);
        }
    }

    // Handle a tap on the 3D view: a tap outside an open dialog dismisses it, otherwise the tap is left to the view to pause
    private boolean onViewTapped() {
        boolean consumed = false;
        if (menuExpanded) {
            collapseMenu();
            consumed = true;
        }
        if (isFeaturePanelOpen() || quizActive) {
            closePanels();
            consumed = true;
        }
        return consumed;
    }

    // Show the moons panel while a planet's moons are framed and keep the selected chip in sync
    private void updateMoonsUi() {
        int planet = renderer.getMoonsViewPlanet();
        if (planet != moonsShownPlanet) {
            moonsShownPlanet = planet;
            if (planet != Renderer.NO_BODY) {
                hideSwipeHint(); // The hint would overlap the bottom panel
                buildMoonChips(planet);
            }
        }

        // The layers panel takes the place of the moons panel while it is open
        moonsPanel.setVisibility(planet != Renderer.NO_BODY && !isFeaturePanelOpen() ? View.VISIBLE : View.GONE);
        if (planet == Renderer.NO_BODY) return;
        for (TextView chip : moonChipViews) {
            chip.setSelected((int) chip.getTag() == renderer.getCameraTarget());
        }
    }

    // Build one chip per moon of the planet, closest moon first, tapping a chip flies to that moon
    private void buildMoonChips(int planet) {
        moonChips.removeAllViews();
        moonChipViews.clear();
        float density = getResources().getDisplayMetrics().density;
        java.util.List<Integer> moons = new java.util.ArrayList<>();
        for (int moon = 0; moon < SolarSystemData.MOON_COUNT; moon++) {
            if (SolarSystemData.MOON_PARENT[moon] == planet) moons.add(moon);
        }
        moons.sort(java.util.Comparator.comparingDouble(moon -> SolarSystemData.MOON_DISTANCE_KM[moon]));

        // A few moons share the width, many moons keep their own width and the row scrolls
        boolean scrolling = moons.size() > 5;
        for (int moon : moons) {
            int target = SolarSystemData.MOON_FIRST + moon;
            TextView chip = createSegment(PlanetData.MOON_NAME_RESOURCES[moon]);
            chip.setTextSize(14);
            chip.setTag(target);
            chip.setOnClickListener(v -> glSurfaceView.queueEvent(() -> renderer.flyTo(target)));
            if (scrolling) {
                chip.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) (48 * density)));
                chip.setPadding((int) (16 * density), 0, (int) (16 * density), 0);
            }
            LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) chip.getLayoutParams();
            params.setMargins((int) (3 * density), 0, (int) (3 * density), 0);
            moonChips.addView(chip);
            moonChipViews.add(chip);
        }
    }

    // Update the subtitle under the planet name: the date, the moon count or the state of a layer
    private void updateSubtitle() {
        int target = renderer.getCameraTarget();
        String subtitle = null;
        if (eclipseActive) {
            subtitle = getEclipseSubtitle();
        } else if (target == SolarSystemData.SOLAR_SYSTEM) {
            subtitle = getString(R.string.positions_on_date,
                    dateFormat.format(new Date(SolarSystemData.millisFromJulianDate(renderer.getJulianDate()))));
        } else if (renderer.getMoonsViewPlanet() != Renderer.NO_BODY) {
            int count = SolarSystemData.moonCountOf(renderer.getMoonsViewPlanet());
            subtitle = count == 1 ? getString(R.string.major_moon_one) : getString(R.string.major_moons, count);
        } else if (layersPanel.getVisibility() == View.VISIBLE) {
            SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
            if (target == SolarSystemData.EARTH && prefs.getBoolean(KEY_LAYER_ATMOSPHERE, true)) {
                subtitle = getString(R.string.atmosphere_glow_on);
            } else if (target == SolarSystemData.VENUS && prefs.getBoolean(KEY_VENUS_CLOUDS, true)) {
                subtitle = getString(R.string.cloud_layer_on);
            }
        }
        if (subtitle == null) {
            tvPlanetSubtitle.setVisibility(View.GONE);
        } else {
            tvPlanetSubtitle.setVisibility(View.VISIBLE);
            if (!subtitle.contentEquals(tvPlanetSubtitle.getText())) {
                tvPlanetSubtitle.setText(subtitle);
            }
        }

        // The layers panel follows the focused body while it is open
        if (layersPanel.getVisibility() == View.VISIBLE && layersTarget != target) {
            rebuildLayersPanel();
        }
    }

    // Show the Solar System view UI while it is the camera target and keep its date texts in sync
    private void updateSkyUi() {
        boolean sky = renderer.getCameraTarget() == SolarSystemData.SOLAR_SYSTEM;
        if (sky != skyShown) {
            skyShown = sky;
            if (sky) {
                closePanels();
                hideSwipeHint(); // The hint would overlap the bottom panel
            }
        }

        // The layers panel takes the place of the date panel while it is open
        skyPanel.setVisibility(sky && !isFeaturePanelOpen() ? View.VISIBLE : View.GONE);
        if (!sky) return;

        double julianDate = renderer.getJulianDate();
        double todayJulianDate = SolarSystemData.julianDateFromMillis(System.currentTimeMillis());
        long days = Math.round(julianDate - todayJulianDate);
        String date = dateFormat.format(new Date(SolarSystemData.millisFromJulianDate(julianDate)));
        tvSkyDate.setText(date);
        tvSkyOffset.setText(days >= 0 ? getString(R.string.days_from_today, days)
                : getString(R.string.days_before_today, -days));
        tvSliderToday.setText(getString(R.string.slider_today, dateFormat.format(new Date())));
        if (!skySliderTouched) {
            skySlider.setValue(Math.clamp(days, skySliderMinDays, skySliderMaxDays));
        }
    }

    // Close every open feature panel so only one is open at a time
    private void closePanels() {
        layersPanel.setVisibility(View.GONE);
        timePanel.setVisibility(View.GONE);
        closeInfoCard();
        stopEclipse(); // Only one feature panel is open at a time
        stopQuiz();
    }

    // Hide the planet info card and put the 3D view back the way it was before it opened
    private void closeInfoCard() {
        if (infoAnimator != null) {
            infoAnimator.cancel();
        }
        planetCard.setVisibility(View.GONE);
        resetInfoCard();
        infoOpen = false;
        infoExpanded = false;
        updateFocus();
    }

    // Put the card back to its collapsed layout so it can be opened again
    private void resetInfoCard() {
        ViewGroup.LayoutParams params = cardScroll.getLayoutParams();
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        cardScroll.setLayoutParams(params);
        cardScroll.scrollTo(0, 0);
        cardButtons.setVisibility(View.VISIBLE);
        cardButtons.setAlpha(1.0f);
        planetCard.setTranslationY(0.0f);
        planetCard.setAlpha(1.0f);
    }

    // Move the planet to the top with a blurred, spinning view for the info card and the quiz, or put the view back
    private void updateFocus() {
        if (renderer == null) return;
        boolean info = infoOpen && !infoExpanded && renderer.getCameraTarget() != SolarSystemData.SOLAR_SYSTEM;
        boolean shifted = info || quizActive;
        glSurfaceView.queueEvent(() -> renderer.setPlanetFocus(shifted, info, info));
    }

    // Set up the planet card: its buttons and the swipe down gesture that dismisses it
    @SuppressLint("ClickableViewAccessibility") // The card only reacts to the dismiss drag, its buttons handle clicks
    private void setupPlanetCard() {
        TextView detailsButton = findViewById(R.id.btn_card_details);
        TextView moonsButton = findViewById(R.id.btn_card_moons);
        detailsButton.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_planet_info, 0, 0, 0);
        moonsButton.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_fly_to, 0, 0, 0);
        TextViewCompat.setCompoundDrawableTintList(moonsButton, ColorStateList.valueOf(0xFF000000)); // Black icon on the white button

        cardScroll = findViewById(R.id.card_scroll);
        cardButtons = findViewById(R.id.card_buttons);

        // Show moons frames the planet together with its moons
        moonsButton.setOnClickListener(v -> {
            int planet = infoTarget;
            closePanels();
            glSurfaceView.queueEvent(() -> renderer.setMoonsView(planet));
        });

        // All details puts the view back and expands the card into the full details
        detailsButton.setOnClickListener(v -> expandInfo());

        // Swiping the card down dismisses it
        final float[] downY = new float[1];
        planetCard.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                downY[0] = event.getRawY();
            } else if (action == MotionEvent.ACTION_MOVE) {
                v.setTranslationY(Math.max(0.0f, event.getRawY() - downY[0]));
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                if (v.getTranslationY() > v.getHeight() / 3.0f) {
                    v.animate().translationY(v.getHeight()).alpha(0.0f).setDuration(150)
                            .withEndAction(this::closePanels).start();
                } else {
                    v.animate().translationY(0.0f).setDuration(150).start();
                }
            } else {
                return false;
            }
            return true;
        });
    }

    // Open the planet info card of the focused body: its quick facts slide up while the planet moves to the top
    private void openInfo() {
        if (renderer == null) return;
        closePanels();
        hideSwipeHint(); // The hint would overlap the bottom card
        int target = renderer.getCameraTarget();
        PlanetData data = getPlanetData(target);
        ((TextView) findViewById(R.id.tv_card_name)).setText(renderer.getBodyName(target));

        // Quick facts section with four rows
        LinearLayout factsLayout = findViewById(R.id.card_facts_layout);
        factsLayout.removeAllViews();
        Drawable boxBackground = Objects.requireNonNull(AppCompatResources.getDrawable(this, R.drawable.bg_info_box));
        addSectionBox(getString(R.string.quick_facts), factsLayout, boxBackground);
        addInfoRow(getString(R.string.label_diameter), data.diameter, factsLayout, boxBackground);
        addInfoRow(getString(R.string.label_mass), data.mass, factsLayout, boxBackground);
        addInfoRow(getString(R.string.label_rotation_period), data.rotationPeriod, factsLayout, boxBackground);
        // A moon has no moons of its own, so the row only belongs to the Sun and the planets
        boolean isMoon = target == SolarSystemData.MOON || target >= SolarSystemData.MOON_FIRST;
        if (!isMoon) {
            addInfoRow(getString(R.string.label_number_of_moons), data.numberOfMoons, factsLayout, boxBackground);
        }

        // The rest of the details follow the same rows, they stay hidden until the card expands
        infoExtraStart = factsLayout.getChildCount();
        buildPlanetDetails(factsLayout, data);
        for (int i = infoExtraStart; i < factsLayout.getChildCount(); i++) {
            factsLayout.getChildAt(i).setVisibility(View.GONE);
        }

        // Only planets with major moons can show them
        findViewById(R.id.btn_card_moons).setVisibility(SolarSystemData.moonCountOf(target) > 0 ? View.VISIBLE : View.GONE);

        infoTarget = target;
        infoOpen = true;
        infoExpanded = false;
        planetCard.setAlpha(0.0f);
        planetCard.setTranslationY(MENU_SLIDE_DP * 8 * getResources().getDisplayMetrics().density);
        planetCard.setVisibility(View.VISIBLE);
        planetCard.animate().alpha(1.0f).translationY(0.0f).setDuration(250).start();
        updateFocus();
    }

    // Expand the card into all the details of the body: the view goes back to how it was and the card grows upwards
    private void expandInfo() {
        if (!infoOpen || infoExpanded) return;
        infoExpanded = true;
        updateFocus();

        // Swap the title to the information title and show the rest of the rows below the quick facts, which stay in place
        boolean isMoon = infoTarget == SolarSystemData.MOON || infoTarget >= SolarSystemData.MOON_FIRST;
        ((TextView) findViewById(R.id.tv_card_name)).setText(isMoon ? R.string.moon_information : R.string.planet_information);
        LinearLayout facts = findViewById(R.id.card_facts_layout);
        for (int i = infoExtraStart; i < facts.getChildCount(); i++) {
            facts.getChildAt(i).setVisibility(View.VISIBLE);
        }

        // The card grows to its full height while the buttons fade out
        int screenHeight = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? getWindowManager().getCurrentWindowMetrics().getBounds().height()
                : getResources().getDisplayMetrics().heightPixels;
        int startHeight = cardScroll.getHeight();
        int endHeight = (int) (screenHeight * 0.55f);
        infoAnimator = ValueAnimator.ofFloat(0.0f, 1.0f);
        infoAnimator.setDuration(380);
        infoAnimator.setInterpolator(new DecelerateInterpolator(1.6f));
        infoAnimator.addUpdateListener(animation -> {
            float fraction = (float) animation.getAnimatedValue();
            ViewGroup.LayoutParams params = cardScroll.getLayoutParams();
            params.height = (int) (startHeight + (endHeight - startHeight) * fraction);
            cardScroll.setLayoutParams(params);
            cardButtons.setAlpha(Math.clamp(1.0f - fraction * 2.5f, 0.0f, 1.0f));
        });
        infoAnimator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                cardButtons.setVisibility(View.GONE);
            }
        });
        infoAnimator.start();
    }

    // Close the info card when the camera leaves its body
    private void updateInfoUi() {
        if (infoOpen && renderer.getCameraTarget() != infoTarget) {
            closePanels();
        }
    }

    /**
     * @param planet      Name of the planet the question is about, the camera flies to it
     * @param question    Text of the question
     * @param options     The four answers
     * @param answer      Index of the correct answer
     * @param explanation One line that explains the answer
     */ // One multiple-choice question of the quiz
        private record QuizQuestion(String planet, String question, String[] options, int answer,
                                    String explanation) {
    }

    // Find the views of the quiz card and set up its buttons
    private void setupQuiz() {
        quizPanel = findViewById(R.id.quiz_panel);
        quizAnswers = findViewById(R.id.quiz_answers);
        tvQuizProgress = findViewById(R.id.tv_quiz_progress);
        tvQuizScore = findViewById(R.id.tv_quiz_score);
        tvQuizQuestion = findViewById(R.id.tv_quiz_question);
        tvQuizExplanation = findViewById(R.id.tv_quiz_explanation);
        btnQuizNext = findViewById(R.id.btn_quiz_next);
        tvQuizScore.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_star, 0, 0, 0);
        btnQuizNext.setOnClickListener(v -> {
            if (quizFinished) {
                startQuizRound();
            } else if (quizIndex + 1 < quizRound.size()) {
                quizIndex++;
                showQuizQuestion();
            } else {
                showQuizResult();
            }
        });
    }

    // Read the bundled questions the first time the quiz opens
    private void loadQuizQuestions() {
        if (!quizBank.isEmpty()) return;
        try (Reader reader = new InputStreamReader(getResources().openRawResource(R.raw.quiz), StandardCharsets.UTF_8)) {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[4096];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                text.append(buffer, 0, read);
            }
            JSONArray array = new JSONObject(text.toString()).getJSONArray("questions");
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.getJSONObject(i);
                JSONArray options = item.getJSONArray("options");
                String[] answers = new String[options.length()];
                for (int option = 0; option < answers.length; option++) {
                    answers[option] = options.getString(option);
                }
                quizBank.add(new QuizQuestion(item.getString("planet"), item.getString("question"), answers,
                        item.getInt("answer"), item.getString("explanation")));
            }
        } catch (IOException | JSONException e) {
            android.util.Log.e("Globe3D.MainActivity", "Could not read the quiz questions", e);
        }
    }

    // Open the quiz card and start a round of questions
    private void startQuiz() {
        if (renderer == null) return;
        loadQuizQuestions();
        if (quizBank.size() < QUIZ_LENGTH) return;
        closePanels();
        hideSwipeHint(); // The hint would overlap the bottom card
        quizActive = true;
        quizPanel.setVisibility(View.VISIBLE);
        startQuizRound();
        updateFocus();
    }

    // Pick ten random questions and show the first one
    private void startQuizRound() {
        List<Integer> indexes = new ArrayList<>();
        for (int i = 0; i < quizBank.size(); i++) {
            indexes.add(i);
        }
        java.util.Collections.shuffle(indexes);
        quizRound = new ArrayList<>(indexes.subList(0, QUIZ_LENGTH));
        quizIndex = 0;
        quizScore = 0;
        quizStreak = 0;
        quizFinished = false;
        showQuizQuestion();
    }

    // Animate the next change of the quiz card: it expands and shrinks to its new content like the info card does
    private void animateQuizPanel() {
        TransitionSet transition = new TransitionSet()
                .addTransition(new Fade())
                .addTransition(new ChangeBounds())
                .setOrdering(TransitionSet.ORDERING_TOGETHER)
                .setDuration(300)
                .setInterpolator(new DecelerateInterpolator(1.6f));
        TransitionManager.beginDelayedTransition(quizPanel, transition);
    }

    // Show the current question with its four answers, and fly to the planet it is about
    private void showQuizQuestion() {
        animateQuizPanel();
        QuizQuestion question = quizBank.get(quizRound.get(quizIndex));
        quizAnswered = false;
        tvQuizProgress.setText(getString(R.string.quiz_progress, quizIndex + 1, quizRound.size()));
        updateQuizScore();
        tvQuizQuestion.setText(question.question);
        tvQuizExplanation.setVisibility(View.GONE);
        btnQuizNext.setVisibility(View.GONE);

        // The answers are rows with a letter and the text, the correct one gets a check mark when the question is answered
        quizAnswers.removeAllViews();
        quizRows.clear();
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < question.options.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_chip_state);
            row.setClickable(true);
            row.setFocusable(true);
            row.setPadding((int) (16 * density), 0, (int) (16 * density), 0);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, (int) (48 * density));
            rowParams.topMargin = (int) (8 * density);
            row.setLayoutParams(rowParams);

            TextView letter = new TextView(this);
            letter.setText(String.valueOf((char) ('A' + i)));
            letter.setTextSize(18);
            letter.setTypeface(null, android.graphics.Typeface.BOLD);
            letter.setTextColor(getColorStateList(R.color.tint_on_selected));
            letter.setLayoutParams(new LinearLayout.LayoutParams((int) (40 * density), ViewGroup.LayoutParams.WRAP_CONTENT));

            TextView text = new TextView(this);
            text.setText(question.options[i]);
            text.setTextSize(18);
            text.setTypeface(null, android.graphics.Typeface.BOLD);
            text.setTextColor(getColorStateList(R.color.tint_on_selected));
            text.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.0f));

            ImageView check = new ImageView(this);
            check.setImageResource(R.drawable.ic_check_circle);
            check.setImageTintList(ColorStateList.valueOf(0xFF000000));
            check.setVisibility(View.GONE);
            check.setLayoutParams(new LinearLayout.LayoutParams((int) (28 * density), (int) (28 * density)));

            row.addView(letter);
            row.addView(text);
            row.addView(check);
            final int chosen = i;
            row.setOnClickListener(v -> answerQuiz(chosen));
            quizAnswers.addView(row);
            quizRows.add(row);
        }

        // The camera flies to the planet the question is about
        quizTarget = planetTarget(question.planet);
    }

    // Get the camera target of a body by its name
    private int planetTarget(String name) {
        for (int target = 0; target < SolarSystemData.BODY_COUNT; target++) {
            if (renderer.getBodyName(target).equals(name)) return target;
        }
        return SolarSystemData.SUN;
    }

    // Show the score and the streak
    private void updateQuizScore() {
        tvQuizScore.setText(getString(R.string.quiz_score, quizScore, quizStreak));
    }

    // Mark the answer: the correct row turns white with a check, every other row dims
    private void answerQuiz(int chosen) {
        if (quizAnswered) return;
        animateQuizPanel();
        quizAnswered = true;
        QuizQuestion question = quizBank.get(quizRound.get(quizIndex));
        boolean correct = chosen == question.answer;
        for (int i = 0; i < quizRows.size(); i++) {
            LinearLayout row = quizRows.get(i);
            if (i == question.answer) {
                row.setSelected(true);
                row.getChildAt(2).setVisibility(View.VISIBLE);
            } else {
                row.setAlpha(0.55f);
            }
        }
        if (correct) {
            quizScore += QUIZ_POINTS;
            quizStreak++;
        } else {
            quizStreak = 0;
        }
        updateQuizScore();

        tvQuizExplanation.setText(getString(R.string.quiz_explanation, getString(correct ? R.string.quiz_correct : R.string.quiz_wrong), question.explanation));
        tvQuizExplanation.setVisibility(View.VISIBLE);
        btnQuizNext.setText(quizIndex + 1 < quizRound.size() ? R.string.quiz_next : R.string.quiz_finish);
        btnQuizNext.setVisibility(View.VISIBLE);
    }

    // Show the result of the round and keep the best score
    private void showQuizResult() {
        animateQuizPanel();
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int best = Math.max(prefs.getInt(KEY_QUIZ_BEST, 0), quizScore);
        prefs.edit().putInt(KEY_QUIZ_BEST, best).apply();
        quizFinished = true;
        tvQuizProgress.setText(R.string.quiz_finished);
        tvQuizQuestion.setText(getString(R.string.quiz_result, quizScore, best));
        quizAnswers.removeAllViews();
        tvQuizExplanation.setVisibility(View.GONE);
        btnQuizNext.setText(R.string.quiz_play_again);
    }

    // Close the quiz card
    private void stopQuiz() {
        if (!quizActive) return;
        quizActive = false;
        quizPanel.setVisibility(View.GONE);
        updateFocus();
    }

    // Keep the camera on the planet of the current question
    private void updateQuizUi() {
        if (quizActive && !quizFinished && !renderer.isTransitioning() && renderer.getCameraTarget() != quizTarget) {
            int target = quizTarget;
            glSurfaceView.queueEvent(() -> renderer.flyTo(target));
        }
    }

    // Show the AR menu item only when ARCore is supported on this device (it may still need to be installed)
    private void checkArAvailability() {
        ArCoreApk.Availability availability = ArCoreApk.getInstance().checkAvailability(this);
        if (availability.isTransient()) {
            // The answer is not ready yet, ask again shortly
            handler.postDelayed(this::checkArAvailability, 200);
            return;
        }
        menuItems.get(4).setVisibility(availability.isSupported() ? View.VISIBLE : View.GONE);
    }

    // Expand the menu with a staggered fade and slide down of each item
    private void expandMenu() {
        if (menuExpanded) return;
        menuExpanded = true;
        btnMenu.setImageResource(R.drawable.ic_menu_close);
        btnMenu.setContentDescription(getString(R.string.menu_close));
        btnMenu.setSelected(true);
        menuContainer.setVisibility(View.VISIBLE);

        float slide = MENU_SLIDE_DP * getResources().getDisplayMetrics().density;
        int order = 0;
        for (ImageButton item : menuItems) {
            if (item.getVisibility() != View.VISIBLE) continue;
            item.animate().cancel();
            item.setAlpha(0.0f);
            item.setTranslationY(-slide);
            item.animate()
                    .alpha(1.0f)
                    .translationY(0.0f)
                    .setStartDelay((long) order * MENU_ANIM_STAGGER)
                    .setDuration(MENU_ANIM_DURATION)
                    .start();
            order++;
        }
    }

    // Collapse the menu with the same staggered fade and slide, then hide the container
    private void collapseMenu() {
        if (!menuExpanded) return;
        menuExpanded = false;
        btnMenu.setImageResource(R.drawable.ic_menu_more);
        btnMenu.setContentDescription(getString(R.string.menu_open));
        btnMenu.setSelected(false);

        float slide = MENU_SLIDE_DP * getResources().getDisplayMetrics().density;
        int order = 0;
        for (ImageButton item : menuItems) {
            if (item.getVisibility() != View.VISIBLE) continue;
            item.animate().cancel();
            item.animate()
                    .alpha(0.0f)
                    .translationY(-slide)
                    .setStartDelay((long) order * MENU_ANIM_STAGGER)
                    .setDuration(MENU_ANIM_DURATION)
                    .start();
            order++;
        }

        // Hide the container after the last item has finished animating
        menuContainer.postDelayed(() -> {
            if (!menuExpanded) {
                menuContainer.setVisibility(View.GONE);
            }
        }, (long) order * MENU_ANIM_STAGGER + MENU_ANIM_DURATION);
    }

    // Register the back handling that closes the topmost open overlay before leaving the app
    private void setupBackHandling() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (menuExpanded) {
                    collapseMenu();
                } else if (isFeaturePanelOpen() || eclipseActive || quizActive) {
                    closePanels();
                } else if (renderer != null && renderer.getMoonsViewPlanet() != Renderer.NO_BODY) {
                    // Leave the moons view
                    glSurfaceView.queueEvent(() -> renderer.setMoonsView(Renderer.NO_BODY));
                } else {
                    // Nothing is open, so hand the back event to the default handling
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    // Draw behind system bars and display cutouts, and offset the controls using the window insets
    @SuppressWarnings("deprecation") // Bar colors are only set below Android 15
    private void setupEdgeToEdge() {
        Window window = getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);

        // Let the 3D scene extend into the cutout area in both portrait and landscape
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.getAttributes().layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.getAttributes().layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }

        // Below Android 15 the bars are not transparent by default, which would tint the scene
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            window.setStatusBarColor(android.graphics.Color.TRANSPARENT);
            window.setNavigationBarColor(android.graphics.Color.TRANSPARENT);
        }

        // The scene is always dark, so the system bar icons must always be light
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        View root = findViewById(R.id.root_layout);
        View planetName = findViewById(R.id.title_container);
        View infoButton = findViewById(R.id.btn_info);
        View layers = findViewById(R.id.layers_panel);
        View sky = findViewById(R.id.sky_panel);
        View card = findViewById(R.id.planet_card);
        View moons = findViewById(R.id.moons_panel);
        View time = findViewById(R.id.time_panel);
        View eclipsePanelView = findViewById(R.id.eclipse_panel);
        View eclipseTimelineView = findViewById(R.id.eclipse_timeline);
        View performanceText = findViewById(R.id.tv_performance_info);
        View menuButton = findViewById(R.id.btn_menu);
        View menuItemsContainer = findViewById(R.id.menu_container);
        View hint = findViewById(R.id.swipe_hint_container);
        View quiz = findViewById(R.id.quiz_panel);

        // Remember the designed margins and padding so repeated inset dispatches never accumulate
        final int[] planetNameBase = marginsOf(planetName);
        final int[] infoButtonBase = marginsOf(infoButton);
        final int[] layersBase = marginsOf(layers);
        final int[] skyBase = marginsOf(sky);
        final int[] cardBase = marginsOf(card);
        final int[] moonsBase = marginsOf(moons);
        final int[] timeBase = marginsOf(time);
        final int[] eclipseBase = marginsOf(eclipsePanelView);
        final int[] timelineBase = marginsOf(eclipseTimelineView);
        final int[] performanceTextBase = marginsOf(performanceText);
        final int[] menuButtonBase = marginsOf(menuButton);
        final int[] menuItemsBase = marginsOf(menuItemsContainer);
        final int[] hintBase = marginsOf(hint);
        final int[] quizBase = marginsOf(quiz);

        ViewCompat.setOnApplyWindowInsetsListener(root, (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());

            // Margins are start/end relative, so map the physical left/right insets to start/end
            boolean rtl = view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            int startInset = rtl ? bars.right : bars.left;
            int endInset = rtl ? bars.left : bars.right;

            // Planet name: keep clear of the status bar / cutout on top and the cutout on either side
            // The title follows the top buttons, so only the sides need the insets
            applyMargins(planetName, planetNameBase[0] + startInset, planetNameBase[1],
                    planetNameBase[2] + endInset, planetNameBase[3]);
            applyMargins(infoButton, infoButtonBase[0] + startInset, infoButtonBase[1] + bars.top,
                    infoButtonBase[2], infoButtonBase[3]);
            applyMargins(layers, layersBase[0] + startInset, layersBase[1],
                    layersBase[2] + endInset, layersBase[3] + bars.bottom);
            applyMargins(sky, skyBase[0] + startInset, skyBase[1],
                    skyBase[2] + endInset, skyBase[3] + bars.bottom);
            applyMargins(card, cardBase[0] + startInset, cardBase[1],
                    cardBase[2] + endInset, cardBase[3] + bars.bottom);
            applyMargins(moons, moonsBase[0] + startInset, moonsBase[1],
                    moonsBase[2] + endInset, moonsBase[3] + bars.bottom);
            applyMargins(time, timeBase[0] + startInset, timeBase[1],
                    timeBase[2] + endInset, timeBase[3] + bars.bottom);
            applyMargins(eclipsePanelView, eclipseBase[0] + startInset, eclipseBase[1],
                    eclipseBase[2] + endInset, eclipseBase[3] + bars.bottom);
            applyMargins(eclipseTimelineView, timelineBase[0] + startInset, timelineBase[1],
                    timelineBase[2] + endInset, timelineBase[3]);
            applyMargins(performanceText, performanceTextBase[0] + startInset, performanceTextBase[1],
                    performanceTextBase[2], performanceTextBase[3]);
            applyMargins(menuButton, menuButtonBase[0], menuButtonBase[1] + bars.top,
                    menuButtonBase[2] + endInset, menuButtonBase[3]);
            applyMargins(menuItemsContainer, menuItemsBase[0], menuItemsBase[1],
                    menuItemsBase[2] + endInset, menuItemsBase[3]);
            applyMargins(hint, hintBase[0], hintBase[1], hintBase[2], hintBase[3] + bars.bottom);
            applyMargins(quiz, quizBase[0] + startInset, quizBase[1],
                    quizBase[2] + endInset, quizBase[3] + bars.bottom);

            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    // Get the current {start, top, end, bottom} margins of a view
    private static int[] marginsOf(View view) {
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        return new int[]{params.getMarginStart(), params.topMargin, params.getMarginEnd(), params.bottomMargin};
    }

    // Apply start, top, end and bottom margins to a view if they changed
    private static void applyMargins(View view, int start, int top, int end, int bottom) {
        ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) view.getLayoutParams();
        if (params.getMarginStart() != start || params.topMargin != top
                || params.getMarginEnd() != end || params.bottomMargin != bottom) {
            params.setMarginStart(start);
            params.setMarginEnd(end);
            params.topMargin = top;
            params.bottomMargin = bottom;
            view.setLayoutParams(params);
        }
    }

    // Show the pause or play symbol in the middle for a moment whenever the simulation pauses or plays
    private void updatePauseFlash() {
        boolean paused = renderer.isPaused();
        if (lastPaused != null && lastPaused != paused) {
            ImageView flash = findViewById(R.id.play_pause_flash);
            flash.setImageResource(paused ? R.drawable.ic_pause : R.drawable.ic_play);
            flash.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
            flash.animate().cancel();
            flash.setAlpha(0.0f);
            flash.setScaleX(0.7f);
            flash.setScaleY(0.7f);
            flash.setVisibility(View.VISIBLE);
            flash.animate().alpha(1.0f).scaleX(1.0f).scaleY(1.0f).setStartDelay(0).setDuration(120)
                    .withEndAction(() -> flash.animate().alpha(0.0f).scaleX(1.15f).scaleY(1.15f).setStartDelay(350).setDuration(250)
                            .withEndAction(() -> flash.setVisibility(View.GONE)).start())
                    .start();
        }
        lastPaused = paused;
    }

    // Runnable for updating planet name display periodically
    private final Runnable updatePlanetNameRunnable = new Runnable() {
        @Override
        public void run() {
            if (renderer != null) {
                String name = eclipseActive ? getString(R.string.eclipse_replay) : renderer.getCameraTargetName();
                if (!name.contentEquals(tvPlanetName.getText())) {
                    tvPlanetName.setText(name);
                }
                updatePauseFlash();
                updateSkyUi();
                updateMoonsUi();
                updateSubtitle();
                updateTimeUi();
                updateEclipseUi();
                updateInfoUi();
                updateQuizUi();
            }
            handler.postDelayed(this, 100); // Update every 100ms
        }
    };

    // Runnable that moves the date slider and the date text every frame while the date glides to the current time
    private final Runnable dateGlideRunnable = new Runnable() {
        @Override
        public void run() {
            if (renderer == null) return;
            updateSkyUi();
            updateTimeUi();
            if (renderer.isDateGliding()) {
                handler.postDelayed(this, 16);
            }
        }
    };

    // Runnable for updating performance metrics display periodically
    private final Runnable updatePerformanceInfoRunnable = new Runnable() {
        @Override
        public void run() {
            if (performanceInfoVisible && renderer != null) {
                // Get FPS from renderer
                float fps = renderer.getFps();

                // Get triangle count from renderer
                int totalTriangles = renderer.getTriangleCount();

                // Get app memory usage (not device memory)
                Runtime runtime = Runtime.getRuntime();
                long usedMemory = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024); // MB
                long nativeMemory = Debug.getNativeHeapSize() / (1024 * 1024); // MB
                long totalAppMemory = usedMemory + nativeMemory;

                tvPerformanceInfo.setText(String.format(
                        getString(R.string.fps_format),
                        fps, totalTriangles, totalAppMemory
                ));
                handler.postDelayed(this, 100); // Update every 100ms
            }
        }
    };

    // Get the planet data of a camera target (the Solar System view shows the Sun)
    private PlanetData getPlanetData(int target) {
        return switch (target) {
            case 0, 10 -> PlanetData.getSun(this);
            case 1 -> PlanetData.getMercury(this);
            case 2 -> PlanetData.getVenus(this);
            case 4 -> PlanetData.getMoon(this);
            case 5 -> PlanetData.getMars(this);
            case 6 -> PlanetData.getJupiter(this);
            case 7 -> PlanetData.getSaturn(this);
            case 8 -> PlanetData.getUranus(this);
            case 9 -> PlanetData.getNeptune(this);
            default -> target >= SolarSystemData.MOON_FIRST
                    ? PlanetData.getMajorMoon(this, target - SolarSystemData.MOON_FIRST) : PlanetData.getEarth(this);
        };
    }

    // Add the details of a body that follow its quick facts to a layout, in sections
    private void buildPlanetDetails(LinearLayout infoContentLayout, PlanetData data) {
        // Get background drawable for info boxes
        Drawable boxBackground = Objects.requireNonNull(AppCompatResources.getDrawable(this, R.drawable.bg_info_box));

        // Essential Physical Information section, the mass, diameter and rotation period already are in the quick facts
        addSectionBox(getString(R.string.section_essential_physical), infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_radius), data.radius, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_gravity), data.gravity, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_density), data.density, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_orbital_period), data.orbitalPeriod, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_axial_tilt), data.axialTilt, infoContentLayout, boxBackground);

        // Orbital and Positional Data section
        addSectionBox(getString(R.string.section_orbital_positional), infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_orbital_speed), data.orbitalSpeed, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_orbital_eccentricity), data.orbitalEccentricity, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_rings), data.rings, infoContentLayout, boxBackground);

        // Atmospheric & Surface Data section
        addSectionBox(getString(R.string.section_atmospheric_surface), infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_atmospheric_composition), data.atmosphericComposition, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_average_surface_temperature), data.averageSurfaceTemperature, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_surface_pressure), data.surfacePressure, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_color_albedo), data.colorAlbedo, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_notable_surface_features), data.notableSurfaceFeatures, infoContentLayout, boxBackground);

        // Exploration & Observation Data section
        addSectionBox(getString(R.string.section_exploration_observation), infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_discovery_date), data.discoveryDate, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_discovered_by), data.discoveredBy, infoContentLayout, boxBackground);
        addInfoRow(getString(R.string.label_missions_visited), data.missionsVisited, infoContentLayout, boxBackground);
    }

    // Add a section header box with rounded corners to the info layout
    private void addSectionBox(String text, LinearLayout parent, Drawable background) {
        TextView sectionView = new TextView(this);
        sectionView.setText(text);
        sectionView.setTextColor(0xFFFFFFFF);
        sectionView.setTextSize(16);
        sectionView.setTypeface(null, android.graphics.Typeface.BOLD);
        sectionView.setPadding(16, 16, 16, 16);
        sectionView.setBackground(background);
        sectionView.setGravity(android.view.Gravity.CENTER);
        sectionView.setMinHeight((int) (48 * getResources().getDisplayMetrics().density));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        params.setMargins(0, 8, 0, 8);
        sectionView.setLayoutParams(params);

        parent.addView(sectionView);
    }

    // Add an info row with label and value boxes that match heights dynamically
    private void addInfoRow(String label, String value, LinearLayout parent, Drawable background) {
        LinearLayout rowLayout = new LinearLayout(this);
        rowLayout.setOrientation(LinearLayout.HORIZONTAL);
        rowLayout.setBaselineAligned(false); // Prevent baseline alignment for equal height boxes
        rowLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        int minBoxHeight = (int) (48 * getResources().getDisplayMetrics().density);

        // Create label box (left side)
        TextView labelView = new TextView(this);
        labelView.setText(label);
        labelView.setTextColor(0xFFFFFFFF);
        labelView.setTextSize(14);
        labelView.setPadding(12, 12, 12, 12);
        labelView.setBackground(Objects.requireNonNull(background.getConstantState()).newDrawable().mutate());
        labelView.setGravity(android.view.Gravity.CENTER);
        labelView.setMinHeight(minBoxHeight);
        labelView.setSingleLine(false);
        labelView.setEllipsize(null);
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1.0f
        );
        labelParams.setMargins(0, 4, 4, 4);

        // Create value box (right side)
        TextView valueView = new TextView(this);
        valueView.setText(value);
        valueView.setTextColor(0xFFFFFFFF);
        valueView.setTextSize(14);
        valueView.setPadding(12, 12, 12, 12);
        valueView.setBackground(background.getConstantState().newDrawable().mutate());
        valueView.setGravity(android.view.Gravity.CENTER);
        valueView.setMinHeight(minBoxHeight);
        valueView.setSingleLine(false);
        valueView.setEllipsize(null);
        LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1.0f
        );
        valueParams.setMargins(4, 4, 0, 4);

        labelView.setLayoutParams(labelParams);
        valueView.setLayoutParams(valueParams);

        rowLayout.addView(labelView);
        rowLayout.addView(valueView);
        parent.addView(rowLayout);

        // Match heights with retry mechanism to ensure both boxes have equal height
        Runnable matchHeights = getRunnable(labelView, valueView, rowLayout);

        // Start matching after initial layout completes
        rowLayout.post(matchHeights);
    }

    // Create a runnable that matches label and value box heights after layout
    @NonNull
    private Runnable getRunnable(TextView labelView, TextView valueView, LinearLayout rowLayout) {
        final int[] retryCount = {0};
        final int MAX_RETRIES = 20;

        return new Runnable() {
            @Override
            public void run() {
                int labelHeight = labelView.getHeight();
                int valueHeight = valueView.getHeight();

                // Retry if heights not ready yet (layout not complete)
                if ((labelHeight == 0 || valueHeight == 0) && retryCount[0] < MAX_RETRIES) {
                    retryCount[0]++;
                    rowLayout.postDelayed(this, 10);
                    return;
                }

                // Match heights if they're different (set both to maximum height)
                if (labelHeight > 0 && valueHeight > 0 && labelHeight != valueHeight) {
                    int maxHeight = Math.max(labelHeight, valueHeight);

                    LinearLayout.LayoutParams newLabelParams = new LinearLayout.LayoutParams(0, maxHeight, 1.0f);
                    newLabelParams.setMargins(0, 4, 4, 4);

                    LinearLayout.LayoutParams newValueParams = new LinearLayout.LayoutParams(0, maxHeight, 1.0f);
                    newValueParams.setMargins(4, 4, 0, 4);

                    labelView.setLayoutParams(newLabelParams);
                    valueView.setLayoutParams(newValueParams);
                }
            }
        };
    }


    // Resume OpenGL surface view rendering when activity resumes
    @Override
    protected void onResume() {
        super.onResume();
        if (glSurfaceView != null) {
            glSurfaceView.onResume();
        }
    }

    // Pause OpenGL surface view rendering when activity pauses
    @Override
    protected void onPause() {
        super.onPause();
        if (glSurfaceView != null) {
            glSurfaceView.onPause();
        }
    }

    // Check if hint should be shown and display it
    private void checkAndShowHint() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int launchCount = prefs.getInt(KEY_LAUNCH_COUNT, 0);

        // Only show if we haven't shown it 3 times yet
        if (launchCount < MAX_HINT_SHOWS) {
            // Show hint after loading is complete and a short delay
            handler.postDelayed(() -> {
                if (swipeHintContainer != null && !hintShownThisSession && loadingScreen != null && loadingScreen.getVisibility() == View.GONE) {
                    swipeHintContainer.setVisibility(View.VISIBLE);
                    swipeHintContainer.setAlpha(0.0f);
                    swipeHintContainer.animate()
                            .alpha(1.0f)
                            .setDuration(500)
                            .start();
                    startShimmerAnimation();
                    hintShownThisSession = true;
                }
            }, 2000); // 2-second delay after loading
        }
    }

    // Start shimmer animation on the hint text and icons (iOS 4 style)
    private void startShimmerAnimation() {
        if (tvSwipeHint == null || icArrowLeftHint == null || icArrowRightHint == null || swipeHintContainer == null)
            return;

        // Wait for views to be measured before starting animation
        swipeHintContainer.post(() -> {
            // Create iOS 4 style shimmer effect that sweeps across from left to right (text only)
            applyShimmerToTextView(tvSwipeHint);
            // Apply fade in/out animation to arrows (30% to 100% opacity)
            applyFadeAnimationToImageView(icArrowLeftHint);
            applyFadeAnimationToImageView(icArrowRightHint);
        });
    }

    // Apply iOS 4 style shimmer to TextView using shader
    private void applyShimmerToTextView(TextView textView) {
        if (textView == null) return;

        int viewWidth = textView.getWidth();
        if (viewWidth == 0) {
            textView.measure(
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            );
            viewWidth = textView.getMeasuredWidth();
        }

        // Create custom animation that updates the shader
        ShimmerAnimation shimmerAnim = new ShimmerAnimation(textView, viewWidth, true);
        shimmerAnim.setDuration(2000);
        shimmerAnim.setRepeatCount(Animation.INFINITE);
        shimmerAnim.setRepeatMode(Animation.RESTART);
        shimmerAnim.setInterpolator(new LinearInterpolator());

        textView.startAnimation(shimmerAnim);
    }

    // Apply fade in/out animation to ImageView (30% to 100% opacity)
    private void applyFadeAnimationToImageView(ImageView imageView) {
        if (imageView == null) return;

        // Create alpha animation that fades from 30% (0.3) to 100% (1.0)
        android.view.animation.AlphaAnimation fadeAnim = new android.view.animation.AlphaAnimation(0.3f, 1.0f);
        fadeAnim.setDuration(1500);
        fadeAnim.setRepeatCount(Animation.INFINITE);
        fadeAnim.setRepeatMode(Animation.REVERSE);
        fadeAnim.setInterpolator(new LinearInterpolator());

        imageView.startAnimation(fadeAnim);
    }

    // Custom animation class for iOS 4 style shimmer effect
    private class ShimmerAnimation extends Animation {
        private final View targetView;
        private final int viewWidth;
        private final boolean isTextView;
        private final LinearGradient gradient;
        private final Matrix matrix;
        private ShimmerMaskDrawable shimmerDrawable;

        public ShimmerAnimation(View view, int width, boolean isText) {
            this.targetView = view;
            this.viewWidth = width;
            this.isTextView = isText;
            this.matrix = new Matrix();

            // Initialize gradient with initial position
            // For iOS 4 style: white text with bright white shimmer highlight
            // Use white with varying alpha - transparent areas show base white, opaque areas create highlight
            float gradientStart = -viewWidth;
            float gradientEnd = gradientStart + viewWidth * 0.6f;
            // Varying alpha creates the highlight - where alpha is high, it's brighter
            int[] colors = {
                    0x60FFFFFF,  // Semi-transparent white (base - text visible)
                    0x80FFFFFF,  // More opaque white
                    0xFFFFFFFF,  // Fully opaque white (bright highlight at center)
                    0x80FFFFFF,  // More opaque white
                    0x60FFFFFF   // Semi-transparent white (base - text visible)
            };
            float[] positions = {0.0f, 0.35f, 0.5f, 0.65f, 1.0f};

            gradient = new LinearGradient(
                    gradientStart, 0, gradientEnd, 0,
                    colors, positions,
                    Shader.TileMode.CLAMP
            );

            // For ImageView, create shimmer drawable wrapper
            if (!isText && targetView instanceof ImageView iv) {
                Drawable original = iv.getDrawable();
                if (original != null) {
                    // Store original drawable
                    originalImageDrawables.put(iv, original);
                    shimmerDrawable = new ShimmerMaskDrawable(original, gradient);
                    iv.setImageDrawable(shimmerDrawable);
                }
            }
        }

        @Override
        protected void applyTransformation(float interpolatedTime, Transformation t) {
            super.applyTransformation(interpolatedTime, t);

            if (targetView == null) return;

            // Calculate gradient position (moves from -viewWidth to +viewWidth)
            float gradientStart = -viewWidth + (interpolatedTime * viewWidth * 3);

            // Update gradient matrix for movement
            matrix.reset();
            matrix.setTranslate(gradientStart, 0);
            gradient.setLocalMatrix(matrix);

            if (isTextView && targetView instanceof TextView tv) {
                // Apply shader to text paint for iOS 4 style shimmer
                Paint paint = tv.getPaint();
                // Apply shader with varying alpha - creates highlight effect
                // The shader replaces text color, so use white with varying alpha
                paint.setShader(gradient);
                paint.setXfermode(null);
                targetView.invalidate();
            } else if (targetView instanceof ImageView && shimmerDrawable != null) {
                // Update the shimmer drawable's gradient
                shimmerDrawable.updateGradient(gradient);
                targetView.invalidate();
            }
        }
    }

    // Custom drawable that applies gradient shader as a mask (iOS 4 style)
    private static class ShimmerMaskDrawable extends Drawable {
        private final Drawable originalDrawable;
        private LinearGradient gradient;
        private final Paint paint;
        private final Paint maskPaint;

        public ShimmerMaskDrawable(Drawable original, LinearGradient grad) {
            this.originalDrawable = original;
            this.gradient = grad;
            this.paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            this.maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            this.maskPaint.setShader(gradient);
            // SRC_ATOP only paints where the icon already has pixels, so the shimmer never spills outside it
            this.maskPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));

            // Copy bounds from original
            if (original != null) {
                setBounds(original.getBounds());
            }
        }

        public void updateGradient(LinearGradient grad) {
            this.gradient = grad;
            this.maskPaint.setShader(gradient);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            if (originalDrawable == null) return;

            // Save layer for proper blending with alpha
            int saveCount = canvas.saveLayer(
                    getBounds().left, getBounds().top,
                    getBounds().right, getBounds().bottom,
                    null
            );

            // Draw original icon first
            originalDrawable.draw(canvas);

            // Draw the gradient highlight only on top of the icon's own pixels (SRC_ATOP, iOS 4 style)
            canvas.drawRect(getBounds(), maskPaint);

            canvas.restoreToCount(saveCount);
        }

        @Override
        public void setAlpha(int alpha) {
            if (originalDrawable != null) {
                originalDrawable.setAlpha(alpha);
            }
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(android.graphics.ColorFilter colorFilter) {
            if (originalDrawable != null) {
                originalDrawable.setColorFilter(colorFilter);
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return originalDrawable != null ? originalDrawable.getOpacity() : android.graphics.PixelFormat.TRANSLUCENT;
        }

        @Override
        public void setBounds(int left, int top, int right, int bottom) {
            super.setBounds(left, top, right, bottom);
            if (originalDrawable != null) {
                originalDrawable.setBounds(left, top, right, bottom);
            }
        }
    }

    // Hide the hint message (called when user swipes)
    public void hideSwipeHint() {
        if (swipeHintContainer != null && swipeHintContainer.getVisibility() == View.VISIBLE) {
            // Remove shimmer overlay views
            removeShimmerFromView(tvSwipeHint);
            removeShimmerFromView(icArrowLeftHint);
            removeShimmerFromView(icArrowRightHint);

            swipeHintContainer.animate()
                    .alpha(0.0f)
                    .setDuration(300)
                    .withEndAction(() -> swipeHintContainer.setVisibility(View.GONE))
                    .start();
        }
    }

    // Remove shimmer overlay from a view
    private void removeShimmerFromView(View targetView) {
        if (targetView == null) return;

        // Clear animation
        targetView.clearAnimation();

        // Remove shader from TextView
        if (targetView instanceof TextView tv) {
            tv.getPaint().setShader(null);
            tv.invalidate();
        }

        // Clear animation for ImageView (fade animation)
        if (targetView instanceof ImageView iv) {
            // Restore original drawable if it was replaced
            Drawable original = originalImageDrawables.remove(iv);
            if (original != null) {
                iv.setImageDrawable(original);
            }
            // Reset alpha to full opacity
            iv.setAlpha(1.0f);
            iv.clearColorFilter();
            iv.invalidate();
        }
    }

    // Increment launch count when app starts
    private void incrementLaunchCount() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int launchCount = prefs.getInt(KEY_LAUNCH_COUNT, 0);
        prefs.edit().putInt(KEY_LAUNCH_COUNT, launchCount + 1).apply();
    }

    // Clean up handler callbacks when activity is destroyed
    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(updatePlanetNameRunnable);
        handler.removeCallbacks(updatePerformanceInfoRunnable);
    }
}
