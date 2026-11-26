package me.eldodebug.soar.gui;

import java.awt.Color;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.lwjgl.input.Keyboard;

import me.eldodebug.soar.Glide;
import me.eldodebug.soar.management.color.AccentColor;
import me.eldodebug.soar.management.color.ColorManager;
import me.eldodebug.soar.management.color.palette.ColorPalette;
import me.eldodebug.soar.management.color.palette.ColorType;
import me.eldodebug.soar.management.mods.impl.LyricsSkyMod;
import me.eldodebug.soar.management.mods.impl.lyricsky.ColorMath;
import me.eldodebug.soar.management.mods.impl.lyricsky.LookCatalog;
import me.eldodebug.soar.management.mods.impl.lyricsky.LyricLine;
import me.eldodebug.soar.management.mods.impl.lyricsky.NvgFonts;
import me.eldodebug.soar.management.mods.impl.lyricsky.WordAnim;
import me.eldodebug.soar.management.mods.settings.Setting;
import me.eldodebug.soar.management.mods.settings.impl.BooleanSetting;
import me.eldodebug.soar.management.mods.settings.impl.ColorSetting;
import me.eldodebug.soar.management.mods.settings.impl.ComboSetting;
import me.eldodebug.soar.management.mods.settings.impl.NumberSetting;
import me.eldodebug.soar.management.mods.settings.impl.TextSetting;
import me.eldodebug.soar.management.nanovg.NanoVGManager;
import me.eldodebug.soar.management.nanovg.font.Font;
import me.eldodebug.soar.management.nanovg.font.Fonts;
import me.eldodebug.soar.ui.comp.Comp;
import me.eldodebug.soar.ui.comp.impl.CompColorPicker;
import me.eldodebug.soar.ui.comp.impl.CompComboBox;
import me.eldodebug.soar.ui.comp.impl.CompSlider;
import me.eldodebug.soar.ui.comp.impl.CompToggleButton;
import me.eldodebug.soar.ui.comp.impl.field.CompModTextBox;
import me.eldodebug.soar.utils.animation.simple.SimpleAnimation;
import me.eldodebug.soar.utils.mouse.MouseUtils;
import me.eldodebug.soar.utils.mouse.Scroll;
import net.minecraft.client.gui.GuiScreen;

/**
 * Lyrics Studio: anteprima dal vivo, galleria dei preset con anteprima di font e gradiente, e tutte le
 * impostazioni del modulo Lyrics divise per schede. Riusa i componenti grafici di Glide.
 */
public class GuiLyricsStudio extends GuiScreen {

	private static final int W = 480, H = 322;
	private static final int ROW_H = 29, COL_W = 220;
	private static final String[] TABS = { "Looks", "Text", "Motion", "HUD", "Source" };

	// sfondi dell'anteprima: giorno, tramonto, notte (alto, basso)
	private static final Color[][] SKIES = {
		{ new Color(96, 165, 250), new Color(186, 230, 253) },
		{ new Color(251, 146, 60), new Color(244, 114, 182) },
		{ new Color(15, 23, 42), new Color(88, 28, 135) }
	};

	private static final class Row {

		final Setting setting;
		final Comp comp;
		final int kind; // 0 slider, 1 toggle, 2 combo, 3 testo, 4 colore

		Row(Setting setting, Comp comp, int kind) {
			this.setting = setting;
			this.comp = comp;
			this.kind = kind;
		}
	}

	private final LyricsSkyMod mod;
	private final GuiScreen parent;

	private final List<List<Row>> rows = new ArrayList<List<Row>>();
	private final Scroll[] scrolls = new Scroll[TABS.length];
	private final SimpleAnimation[] tileHover = new SimpleAnimation[LookCatalog.ALL.length];

	private final LyricLine previewLine = new LyricLine(0, "Summer after high school");
	private final WordAnim anim = new WordAnim();
	private final float[] gs = new float[3], ge = new float[3], un = new float[3], tmp = new float[3];

	private final float[] rbt = new float[3];
	private boolean rainbowMode;

	private int tab;
	private int sky = 1;

	private String toast = "";
	private long toastUntil;

	public GuiLyricsStudio(LyricsSkyMod mod, GuiScreen parent) {

		this.mod = mod;
		this.parent = parent;

		for (int i = 0; i < scrolls.length; i++) {
			scrolls[i] = new Scroll();
		}

		for (int i = 0; i < tileHover.length; i++) {
			tileHover[i] = new SimpleAnimation(0f);
		}

		for (int i = 0; i < TABS.length; i++) {
			rows.add(new ArrayList<Row>());
		}

		// scheda Text
		add(1, mod.fontSetting);
		add(1, mod.customFontSetting);
		add(1, mod.caseSetting);
		add(1, mod.colorModeSetting);
		add(1, mod.emphasisSetting);
		add(1, mod.opacitySetting);
		add(1, mod.glowSetting);
		add(1, mod.shadowSetting);
		add(1, mod.shadowStrengthSetting);
		add(1, mod.beatSetting);
		add(1, mod.gradientStartSetting);
		add(1, mod.gradientEndSetting);
		add(1, mod.otherColorSetting);

		// scheda Motion
		add(2, mod.whereSetting);
		add(2, mod.showSetting);
		add(2, mod.animationSetting);
		add(2, mod.followSetting);
		add(2, mod.curveSetting);
		add(2, mod.layoutSetting);
		add(2, mod.scaleSetting);
		add(2, mod.distanceSetting);
		add(2, mod.heightSetting);
		add(2, mod.spreadSetting);
		add(2, mod.tiltSetting);
		add(2, mod.fadeSetting);
		add(2, mod.linesSetting);
		add(2, mod.orbitSetting);
		add(2, mod.visibilitySetting);

		// scheda HUD
		add(3, mod.hudSetting);
		add(3, mod.hudTimeSetting);
		add(3, mod.hudEqSetting);
		add(3, mod.titleCardSetting);
		add(3, mod.hidePausedSetting);

		// scheda Source
		add(4, mod.extraSourceSetting);
		add(4, mod.anyPlayerSetting);
		add(4, mod.offsetSetting);
	}

	private void add(int tabIndex, Setting s) {

		Comp comp;
		int kind;

		if (s instanceof NumberSetting) {
			CompSlider c = new CompSlider((NumberSetting) s);
			c.setWidth(75);
			comp = c;
			kind = 0;
		} else if (s instanceof BooleanSetting) {
			CompToggleButton c = new CompToggleButton((BooleanSetting) s);
			c.setScale(0.85F);
			comp = c;
			kind = 1;
		} else if (s instanceof ComboSetting) {
			comp = new CompComboBox(75, (ComboSetting) s);
			kind = 2;
		} else if (s instanceof TextSetting) {
			CompModTextBox c = new CompModTextBox((TextSetting) s);
			c.setWidth(75);
			c.setHeight(16);
			comp = c;
			kind = 3;
		} else {
			CompColorPicker c = new CompColorPicker((ColorSetting) s);
			c.setScale(0.8F);
			comp = c;
			kind = 4;
		}

		rows.get(tabIndex).add(new Row(s, comp, kind));
	}

	@Override
	public boolean doesGuiPauseGame() {
		return false;
	}

	// ------------------------------------------------------------------ geometria

	private float wx() {
		return (width - W) / 2f;
	}

	private float wy() {
		return (height - H) / 2f;
	}

	private float contentX() {
		return wx() + 14f;
	}

	private float contentY() {
		return wy() + 178f;
	}

	private float contentW() {
		return W - 28f;
	}

	private float contentH() {
		return H - 178f - 14f;
	}

	private float tabX(int i) {

		float w = (contentW() - (TABS.length - 1) * 6f) / TABS.length;
		return contentX() + i * (w + 6f);
	}

	private float tabW() {
		return (contentW() - (TABS.length - 1) * 6f) / TABS.length;
	}

	private static final int COLS = 4;
	private static final float BTN_W = 52f, BTN_H = 16f;

	private float btnX(int i) {
		return contentX() + contentW() - 10f - (3 - i) * (BTN_W + 4f) + 4f;
	}

	private float btnY() {
		return wy() + 46f + 98f - BTN_H - 8f;
	}

	private void toast(String text) {
		toast = text;
		toastUntil = System.currentTimeMillis() + 2500L;
	}

	private float tileW() {
		return (contentW() - (COLS - 1) * 6f) / COLS;
	}

	private static final float TILE_H = 42f;

	private float looksHeight() {

		int rowsCount = (LookCatalog.ALL.length + COLS - 1) / COLS;
		return rowsCount * (TILE_H + 6f);
	}

	private float rowsHeight(int tabIndex) {
		return ((rows.get(tabIndex).size() + 1) / 2) * ROW_H;
	}

	private boolean anyPickerOpen(int tabIndex) {

		for (Row r : rows.get(tabIndex)) {

			if (r.comp instanceof CompColorPicker && ((CompColorPicker) r.comp).isOpen()) {
				return true;
			}
		}

		return false;
	}

	// ------------------------------------------------------------------ disegno

	@Override
	public void drawScreen(int mouseX, int mouseY, float partialTicks) {

		Glide.getInstance().getNanoVGManager().setupAndDraw(() -> draw(mouseX, mouseY, partialTicks));
	}

	private void colors() {

		Color a = mod.gradientStartSetting.getColor(), b = mod.gradientEndSetting.getColor(), o = mod.otherColorSetting.getColor();
		gs[0] = a.getRed() / 255f; gs[1] = a.getGreen() / 255f; gs[2] = a.getBlue() / 255f;
		ge[0] = b.getRed() / 255f; ge[1] = b.getGreen() / 255f; ge[2] = b.getBlue() / 255f;
		un[0] = o.getRed() / 255f; un[1] = o.getGreen() / 255f; un[2] = o.getBlue() / 255f;

		String mode = mod.colorModeSetting.getOption().getTranslate().name();
		rainbowMode = mode.endsWith("_RAINBOW");

		if (mode.endsWith("_THEME")) {

			AccentColor ac = Glide.getInstance().getColorManager().getCurrentColor();
			Color c1 = ac.getColor1(), c2 = ac.getColor2();
			gs[0] = c1.getRed() / 255f; gs[1] = c1.getGreen() / 255f; gs[2] = c1.getBlue() / 255f;
			ge[0] = c2.getRed() / 255f; ge[1] = c2.getGreen() / 255f; ge[2] = c2.getBlue() / 255f;
		} else if (mode.endsWith("_ONE")) {
			System.arraycopy(gs, 0, ge, 0, 3);
		} else if (mode.endsWith("_SKY")) {

			Color top = SKIES[sky][0];
			gs[0] = 0.28f * top.getRed() / 255f + 0.72f;
			gs[1] = 0.28f * top.getGreen() / 255f + 0.72f;
			gs[2] = 0.28f * top.getBlue() / 255f + 0.72f;

			for (int i = 0; i < 3; i++) {
				ge[i] = gs[i] + (1f - gs[i]) * 0.3f;
			}
		}
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private void draw(int mouseX, int mouseY, float partialTicks) {

		NanoVGManager nvg = Glide.getInstance().getNanoVGManager();
		ColorManager colorManager = Glide.getInstance().getColorManager();
		ColorPalette palette = colorManager.getPalette();
		AccentColor accent = colorManager.getCurrentColor();

		colors();

		float wx = wx(), wy = wy();

		// sfondo scurito + finestra
		nvg.drawRoundedRect(0, 0, width, height, 0, new Color(0, 0, 0, 120));
		nvg.drawShadow(wx, wy, W, H, 12);
		nvg.drawRoundedRect(wx, wy, W, H, 12, palette.getBackgroundColor(ColorType.NORMAL));

		// titolo e pulsanti in alto
		nvg.drawText("Lyrics Studio", wx + 16, wy + 13, palette.getFontColor(ColorType.DARK), 14, Fonts.MEDIUM);
		nvg.drawText(mod.statusText(), wx + 16, wy + 29, palette.getFontColor(ColorType.NORMAL), 8.5F, Fonts.REGULAR);

		drawButton(nvg, palette, accent, "Move HUD", wx + W - 158, wy + 12, 66, 18, MouseUtils.isInside(mouseX, mouseY, wx + W - 158, wy + 12, 66, 18), false);
		drawButton(nvg, palette, accent, "Close", wx + W - 84, wy + 12, 66, 18, MouseUtils.isInside(mouseX, mouseY, wx + W - 84, wy + 12, 66, 18), true);

		drawPreview(nvg, palette, accent, contentX(), wy + 46, contentW(), 98, mouseX, mouseY);

		// schede
		for (int i = 0; i < TABS.length; i++) {

			float tx = tabX(i), ty = wy + 150, tw = tabW(), th = 20;
			boolean hover = MouseUtils.isInside(mouseX, mouseY, tx, ty, tw, th);

			if (i == tab) {
				nvg.drawGradientRoundedRect(tx, ty, tw, th, 7, accent.getColor1(), accent.getColor2());
				nvg.drawCenteredText(TABS[i], tx + tw / 2f, ty + 5.5F, Color.WHITE, 9.5F, Fonts.MEDIUM);
			} else {
				nvg.drawRoundedRect(tx, ty, tw, th, 7, hover ? palette.getBackgroundColor(ColorType.DARK, 255) : palette.getBackgroundColor(ColorType.DARK));
				nvg.drawCenteredText(TABS[i], tx + tw / 2f, ty + 5.5F, palette.getFontColor(ColorType.DARK), 9.5F, Fonts.MEDIUM);
			}
		}

		// contenuto della scheda, con scorrimento
		float cx = contentX(), cy = contentY(), cw = contentW(), ch = contentH();
		Scroll scroll = scrolls[tab];
		float total = tab == 0 ? looksHeight() : rowsHeight(tab) + (tab == 3 ? 34 : 0) + (tab == 4 ? 40 : 0) + (anyPickerOpen(tab) ? 105 : 0) + (tab == 1 ? 4 : 0);

		scroll.setMaxScroll(Math.max(0f, total - ch));

		if (MouseUtils.isInside(mouseX, mouseY, cx, cy, cw, ch)) {
			scroll.onScroll();
		}

		scroll.onAnimation();
		float sv = scroll.getValue();

		nvg.save();
		nvg.scissor(cx, cy, cw, ch);
		nvg.translate(0, sv);

		if (tab == 0) {
			drawLooks(nvg, palette, accent, cx, cy, mouseX, (int) (mouseY - sv));
		} else {
			drawRows(nvg, palette, accent, tab, cx, cy, mouseX, (int) (mouseY - sv), partialTicks);
		}

		nvg.restore();
	}

	private void drawButton(NanoVGManager nvg, ColorPalette palette, AccentColor accent, String text, float x, float y, float w, float h, boolean hover, boolean primary) {

		if (primary) {
			nvg.drawGradientRoundedRect(x, y, w, h, 7, accent.getColor1(), accent.getColor2());
			nvg.drawCenteredText(text, x + w / 2f, y + 4.5F, Color.WHITE, 9.5F, Fonts.MEDIUM);
		} else {
			nvg.drawRoundedRect(x, y, w, h, 7, hover ? palette.getBackgroundColor(ColorType.DARK, 255) : palette.getBackgroundColor(ColorType.DARK));
			nvg.drawCenteredText(text, x + w / 2f, y + 4.5F, palette.getFontColor(ColorType.DARK), 9.5F, Fonts.MEDIUM);
		}
	}

	// ---- anteprima dal vivo

	private void drawPreview(NanoVGManager nvg, ColorPalette palette, AccentColor accent, float x, float y, float w, float h, int mouseX, int mouseY) {

		nvg.drawGradientRoundedRect(x, y, w, h, 10, SKIES[sky][0], SKIES[sky][1]);

		// scelta dello sfondo
		for (int i = 0; i < 3; i++) {

			float bx = x + w - 56 + i * 16, by = y + 8;
			nvg.drawCircle(bx + 5, by + 5, 6, i == sky ? Color.WHITE : new Color(255, 255, 255, 90));
			nvg.drawCircle(bx + 5, by + 5, 4, SKIES[i][0]);
		}

		Font font = NvgFonts.get(mod.currentFontId(), mod.customFontSetting.getText(), mod.fontsDir());
		int caseMode = mod.caseMode();
		boolean reveal = mod.showSetting.getOption().getTranslate().name().endsWith("_WORD");
		float emph = mod.emphasisSetting.getValueFloat() / 100f;
		float opacity = mod.opacitySetting.getValueFloat();
		int animMode = mod.animMode();

		double span = 4400.0;
		double t = System.currentTimeMillis() % 6400L;
		previewLine.ensureWords();
		int curWord = WordAnim.currentWord(previewLine, t / span);

		String[] words = previewLine.cased(caseMode);
		int n = words.length;
		float size = 26f;
		float space = Math.max(3f, nvg.getTextWidth(" ", size, font));
		float total = space * (n - 1);

		for (int k = 0; k < n; k++) {
			total += nvg.getTextWidth(words[k], size, font);
		}

		// riga troppo larga: rimpicciolisce
		float fit = total > w - 40f ? (w - 40f) / total : 1f;
		size *= fit;
		space *= fit;
		total *= fit;

		float cursor = x + w / 2f - total / 2f;
		float baseY = y + h / 2f - size / 2f + 2f;

		nvg.save();
		nvg.scissor(x, y, w, h);

		for (int k = 0; k < n; k++) {

			float ww = nvg.getTextWidth(words[k], size, font);

			anim.compute(previewLine, k, t, 0L, span, curWord, reveal);

			if (anim.vis > 0.01f) {

				float e = anim.emph * anim.emph * (3f - 2f * anim.emph);
				float sz = size;
				float yOff = 0f;

				switch (animMode) {
				case LookCatalog.ANIM_RISE:
					yOff = (1f - anim.vis) * size * 0.5f;
					break;
				case LookCatalog.ANIM_ZOOM:
					sz *= 1.5f - 0.5f * anim.vis;
					break;
				case LookCatalog.ANIM_POP:
					sz *= 0.75f + 0.25f * anim.vis;
					break;
				default:
					break;
				}

				sz *= 1f + emph * e * 0.8f;

				float f = total > 0 ? Math.max(0f, Math.min(1f, (cursor + ww / 2f - (x + w / 2f - total / 2f)) / total)) : 0f;

				if (rainbowMode) {
					ColorMath.rainbow(f, (float) ((System.nanoTime() / 1.0E9) * 0.12 % 1.0), rbt);
				}

				for (int i = 0; i < 3; i++) {
					float c = rainbowMode ? rbt[i] : lerp(gs[i], ge[i], f);
					c = lerp(un[i], c, anim.mix);
					tmp[i] = lerp(c, 1f, 0.28f * e);
				}

				float a = anim.vis * opacity * (0.78f + 0.22f * anim.mix);
				float tx = cursor - (sz - size) * ww / size / 2f;
				float ty = baseY + (size - sz) / 2f + yOff;

				if (mod.shadowSetting.isToggled()) {
					nvg.drawText(words[k], tx + 1f, ty + 1f, NvgFonts.color(0f, 0f, 0f, a * Math.min(0.9f, 0.5f * mod.shadowStrengthSetting.getValueFloat())), sz, font);
				}

				float glowAmt = mod.glowSetting.isToggled() ? 1f : 0f;
				boolean beat = mod.beatSetting.isToggled();

				if (beat) {
					glowAmt = Math.max(glowAmt * 0.5f, e);
				}

				if (glowAmt > 0.05f) {
					nvg.drawTextGlowing(words[k], tx, ty, NvgFonts.color(tmp[0], tmp[1], tmp[2], a), beat ? 2f + 7f * glowAmt : 7f, sz, font);
				} else {
					nvg.drawText(words[k], tx, ty, NvgFonts.color(tmp[0], tmp[1], tmp[2], a), sz, font);
				}
			}

			cursor += ww + space;
		}

		nvg.restore();

		// pulsanti: copia / incolla il look, azzera la scheda
		String[] labels = { "Copy look", "Paste look", "Reset tab" };

		for (int i = 0; i < 3; i++) {

			float bx = btnX(i), by = btnY();
			boolean hover = MouseUtils.isInside(mouseX, mouseY, bx, by, BTN_W, BTN_H);
			nvg.drawRoundedRect(bx, by, BTN_W, BTN_H, 6, new Color(0, 0, 0, hover ? 140 : 95));
			nvg.drawCenteredText(labels[i], bx + BTN_W / 2f, by + 4.5F, Color.WHITE, 8F, Fonts.MEDIUM);
		}

		if (System.currentTimeMillis() < toastUntil) {
			nvg.drawText(toast, x + 12, y + 10, Color.WHITE, 9F, Fonts.MEDIUM);
		}

		// didascalia
		LookCatalog.Look look = mod.currentLook();
		String caption = (look == null ? "Custom" : look.label) + "  -  " + mod.currentFontId();
		nvg.drawText(caption, x + 12, y + h - 15, new Color(255, 255, 255, 190), 8F, Fonts.REGULAR);
	}

	// ---- galleria dei preset

	private void drawLooks(NanoVGManager nvg, ColorPalette palette, AccentColor accent, float cx, float cy, int mouseX, int mouseY) {

		float tw = tileW();
		LookCatalog.Look selected = mod.currentLook();

		for (int i = 0; i < LookCatalog.ALL.length; i++) {

			LookCatalog.Look look = LookCatalog.ALL[i];
			int col = i % COLS, row = i / COLS;
			float tx = cx + col * (tw + 6f), ty = cy + row * (TILE_H + 6f);
			boolean hover = MouseUtils.isInside(mouseX, mouseY, tx, ty, tw, TILE_H);
			boolean isSel = selected != null && selected.id.equals(look.id);

			tileHover[i].setAnimation(hover ? 1f : 0f, 14);

			nvg.drawRoundedRect(tx, ty, tw, TILE_H, 8, palette.getBackgroundColor(ColorType.DARK));

			if (tileHover[i].getValue() > 0.02f) {
				nvg.drawRoundedRect(tx, ty, tw, TILE_H, 8, new Color(255, 255, 255, (int) (22 * tileHover[i].getValue())));
			}

			if (isSel) {
				nvg.drawGradientOutlineRoundedRect(tx, ty, tw, TILE_H, 8, 1.6F, accent.getColor1(), accent.getColor2());
			}

			// campione di testo con il font e il gradiente del preset
			String id = look.isCustom() ? mod.currentFontId() : look.font;
			Font font = NvgFonts.get(id, mod.customFontSetting.getText(), mod.fontsDir());
			float[] a = look.isCustom() ? gs : look.a, b = look.isCustom() ? ge : look.b;
			int caseMode = look.isCustom() ? mod.caseMode() : look.textCase;
			String w1 = caseMode == LookCatalog.CASE_UPPER ? "SING" : (caseMode == LookCatalog.CASE_LOWER ? "sing" : "Sing");
			String w2 = caseMode == LookCatalog.CASE_UPPER ? "ALONG" : (caseMode == LookCatalog.CASE_LOWER ? "along" : "Along");
			float size = 13f;
			float sp = Math.max(3f, nvg.getTextWidth(" ", size, font));
			float tot = nvg.getTextWidth(w1, size, font) + sp + nvg.getTextWidth(w2, size, font);

			if (tot > tw - 14f) {
				size *= (tw - 14f) / tot;
				sp = Math.max(2f, nvg.getTextWidth(" ", size, font));
				tot = nvg.getTextWidth(w1, size, font) + sp + nvg.getTextWidth(w2, size, font);
			}

			float x0 = tx + tw / 2f - tot / 2f;
			float y0 = ty + 7f;
			boolean glow = look.isCustom() ? mod.glowSetting.isToggled() : look.glow;
			Color c1 = NvgFonts.color(a[0], a[1], a[2], 1f), c2 = NvgFonts.color(b[0], b[1], b[2], 1f);

			if (glow) {
				nvg.drawTextGlowing(w1, x0, y0, c1, 5f, size, font);
				nvg.drawTextGlowing(w2, x0 + nvg.getTextWidth(w1, size, font) + sp, y0, c2, 5f, size, font);
			} else {
				nvg.drawText(w1, x0, y0, c1, size, font);
				nvg.drawText(w2, x0 + nvg.getTextWidth(w1, size, font) + sp, y0, c2, size, font);
			}

			nvg.drawCenteredText(look.isCustom() ? "Custom (your settings)" : look.label, tx + tw / 2f, ty + TILE_H - 12f, palette.getFontColor(ColorType.NORMAL), 7.5F, Fonts.REGULAR);
		}
	}

	// ---- schede con i controlli

	private void drawRows(NanoVGManager nvg, ColorPalette palette, AccentColor accent, int tabIndex, float cx, float cy, int mouseX, int mouseY, float partialTicks) {

		List<Row> list = rows.get(tabIndex);
		float tw = contentW();
		Color dark = palette.getBackgroundColor(ColorType.DARK);

		// disegniamo i selettori colore per ultimi, cosi' il loro pannello resta sopra le altre celle
		for (int pass = 0; pass < 2; pass++) {

			for (int i = 0; i < list.size(); i++) {

				Row r = list.get(i);

				if ((r.kind == 4) != (pass == 1)) {
					continue;
				}

				float colX = cx + (i % 2) * (COL_W + (tw - 2 * COL_W));
				float rowY = cy + (i / 2) * ROW_H;

				if (pass == 0) {
					nvg.drawRoundedRect(colX, rowY, COL_W, ROW_H - 4, 8, dark);
					nvg.drawText(r.setting.getName(), colX + 10, rowY + 8.5F, palette.getFontColor(ColorType.DARK), 9.5F, Fonts.MEDIUM);
				}

				place(r, colX, rowY);
				r.comp.draw(mouseX, mouseY, partialTicks);
			}
		}

		if (tabIndex == 3) {

			float by = cy + rowsHeight(3) + 4f;
			drawButton(nvg, palette, accent, "Move & resize the HUD", cx, by, 150, 20, MouseUtils.isInside(mouseX, mouseY, cx, by, 150, 20), true);
			nvg.drawText("Drag the box, scroll to resize.", cx + 160, by + 6F, palette.getFontColor(ColorType.NORMAL), 8.5F, Fonts.REGULAR);
		}

		if (tabIndex == 4) {

			float ty = cy + rowsHeight(4) + 6f;
			nvg.drawText("Your own lyrics: put Artist - Title.lrc in", cx + 2, ty, palette.getFontColor(ColorType.NORMAL), 8.5F, Fonts.REGULAR);
			nvg.drawText(".minecraft/glide/lyrics   (they win over online sources)", cx + 2, ty + 11, palette.getFontColor(ColorType.DARK), 8.5F, Fonts.MEDIUM);
			nvg.drawText("Your own fonts: put .ttf / .otf in .minecraft/glide/fonts", cx + 2, ty + 25, palette.getFontColor(ColorType.NORMAL), 8.5F, Fonts.REGULAR);
		}
	}

	/** Posizioni dei controlli dentro una cella, come nel menu delle impostazioni di Glide. */
	private void place(Row r, float colX, float rowY) {

		switch (r.kind) {
		case 0:
			r.comp.setX(colX + 135);
			r.comp.setY(rowY + 13);
			break;
		case 1:
			r.comp.setX(colX + 182);
			r.comp.setY(rowY + 7);
			break;
		case 2:
			r.comp.setX(colX + 135);
			r.comp.setY(rowY + 10);
			break;
		case 3:
			r.comp.setX(colX + 135);
			r.comp.setY(rowY + 6);
			break;
		default:
			r.comp.setX(colX + 112.4F);
			r.comp.setY(rowY + 7.5F);
			break;
		}
	}

	// ------------------------------------------------------------------ input

	@Override
	protected void mouseClicked(int mouseX, int mouseY, int mouseButton) throws IOException {

		float wx = wx(), wy = wy();

		if (mouseButton == 0) {

			if (MouseUtils.isInside(mouseX, mouseY, wx + W - 84, wy + 12, 66, 18)) {
				mc.displayGuiScreen(parent);
				return;
			}

			if (MouseUtils.isInside(mouseX, mouseY, wx + W - 158, wy + 12, 66, 18)) {
				mc.displayGuiScreen(new GuiEditHUD(false));
				return;
			}

			float px = contentX(), py = wy + 46, pw = contentW();

			for (int i = 0; i < 3; i++) {

				if (MouseUtils.isInside(mouseX, mouseY, px + pw - 56 + i * 16 - 1, py + 7, 12, 12)) {
					sky = i;
				}
			}

			for (int i = 0; i < 3; i++) {

				if (!MouseUtils.isInside(mouseX, mouseY, btnX(i), btnY(), BTN_W, BTN_H)) {
					continue;
				}

				if (i == 0) {
					setClipboardString(mod.exportLook());
					toast("Look copied: paste it anywhere to share it");
				} else if (i == 1) {
					toast(mod.importLook(getClipboardString()) ? "Look applied" : "That is not a valid look code");
				} else {

					if (tab == 0) {
						mod.selectLook(LookCatalog.find("lavender"));
					} else {

						for (Row r : rows.get(tab)) {
							r.setting.reset();
						}
					}

					toast("Tab reset");
				}

				return;
			}

			for (int i = 0; i < TABS.length; i++) {

				if (MouseUtils.isInside(mouseX, mouseY, tabX(i), wy + 150, tabW(), 20)) {
					tab = i;
				}
			}
		}

		float sv = scrolls[tab].getValue();
		float cx = contentX(), cy = contentY();

		if (!MouseUtils.isInside(mouseX, mouseY, cx, cy, contentW(), contentH())) {
			return;
		}

		int my = (int) (mouseY - sv);

		if (tab == 0) {

			if (mouseButton == 0) {

				float tw = tileW();

				for (int i = 0; i < LookCatalog.ALL.length; i++) {

					float tx = cx + (i % COLS) * (tw + 6f), ty = cy + (i / COLS) * (TILE_H + 6f);

					if (MouseUtils.isInside(mouseX, my, tx, ty, tw, TILE_H)) {
						mod.selectLook(LookCatalog.ALL[i]);
					}
				}
			}

			return;
		}

		if (tab == 3 && mouseButton == 0) {

			float by = cy + rowsHeight(3) + 4f;

			if (MouseUtils.isInside(mouseX, my, cx, by, 150, 20)) {
				mc.displayGuiScreen(new GuiEditHUD(false));
				return;
			}
		}

		for (Row r : rows.get(tab)) {
			r.comp.mouseClicked(mouseX, my, mouseButton);
		}
	}

	@Override
	protected void mouseReleased(int mouseX, int mouseY, int state) {

		for (Row r : rows.get(tab)) {
			r.comp.mouseReleased(mouseX, (int) (mouseY - scrolls[tab].getValue()), state);
		}
	}

	@Override
	protected void keyTyped(char typedChar, int keyCode) throws IOException {

		// il campo di testo del font puo' avere il focus: prima gli passiamo i tasti
		for (Row r : rows.get(tab)) {
			r.comp.keyTyped(typedChar, keyCode);
		}

		if (keyCode == Keyboard.KEY_ESCAPE) {
			mc.displayGuiScreen(parent);
		}
	}
}
