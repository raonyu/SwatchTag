package com.example.swatchtag;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

public class MainActivity extends AppCompatActivity {

    private static class SwatchItem {
        String code;
        String itemName;
        String category;
        String hex;
        String hex1;
        String hex2;
        String hex3;
        String texture;
        String memo;

        SwatchItem(String code, String itemName, String category, String hex,
                   String hex1, String hex2, String hex3, String texture, String memo) {
            this.code = code;
            this.itemName = itemName;
            this.category = category;
            this.hex = hex;
            this.hex1 = hex1;
            this.hex2 = hex2;
            this.hex3 = hex3;
            this.texture = texture;
            this.memo = memo;
        }

        String getDesc() {
            return hex + " " + texture;
        }
    }

    private static final int ITEMS_PER_PAGE = 9;
    private static final String PREFS_NAME = "SwatchTagArchivePrefs";
    private static final String KEY_SWATCH_LIST = "saved_swatches_json";
    private static final String KEY_NEXT_SEQ = "next_sequence_num";

    private static final int COLOR_INK_BLACK = Color.parseColor("#111111");
    private static final int COLOR_PURE_WHITE = Color.parseColor("#FFFFFF");
    private static final int COLOR_WELL_LIGHT = Color.parseColor("#F4F3EF");
    private static final int COLOR_FIT_TOGGLE_BG = Color.parseColor("#F2F1EC");
    private static final int COLOR_MUTED_GRAY = Color.parseColor("#8E8E93");
    private static final int COLOR_FILTER_INACTIVE = Color.parseColor("#999999");
    private static final int COLOR_DISABLED_GRAY = Color.parseColor("#C7C7CC");

    private final List<SwatchItem> allSwatches = new ArrayList<>();
    private final Map<String, Bitmap> textureCache = new HashMap<>();
    private final PathInterpolator smoothInterpolator = EditorialHeaderView.WEIGHTED_SPRING_INTERPOLATOR;

    private int nextSequenceNumber = 10;
    private boolean splashTransitioned = false;

    private Typeface displayHeaderFont = null;
    private Typeface bankPrinterFont = null;

    private EditorialHeaderView masterHeader;
    private View pageSpecView;
    private View pageBookView;
    private View pageFitView;
    private final View[] pageViews = new View[3];

    private String currentCategory = "OUTER";
    private String currentTexture = "COTTON";
    private String currentHex = null;
    private String currentHex1 = null;
    private String currentHex2 = null;
    private String currentHex3 = null;

    private String currentBookFilter = "ALL";
    private int currentBookPage = 0;

    private boolean isOuterExpanded = false;
    private boolean isAccExpanded = false;

    private ActivityResultLauncher<String> galleryPickerLauncher;
    private ActivityResultLauncher<Void> cameraTakeLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        initCustomFonts();
        loadSwatchesFromStorage();
        initMediaLaunchers();
        buildEditorialWorkspace();

        // 상단 상태바 & 하단 네비게이션바 배경색(#FAF9F6) 통일 + 아이콘 검은색 변경
        int bgCream = Color.parseColor("#FAF9F6");
        getWindow().setStatusBarColor(bgCream);
        getWindow().setNavigationBarColor(bgCream);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.view.WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                int lightBars = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(lightBars, lightBars);
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
            getWindow().getDecorView().setSystemUiVisibility(flags);
        }

        showSplashWithDepthTransition();
    }

    private void buildEditorialWorkspace() {
        float density = getResources().getDisplayMetrics().density;

        LinearLayout masterRoot = new LinearLayout(this);
        masterRoot.setOrientation(LinearLayout.VERTICAL);
        masterRoot.setBackgroundColor(Color.parseColor("#FAF9F6"));
        masterRoot.setClipChildren(false);
        masterRoot.setClipToPadding(false);
        masterRoot.setPadding(0, (int) (2 * density), 0, 0);

        masterHeader = new EditorialHeaderView(this);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (int) (52 * density)
        );
        masterHeader.setLayoutParams(headerLp);
        masterRoot.addView(masterHeader);

        FrameLayout bodyStage = new FrameLayout(this);
        bodyStage.setClipChildren(true);
        bodyStage.setClipToPadding(true);
        LinearLayout.LayoutParams stageLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
        );
        bodyStage.setLayoutParams(stageLp);
        masterRoot.addView(bodyStage);

        LayoutInflater inflater = LayoutInflater.from(this);
        pageSpecView = inflater.inflate(R.layout.activity_tag_maker, bodyStage, false);
        pageBookView = inflater.inflate(R.layout.activity_swatch_binder, bodyStage, false);
        pageFitView = inflater.inflate(R.layout.activity_fit_slider, bodyStage, false);

        hideInnerHeader(pageSpecView);
        hideInnerHeader(pageBookView);
        hideInnerHeader(pageFitView);

        pageViews[0] = pageSpecView;
        pageViews[1] = pageBookView;
        pageViews[2] = pageFitView;

        for (View pv : pageViews) {
            pv.setPadding(pv.getPaddingLeft(), 0, pv.getPaddingRight(), pv.getPaddingBottom());
            bodyStage.addView(pv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
        }

        setContentView(masterRoot);
        applyBankPrinterFontToScreen(bodyStage);

        initSpecPageController();
        initBookPageController();
        initFitPageController();

        masterHeader.setOnHeaderScrollListener(new EditorialHeaderView.OnHeaderScrollListener() {
            @Override
            public void onScrollChanged(float scrollPosition) {
                updateBodyPagesScroll(scrollPosition);
            }

            @Override
            public void onTabSettled(int activeIndex) {
                hideKeyboard();
            }
        });

        masterHeader.setActiveTab(0, false);
    }

    private void hideInnerHeader(View pageRoot) {
        if (pageRoot == null) return;
        View header = pageRoot.findViewById(R.id.editorialHeader);
        if (header != null) header.setVisibility(View.GONE);
    }

    private void updateBodyPagesScroll(float scrollPos) {
        int w = getResources().getDisplayMetrics().widthPixels;

        for (int i = 0; i < pageViews.length; i++) {
            View page = pageViews[i];
            if (page == null) continue;

            float offset = i - scrollPos;
            if (Math.abs(offset) >= 1.0f) {
                page.setVisibility(View.INVISIBLE);
            } else {
                page.setVisibility(View.VISIBLE);
                page.setTranslationX(offset * w);
                page.setAlpha(1.0f);
                page.setScaleX(1.0f);
                page.setScaleY(1.0f);
            }
        }
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
            }
        }
    }

    private void showSplashWithDepthTransition() {
        splashTransitioned = false;

        final View paperSheet = pageSpecView.findViewById(R.id.paperSpecSheet);
        final View fabCam = pageSpecView.findViewById(R.id.btnCamera);
        float density = getResources().getDisplayMetrics().density;

        if (masterHeader != null) {
            masterHeader.setAlpha(0f);
            masterHeader.setTranslationY(-18f * density);
        }
        if (paperSheet != null) {
            paperSheet.setAlpha(0f);
            paperSheet.setScaleX(0.91f);
            paperSheet.setScaleY(0.91f);
            paperSheet.setTranslationY(24f * density);
        }
        if (fabCam != null) {
            fabCam.setAlpha(0f);
            fabCam.setScaleX(0.75f);
            fabCam.setScaleY(0.75f);
        }

        final ViewGroup contentContainer = findViewById(android.R.id.content);
        final SplashPhysicsView[] splashHolder = new SplashPhysicsView[1];

        Runnable triggerDepthTransition = () -> {
            if (splashTransitioned) return;
            splashTransitioned = true;

            final SplashPhysicsView splash = splashHolder[0];
            if (splash == null) return;

            splash.triggerExitScatter();

            PathInterpolator springOut = new PathInterpolator(0.22f, 1.0f, 0.36f, 1.0f);
            PathInterpolator fluidIn = new PathInterpolator(0.16f, 1.0f, 0.30f, 1.0f);

            splash.animate()
                    .scaleX(1.18f)
                    .scaleY(1.18f)
                    .alpha(0f)
                    .setDuration(520)
                    .setInterpolator(springOut)
                    .withEndAction(() -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            splash.setRenderEffect(null);
                        }
                        if (contentContainer != null) {
                            contentContainer.removeView(splash);
                        }
                    })
                    .start();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                ValueAnimator blurAnim = ValueAnimator.ofFloat(1f, 36f * density);
                blurAnim.setDuration(480);
                blurAnim.setInterpolator(springOut);
                blurAnim.addUpdateListener(anim -> {
                    float r = (float) anim.getAnimatedValue();
                    splash.setRenderEffect(RenderEffect.createBlurEffect(r, r, Shader.TileMode.DECAL));
                });
                blurAnim.start();
            }

            if (masterHeader != null) {
                masterHeader.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(70)
                        .setDuration(480)
                        .setInterpolator(fluidIn)
                        .start();
            }
            if (paperSheet != null) {
                paperSheet.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .translationY(0f)
                        .setStartDelay(110)
                        .setDuration(560)
                        .setInterpolator(fluidIn)
                        .start();
            }
            if (fabCam != null) {
                fabCam.animate()
                        .alpha(1f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setStartDelay(180)
                        .setDuration(500)
                        .setInterpolator(fluidIn)
                        .start();
            }
        };

        SplashPhysicsView splashView = new SplashPhysicsView(this, displayHeaderFont, triggerDepthTransition);
        splashView.setElevation(20f * density);
        splashHolder[0] = splashView;

        if (contentContainer != null) {
            contentContainer.addView(splashView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
        }
    }

    private void initCustomFonts() {
        try {
            displayHeaderFont = Typeface.createFromAsset(getAssets(), "fonts/zoom_regular.otf");
        } catch (Exception e) {
            displayHeaderFont = Typeface.create(Typeface.DEFAULT, Typeface.BOLD);
        }
        try {
            bankPrinterFont = Typeface.createFromAsset(getAssets(), "fonts/F25_Bank_Printer.otf");
        } catch (Exception e) {
            bankPrinterFont = Typeface.MONOSPACE;
        }
    }

    private void applyBankPrinterFontToScreen(View root) {
        if (root == null || bankPrinterFont == null) return;
        if (root instanceof EditorialHeaderView) return;
        if (root instanceof TextView) {
            TextView tv = (TextView) root;
            tv.setTypeface(bankPrinterFont);
            if (tv.getId() != R.id.btnCamera) {
                float oneSpPx = TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_SP,
                        1f,
                        getResources().getDisplayMetrics()
                );
                tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, tv.getTextSize() + oneSpPx);
            }
        } else if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyBankPrinterFontToScreen(group.getChildAt(i));
            }
        }
    }

    private void loadSwatchesFromStorage() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String jsonStr = prefs.getString(KEY_SWATCH_LIST, null);
        nextSequenceNumber = prefs.getInt(KEY_NEXT_SEQ, 10);

        if (jsonStr == null) {
            initDefaultSwatchData();
            saveSwatchesToStorage();
            return;
        }

        allSwatches.clear();
        try {
            JSONArray arr = new JSONArray(jsonStr);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                allSwatches.add(new SwatchItem(
                        obj.optString("code", "SW-01"),
                        obj.optString("itemName", ""),
                        obj.optString("category", "OUTER"),
                        obj.optString("hex", "#8FA8B2"),
                        obj.optString("hex1", "#8FA8B2"),
                        obj.optString("hex2", "#5C7680"),
                        obj.optString("hex3", "#C7D3D8"),
                        obj.optString("texture", "COTTON"),
                        obj.optString("memo", "")
                ));
            }
        } catch (Exception e) {
            initDefaultSwatchData();
        }
    }

    private void saveSwatchesToStorage() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        JSONArray arr = new JSONArray();
        try {
            for (SwatchItem item : allSwatches) {
                JSONObject obj = new JSONObject();
                obj.put("code", item.code);
                obj.put("itemName", item.itemName);
                obj.put("category", item.category);
                obj.put("hex", item.hex);
                obj.put("hex1", item.hex1);
                obj.put("hex2", item.hex2);
                obj.put("hex3", item.hex3);
                obj.put("texture", item.texture);
                obj.put("memo", item.memo);
                arr.put(obj);
            }
        } catch (Exception ignored) {}

        prefs.edit()
                .putString(KEY_SWATCH_LIST, arr.toString())
                .putInt(KEY_NEXT_SEQ, nextSequenceNumber)
                .apply();
    }

    private void initDefaultSwatchData() {
        allSwatches.clear();
        allSwatches.add(new SwatchItem("SW-01", "BIKER LEATHER JACKET", "OUTER", "#1F2937", "#1F2937", "#374151", "#111827", "LEATHER", "Supple calfskin\nSubtle soft gloss"));
        allSwatches.add(new SwatchItem("SW-02", "BURGUNDY SUEDE COAT", "OUTER", "#4A1C1F", "#4A1C1F", "#6B2D30", "#2E1012", "SUEDE", "Peached suede\nMottled velvet nap"));
        allSwatches.add(new SwatchItem("SW-03", "SLATE COTTON SHIRT", "TOP", "#8FA8B2", "#8FA8B2", "#5C7680", "#C7D3D8", "COTTON", "100% Matte Cotton\nDry & soft touch"));
        allSwatches.add(new SwatchItem("SW-04", "OATMEAL MERINO KNIT", "TOP", "#D6CFC7", "#D6CFC7", "#BFB6AC", "#EAE4DC", "WOOL", "Cozy brushed wool\nFine horizontal knit"));
        allSwatches.add(new SwatchItem("SW-05", "SAGE OXFORD TEE", "TOP", "#7C9082", "#7C9082", "#5E7164", "#A3B5A8", "COTTON", "Crisp organic cotton\nBreathable weave"));
        allSwatches.add(new SwatchItem("SW-06", "CHARCOAL WOOL SLACKS", "BOTTOM", "#4B5563", "#4B5563", "#374151", "#6B7280", "WOOL", "Tailored winter wool\nSoft warm drape"));
        allSwatches.add(new SwatchItem("SW-07", "BROWN SUEDE TROUSER", "BOTTOM", "#7A5240", "#7A5240", "#5C3B2E", "#9C715E", "SUEDE", "Vintage brushed suede\nWarm autumn tone"));
        allSwatches.add(new SwatchItem("SW-08", "RAW INDIGO DENIM", "BOTTOM", "#2C3E50", "#2C3E50", "#1A252F", "#465C71", "COTTON", "Heavyweight twill\nMatte indigo finish"));
        allSwatches.add(new SwatchItem("SW-09", "BLACK CHELSEA BOOTS", "ACC", "#1C1C1E", "#1C1C1E", "#2C2C2E", "#0A0A0C", "LEATHER", "Smooth calf leather\nClean minimal sheen"));
        nextSequenceNumber = 10;
    }

    private void initMediaLaunchers() {
        galleryPickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                (Uri uri) -> {
                    if (uri != null) {
                        try {
                            Bitmap bmp = MediaStore.Images.Media.getBitmap(getContentResolver(), uri);
                            extractThreeColorsFromBitmap(bmp);
                        } catch (Exception ignored) {}
                    }
                }
        );

        cameraTakeLauncher = registerForActivityResult(
                new ActivityResultContracts.TakePicturePreview(),
                (Bitmap bmp) -> {
                    if (bmp != null) {
                        extractThreeColorsFromBitmap(bmp);
                    }
                }
        );
    }

    private void showPhotoSourceDialog() {
        String[] options = new String[]{"CAMERA", "GALLERY"};
        new AlertDialog.Builder(this)
                .setTitle("UPLOAD CLOTHING PHOTO")
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        cameraTakeLauncher.launch(null);
                    } else {
                        galleryPickerLauncher.launch("image/*");
                    }
                })
                .show();
    }

    private void extractThreeColorsFromBitmap(Bitmap rawBmp) {
        if (rawBmp == null) return;

        Bitmap bmp = Bitmap.createScaledBitmap(rawBmp, 120, 120, true);
        int w = bmp.getWidth();
        int h = bmp.getHeight();

        List<Integer> borderColors = new ArrayList<>();
        int marginX = Math.max(1, (int) (w * 0.12f));
        int marginY = Math.max(1, (int) (h * 0.12f));

        for (int y = 0; y < h; y += 3) {
            for (int x = 0; x < w; x += 3) {
                if (x < marginX || x >= w - marginX || y < marginY || y >= h - marginY) {
                    borderColors.add(bmp.getPixel(x, y));
                }
            }
        }

        List<Integer> garmentPixels = new ArrayList<>();
        int startX = (int) (w * 0.22f), endX = (int) (w * 0.78f);
        int startY = (int) (h * 0.22f), endY = (int) (h * 0.78f);

        for (int y = startY; y < endY; y += 2) {
            for (int x = startX; x < endX; x += 2) {
                int pixel = bmp.getPixel(x, y);
                if (!isSimilarToBackground(pixel, borderColors, 42)) {
                    garmentPixels.add(pixel);
                }
            }
        }

        if (garmentPixels.size() < 30) {
            garmentPixels.clear();
            for (int y = startY; y < endY; y += 2) {
                for (int x = startX; x < endX; x += 2) {
                    garmentPixels.add(bmp.getPixel(x, y));
                }
            }
        }

        Collections.sort(garmentPixels, (c1, c2) -> Integer.compare(getLuminance(c1), getLuminance(c2)));

        int mainColor = averageRange(garmentPixels, 0.40f, 0.60f);
        int deepColor = averageRange(garmentPixels, 0.12f, 0.32f);
        int lightColor = averageRange(garmentPixels, 0.68f, 0.88f);

        currentHex1 = String.format("#%06X", (0xFFFFFF & mainColor));
        currentHex2 = String.format("#%06X", (0xFFFFFF & deepColor));
        currentHex3 = String.format("#%06X", (0xFFFFFF & lightColor));
        currentHex = currentHex1;

        updateSpecColorwayUI(currentHex1, currentHex2, currentHex3);
        refreshSpecSwatchPreview();
        Toast.makeText(this, "GARMENT COLORS EXTRACTED", Toast.LENGTH_SHORT).show();
    }

    private boolean isSimilarToBackground(int pixel, List<Integer> bgColors, int threshold) {
        int r = Color.red(pixel), g = Color.green(pixel), b = Color.blue(pixel);
        int threshSq = threshold * threshold * 3;
        int matchCount = 0;

        for (int bg : bgColors) {
            int dr = r - Color.red(bg);
            int dg = g - Color.green(bg);
            int db = b - Color.blue(bg);
            if (dr * dr + dg * dg + db * db < threshSq) {
                matchCount++;
                if (matchCount >= 4) return true;
            }
        }
        return false;
    }

    private int getLuminance(int color) {
        return (int) (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color));
    }

    private int averageRange(List<Integer> sortedPixels, float startRatio, float endRatio) {
        if (sortedPixels.isEmpty()) return Color.parseColor("#8FA8B2");
        int start = Math.max(0, (int) (sortedPixels.size() * startRatio));
        int end = Math.min(sortedPixels.size() - 1, (int) (sortedPixels.size() * endRatio));
        int rSum = 0, gSum = 0, bSum = 0, count = 0;

        for (int i = start; i <= end; i++) {
            int c = sortedPixels.get(i);
            rSum += Color.red(c);
            gSum += Color.green(c);
            bSum += Color.blue(c);
            count++;
        }
        if (count == 0) return sortedPixels.get(sortedPixels.size() / 2);
        return Color.rgb(rSum / count, gSum / count, bSum / count);
    }

    private List<SwatchItem> getByCategory(String category) {
        List<SwatchItem> list = new ArrayList<>();
        for (SwatchItem item : allSwatches) {
            if (category.equals("ALL") || item.category.equals(category)) {
                list.add(item);
            }
        }
        return list;
    }

    private void applyFabricMaterial(PinkingSwatchView swatchView, String hex, String textureType) {
        int baseColor = Color.parseColor(hex);
        swatchView.setSwatchColor(baseColor);

        String cacheKey = hex + "_" + textureType;
        Bitmap texBmp = textureCache.get(cacheKey);
        if (texBmp == null) {
            texBmp = buildMaterialBitmap(baseColor, textureType);
            textureCache.put(cacheKey, texBmp);
        }
        swatchView.setTextureBitmap(texBmp);
    }

    private float[] smoothField(float[] field, int size, int passes) {
        float[] src = field;
        float[] dst = new float[size * size];
        for (int p = 0; p < passes; p++) {
            for (int y = 0; y < size; y++) {
                int y0 = Math.max(0, y - 1);
                int y1 = y;
                int y2 = Math.min(size - 1, y + 1);
                for (int x = 0; x < size; x++) {
                    int x0 = Math.max(0, x - 1);
                    int x1 = x;
                    int x2 = Math.min(size - 1, x + 1);

                    dst[y * size + x] = (
                            src[y0 * size + x0] + 2f * src[y0 * size + x1] + src[y0 * size + x2] +
                                    2f * src[y1 * size + x0] + 4f * src[y1 * size + x1] + 2f * src[y1 * size + x2] +
                                    src[y2 * size + x0] + 2f * src[y2 * size + x1] + src[y2 * size + x2]
                    ) / 16f;
                }
            }
            float[] tmp = src;
            src = dst;
            dst = tmp;
        }
        return src;
    }

    private Bitmap buildMaterialBitmap(int baseColor, String textureType) {
        final int size = 280;
        int baseR = Color.red(baseColor);
        int baseG = Color.green(baseColor);
        int baseB = Color.blue(baseColor);

        if ("COTTON".equals(textureType)) {
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            bmp.eraseColor(baseColor);
            return bmp;

        } else if ("WOOL".equals(textureType)) {
            int[] pixels = new int[size * size];
            float[] knitField = new float[size * size];
            float[] fineFuzz = new float[size * size];
            float[] cloudMelange = new float[size * size];

            Random rnd = new Random(baseColor ^ 0x6D2B);
            for (int i = 0; i < fineFuzz.length; i++) {
                fineFuzz[i] = rnd.nextFloat() * 2f - 1f;
                cloudMelange[i] = rnd.nextFloat() * 2f - 1f;
            }
            fineFuzz = smoothField(fineFuzz, size, 1);
            cloudMelange = smoothField(cloudMelange, size, 5);

            final float rowHeight = 5.4f;
            final float stitchLength = 7.2f;

            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    float organicY = 0.55f * (float) Math.sin(x * 0.08f + y * 0.03f) + fineFuzz[y * size + x] * 0.45f;
                    float organicX = 0.50f * (float) Math.cos(y * 0.09f) + fineFuzz[y * size + x] * 0.35f;

                    float ry = (y + organicY + 50f) / rowHeight;
                    int row = (int) Math.floor(ry);
                    float v = ry - row;

                    float distFromRowCenter = Math.abs(v - 0.5f) * 2.0f;
                    float rowPlumpness = (float) Math.sin(v * Math.PI);

                    float rowShift = ((row & 1) == 0) ? 0.0f : 0.25f;
                    float rx = (x + organicX) / stitchLength + (distFromRowCenter * 0.52f) + rowShift;
                    float u = rx - (float) Math.floor(rx);

                    float horizontalLoop = 0.78f + 0.22f * (float) Math.sin(u * 2.0 * Math.PI);

                    knitField[y * size + x] = (rowPlumpness * horizontalLoop) * 0.52f
                            + cloudMelange[y * size + x] * 0.32f
                            + fineFuzz[y * size + x] * 0.22f;
                }
            }

            knitField = smoothField(knitField, size, 2);

            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    float h = knitField[y * size + x];
                    float centered = (h - 0.26f) * 24f;
                    int delta = Math.round(centered + fineFuzz[y * size + x] * 4.5f);

                    int r = clamp(baseR + delta);
                    int g = clamp(baseG + delta);
                    int b = clamp(baseB + delta);
                    pixels[y * size + x] = Color.rgb(r, g, b);
                }
            }
            return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888);

        } else if ("LEATHER".equals(textureType) || "NYLON".equals(textureType)) {
            int[] pixels = new int[size * size];
            float[] fineGrain = new float[size * size];

            Random rnd = new Random(baseColor ^ 0x8A3D);
            for (int i = 0; i < fineGrain.length; i++) {
                fineGrain[i] = rnd.nextFloat() * 2f - 1f;
            }

            fineGrain = smoothField(fineGrain, size, 4);

            for (int y = 0; y < size; y++) {
                float v = y / (float) size;
                int yUp = Math.max(0, y - 1);
                int yDn = Math.min(size - 1, y + 1);

                for (int x = 0; x < size; x++) {
                    float u = x / (float) size;
                    int xLt = Math.max(0, x - 1);
                    int xRt = Math.min(size - 1, x + 1);

                    float gx = fineGrain[y * size + xLt] - fineGrain[y * size + xRt];
                    float gy = fineGrain[yUp * size + x] - fineGrain[yDn * size + x];

                    float subtleGrain = (gx * 0.65f + gy * 0.65f) * 18f;
                    float microGloss = Math.max(0f, gx + gy) * 14f;

                    float dx = u - 0.34f;
                    float dy = v - 0.30f;
                    float distSq = dx * dx + dy * dy;
                    float softLuster = 15f * (float) Math.exp(-distSq * 3.2f) - 6f * (u * 0.5f + v * 0.5f);

                    int delta = Math.round(subtleGrain + microGloss + softLuster);
                    int r = clamp(baseR + delta);
                    int g = clamp(baseG + delta);
                    int b = clamp(baseB + delta);

                    pixels[y * size + x] = Color.rgb(r, g, b);
                }
            }
            return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888);

        } else {
            int[] pixels = new int[size * size];
            float[] rawNoise = new float[size * size];
            Random rnd = new Random(baseColor ^ 0x9E37);

            for (int i = 0; i < rawNoise.length; i++) {
                rawNoise[i] = rnd.nextFloat() * 2f - 1f;
            }

            for (int y = 0; y < size; y++) {
                float v = y / (float) size;
                int yPrev = Math.max(0, y - 1);
                for (int x = 0; x < size; x++) {
                    float u = x / (float) size;
                    int xPrev = Math.max(0, x - 1);

                    float c1 = (float) (Math.sin(u * 7.5f + Math.cos(v * 6.2f)) * Math.cos(v * 6.8f - Math.sin(u * 5.4f)));
                    float c2 = (float) (Math.sin((u * 0.7f - v * 0.7f) * 14.0f) * Math.cos((u * 0.7f + v * 0.7f) * 11.5f));
                    float c3 = (float) Math.sin(u * 21.0f + v * 18.0f + 1.6f * c1);
                    float mottledNap = (c1 * 0.55f + c2 * 0.30f + c3 * 0.15f) * 34f;

                    float fineNap = (rawNoise[y * size + x] * 0.65f + rawNoise[yPrev * size + xPrev] * 0.35f) * 26f;

                    int delta = Math.round(mottledNap + fineNap);
                    int r = clamp(baseR + delta);
                    int g = clamp(baseG + delta);
                    int b = clamp(baseB + delta);

                    pixels[y * size + x] = Color.rgb(r, g, b);
                }
            }
            return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888);
        }
    }

    private int clamp(int val) {
        return Math.max(0, Math.min(255, val));
    }

    private void initSpecPageController() {
        resetSpecForm();

        TextView btnOuter = pageSpecView.findViewById(R.id.btnCatOuter);
        TextView btnTop = pageSpecView.findViewById(R.id.btnCatTop);
        TextView btnBottom = pageSpecView.findViewById(R.id.btnCatBottom);
        TextView btnAcc = pageSpecView.findViewById(R.id.btnCatAcc);
        TextView[] catBtns = new TextView[]{btnOuter, btnTop, btnBottom, btnAcc};

        for (TextView btn : catBtns) {
            if (btn != null) {
                btn.setOnClickListener(v -> {
                    currentCategory = ((TextView) v).getText().toString().trim();
                    updateSelectorStyle(catBtns, (TextView) v);
                });
            }
        }

        TextView btnCotton = pageSpecView.findViewById(R.id.btnTexCotton);
        TextView btnWool = pageSpecView.findViewById(R.id.btnTexWool);
        TextView btnSuede = pageSpecView.findViewById(R.id.btnTexSuede);
        TextView btnLeather = pageSpecView.findViewById(R.id.btnTexNylon);
        TextView[] texBtns = new TextView[]{btnCotton, btnWool, btnSuede, btnLeather};

        View.OnClickListener texListener = v -> {
            currentTexture = ((TextView) v).getText().toString().trim();
            updateSelectorStyle(texBtns, (TextView) v);
            refreshSpecSwatchPreview();
        };

        for (TextView btn : texBtns) {
            if (btn != null) {
                btn.setOnClickListener(texListener);
            }
        }

        TextView tvHex1 = pageSpecView.findViewById(R.id.tvHex1);
        TextView tvHex2 = pageSpecView.findViewById(R.id.tvHex2);
        TextView tvHex3 = pageSpecView.findViewById(R.id.tvHex3);

        pageSpecView.findViewById(R.id.layoutChip1).setOnClickListener(v -> {
            if (currentHex1 != null) {
                currentHex = tvHex1.getText().toString().trim();
                refreshSpecSwatchPreview();
            }
        });
        pageSpecView.findViewById(R.id.layoutChip2).setOnClickListener(v -> {
            if (currentHex2 != null) {
                currentHex = tvHex2.getText().toString().trim();
                refreshSpecSwatchPreview();
            }
        });
        pageSpecView.findViewById(R.id.layoutChip3).setOnClickListener(v -> {
            if (currentHex3 != null) {
                currentHex = tvHex3.getText().toString().trim();
                refreshSpecSwatchPreview();
            }
        });

        View framePreview = pageSpecView.findViewById(R.id.frameSwatchPreview);
        if (framePreview != null) {
            framePreview.setOnClickListener(v -> showPhotoSourceDialog());
        }
        View btnCamera = pageSpecView.findViewById(R.id.btnCamera);
        if (btnCamera != null) {
            btnCamera.setOnClickListener(v -> showPhotoSourceDialog());
        }

        EditText etItemName = pageSpecView.findViewById(R.id.etClothMemo);
        EditText etMemo = pageSpecView.findViewById(R.id.tvHandFeelDesc);

        View btnSaveSwatch = pageSpecView.findViewById(R.id.btnSaveSwatch);
        if (btnSaveSwatch != null) {
            btnSaveSwatch.setOnClickListener(v -> {
                if (currentHex == null) {
                    Toast.makeText(this, "UPLOAD A PHOTO FIRST (+)", Toast.LENGTH_SHORT).show();
                    return;
                }

                String newCode = String.format("SW-%02d", nextSequenceNumber++);
                String itemName = etItemName != null && !etItemName.getText().toString().trim().isEmpty()
                        ? etItemName.getText().toString().trim()
                        : "UNTITLED ITEM";
                String memoText = etMemo != null ? etMemo.getText().toString().trim() : "";

                allSwatches.add(new SwatchItem(
                        newCode, itemName, currentCategory, currentHex,
                        currentHex1, currentHex2, currentHex3, currentTexture, memoText
                ));
                saveSwatchesToStorage();

                Toast.makeText(this, newCode + " SAVED", Toast.LENGTH_SHORT).show();
                resetSpecForm();
                refreshBookGrid();
                refreshFitCarousels();
            });
        }
    }

    private void resetSpecForm() {
        currentCategory = "OUTER";
        currentTexture = "COTTON";
        currentHex = null;
        currentHex1 = null;
        currentHex2 = null;
        currentHex3 = null;

        TextView tvSpecNo = pageSpecView.findViewById(R.id.tvSpecNo);
        if (tvSpecNo != null) {
            tvSpecNo.setText(String.format("NO. SW-%02d", nextSequenceNumber));
        }

        EditText etItemName = pageSpecView.findViewById(R.id.etClothMemo);
        EditText etMemo = pageSpecView.findViewById(R.id.tvHandFeelDesc);
        if (etItemName != null) etItemName.setText("");
        if (etMemo != null) etMemo.setText("");

        TextView btnOuter = pageSpecView.findViewById(R.id.btnCatOuter);
        TextView btnTop = pageSpecView.findViewById(R.id.btnCatTop);
        TextView btnBottom = pageSpecView.findViewById(R.id.btnCatBottom);
        TextView btnAcc = pageSpecView.findViewById(R.id.btnCatAcc);
        updateSelectorStyle(new TextView[]{btnOuter, btnTop, btnBottom, btnAcc}, btnOuter);

        TextView btnCotton = pageSpecView.findViewById(R.id.btnTexCotton);
        TextView btnWool = pageSpecView.findViewById(R.id.btnTexWool);
        TextView btnSuede = pageSpecView.findViewById(R.id.btnTexSuede);
        TextView btnLeather = pageSpecView.findViewById(R.id.btnTexNylon);
        updateSelectorStyle(new TextView[]{btnCotton, btnWool, btnSuede, btnLeather}, btnCotton);

        updateSpecColorwayUI(null, null, null);
        refreshSpecSwatchPreview();
    }

    private void updateSpecColorwayUI(String hex1, String hex2, String hex3) {
        View chip1 = pageSpecView.findViewById(R.id.colorChip1);
        View chip2 = pageSpecView.findViewById(R.id.colorChip2);
        View chip3 = pageSpecView.findViewById(R.id.colorChip3);
        TextView tv1 = pageSpecView.findViewById(R.id.tvHex1);
        TextView tv2 = pageSpecView.findViewById(R.id.tvHex2);
        TextView tv3 = pageSpecView.findViewById(R.id.tvHex3);

        if (hex1 == null) {
            if (chip1 != null) chip1.setBackgroundColor(COLOR_WELL_LIGHT);
            if (chip2 != null) chip2.setBackgroundColor(COLOR_WELL_LIGHT);
            if (chip3 != null) chip3.setBackgroundColor(COLOR_WELL_LIGHT);
            if (tv1 != null) tv1.setText("-");
            if (tv2 != null) tv2.setText("-");
            if (tv3 != null) tv3.setText("-");
        } else {
            if (chip1 != null) chip1.setBackgroundColor(Color.parseColor(hex1));
            if (chip2 != null) chip2.setBackgroundColor(Color.parseColor(hex2));
            if (chip3 != null) chip3.setBackgroundColor(Color.parseColor(hex3));
            if (tv1 != null) tv1.setText(hex1);
            if (tv2 != null) tv2.setText(hex2);
            if (tv3 != null) tv3.setText(hex3);
        }
    }

    private void refreshSpecSwatchPreview() {
        PinkingSwatchView swatch = pageSpecView.findViewById(R.id.ivFabricSwatch);
        if (swatch == null) return;

        if (currentHex == null) {
            swatch.setVisibility(View.INVISIBLE);
        } else {
            swatch.setVisibility(View.VISIBLE);
            applyFabricMaterial(swatch, currentHex, currentTexture);
        }
    }

    private void showSwatchDetailDialog(SwatchItem item, boolean readOnly, Runnable onDataChanged) {
        View dialogRoot = LayoutInflater.from(this).inflate(R.layout.activity_tag_maker, null);
        applyBankPrinterFontToScreen(dialogRoot);

        hideInnerHeader(dialogRoot);
        View btnCam = dialogRoot.findViewById(R.id.btnCamera);
        View btnSaveNew = dialogRoot.findViewById(R.id.btnSaveSwatch);
        View layoutModalActions = dialogRoot.findViewById(R.id.layoutModalActions);

        if (btnCam != null) btnCam.setVisibility(View.GONE);
        if (btnSaveNew != null) btnSaveNew.setVisibility(View.GONE);
        if (layoutModalActions != null) {
            layoutModalActions.setVisibility(readOnly ? View.GONE : View.VISIBLE);
        }

        dialogRoot.setBackgroundColor(Color.TRANSPARENT);
        dialogRoot.setPadding(0, 0, 0, 0);

        TextView tvSpecNo = dialogRoot.findViewById(R.id.tvSpecNo);
        EditText etItemName = dialogRoot.findViewById(R.id.etClothMemo);
        EditText etMemo = dialogRoot.findViewById(R.id.tvHandFeelDesc);
        PinkingSwatchView swatchPreview = dialogRoot.findViewById(R.id.ivFabricSwatch);

        swatchPreview.setVisibility(View.VISIBLE);
        tvSpecNo.setText("NO. " + item.code);
        etItemName.setText(item.itemName);
        etMemo.setText(item.memo);

        if (readOnly) {
            etItemName.setEnabled(false);
            etItemName.setFocusable(false);
            etMemo.setEnabled(false);
            etMemo.setFocusable(false);
        }

        final String[] editCategory = {item.category};
        final String[] editTexture = {item.texture};
        final String[] editHex = {item.hex};

        TextView[] catBtns = new TextView[]{
                dialogRoot.findViewById(R.id.btnCatOuter),
                dialogRoot.findViewById(R.id.btnCatTop),
                dialogRoot.findViewById(R.id.btnCatBottom),
                dialogRoot.findViewById(R.id.btnCatAcc)
        };
        for (TextView btn : catBtns) {
            if (btn.getText().toString().trim().equals(editCategory[0])) {
                updateSelectorStyle(catBtns, btn);
            }
            if (!readOnly) {
                btn.setOnClickListener(v -> {
                    editCategory[0] = ((TextView) v).getText().toString().trim();
                    updateSelectorStyle(catBtns, (TextView) v);
                });
            }
        }

        TextView[] texBtns = new TextView[]{
                dialogRoot.findViewById(R.id.btnTexCotton),
                dialogRoot.findViewById(R.id.btnTexWool),
                dialogRoot.findViewById(R.id.btnTexSuede),
                dialogRoot.findViewById(R.id.btnTexNylon)
        };
        for (TextView btn : texBtns) {
            if (btn.getText().toString().trim().equals(editTexture[0])) {
                updateSelectorStyle(texBtns, btn);
            }
            if (!readOnly) {
                btn.setOnClickListener(v -> {
                    editTexture[0] = ((TextView) v).getText().toString().trim();
                    updateSelectorStyle(texBtns, (TextView) v);
                    applyFabricMaterial(swatchPreview, editHex[0], editTexture[0]);
                });
            }
        }

        View chip1 = dialogRoot.findViewById(R.id.colorChip1);
        View chip2 = dialogRoot.findViewById(R.id.colorChip2);
        View chip3 = dialogRoot.findViewById(R.id.colorChip3);
        TextView tv1 = dialogRoot.findViewById(R.id.tvHex1);
        TextView tv2 = dialogRoot.findViewById(R.id.tvHex2);
        TextView tv3 = dialogRoot.findViewById(R.id.tvHex3);

        chip1.setBackgroundColor(Color.parseColor(item.hex1));
        chip2.setBackgroundColor(Color.parseColor(item.hex2));
        chip3.setBackgroundColor(Color.parseColor(item.hex3));
        tv1.setText(item.hex1);
        tv2.setText(item.hex2);
        tv3.setText(item.hex3);

        if (!readOnly) {
            dialogRoot.findViewById(R.id.layoutChip1).setOnClickListener(v -> {
                editHex[0] = item.hex1;
                applyFabricMaterial(swatchPreview, editHex[0], editTexture[0]);
            });
            dialogRoot.findViewById(R.id.layoutChip2).setOnClickListener(v -> {
                editHex[0] = item.hex2;
                applyFabricMaterial(swatchPreview, editHex[0], editTexture[0]);
            });
            dialogRoot.findViewById(R.id.layoutChip3).setOnClickListener(v -> {
                editHex[0] = item.hex3;
                applyFabricMaterial(swatchPreview, editHex[0], editTexture[0]);
            });
        }

        applyFabricMaterial(swatchPreview, editHex[0], editTexture[0]);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(dialogRoot)
                .create();

        dialog.setCanceledOnTouchOutside(true);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        if (!readOnly) {
            dialogRoot.findViewById(R.id.btnModalDelete).setOnClickListener(v -> {
                allSwatches.remove(item);
                saveSwatchesToStorage();
                Toast.makeText(this, item.code + " DELETED", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                if (onDataChanged != null) onDataChanged.run();
            });

            dialogRoot.findViewById(R.id.btnModalClose).setOnClickListener(v -> dialog.dismiss());

            dialogRoot.findViewById(R.id.btnModalUpdate).setOnClickListener(v -> {
                item.itemName = etItemName.getText().toString().trim();
                item.category = editCategory[0];
                item.texture = editTexture[0];
                item.hex = editHex[0];
                item.memo = etMemo.getText().toString().trim();
                saveSwatchesToStorage();
                Toast.makeText(this, item.code + " UPDATED", Toast.LENGTH_SHORT).show();
                dialog.dismiss();
                if (onDataChanged != null) onDataChanged.run();
            });
        }

        dialog.show();
    }

    private void initBookPageController() {
        TextView[] filterBtns = new TextView[]{
                pageBookView.findViewById(R.id.btnFilterAll),
                pageBookView.findViewById(R.id.btnFilterOuter),
                pageBookView.findViewById(R.id.btnFilterTop),
                pageBookView.findViewById(R.id.btnFilterBottom),
                pageBookView.findViewById(R.id.btnFilterAcc)
        };

        TextView btnPrev = pageBookView.findViewById(R.id.btnPrevPage);
        TextView btnNext = pageBookView.findViewById(R.id.btnNextPage);

        for (TextView btn : filterBtns) {
            if (btn != null) {
                if (btn.getText().toString().trim().equals(currentBookFilter)) {
                    updateArchiveFilterStyle(filterBtns, btn);
                }
                btn.setOnClickListener(v -> {
                    currentBookFilter = ((TextView) v).getText().toString().trim();
                    currentBookPage = 0;
                    updateArchiveFilterStyle(filterBtns, (TextView) v);
                    refreshBookGrid();
                });
            }
        }

        if (btnPrev != null) {
            btnPrev.setOnClickListener(v -> {
                if (currentBookPage > 0) {
                    currentBookPage--;
                    refreshBookGrid();
                }
            });
        }

        if (btnNext != null) {
            btnNext.setOnClickListener(v -> {
                List<SwatchItem> filtered = getByCategory(currentBookFilter);
                int totalPages = Math.max(1, (filtered.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
                if (currentBookPage < totalPages - 1) {
                    currentBookPage++;
                    refreshBookGrid();
                }
            });
        }

        refreshBookGrid();
    }

    private void refreshBookGrid() {
        GridLayout grid = pageBookView.findViewById(R.id.gridSwatchBook);
        TextView tvCount = pageBookView.findViewById(R.id.tvSwatchCount);
        TextView btnPrev = pageBookView.findViewById(R.id.btnPrevPage);
        TextView btnNext = pageBookView.findViewById(R.id.btnNextPage);
        TextView tvPage = pageBookView.findViewById(R.id.tvPageIndicator);

        if (grid == null) return;
        grid.removeAllViews();

        List<SwatchItem> filtered = getByCategory(currentBookFilter);
        int totalPages = Math.max(1, (filtered.size() + ITEMS_PER_PAGE - 1) / ITEMS_PER_PAGE);
        if (currentBookPage >= totalPages) {
            currentBookPage = totalPages - 1;
        }
        if (currentBookPage < 0) {
            currentBookPage = 0;
        }

        int startIndex = currentBookPage * ITEMS_PER_PAGE;
        float density = getResources().getDisplayMetrics().density;
        int swatchPx = (int) (76 * density);

        for (int slot = 0; slot < ITEMS_PER_PAGE; slot++) {
            int dataIndex = startIndex + slot;

            LinearLayout cell = new LinearLayout(this);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            lp.columnSpec = GridLayout.spec(slot % 3, 1f);
            lp.bottomMargin = (int) (14 * density);
            cell.setLayoutParams(lp);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);

            LinearLayout.LayoutParams swatchLp = new LinearLayout.LayoutParams(swatchPx, swatchPx);
            swatchLp.gravity = Gravity.CENTER_HORIZONTAL;
            PinkingSwatchView swatchView = new PinkingSwatchView(this, null);
            swatchView.setLayoutParams(swatchLp);

            LinearLayout.LayoutParams textLp1 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            textLp1.gravity = Gravity.CENTER_HORIZONTAL;

            TextView tvTitle = new TextView(this);
            tvTitle.setLayoutParams(textLp1);
            tvTitle.setGravity(Gravity.CENTER);
            tvTitle.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            if (bankPrinterFont != null) tvTitle.setTypeface(bankPrinterFont);
            tvTitle.setTextSize(8.5f);
            tvTitle.setTextColor(COLOR_INK_BLACK);
            tvTitle.setPadding(0, (int) (5 * density), 0, 0);
            tvTitle.setSingleLine(true);

            LinearLayout.LayoutParams textLp2 = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            textLp2.gravity = Gravity.CENTER_HORIZONTAL;

            TextView tvSub = new TextView(this);
            tvSub.setLayoutParams(textLp2);
            tvSub.setGravity(Gravity.CENTER);
            tvSub.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            if (bankPrinterFont != null) tvSub.setTypeface(bankPrinterFont);
            tvSub.setTextSize(8.0f);
            tvSub.setTextColor(COLOR_MUTED_GRAY);
            tvSub.setSingleLine(true);

            cell.addView(swatchView);
            cell.addView(tvTitle);
            cell.addView(tvSub);

            if (dataIndex < filtered.size()) {
                SwatchItem data = filtered.get(dataIndex);
                applyFabricMaterial(swatchView, data.hex, data.texture);
                tvTitle.setText(data.code + " · " + data.category);
                tvSub.setText(data.getDesc());
                cell.setVisibility(View.VISIBLE);

                cell.setOnClickListener(v -> showSwatchDetailDialog(
                        data,
                        false,
                        () -> {
                            refreshBookGrid();
                            refreshFitCarousels();
                        }
                ));
            } else {
                tvTitle.setText("SW-00 · OUTER");
                tvSub.setText("#000000 COTTON");
                cell.setVisibility(View.INVISIBLE);
            }

            grid.addView(cell);
        }

        if (tvCount != null) {
            tvCount.setText(String.format("%02d SWATCHES · %s", filtered.size(), currentBookFilter));
        }

        if (tvPage != null) {
            tvPage.setText(String.format("%02d / %02d", currentBookPage + 1, totalPages));
        }

        if (btnPrev != null) {
            boolean hasPrev = currentBookPage > 0;
            btnPrev.setEnabled(hasPrev);
            btnPrev.setTextColor(hasPrev ? COLOR_INK_BLACK : COLOR_DISABLED_GRAY);
        }
        if (btnNext != null) {
            boolean hasNext = currentBookPage < totalPages - 1;
            btnNext.setEnabled(hasNext);
            btnNext.setTextColor(hasNext ? COLOR_INK_BLACK : COLOR_DISABLED_GRAY);
        }
    }

    private void initFitPageController() {
        isOuterExpanded = false;
        isAccExpanded = false;

        ViewPager2 pagerOuter = pageFitView.findViewById(R.id.pagerOuter);
        ViewPager2 pagerAcc = pageFitView.findViewById(R.id.pagerAcc);
        TextView btnToggleOuter = pageFitView.findViewById(R.id.btnToggleOuterRow);
        TextView btnToggleAcc = pageFitView.findViewById(R.id.btnToggleAccRow);

        refreshFitCarousels();

        btnToggleOuter.setOnClickListener(v -> {
            isOuterExpanded = !isOuterExpanded;
            btnToggleOuter.setBackgroundColor(isOuterExpanded ? COLOR_INK_BLACK : COLOR_FIT_TOGGLE_BG);
            btnToggleOuter.setTextColor(isOuterExpanded ? COLOR_PURE_WHITE : COLOR_MUTED_GRAY);
            toggleSliderRowSmoothly(pagerOuter, isOuterExpanded);
        });

        btnToggleAcc.setOnClickListener(v -> {
            isAccExpanded = !isAccExpanded;
            btnToggleAcc.setBackgroundColor(isAccExpanded ? COLOR_INK_BLACK : COLOR_FIT_TOGGLE_BG);
            btnToggleAcc.setTextColor(isAccExpanded ? COLOR_PURE_WHITE : COLOR_MUTED_GRAY);
            toggleSliderRowSmoothly(pagerAcc, isAccExpanded);
        });
    }

    private void refreshFitCarousels() {
        ViewPager2 pagerOuter = pageFitView.findViewById(R.id.pagerOuter);
        ViewPager2 pagerTop = pageFitView.findViewById(R.id.pagerTop);
        ViewPager2 pagerBottom = pageFitView.findViewById(R.id.pagerBottom);
        ViewPager2 pagerAcc = pageFitView.findViewById(R.id.pagerAcc);

        final int UNIFIED_SWATCH_DP = 102;
        setupArc3DCarousel(pagerOuter, getByCategory("OUTER"), UNIFIED_SWATCH_DP);
        setupArc3DCarousel(pagerTop, getByCategory("TOP"), UNIFIED_SWATCH_DP);
        setupArc3DCarousel(pagerBottom, getByCategory("BOTTOM"), UNIFIED_SWATCH_DP);
        setupArc3DCarousel(pagerAcc, getByCategory("ACC"), UNIFIED_SWATCH_DP);
    }

    private void toggleSliderRowSmoothly(final ViewPager2 pager, final boolean show) {
        if (pager == null) return;
        float density = getResources().getDisplayMetrics().density;
        final int targetHeight = (int) (126 * density);

        if (show) {
            ViewGroup.LayoutParams lp = pager.getLayoutParams();
            lp.height = 0;
            pager.setLayoutParams(lp);
            pager.setAlpha(0f);
            pager.setScaleX(0.86f);
            pager.setScaleY(0.86f);
            pager.setVisibility(View.VISIBLE);

            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(340);
            anim.setInterpolator(smoothInterpolator);
            anim.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                ViewGroup.LayoutParams params = pager.getLayoutParams();
                params.height = Math.max(1, (int) (targetHeight * f));
                pager.setLayoutParams(params);
                pager.setAlpha(f);
                float scale = 0.86f + (0.14f * f);
                pager.setScaleX(scale);
                pager.setScaleY(scale);
                pager.requestTransform();
            });
            anim.start();
        } else {
            final int initialHeight = pager.getHeight() > 0 ? pager.getHeight() : targetHeight;
            ValueAnimator anim = ValueAnimator.ofFloat(1f, 0f);
            anim.setDuration(300);
            anim.setInterpolator(smoothInterpolator);
            anim.addUpdateListener(a -> {
                float f = (float) a.getAnimatedValue();
                ViewGroup.LayoutParams params = pager.getLayoutParams();
                params.height = Math.max(0, (int) (initialHeight * f));
                pager.setLayoutParams(params);
                pager.setAlpha(f);
                float scale = 0.86f + (0.14f * f);
                pager.setScaleX(scale);
                pager.setScaleY(scale);
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    pager.setVisibility(View.GONE);
                }
            });
            anim.start();
        }
    }

    private void setupArc3DCarousel(ViewPager2 pager, List<SwatchItem> items, int sizeDp) {
        SwatchSliderAdapter adapter = new SwatchSliderAdapter(pager, items, sizeDp);
        pager.setAdapter(adapter);
        pager.setOffscreenPageLimit(3);
        ChildRecyclerViewHelper.applyWeightedSwipePhysics(pager);
        pager.setPageTransformer(new StripeTiltTransformer());

        if (items.size() <= 1) {
            pager.setUserInputEnabled(false);
            pager.setCurrentItem(0, false);
        } else if (items.size() == 2) {
            pager.setUserInputEnabled(true);
            pager.setCurrentItem(0, false);
        } else {
            pager.setUserInputEnabled(true);
            int middleStart = (SwatchSliderAdapter.LOOP_COUNT / 2);
            middleStart = middleStart - (middleStart % items.size());
            pager.setCurrentItem(middleStart, false);
        }
        pager.post(pager::requestTransform);
    }

    private void animatePagerToItemWithWeight(final ViewPager2 pager, int targetPosition) {
        int current = pager.getCurrentItem();
        if (current == targetPosition || pager.isFakeDragging()) return;

        int pagePx = pager.getWidth() - pager.getPaddingLeft() - pager.getPaddingRight();
        if (pagePx <= 0) {
            pager.setCurrentItem(targetPosition, true);
            return;
        }

        final float totalDragPx = (current - targetPosition) * pagePx;
        ValueAnimator animator = ValueAnimator.ofFloat(0f, totalDragPx);
        animator.setDuration(EditorialHeaderView.WEIGHTED_SETTLE_DURATION_MS);
        animator.setInterpolator(EditorialHeaderView.WEIGHTED_SPRING_INTERPOLATOR);

        final float[] prevValue = {0f};
        pager.beginFakeDrag();
        animator.addUpdateListener(anim -> {
            if (!pager.isFakeDragging()) return;
            float val = (float) anim.getAnimatedValue();
            float delta = val - prevValue[0];
            prevValue[0] = val;
            pager.fakeDragBy(delta);
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                if (pager.isFakeDragging()) {
                    pager.endFakeDrag();
                }
            }

            @Override
            public void onAnimationCancel(Animator animation) {
                if (pager.isFakeDragging()) {
                    pager.endFakeDrag();
                }
            }
        });
        animator.start();
    }

    private static class ChildRecyclerViewHelper {
        static void applyWeightedSwipePhysics(ViewPager2 pager) {
            View child = pager.getChildAt(0);
            if (child instanceof RecyclerView) {
                RecyclerView rv = (RecyclerView) child;
                rv.setClipToPadding(false);
                rv.setClipChildren(false);
                rv.setOverScrollMode(View.OVER_SCROLL_NEVER);

                rv.setOnTouchListener(new View.OnTouchListener() {
                    private float downX = 0f;
                    private float smoothedX = 0f;

                    @Override
                    public boolean onTouch(View v, MotionEvent event) {
                        switch (event.getActionMasked()) {
                            case MotionEvent.ACTION_DOWN:
                                downX = event.getX();
                                smoothedX = downX;
                                break;
                            case MotionEvent.ACTION_MOVE:
                            case MotionEvent.ACTION_UP:
                            case MotionEvent.ACTION_CANCEL:
                                float weightedTargetX = downX + (event.getX() - downX) * 0.68f;
                                smoothedX = smoothedX + (weightedTargetX - smoothedX) * 0.75f;
                                event.setLocation(smoothedX, event.getY());
                                break;
                        }
                        return false;
                    }
                });
            }
        }
    }

    private class SwatchSliderAdapter extends RecyclerView.Adapter<SwatchSliderAdapter.Holder> {
        static final int LOOP_COUNT = 600;
        private final ViewPager2 pager;
        private final List<SwatchItem> items;
        private final int sizeDp;

        SwatchSliderAdapter(ViewPager2 pager, List<SwatchItem> items, int sizeDp) {
            this.pager = pager;
            this.items = items;
            this.sizeDp = sizeDp;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            float density = parent.getResources().getDisplayMetrics().density;
            int px = (int) (sizeDp * density);

            LinearLayout container = new LinearLayout(parent.getContext());
            container.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
            ));
            container.setOrientation(LinearLayout.VERTICAL);
            container.setGravity(Gravity.CENTER);
            container.setClipChildren(false);
            container.setClipToPadding(false);

            LinearLayout.LayoutParams swatchLp = new LinearLayout.LayoutParams(px, px);
            swatchLp.gravity = Gravity.CENTER_HORIZONTAL;
            PinkingSwatchView swatch = new PinkingSwatchView(parent.getContext(), null);
            swatch.setLayoutParams(swatchLp);

            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            labelLp.gravity = Gravity.CENTER_HORIZONTAL;

            TextView label = new TextView(parent.getContext());
            label.setLayoutParams(labelLp);
            label.setGravity(Gravity.CENTER);
            label.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
            if (bankPrinterFont != null) label.setTypeface(bankPrinterFont);
            label.setTextSize(8.5f);
            label.setTextColor(COLOR_INK_BLACK);
            label.setPadding(0, (int) (0), 0, 0);

            container.addView(swatch);
            container.addView(label);
            return new Holder(container, swatch, label);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            if (items.isEmpty()) return;
            SwatchItem item = items.get(position % items.size());
            applyFabricMaterial(holder.swatch, item.hex, item.texture);
            holder.label.setText(item.code + " · " + item.texture);

            holder.itemView.setOnClickListener(v -> {
                if (pager.getCurrentItem() != position) {
                    animatePagerToItemWithWeight(pager, position);
                } else {
                    showSwatchDetailDialog(item, true, null);
                }
            });
        }

        @Override
        public int getItemCount() {
            if (items.isEmpty()) return 0;
            if (items.size() <= 2) return items.size();
            return LOOP_COUNT;
        }

        class Holder extends RecyclerView.ViewHolder {
            PinkingSwatchView swatch;
            TextView label;

            Holder(View v, PinkingSwatchView s, TextView l) {
                super(v);
                this.swatch = s;
                this.swatch.setFocusBlur(0f);
                this.label = l;
            }
        }
    }

    private void updateSelectorStyle(TextView[] buttons, TextView selected) {
        for (TextView btn : buttons) {
            if (btn == null) continue;
            if (btn == selected) {
                btn.setBackgroundColor(COLOR_INK_BLACK);
                btn.setTextColor(COLOR_PURE_WHITE);
            } else {
                btn.setBackgroundColor(COLOR_WELL_LIGHT);
                btn.setTextColor(COLOR_MUTED_GRAY);
            }
        }
    }

    private void updateArchiveFilterStyle(TextView[] buttons, TextView selected) {
        for (TextView btn : buttons) {
            if (btn == null) continue;
            if (btn == selected) {
                btn.setTextColor(COLOR_INK_BLACK);
                if (bankPrinterFont != null) btn.setTypeface(bankPrinterFont, Typeface.BOLD);
            } else {
                btn.setTextColor(COLOR_FILTER_INACTIVE);
                if (bankPrinterFont != null) btn.setTypeface(bankPrinterFont, Typeface.NORMAL);
            }
        }
    }
}