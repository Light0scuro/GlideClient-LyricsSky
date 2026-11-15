package me.eldodebug.soar.management.mods.impl.lyricsky;

import java.awt.Color;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.lwjgl.nanovg.NanoVG;

import me.eldodebug.soar.Glide;
import me.eldodebug.soar.management.nanovg.font.Font;
import me.eldodebug.soar.management.nanovg.font.Fonts;
import me.eldodebug.soar.utils.IOUtils;
import net.minecraft.util.ResourceLocation;

/**
 * Registra in NanoVG i font delle lyrics (inclusi quelli caricati dall'utente) per disegnare l'HUD e le
 * anteprime con lo stesso font del testo nel mondo. Va usato dal thread di rendering.
 *
 * I font di sistema (Sans/Serif/Mono) e quelli indicati per nome non possono essere caricati in NanoVG:
 * per l'HUD e le anteprime si usa Inter SemiBold al loro posto.
 */
public final class NvgFonts {

	private static final Map<String, Font> CACHE = new HashMap<String, Font>();
	private static final List<ByteBuffer> KEEP = new ArrayList<ByteBuffer>();

	private static String customKey = "";
	private static Font customFont = Fonts.SEMIBOLD;
	private static int customGen;

	private NvgFonts() {
	}

	/** Font NanoVG per un id del catalogo (o "custom"). Se non disponibile ritorna Inter SemiBold. */
	public static Font get(String id, String customName, File fontsDir) {

		if (id.equals("custom")) {
			return custom(customName == null ? "" : customName.trim(), fontsDir);
		}

		// i font di base di Glide sono gia' registrati
		switch (id) {
		case "semibold": return Fonts.SEMIBOLD;
		case "medium": return Fonts.MEDIUM;
		case "regular": return Fonts.REGULAR;
		case "mojangles": return Fonts.MOJANGLES;
		default: break;
		}

		Font cached = CACHE.get(id);

		if (cached != null) {
			return cached;
		}

		String res = FontCatalog.resourceFor(id);
		Font font = Fonts.SEMIBOLD;

		if (res != null) {

			ResourceLocation location = new ResourceLocation("soar/fonts/" + res);
			Font loaded = register("lyr-" + id, IOUtils.resourceToByteBuffer(location), location);

			if (loaded != null) {
				font = loaded;
			}
		}

		CACHE.put(id, font);
		return font;
	}

	private static Font custom(String name, File dir) {

		if (name.isEmpty()) {
			return Fonts.SEMIBOLD;
		}

		File file = new File(dir, name);

		if (!file.isFile()) {
			file = new File(name);
		}

		if (!file.isFile()) {
			return Fonts.SEMIBOLD;
		}

		String key = file.getAbsolutePath() + '|' + file.lastModified();

		if (key.equals(customKey)) {
			return customFont;
		}

		customKey = key;
		customFont = Fonts.SEMIBOLD;

		// NanoVG non puo' rimuovere un font: ogni file nuovo prende un nome nuovo
		Font loaded = register("lyr-custom-" + (++customGen), IOUtils.resourceToByteBuffer(file), new ResourceLocation("soar/fonts/lyrics/custom"));

		if (loaded != null) {
			customFont = loaded;
		}

		return customFont;
	}

	private static Font register(String name, ByteBuffer data, ResourceLocation location) {

		if (data == null) {
			return null;
		}

		long ctx = Glide.getInstance().getNanoVGManager().getContext();

		if (NanoVG.nvgCreateFontMem(ctx, name, data, false) == -1) {
			return null;
		}

		// lettere non latine: stessi font di riserva usati da Glide
		NanoVG.nvgAddFallbackFont(ctx, name, Fonts.FALLBACK.getName());
		NanoVG.nvgAddFallbackFont(ctx, name, Fonts.UNIFONT.getName());

		KEEP.add(data); // NanoVG non copia i dati: devono restare vivi
		Font font = new Font(name, location);
		font.setLoaded(true);
		return font;
	}

	// ------------------------------------------------------------------ colori

	/**
	 * Colore con canali quantizzati. NanoVGManager tiene in cache (senza mai liberarla) una struttura nativa
	 * per ogni colore diverso usato: con sfumature animate i colori sarebbero migliaia. Quantizzando restano
	 * poche centinaia al massimo.
	 */
	public static Color color(float r, float g, float b, float a) {
		return new Color(q(r, 8), q(g, 8), q(b, 8), q(a, 16));
	}

	private static int q(float v, int step) {

		int i = Math.round((v < 0f ? 0f : (v > 1f ? 1f : v)) * 255f);
		return Math.min(255, Math.round(i / (float) step) * step);
	}
}
