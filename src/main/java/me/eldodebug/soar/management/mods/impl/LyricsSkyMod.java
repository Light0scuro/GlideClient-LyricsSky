package me.eldodebug.soar.management.mods.impl;

import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import org.lwjgl.input.Keyboard;

import me.eldodebug.soar.Glide;
import me.eldodebug.soar.gui.GuiEditHUD;
import me.eldodebug.soar.gui.GuiLyricsStudio;
import me.eldodebug.soar.management.color.AccentColor;
import me.eldodebug.soar.management.event.EventTarget;
import me.eldodebug.soar.management.event.impl.EventKey;
import me.eldodebug.soar.management.event.impl.EventRender2D;
import me.eldodebug.soar.management.event.impl.EventRender3D;
import me.eldodebug.soar.management.event.impl.EventTick;
import me.eldodebug.soar.management.language.TranslateText;
import me.eldodebug.soar.management.mods.HUDMod;
import me.eldodebug.soar.management.mods.impl.lyricsky.ColorMath;
import me.eldodebug.soar.management.mods.impl.lyricsky.FontCatalog;
import me.eldodebug.soar.management.mods.impl.lyricsky.LookCatalog;
import me.eldodebug.soar.management.mods.impl.lyricsky.LookCode;
import me.eldodebug.soar.management.mods.impl.lyricsky.LyricFonts;
import me.eldodebug.soar.management.mods.impl.lyricsky.LyricLine;
import me.eldodebug.soar.management.mods.impl.lyricsky.LyricsProvider;
import me.eldodebug.soar.management.mods.impl.lyricsky.NvgFonts;
import me.eldodebug.soar.management.mods.impl.lyricsky.SkyMath;
import me.eldodebug.soar.management.mods.impl.lyricsky.SpotifyBridge;
import me.eldodebug.soar.management.mods.impl.lyricsky.WordAnim;
import me.eldodebug.soar.management.mods.settings.impl.BooleanSetting;
import me.eldodebug.soar.management.mods.settings.impl.ColorSetting;
import me.eldodebug.soar.management.mods.settings.impl.ComboSetting;
import me.eldodebug.soar.management.mods.settings.impl.KeybindSetting;
import me.eldodebug.soar.management.mods.settings.impl.NumberSetting;
import me.eldodebug.soar.management.mods.settings.impl.TextSetting;
import me.eldodebug.soar.management.mods.settings.impl.combo.Option;
import me.eldodebug.soar.management.nanovg.NanoVGManager;
import me.eldodebug.soar.management.nanovg.font.Font;
import me.eldodebug.soar.management.nanovg.font.Fonts;
import me.eldodebug.soar.management.notification.NotificationType;
import me.eldodebug.soar.utils.ColorUtils;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.WorldRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;

/**
 * Lyrics sincronizzate della canzone Spotify in ascolto.
 *
 * Nel mondo: Sky (scritte in grande sulla cupola attorno a te) o Floating (davanti a te, sempre dove guardi).
 * Sull'HUD (spostabile e ridimensionabile nell'editor di Glide): barra karaoke e/o sottotitoli.
 * Parola per parola o a riga intera, con preset di stile, gradiente o colore del cielo, scheda "now playing"
 * e una schermata "Lyrics Studio" con anteprima dal vivo.
 *
 * Ottimizzazione: rete e lettura di Spotify girano su thread separati; nel mondo le parole sono texture in
 * cache (colori e gradiente sono solo colori dei vertici); nessuna allocazione per frame nel mondo; si
 * disegnano solo le righe nella finestra di tempo visibile e davanti alla camera.
 */
public class LyricsSkyMod extends HUDMod {

	private static final List<LyricLine> EMPTY = Collections.emptyList();

	// unita' di mondo per pixel di raster del font grande
	private static final float WORLD_PER_PX = 0.0105f;
	private static final float ROW_LIMIT_SKY = 520f;
	private static final float ROW_LIMIT_FLOAT = 460f;
	private static final double CARD_SECS = 5.0;

	// HUD, in unita' non scalate
	private static final float BAR_W = 270f, BAR_H = 20f, SUB_W = 380f, SUB_SIZE = 15f;

	private static final String[] ANIM_NAMES = { "pop", "fade", "rise", "zoom" };
	private static final String[] CASE_NAMES = { "normal", "upper", "lower" };

	private static ArrayList<Option> opts(TranslateText... keys) {

		ArrayList<Option> list = new ArrayList<Option>();

		for (TranslateText k : keys) {
			list.add(new Option(k));
		}

		return list;
	}

	/** Opzioni di un combo a partire da un prefisso e dagli id (es. LYRICS_FONT_ + "poppins"). */
	private static ArrayList<Option> optsFor(String prefix, String... ids) {

		ArrayList<Option> list = new ArrayList<Option>();

		for (String id : ids) {
			list.add(new Option(TranslateText.valueOf(prefix + id.toUpperCase(Locale.ROOT))));
		}

		return list;
	}

	private static String[] fontIds() {

		String[] ids = new String[FontCatalog.ALL.length];

		for (int i = 0; i < ids.length; i++) {
			ids[i] = FontCatalog.ALL[i].id;
		}

		return ids;
	}

	private static String[] lookIds() {

		String[] ids = new String[LookCatalog.ALL.length];

		for (int i = 0; i < ids.length; i++) {
			ids[i] = LookCatalog.ALL[i].id;
		}

		return ids;
	}

	// ---- dove e come

	public ComboSetting whereSetting = new ComboSetting(TranslateText.LYRICS_WHERE, this, TranslateText.LYRICS_WHERE_SKY,
			opts(TranslateText.LYRICS_WHERE_SKY, TranslateText.LYRICS_WHERE_FLOATING, TranslateText.LYRICS_WHERE_OFF));
	public ComboSetting showSetting = new ComboSetting(TranslateText.LYRICS_SHOW, this, TranslateText.LYRICS_SHOW_WORD,
			opts(TranslateText.LYRICS_SHOW_WORD, TranslateText.LYRICS_SHOW_LINE));
	public BooleanSetting followSetting = new BooleanSetting(TranslateText.FOLLOW_VIEW, this, true);

	// ---- stile
	public ComboSetting lookSetting = new ComboSetting(TranslateText.LYRICS_LOOK, this, TranslateText.LYRICS_LOOK_LAVENDER, optsFor("LYRICS_LOOK_", lookIds()));
	public ComboSetting animationSetting = new ComboSetting(TranslateText.LYRICS_ANIMATION, this, TranslateText.LYRICS_ANIM_POP,
			opts(TranslateText.LYRICS_ANIM_POP, TranslateText.LYRICS_ANIM_FADE, TranslateText.LYRICS_ANIM_RISE, TranslateText.LYRICS_ANIM_ZOOM));
	public ComboSetting caseSetting = new ComboSetting(TranslateText.LYRICS_CASE, this, TranslateText.LYRICS_CASE_NORMAL,
			opts(TranslateText.LYRICS_CASE_NORMAL, TranslateText.LYRICS_CASE_UPPER, TranslateText.LYRICS_CASE_LOWER));
	public ComboSetting fontSetting = new ComboSetting(TranslateText.LYRICS_FONT, this, TranslateText.LYRICS_FONT_POPPINS, optsFor("LYRICS_FONT_", fontIds()));
	public TextSetting customFontSetting = new TextSetting(TranslateText.LYRICS_CUSTOM_FONT, this, "");

	public ComboSetting colorModeSetting = new ComboSetting(TranslateText.LYRICS_COLOR_MODE, this, TranslateText.LYRICS_COLOR_GRADIENT,
			opts(TranslateText.LYRICS_COLOR_GRADIENT, TranslateText.LYRICS_COLOR_ONE, TranslateText.LYRICS_COLOR_SKY,
					TranslateText.LYRICS_COLOR_RAINBOW, TranslateText.LYRICS_COLOR_THEME));
	public ColorSetting gradientStartSetting = new ColorSetting(TranslateText.LYRICS_GRADIENT_START, this, new Color(255, 255, 255), false);
	public ColorSetting gradientEndSetting = new ColorSetting(TranslateText.LYRICS_GRADIENT_END, this, new Color(196, 181, 253), false);
	public ColorSetting otherColorSetting = new ColorSetting(TranslateText.OTHER_LINES_COLOR, this, new Color(190, 190, 205), false);

	public NumberSetting opacitySetting = new NumberSetting(TranslateText.LYRICS_OPACITY, this, 1.0, 0.1, 1.0, false);
	public NumberSetting emphasisSetting = new NumberSetting(TranslateText.LYRICS_EMPHASIS, this, 32, 0, 80, true);
	public BooleanSetting glowSetting = new BooleanSetting(TranslateText.LYRICS_GLOW, this, false);
	public BooleanSetting shadowSetting = new BooleanSetting(TranslateText.SHADOW, this, true);
	public NumberSetting shadowStrengthSetting = new NumberSetting(TranslateText.LYRICS_SHADOW_STRENGTH, this, 1.0, 0.2, 2.0, false);
	public BooleanSetting beatSetting = new BooleanSetting(TranslateText.LYRICS_BEAT, this, false);

	// ---- geometria nel mondo
	public NumberSetting scaleSetting = new NumberSetting(TranslateText.SCALE, this, 1.4, 0.3, 4.0, false);
	public NumberSetting distanceSetting = new NumberSetting(TranslateText.DISTANCE, this, 18, 5, 60, true);
	public NumberSetting heightSetting = new NumberSetting(TranslateText.HEIGHT, this, 28, 0, 80, true);
	public NumberSetting spreadSetting = new NumberSetting(TranslateText.LYRICS_SPREAD, this, 35, 10, 90, true);
	public NumberSetting tiltSetting = new NumberSetting(TranslateText.LYRICS_TILT, this, 8, 0, 30, true);
	public NumberSetting fadeSetting = new NumberSetting(TranslateText.LYRICS_FADE_TIME, this, 1.8, 0.5, 5.0, false);
	public NumberSetting linesSetting = new NumberSetting(TranslateText.LINES_SHOWN, this, 3, 1, 6, true);
	public BooleanSetting curveSetting = new BooleanSetting(TranslateText.LYRICS_CURVE, this, true);
	public ComboSetting layoutSetting = new ComboSetting(TranslateText.LYRICS_LAYOUT, this, TranslateText.LYRICS_LAYOUT_LINE,
			opts(TranslateText.LYRICS_LAYOUT_LINE, TranslateText.LYRICS_LAYOUT_SCATTER));
	public NumberSetting orbitSetting = new NumberSetting(TranslateText.LYRICS_ORBIT, this, 0, 0, 20, false);
	public ComboSetting visibilitySetting = new ComboSetting(TranslateText.LYRICS_VISIBILITY, this, TranslateText.LYRICS_VIS_ALWAYS,
			opts(TranslateText.LYRICS_VIS_ALWAYS, TranslateText.LYRICS_VIS_DAY, TranslateText.LYRICS_VIS_NIGHT));
	public BooleanSetting titleCardSetting = new BooleanSetting(TranslateText.LYRICS_TITLE_CARD, this, true);

	// ---- HUD
	public ComboSetting hudSetting = new ComboSetting(TranslateText.LYRICS_HUD, this, TranslateText.LYRICS_HUD_BAR,
			opts(TranslateText.LYRICS_HUD_BAR, TranslateText.LYRICS_HUD_SUBS, TranslateText.LYRICS_HUD_BOTH, TranslateText.LYRICS_HUD_CARD, TranslateText.LYRICS_HUD_OFF));
	public BooleanSetting hudTimeSetting = new BooleanSetting(TranslateText.LYRICS_HUD_TIME, this, true);
	public BooleanSetting hudEqSetting = new BooleanSetting(TranslateText.LYRICS_HUD_EQ, this, true);

	// ---- fonti e sincronizzazione
	public NumberSetting offsetSetting = new NumberSetting(TranslateText.TIMING_OFFSET, this, 0, -3000, 3000, true);
	public BooleanSetting extraSourceSetting = new BooleanSetting(TranslateText.LYRICS_EXTRA_SOURCE, this, true);
	public BooleanSetting hidePausedSetting = new BooleanSetting(TranslateText.LYRICS_HIDE_PAUSED, this, false);
	public BooleanSetting anyPlayerSetting = new BooleanSetting(TranslateText.LYRICS_ANY_PLAYER, this, false);
	public KeybindSetting toggleKeySetting = new KeybindSetting(TranslateText.LYRICS_TOGGLE_KEY, this, Keyboard.KEY_NONE);

	/** "Pulsante": quando viene acceso apre il Lyrics Studio e si rispegne da solo. */
	public BooleanSetting openStudioSetting = new BooleanSetting(TranslateText.LYRICS_OPEN_STUDIO, this, false);

	private final SpotifyBridge bridge = new SpotifyBridge();
	private final LyricFonts fonts = new LyricFonts();
	private final WordAnim anim = new WordAnim();
	private final AtomicInteger generation = new AtomicInteger();

	private volatile List<LyricLine> lyrics = EMPTY;
	private volatile boolean notFoundPending;

	private String currentKey = "";
	private int lineIndex;
	private long cardStartNano;

	private String lastFontId = "", lastCustom = "";
	private Option lastLook;

	// impostazioni lette una volta per frame
	private int fCase, fAnim;
	private float fEmph, fOpacity;
	private boolean fGlow, fShadow, fBeat, fRainbow;
	private float fPulse, fShadowStrength, fScatterYaw, fTilt, rainbowPhase, orbitDeg;
	private boolean hidden, bridgeAny;

	// posizioni delle righe nel cielo, riusate (nessuna allocazione per frame)
	private static final class Placement {
		int idx = -1;
		float yawRel, yawAbs, elev, dist, roll, size;
	}

	private final Placement[] placements = new Placement[16];
	private long rng = 0x9E3779B97F4A7C15L;

	private float skyYaw;
	private boolean skyInit;
	private long lastFrameNano;

	private final float[] gs = new float[3], ge = new float[3], un = new float[3], cl = new float[3], cr = new float[3];
	private final float[] pos = new float[4], rb = new float[3];

	// HUD
	private Font hudFont;
	private String hudTitle = "", hudArtist = "";
	private long hudDur;
	private Font cardFont;
	private String cardTitleSrc = "", cardTitleOut = "", cardArtistSrc = "", cardArtistOut = "";
	private int cardPosSec = -1;
	private String cardPosStr = "0:00", cardDurStr = "0:00";
	private long cardDurFor = -1L;
	private boolean positioned;
	private String timeStr = "0:00";
	private int timeSec = -1;
	private float barScroll;
	private long lastBarNano;
	private final String[] hudWords = new String[64];
	private final float[] hudX = new float[64], hudW = new float[64], hudRowW = new float[64];
	private final int[] hudRow = new int[64];
	private final List<LyricLine> demoLines = Arrays.asList(new LyricLine(0, "Your lyrics will appear here"), new LyricLine(4000, "Move and resize this box"));

	public LyricsSkyMod() {

		super(TranslateText.LYRICS_SKY, TranslateText.LYRICS_SKY_DESCRIPTION, "spotify lyrics sky music karaoke");

		for (int i = 0; i < placements.length; i++) {
			placements[i] = new Placement();
		}
	}

	@Override
	public void onEnable() {

		super.onEnable();

		if (!isToggled()) {
			return;
		}

		if (!SpotifyBridge.isSupported()) {
			Glide.getInstance().getNotificationManager().post(getName(), "Windows only", NotificationType.WARNING);
			setToggled(false);
			return;
		}

		// cartelle dove l'utente puo' mettere i propri font (.ttf / .otf) e i file .lrc personali
		new File(Glide.getInstance().getFileManager().getGlideDir(), "fonts").mkdirs();
		new File(Glide.getInstance().getFileManager().getGlideDir(), "lyrics").mkdirs();

		currentKey = "";
		skyInit = false;
		lastLook = null;
		bridgeAny = anyPlayerSetting.isToggled();
		bridge.start(bridgeAny);
	}

	@Override
	public void onDisable() {

		super.onDisable();

		bridge.stop();
		generation.incrementAndGet();
		lyrics = EMPTY;
		currentKey = "";
		fonts.clear();
		resetPlacements();
	}

	private void resetPlacements() {

		for (Placement p : placements) {
			p.idx = -1;
		}
	}

	private TranslateText where() {
		return whereSetting.getOption().getTranslate();
	}

	private TranslateText hud() {
		return hudSetting.getOption().getTranslate();
	}

	/** Id dopo il prefisso (es. LYRICS_FONT_POPPINS -> poppins). I prefissi usati hanno tutti 12 caratteri. */
	private static String idOf(TranslateText t) {
		return t.name().substring(12).toLowerCase(Locale.ROOT);
	}

	// ------------------------------------------------------------------ preset

	private static Option optionFor(ComboSetting setting, String prefix, String id) {
		return setting.getOptionByNameKey(TranslateText.valueOf(prefix + id.toUpperCase(Locale.ROOT)).getKey());
	}

	private static void setColor(ColorSetting cs, float[] rgb) {

		Color c = new Color(Math.round(rgb[0] * 255f), Math.round(rgb[1] * 255f), Math.round(rgb[2] * 255f));

		// il selettore colore lavora in HSB: teniamo allineati anche quei valori
		cs.setColor(c);
		cs.setHue(ColorUtils.getHue(c));
		cs.setSaturation(ColorUtils.getSaturation(c));
		cs.setBrightness(ColorUtils.getBrightness(c));
	}

	/** Copia nelle impostazioni font, colori, maiuscole, glow e animazione del preset (poi restano modificabili). */
	public void applyLook(LookCatalog.Look look) {

		if (look == null || look.isCustom()) {
			return;
		}

		fontSetting.setOption(optionFor(fontSetting, "LYRICS_FONT_", look.font));
		setColor(gradientStartSetting, look.a);
		setColor(gradientEndSetting, look.b);
		caseSetting.setOption(optionFor(caseSetting, "LYRICS_CASE_", CASE_NAMES[look.textCase]));
		glowSetting.setToggled(look.glow);
		animationSetting.setOption(optionFor(animationSetting, "LYRICS_ANIM_", ANIM_NAMES[look.anim]));
	}

	private static void setColor(ColorSetting cs, int rgb) {
		setColor(cs, new float[] { ((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f });
	}

	/** Codice di testo del look attuale, da condividere con un amico. */
	public String exportLook() {

		String font = currentFontId();

		// il font personale e' un file sul tuo PC: non si puo' condividere
		if (font.equals("custom")) {
			font = "semibold";
		}

		return LookCode.encode(font, gradientStartSetting.getColor().getRGB(), gradientEndSetting.getColor().getRGB(), caseMode(), animMode(), glowSetting.isToggled());
	}

	/** Applica un codice look. Ritorna false, senza cambiare nulla, se il codice non e' valido. */
	public boolean importLook(String code) {

		LookCode.Data d = LookCode.decode(code);

		if (d == null) {
			return false;
		}

		fontSetting.setOption(optionFor(fontSetting, "LYRICS_FONT_", d.font));
		setColor(gradientStartSetting, d.a);
		setColor(gradientEndSetting, d.b);
		caseSetting.setOption(optionFor(caseSetting, "LYRICS_CASE_", CASE_NAMES[d.textCase]));
		animationSetting.setOption(optionFor(animationSetting, "LYRICS_ANIM_", ANIM_NAMES[d.anim]));
		glowSetting.setToggled(d.glow);

		// il look importato non e' uno dei preset: lo segniamo come "Custom"
		lookSetting.setOption(optionFor(lookSetting, "LYRICS_LOOK_", "custom"));
		lastLook = lookSetting.getOption();
		return true;
	}

	/** Sceglie un preset (usato dallo Studio): lo registra e ne applica i valori. */
	public void selectLook(LookCatalog.Look look) {

		lookSetting.setOption(optionFor(lookSetting, "LYRICS_LOOK_", look.id));
		lastLook = lookSetting.getOption();
		applyLook(look);
	}

	public LookCatalog.Look currentLook() {
		return LookCatalog.find(idOf(lookSetting.getOption().getTranslate()));
	}

	/** Id del font scelto (voce del catalogo o "custom"). */
	public String currentFontId() {
		return idOf(fontSetting.getOption().getTranslate());
	}

	// ------------------------------------------------------------------ logica (tick)

	@EventTarget
	public void onTick(EventTick event) {

		updateFont();

		// cambio di lettore (Spotify / qualsiasi): la lettura viene riavviata in modo sicuro
		if (anyPlayerSetting.isToggled() != bridgeAny) {
			bridgeAny = anyPlayerSetting.isToggled();
			bridge.start(bridgeAny);
			currentKey = "";
		}

		// preset scelto dal menu: copia i suoi valori nelle impostazioni (restano poi modificabili)
		Option look = lookSetting.getOption();

		if (lastLook == null) {
			lastLook = look;
		} else if (look != lastLook) {
			lastLook = look;
			applyLook(currentLook());
		}

		if (openStudioSetting.isToggled()) {
			openStudioSetting.setToggled(false);
			mc.displayGuiScreen(new GuiLyricsStudio(this, mc.currentScreen));
		}

		if (notFoundPending) {
			notFoundPending = false;
			Glide.getInstance().getNotificationManager().post(getName(), "No synced lyrics found", NotificationType.INFO);
		}

		SpotifyBridge.Snapshot s = bridge.get();

		if (s == null) {
			return;
		}

		String key = s.artist + '\u0000' + s.title;

		if (key.equals(currentKey)) {
			return;
		}

		currentKey = key;
		lineIndex = 0;
		lyrics = EMPTY;
		cardStartNano = System.nanoTime();
		resetPlacements();

		final int gen = generation.incrementAndGet();
		File lyricsDir = new File(Glide.getInstance().getFileManager().getGlideDir(), "lyrics");

		LyricsProvider.fetch(s.artist, s.title, s.durationMs, lyricsDir, extraSourceSetting.isToggled(), new LyricsProvider.Callback() {
			@Override
			public void onResult(List<LyricLine> lines) {

				if (generation.get() != gen) {
					return;
				}

				lyrics = lines;

				if (lines.isEmpty()) {
					notFoundPending = true;
				}
			}
		});
	}

	@EventTarget
	public void onKey(EventKey event) {

		int key = toggleKeySetting.getKeyCode();

		// il tasto mostra/nasconde le lyrics senza spegnere il modulo (solo in gioco, non nei menu)
		if (key != Keyboard.KEY_NONE && event.getKeyCode() == key && mc.currentScreen == null) {
			hidden = !hidden;
			Glide.getInstance().getNotificationManager().post(getName(), hidden ? "Lyrics hidden" : "Lyrics shown", NotificationType.INFO);
		}
	}

	private void updateFont() {

		String id = currentFontId();
		String custom = customFontSetting.getText();

		if (fonts.isReady() && id.equals(lastFontId) && (!id.equals("custom") || custom.equals(lastCustom))) {
			return;
		}

		lastFontId = id;
		lastCustom = custom;

		fonts.configure(id + '|' + (id.equals("custom") ? custom : ""), LyricFonts.load(id, custom, fontsDir()));
	}

	public int caseMode() {

		TranslateText c = caseSetting.getOption().getTranslate();
		return c == TranslateText.LYRICS_CASE_UPPER ? LookCatalog.CASE_UPPER : (c == TranslateText.LYRICS_CASE_LOWER ? LookCatalog.CASE_LOWER : LookCatalog.CASE_NORMAL);
	}

	public int animMode() {

		TranslateText a = animationSetting.getOption().getTranslate();
		return a == TranslateText.LYRICS_ANIM_FADE ? LookCatalog.ANIM_FADE : (a == TranslateText.LYRICS_ANIM_RISE ? LookCatalog.ANIM_RISE : (a == TranslateText.LYRICS_ANIM_ZOOM ? LookCatalog.ANIM_ZOOM : LookCatalog.ANIM_POP));
	}

	private void readSettings() {

		fCase = caseMode();
		fAnim = animMode();
		fEmph = emphasisSetting.getValueFloat() / 100f;
		fOpacity = opacitySetting.getValueFloat();
		fGlow = glowSetting.isToggled();
		fShadow = shadowSetting.isToggled();
		fBeat = beatSetting.isToggled();
		fShadowStrength = shadowStrengthSetting.getValueFloat();
		fRainbow = colorModeSetting.getOption().getTranslate() == TranslateText.LYRICS_COLOR_RAINBOW;
		rainbowPhase = (float) ((System.nanoTime() / 1.0E9) * 0.12 % 1.0);
	}

	private double songTime(SpotifyBridge.Snapshot s, long now) {

		double t = s.positionMs + offsetSetting.getValue();

		if (s.playing) {
			t += (now - s.nanoStamp) / 1000000.0;
		}

		if (s.durationMs > 0 && t > s.durationMs) {
			t = s.durationMs;
		}

		return t;
	}

	/** Sposta l'indice della riga corrente (pochi passi per frame). Ritorna -1 prima della prima riga. */
	private int advanceIndex(List<LyricLine> ls, double t) {

		int n = ls.size();

		if (lineIndex >= n) {
			lineIndex = n - 1;
		}

		while (lineIndex + 1 < n && ls.get(lineIndex + 1).timeMs <= t) {
			lineIndex++;
		}

		while (lineIndex > 0 && ls.get(lineIndex).timeMs > t) {
			lineIndex--;
		}

		return ls.get(0).timeMs > t ? -1 : lineIndex;
	}

	private float rand() {
		rng ^= rng << 13;
		rng ^= rng >>> 7;
		rng ^= rng << 17;
		return (rng >>> 40) / 16777216f;
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static void load(float[] dst, Color c) {
		dst[0] = c.getRed() / 255f;
		dst[1] = c.getGreen() / 255f;
		dst[2] = c.getBlue() / 255f;
	}

	/** Colori della frame: gradiente (dalle impostazioni), colore unico o colore del cielo. */
	private void prepareColors(float pt, Entity view) {

		load(gs, gradientStartSetting.getColor());
		load(ge, gradientEndSetting.getColor());

		TranslateText mode = colorModeSetting.getOption().getTranslate();

		if (mode == TranslateText.LYRICS_COLOR_ONE) {
			System.arraycopy(gs, 0, ge, 0, 3);
		} else if (mode == TranslateText.LYRICS_COLOR_SKY && mc.theWorld != null && view != null) {

			// tinta chiara del colore del cielo, cosi' il testo "si intona" con l'ora e il bioma
			Vec3 sky = mc.theWorld.getSkyColor(view, pt);
			gs[0] = lerp((float) sky.xCoord, 1f, 0.72f);
			gs[1] = lerp((float) sky.yCoord, 1f, 0.72f);
			gs[2] = lerp((float) sky.zCoord, 1f, 0.72f);

			for (int i = 0; i < 3; i++) {
				ge[i] = lerp(gs[i], 1f, 0.3f);
			}
		} else if (mode == TranslateText.LYRICS_COLOR_THEME) {

			// i due colori dell'accento scelto nelle impostazioni di Glide
			AccentColor accent = Glide.getInstance().getColorManager().getCurrentColor();
			load(gs, accent.getColor1());
			load(ge, accent.getColor2());
		}

		load(un, otherColorSetting.getColor());
	}

	/** Colore di una parola in un punto del gradiente (f = 0..1 lungo la riga). */
	private void gradColor(float[] dst, float f, float mix, float white) {

		if (fRainbow) {
			ColorMath.rainbow(f, rainbowPhase, rb);
		}

		for (int i = 0; i < 3; i++) {
			float c = fRainbow ? rb[i] : lerp(gs[i], ge[i], f);
			c = lerp(un[i], c, mix);
			dst[i] = lerp(c, 1f, white);
		}
	}

	private File fontsDirCache;

	public File fontsDir() {

		if (fontsDirCache == null) {
			fontsDirCache = new File(Glide.getInstance().getFileManager().getGlideDir(), "fonts");
		}

		return fontsDirCache;
	}

	// ------------------------------------------------------------------ disegno di una parola (mondo)

	private static void quad(WorldRenderer wr, float x0, float y0, float x1, float y1,
			float rl, float gl, float bl, float rr, float gr, float br, float a) {

		wr.pos(x0, y0, 0.0).tex(0.0, 0.0).color(rl, gl, bl, a).endVertex();
		wr.pos(x0, y1, 0.0).tex(0.0, 1.0).color(rl, gl, bl, a).endVertex();
		wr.pos(x1, y1, 0.0).tex(1.0, 1.0).color(rr, gr, br, a).endVertex();
		wr.pos(x1, y0, 0.0).tex(1.0, 0.0).color(rr, gr, br, a).endVertex();
	}

	/** Disegna una parola centrata in (cx, cy); sc = fattore di scala. Alone, ombra e testo in un'unica chiamata. */
	private void drawWord(Tessellator tess, WorldRenderer wr, LyricFonts.Word w, float cx, float cy, float sc,
			float[] left, float[] right, float a) {

		float hw = (w.adv / 2f + LyricFonts.PAD) * sc, hh = w.h / 2f * sc;

		GlStateManager.bindTexture(w.tex);
		wr.begin(7, DefaultVertexFormats.POSITION_TEX_COLOR);

		float glow = fGlow ? 1f : 0f;

		if (fBeat) {
			// con "glow with the beat" l'alone pulsa su ogni parola cantata
			glow = Math.max(glow * 0.5f, fPulse);
		}

		if (glow > 0.02f) {
			// alone: una copia piu' grande e molto trasparente nel colore del testo
			float k = fBeat ? 1.12f + 0.2f * glow : 1.2f;
			float ga = fBeat ? a * 0.34f * glow : a * 0.3f;
			quad(wr, cx - hw * k, cy - hh * k, cx + hw * k, cy + hh * k, left[0], left[1], left[2], right[0], right[1], right[2], ga);
		}

		if (fShadow) {
			float off = w.h * 0.045f * sc;
			quad(wr, cx - hw + off, cy - hh + off * 1.3f, cx + hw + off, cy + hh + off * 1.3f, 0f, 0f, 0f, 0f, 0f, 0f, a * Math.min(0.9f, 0.5f * fShadowStrength));
		}

		quad(wr, cx - hw, cy - hh, cx + hw, cy + hh, left[0], left[1], left[2], right[0], right[1], right[2], a);
		tess.draw();
	}

	// ------------------------------------------------------------------ rendering 3D (Sky e Floating)

	private void worldState() {

		GlStateManager.enableTexture2D();
		GlStateManager.disableLighting();
		GlStateManager.disableDepth();
		GlStateManager.depthMask(false);
		GlStateManager.disableCull();
		GlStateManager.enableBlend();
		GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
	}

	private void worldStateEnd() {

		GlStateManager.enableCull();
		GlStateManager.depthMask(true);
		GlStateManager.enableDepth();
		GlStateManager.disableBlend();
		GlStateManager.color(1f, 1f, 1f, 1f);
	}

	@EventTarget
	public void onRender3D(EventRender3D event) {

		SpotifyBridge.Snapshot s = bridge.get();
		List<LyricLine> ls = lyrics;
		Entity view = mc.getRenderViewEntity();
		TranslateText where = where();

		if (s == null || mc.theWorld == null || view == null || mc.gameSettings.hideGUI || !fonts.isReady()
				|| where == TranslateText.LYRICS_WHERE_OFF || hidden || (hidePausedSetting.isToggled() && !s.playing)) {
			return;
		}

		// visibilita' per ora del giorno
		TranslateText vis = visibilitySetting.getOption().getTranslate();

		if (vis != TranslateText.LYRICS_VIS_ALWAYS && mc.theWorld.isDaytime() != (vis == TranslateText.LYRICS_VIS_DAY)) {
			return;
		}

		readSettings();

		long now = System.nanoTime();
		float pt = event.getPartialTicks();

		float vYaw = view.prevRotationYaw + MathHelper.wrapAngleTo180_float(view.rotationYaw - view.prevRotationYaw) * pt;
		float vPitch = view.prevRotationPitch + (view.rotationPitch - view.prevRotationPitch) * pt;
		float dt = lastFrameNano == 0L ? 0f : Math.min(0.1f, (now - lastFrameNano) / 1.0E9f);
		lastFrameNano = now;

		// orbita lenta: le scritte girano attorno a te
		orbitDeg += dt * orbitSetting.getValueFloat();

		if (orbitDeg >= 360f) {
			orbitDeg -= 360f;
		}

		// l'angolo "morbido" con cui le scritte seguono lo sguardo
		if (!skyInit) {
			skyYaw = vYaw;
			skyInit = true;
		} else {
			skyYaw += MathHelper.wrapAngleTo180_float(vYaw - skyYaw) * (1f - (float) Math.exp(-4f * dt));
		}

		prepareColors(pt, view);

		boolean stateSet = false;
		float eye = view.getEyeHeight();

		if (!ls.isEmpty()) {

			double t = songTime(s, now);
			advanceIndex(ls, t);
			stateSet = drawLines(ls, t, vYaw, vPitch, eye, where == TranslateText.LYRICS_WHERE_SKY);
		}

		// scheda "now playing"
		double since = (now - cardStartNano) / 1.0E9;

		if (titleCardSetting.isToggled() && cardStartNano != 0L && since < CARD_SECS) {

			if (!stateSet) {
				worldState();
				stateSet = true;
			}

			drawCard(s, since, vPitch, eye);
		}

		if (stateSet) {
			worldStateEnd();
		}
	}

	private void spawn(Placement p, int idx) {

		p.idx = idx;

		float sign = (idx & 1) == 0 ? 1f : -1f;
		p.yawRel = sign * (0.25f + 0.75f * rand()) * spreadSetting.getValueFloat();
		p.yawAbs = skyYaw + p.yawRel;
		p.elev = heightSetting.getValueFloat() + ((idx & 1) == 0 ? 3f : -4f) + (rand() - 0.5f) * 8f;
		p.dist = distanceSetting.getValueFloat() * (0.85f + 0.3f * rand());
		p.roll = (rand() - 0.5f) * 2f * tiltSetting.getValueFloat();
		p.size = 0.9f + 0.35f * rand();
	}

	/** Disegna le righe visibili. Ritorna true se ha attivato lo stato GL (da ripristinare dal chiamante). */
	private boolean drawLines(List<LyricLine> ls, double t, float vYaw, float vPitch, float eye, boolean sky) {

		int n = ls.size();
		int lo = Math.max(0, lineIndex - (sky ? linesSetting.getValueInt() : 2) + 1);
		int hi = Math.min(n - 1, lineIndex + 1);
		float fadeMs = fadeSetting.getValueFloat() * 1000f;

		boolean reveal = showSetting.getOption().getTranslate() == TranslateText.LYRICS_SHOW_WORD;
		boolean scatter = sky && layoutSetting.getOption().getTranslate() == TranslateText.LYRICS_LAYOUT_SCATTER;
		boolean curved = sky && !scatter && curveSetting.isToggled();
		fScatterYaw = Math.max(12f, spreadSetting.getValueFloat() * 0.6f);
		fTilt = tiltSetting.getValueFloat();
		boolean follow = followSetting.isToggled();
		float userScale = scaleSetting.getValueFloat();
		float rowLimit = sky ? ROW_LIMIT_SKY : ROW_LIMIT_FLOAT;
		float rowH = fonts.height(LyricFonts.BIG) * 1.12f;

		boolean stateSet = false;

		for (int i = lo; i <= hi; i++) {

			LyricLine l = ls.get(i);
			long start = l.timeMs;
			long span = WordAnim.spanOf(ls, i);
			double spanEnd = start + span;

			if (t < start - 250.0 || t > spanEnd + fadeMs) {
				continue;
			}

			float yawC, elev, dist, roll, size;

			if (sky) {

				Placement p = placements[i & 15];

				if (p.idx != i) {
					spawn(p, i);
				}

				yawC = (follow ? skyYaw + p.yawRel : p.yawAbs) + orbitDeg;
				elev = p.elev;
				dist = p.dist;
				roll = p.roll;
				size = p.size;

				// fuori dal campo visivo: non disegniamo nulla
				if (Math.abs(MathHelper.wrapAngleTo180_float(yawC - vYaw)) > 110f) {
					continue;
				}
			} else {
				// Floating: attaccato allo sguardo, poco sopra il mirino
				yawC = vYaw;
				elev = -vPitch + 6f;
				dist = 7f;
				roll = 0f;
				size = 1f;
			}

			float fadeIn = WordAnim.clamp01((float) ((t - (start - 250.0)) / 350.0));
			float fo = t > spanEnd ? WordAnim.clamp01((float) ((t - spanEnd) / fadeMs)) : 0f;
			float alpha = (1f - (1f - fadeIn) * (1f - fadeIn)) * (1f - fo * fo) * fOpacity;

			if (alpha < 0.01f) {
				continue;
			}

			// entrata con un piccolo rimbalzo, poi la riga rimpicciolisce
			float c1 = 1.70158f, c3 = c1 + 1f, f1 = fadeIn - 1f;
			float life = (1f + c3 * f1 * f1 * f1 + c1 * f1 * f1) * (1f - 0.3f * fo);

			l.prepare(fonts, rowLimit, fCase);

			float fit = l.maxRowW > rowLimit * 1.35f ? rowLimit * 1.35f / l.maxRowW : 1f;
			float s = WORLD_PER_PX * userScale * (sky ? 1f : 0.45f) * size * life * fit;
			float stackY = sky ? 0f : (i - lineIndex) * (l.rows + 0.35f) * rowH;

			if (!stateSet) {
				worldState();
				stateSet = true;
			}

			drawLine3D(l, i, t, start, span, alpha, s, yawC, elev, dist, eye, roll, stackY, rowH, curved, scatter, reveal);
		}

		return stateSet;
	}

	private void drawLine3D(LyricLine l, int lineIdx, double t, long start, double span, float alpha, float s, float yawC, float elev,
			float dist, float eye, float roll, float stackY, float rowH, boolean curved, boolean scatter, boolean reveal) {

		int nW = l.words.length;
		int curWord = WordAnim.currentWord(l, (t - start) / span);
		float tanRoll = (float) Math.tan(Math.toRadians(roll));
		float half = l.maxRowW / 2f;

		Tessellator tess = Tessellator.getInstance();
		WorldRenderer wr = tess.getWorldRenderer();

		if (!curved && !scatter) {
			SkyMath.flat(pos, yawC, elev, dist, eye);
			GlStateManager.pushMatrix();
			GlStateManager.translate(pos[0], pos[1], pos[2]);
			GlStateManager.rotate(-yawC, 0f, 1f, 0f);
			GlStateManager.rotate(-elev, 1f, 0f, 0f);
			GlStateManager.rotate(roll, 0f, 0f, 1f);
			GlStateManager.scale(-s, -s, s);
		}

		for (int k = 0; k < nW; k++) {

			anim.compute(l, k, t, start, span, curWord, reveal);

			if (anim.vis <= 0.01f) {
				continue;
			}

			LyricFonts.Word w = l.bigWords[k];
			int row = l.bigRow[k];
			float cx = -l.rowW[row] / 2f + l.bigX[k] + w.adv / 2f;
			float cy = (row - (l.rows - 1) / 2f) * rowH + stackY;

			// entrata della parola: pop, dissolvenza, salita o zoom
			float sc;

			switch (fAnim) {
			case LookCatalog.ANIM_FADE:
				sc = 1f;
				break;
			case LookCatalog.ANIM_RISE:
				sc = 1f;
				cy += (1f - anim.vis) * rowH * 0.6f;
				break;
			case LookCatalog.ANIM_ZOOM:
				sc = 1.7f - 0.7f * anim.vis;
				break;
			default:
				sc = 0.7f + 0.3f * anim.vis;
				break;
			}

			float e = anim.emph * anim.emph * (3f - 2f * anim.emph);
			sc *= 1f + fEmph * e;
			fPulse = e;

			float fl = WordAnim.clamp01((cx - w.adv / 2f + half) / l.maxRowW);
			float fr = WordAnim.clamp01((cx + w.adv / 2f + half) / l.maxRowW);

			gradColor(cl, fl, anim.mix, 0.28f * e);
			gradColor(cr, fr, anim.mix, 0.28f * e);

			float a = alpha * anim.vis * (0.78f + 0.22f * anim.mix);
			float qx = cx, qy = cy;

			if (scatter) {

				// ogni parola ha il suo punto nel cielo, sempre lo stesso per quella riga
				float yawK = yawC + (SkyMath.scatter(lineIdx, k, 0) - 0.5f) * 2f * fScatterYaw;
				float elevK = elev + (SkyMath.scatter(lineIdx, k, 1) - 0.5f) * 2f * 12f;
				float rollK = (SkyMath.scatter(lineIdx, k, 2) - 0.5f) * 2f * Math.max(fTilt, 6f);
				float sk = s * (0.8f + 0.5f * SkyMath.scatter(lineIdx, k, 3));

				SkyMath.flat(pos, yawK, elevK, dist, eye);
				GlStateManager.pushMatrix();
				GlStateManager.translate(pos[0], pos[1], pos[2]);
				GlStateManager.rotate(-yawK, 0f, 1f, 0f);
				GlStateManager.rotate(-elevK, 1f, 0f, 0f);
				GlStateManager.rotate(rollK, 0f, 0f, 1f);
				GlStateManager.scale(-sk, -sk, sk);
				drawWord(tess, wr, w, 0f, 0f, sc, cl, cr, a);
				GlStateManager.popMatrix();
				continue;
			}

			if (curved) {
				// ogni parola sta sulla cupola, di fronte al centro: la riga appare curva
				SkyMath.curved(pos, yawC, elev, dist, cx, cy, s, tanRoll, eye);
				GlStateManager.pushMatrix();
				GlStateManager.translate(pos[0], pos[1], pos[2]);
				GlStateManager.rotate(-pos[3], 0f, 1f, 0f);
				GlStateManager.rotate(-elev, 1f, 0f, 0f);
				GlStateManager.rotate(roll, 0f, 0f, 1f);
				GlStateManager.scale(-s, -s, s);
				qx = 0f;
				qy = 0f;
			}

			drawWord(tess, wr, w, qx, qy, sc, cl, cr, a);

			if (curved) {
				GlStateManager.popMatrix();
			}
		}

		if (!curved && !scatter) {
			GlStateManager.popMatrix();
		}
	}

	/** Scheda "NOW PLAYING / titolo / artista" con due filetti, attaccata allo sguardo. */
	private void drawCard(SpotifyBridge.Snapshot s, double since, float vPitch, float eye) {

		fPulse = 0f;
		float a = (float) Math.min(1.0, since / 0.5) * (float) Math.min(1.0, (CARD_SECS - since) / 1.0) * fOpacity;

		if (a <= 0.01f) {
			return;
		}

		LyricFonts.Word wn = fonts.get(LyricFonts.BIG, "NOW PLAYING");
		LyricFonts.Word wt = fonts.get(LyricFonts.BIG, s.title);
		LyricFonts.Word wa = fonts.get(LyricFonts.BIG, s.artist);

		float sc = WORLD_PER_PX * scaleSetting.getValueFloat() * 0.5f;
		float elev = -vPitch + 8f;
		float fitT = Math.min(1f, 760f / wt.adv);
		float fitA = Math.min(1f, 520f / wa.adv);
		float rule = Math.max(wt.adv * fitT / 2f + 24f, 140f);

		SkyMath.flat(pos, skyYaw, elev, 7f, eye);
		GlStateManager.pushMatrix();
		GlStateManager.translate(pos[0], pos[1], pos[2]);
		GlStateManager.rotate(-skyYaw, 0f, 1f, 0f);
		GlStateManager.rotate(-elev, 1f, 0f, 0f);
		GlStateManager.scale(-sc, -sc, sc);

		// filetti sopra e sotto
		Tessellator tess = Tessellator.getInstance();
		WorldRenderer wr = tess.getWorldRenderer();
		GlStateManager.disableTexture2D();
		wr.begin(7, DefaultVertexFormats.POSITION_COLOR);

		for (int i = 0; i < 2; i++) {
			float y0 = i == 0 ? -66f : 70f;
			wr.pos(-rule, y0, 0.0).color(gs[0], gs[1], gs[2], a * 0.55f).endVertex();
			wr.pos(-rule, y0 + 1.6f, 0.0).color(gs[0], gs[1], gs[2], a * 0.55f).endVertex();
			wr.pos(rule, y0 + 1.6f, 0.0).color(ge[0], ge[1], ge[2], a * 0.55f).endVertex();
			wr.pos(rule, y0, 0.0).color(ge[0], ge[1], ge[2], a * 0.55f).endVertex();
		}

		tess.draw();
		GlStateManager.enableTexture2D();

		drawWord(tess, wr, wn, 0f, -42f, 0.34f, un, un, a * 0.75f);

		cl[0] = gs[0]; cl[1] = gs[1]; cl[2] = gs[2];
		cr[0] = ge[0]; cr[1] = ge[1]; cr[2] = ge[2];
		drawWord(tess, wr, wt, 0f, 2f, fitT, cl, cr, a);

		cl[0] = cr[0] = 1f; cl[1] = cr[1] = 1f; cl[2] = cr[2] = 1f;
		drawWord(tess, wr, wa, 0f, 46f, 0.55f * fitA, cl, cr, a * 0.85f);

		GlStateManager.popMatrix();
	}

	// ------------------------------------------------------------------ HUD (NanoVG): barra e sottotitoli

	private float sx(float v) {
		return getX() + v * getScale();
	}

	private float sy(float v) {
		return getY() + v * getScale();
	}

	private float hs(float v) {
		return v * getScale();
	}

	@EventTarget
	public void onRender2D(EventRender2D event) {

		TranslateText hud = hud();

		if (hud == TranslateText.LYRICS_HUD_OFF || mc.gameSettings.hideGUI) {
			// senza dimensioni l'HUD non si puo' afferrare nell'editor
			setWidth(0);
			setHeight(0);
			return;
		}

		boolean cardStyle = hud == TranslateText.LYRICS_HUD_CARD;
		SpotifyBridge.Snapshot s = bridge.get();
		List<LyricLine> real = lyrics;
		// la scheda "Now Playing" non ha bisogno delle lyrics, le altre si'
		boolean live = s != null && (cardStyle || !real.isEmpty()) && !(hidePausedSetting.isToggled() && !s.playing);

		// nell'editor dell'HUD mostriamo un esempio, cosi' si puo' posizionare anche senza musica
		if (!isEditing() && (hidden || !live)) {
			return;
		}

		readSettings();

		Entity view = mc.getRenderViewEntity() != null ? mc.getRenderViewEntity() : mc.thePlayer;
		prepareColors(event.getPartialTicks(), view);
		hudFont = NvgFonts.get(currentFontId(), customFontSetting.getText(), fontsDir());

		if (!positioned) {

			positioned = true;

			// posizione iniziale: in alto al centro (se l'utente non l'ha ancora spostato)
			if (getX() == 100 && getY() == 100) {
				ScaledResolution sr = new ScaledResolution(mc);
				setX((int) ((sr.getScaledWidth() - BAR_W * getScale()) / 2f));
				setY(6);
			}
		}

		final List<LyricLine> ls;
		final double t;
		final int cur;
		final boolean playing;

		if (live) {
			long now = System.nanoTime();
			ls = real;
			t = songTime(s, now);
			cur = real.isEmpty() ? -1 : advanceIndex(real, t);
			playing = s.playing;
			hudTitle = s.title;
			hudArtist = s.artist;
			hudDur = s.durationMs;
		} else {
			hudTitle = "Song title";
			hudArtist = "Artist";
			hudDur = 200000L;
			ls = demoLines;
			t = System.currentTimeMillis() % 4800L;
			cur = t >= 4000.0 ? 1 : 0;
			playing = true;
		}

		NanoVGManager nvg = Glide.getInstance().getNanoVGManager();
		nvg.setupAndDraw(() -> drawHud(ls, t, cur, playing, hud));
	}

	private void drawHud(List<LyricLine> ls, double t, int cur, boolean playing, TranslateText hud) {

		if (hud == TranslateText.LYRICS_HUD_CARD) {
			drawNowPlaying(t);
			return;
		}

		boolean bar = hud == TranslateText.LYRICS_HUD_BAR || hud == TranslateText.LYRICS_HUD_BOTH;
		boolean subs = hud == TranslateText.LYRICS_HUD_SUBS || hud == TranslateText.LYRICS_HUD_BOTH;
		float w = subs ? SUB_W : BAR_W;
		float y = 0f;

		if (bar) {
			drawBar(ls, t, cur, playing, (w - BAR_W) / 2f, 0f);
			y = BAR_H + (subs ? 8f : 0f);
		}

		if (subs) {
			y += drawSubtitles(ls, t, cur, y, w);
		}

		setWidth((int) w);
		setHeight((int) Math.ceil(y));
	}

	/** Scheda "Now Playing": titolo, artista e barra di avanzamento con i colori del gradiente. */
	private void drawNowPlaying(double t) {

		NanoVGManager nvg = Glide.getInstance().getNanoVGManager();
		float w = 220f, h = 54f, maxW = w - 24f, barW = w - 24f;

		drawBackground(0f, 0f, w, h, 9f * getScale());

		// i testi lunghi vengono accorciati con "..." una volta sola (non a ogni frame)
		if (cardFont != hudFont || !hudTitle.equals(cardTitleSrc)) {
			cardTitleSrc = hudTitle;
			cardTitleOut = ellipsize(nvg, hudTitle, 10.5f, maxW, hudFont);
		}

		if (cardFont != hudFont || !hudArtist.equals(cardArtistSrc)) {
			cardArtistSrc = hudArtist;
			cardArtistOut = ellipsize(nvg, hudArtist, 8.5f, maxW, Fonts.REGULAR);
		}

		cardFont = hudFont;

		nvg.drawText(cardTitleOut, sx(12f), sy(8f), NvgFonts.color(1f, 1f, 1f, fOpacity), hs(10.5f), hudFont);
		nvg.drawText(cardArtistOut, sx(12f), sy(22.5f), NvgFonts.color(0.75f, 0.75f, 0.82f, fOpacity), hs(8.5f), Fonts.REGULAR);

		// barra di avanzamento
		float frac = hudDur > 0 ? WordAnim.clamp01((float) (t / hudDur)) : 0f;
		nvg.drawRoundedRect(sx(12f), sy(38f), hs(barW), hs(3f), hs(1.5f), NvgFonts.color(1f, 1f, 1f, 0.18f * fOpacity));

		if (frac > 0.004f) {
			nvg.drawGradientRoundedRect(sx(12f), sy(38f), hs(Math.max(3f, barW * frac)), hs(3f), hs(1.5f),
					NvgFonts.color(gs[0], gs[1], gs[2], fOpacity), NvgFonts.color(ge[0], ge[1], ge[2], fOpacity));
		}

		// tempi, aggiornati solo quando cambiano
		int sec = (int) (t / 1000.0);

		if (sec != cardPosSec) {
			cardPosSec = sec;
			cardPosStr = mmss((long) t);
		}

		if (hudDur != cardDurFor) {
			cardDurFor = hudDur;
			cardDurStr = mmss(hudDur);
		}

		Color dim = NvgFonts.color(0.7f, 0.7f, 0.78f, fOpacity);
		nvg.drawText(cardPosStr, sx(12f), sy(43f), dim, hs(7f), Fonts.REGULAR);
		nvg.drawText(cardDurStr, sx(12f + barW - nvg.getTextWidth(cardDurStr, 7f, Fonts.REGULAR)), sy(43f), dim, hs(7f), Fonts.REGULAR);

		setWidth((int) w);
		setHeight((int) h);
	}

	private static String ellipsize(NanoVGManager nvg, String text, float size, float maxW, Font font) {

		if (nvg.getTextWidth(text, size, font) <= maxW) {
			return text;
		}

		String cut = text;

		while (cut.length() > 1 && nvg.getTextWidth(cut + "...", size, font) > maxW) {
			cut = cut.substring(0, cut.length() - 1);
		}

		return cut + "...";
	}

	private static String mmss(long ms) {

		long sec = Math.max(0L, ms / 1000L);
		return (sec / 60) + ":" + (sec % 60 < 10 ? "0" : "") + (sec % 60);
	}

	private void drawBar(List<LyricLine> ls, double t, int cur, boolean playing, float bx, float by) {

		NanoVGManager nvg = Glide.getInstance().getNanoVGManager();

		drawBackground(bx, by, BAR_W, BAR_H, BAR_H / 2f * getScale());

		int shown = Math.max(cur, 0);
		LyricLine l = ls.get(shown);
		LyricLine nx = shown + 1 < ls.size() ? ls.get(shown + 1) : null;
		String[] cw = l.cased(fCase);
		String[] nw = nx == null ? null : nx.cased(fCase);

		boolean showTime = hudTimeSetting.isToggled(), showEq = hudEqSetting.isToggled();
		float left = bx + (showTime ? 38f : 14f), right = bx + BAR_W - (showEq ? 30f : 12f);
		float size = 9f;
		float ty = by + (BAR_H - size) / 2f - 0.5f;

		// tempo trascorso
		if (showTime) {

			int sec = (int) (t / 1000.0);

			if (sec != timeSec) {
				timeSec = sec;
				timeStr = (sec / 60) + ":" + (sec % 60 < 10 ? "0" : "") + (sec % 60);
			}

			nvg.drawText(timeStr, sx(bx + 12f), sy(by + (BAR_H - 7.5f) / 2f - 0.5f), NvgFonts.color(1f, 1f, 1f, 0.75f * fOpacity), hs(7.5f), hudFont);
		}

		// riga corrente + successiva in una striscia che scorre
		float space = Math.max(2f, nvg.getTextWidth(" ", size, hudFont));
		int nc = Math.min(cw.length, 40);
		int nn = nw == null ? 0 : Math.min(nw.length, 20);
		float p = 0f;

		for (int k = 0; k < nc; k++) {
			hudWords[k] = cw[k];
			hudW[k] = nvg.getTextWidth(cw[k], size, hudFont);
			hudX[k] = p;
			p += hudW[k] + space;
		}

		p += 12f;

		for (int k = 0; k < nn; k++) {
			hudWords[nc + k] = nw[k];
			hudW[nc + k] = nvg.getTextWidth(nw[k], size, hudFont);
			hudX[nc + k] = p;
			p += hudW[nc + k] + space;
		}

		int curWord = cur < 0 ? -1 : WordAnim.currentWord(l, (t - l.timeMs) / (double) WordAnim.spanOf(ls, shown));
		float stripW = right - left;
		float target = 0f;

		if (curWord >= 0 && curWord < nc) {
			float center = hudX[curWord] + hudW[curWord] / 2f;
			target = Math.max(0f, Math.min(center - stripW / 2f, p - stripW));
		}

		long now = System.nanoTime();
		float dt = lastBarNano == 0L ? 0f : Math.min(0.1f, (now - lastBarNano) / 1.0E9f);
		lastBarNano = now;
		barScroll += (target - barScroll) * (1f - (float) Math.exp(-10f * dt));

		nvg.save();
		nvg.scissor(sx(left), sy(by), hs(stripW), hs(BAR_H));

		// pillola con il colore del gradiente dietro la parola in corso
		if (curWord >= 0 && curWord < nc) {
			nvg.drawRoundedRect(sx(left + hudX[curWord] - barScroll - 3f), sy(by + 3f), hs(hudW[curWord] + 6f), hs(BAR_H - 6f),
					hs((BAR_H - 6f) / 2f), NvgFonts.color((gs[0] + ge[0]) / 2f * 0.75f, (gs[1] + ge[1]) / 2f * 0.75f, (gs[2] + ge[2]) / 2f * 0.75f, 0.92f * fOpacity));
		}

		for (int k = 0; k < nc + nn; k++) {

			float wx = left + hudX[k] - barScroll;

			if (wx > right + 6f || wx + hudW[k] < left - 6f) {
				continue;
			}

			float c, a;

			if (k >= nc) {
				c = 0.55f;
				a = 0.8f;
			} else if (k <= curWord) {
				c = 1f;
				a = 1f;
			} else {
				c = 0.62f;
				a = 0.9f;
			}

			nvg.drawText(hudWords[k], sx(wx), sy(ty), NvgFonts.color(c, c, c, a * fOpacity), hs(size), hudFont);
		}

		nvg.restore();

		// barrette "equalizzatore"
		if (showEq) {

			double ms = now / 1000000.0;
			float mid = by + BAR_H / 2f;

			for (int i = 0; i < 4; i++) {

				float h = playing ? 3f + 7f * (float) Math.abs(Math.sin(ms / 180.0 + i * 1.7)) : 3f;
				nvg.drawRoundedRect(sx(bx + BAR_W - 24f + i * 4f), sy(mid - h / 2f), hs(2.2f), hs(h), hs(1.1f),
						NvgFonts.color((gs[0] + ge[0]) / 2f, (gs[1] + ge[1]) / 2f, (gs[2] + ge[2]) / 2f, 0.95f * fOpacity));
			}
		}
	}

	/** Sottotitoli a piu' righe. Ritorna l'altezza occupata (riservata anche quando non c'e' testo). */
	private float drawSubtitles(List<LyricLine> ls, double t, int cur, float y0, float w) {

		NanoVGManager nvg = Glide.getInstance().getNanoVGManager();
		float rowH = SUB_SIZE * 1.4f;

		if (cur < 0) {
			return rowH * 2f + 4f;
		}

		LyricLine l = ls.get(cur);
		long start = l.timeMs;
		long span = WordAnim.spanOf(ls, cur);
		double spanEnd = start + span;
		float alpha = WordAnim.clamp01((float) ((spanEnd + 700.0 - t) / 300.0)) * fOpacity;

		String[] words = l.cased(fCase);
		int n = Math.min(words.length, 40);
		float space = Math.max(2f, nvg.getTextWidth(" ", SUB_SIZE, hudFont));
		float maxW = w - 24f;

		// a capo
		float x = 0f;
		int row = 0;

		for (int k = 0; k < n; k++) {

			float ww = nvg.getTextWidth(words[k], SUB_SIZE, hudFont);

			if (x > 0f && x + ww > maxW) {
				hudRowW[row] = x - space;
				row++;
				x = 0f;
			}

			hudRow[k] = row;
			hudX[k] = x;
			hudW[k] = ww;
			x += ww + space;
		}

		hudRowW[row] = Math.max(1f, x - space);
		int rows = row + 1;
		float blockH = Math.max(2, rows) * rowH + 4f;

		if (alpha <= 0.01f) {
			return blockH;
		}

		boolean reveal = showSetting.getOption().getTranslate() == TranslateText.LYRICS_SHOW_WORD;
		int curWord = WordAnim.currentWord(l, (t - start) / (double) span);
		float top = y0 + (blockH - rows * rowH) / 2f;

		for (int k = 0; k < n; k++) {

			anim.compute(l, k, t, start, span, curWord, reveal);

			if (anim.vis <= 0.01f) {
				continue;
			}

			float e = anim.emph * anim.emph * (3f - 2f * anim.emph);
			float size = SUB_SIZE;
			float yOff = 0f;

			switch (fAnim) {
			case LookCatalog.ANIM_RISE:
				yOff = (1f - anim.vis) * rowH * 0.5f;
				break;
			case LookCatalog.ANIM_ZOOM:
				size *= 1.5f - 0.5f * anim.vis;
				break;
			case LookCatalog.ANIM_POP:
				size *= 0.75f + 0.25f * anim.vis;
				break;
			default:
				break;
			}

			size *= 1f + fEmph * e * 0.8f;

			float ww = hudW[k] * size / SUB_SIZE;
			int r = hudRow[k];
			float cx = w / 2f - hudRowW[r] / 2f + hudX[k] + hudW[k] / 2f;
			float tx = cx - ww / 2f;
			float ty = top + r * rowH + (rowH - size) / 2f + yOff;

			gradColor(cl, WordAnim.clamp01((hudX[k] + hudW[k] / 2f) / hudRowW[r]), anim.mix, 0.28f * e);
			float a = alpha * anim.vis * (0.78f + 0.22f * anim.mix);

			if (fShadow) {
				nvg.drawText(words[k], sx(tx + 0.8f), sy(ty + 0.8f), NvgFonts.color(0f, 0f, 0f, a * Math.min(0.9f, 0.5f * fShadowStrength)), hs(size), hudFont);
			}

			float glowAmt = fGlow ? 1f : 0f;

			if (fBeat) {
				glowAmt = Math.max(glowAmt * 0.5f, e);
			}

			if (glowAmt > 0.05f) {
				nvg.drawTextGlowing(words[k], sx(tx), sy(ty), NvgFonts.color(cl[0], cl[1], cl[2], a), hs(fBeat ? 2f + 6f * glowAmt : 6f), hs(size), hudFont);
			} else {
				nvg.drawText(words[k], sx(tx), sy(ty), NvgFonts.color(cl[0], cl[1], cl[2], a), hs(size), hudFont);
			}
		}

		return blockH;
	}

	/** Riga di stato per lo Studio: cosa sta suonando e se le lyrics sono pronte. */
	public String statusText() {

		SpotifyBridge.Snapshot s = bridge.get();

		if (s == null) {
			return "Waiting for Spotify (desktop app)";
		}

		return s.artist + " - " + s.title + (lyrics.isEmpty() ? "   |   no synced lyrics yet" : "   |   lyrics synced");
	}
}
