package me.eldodebug.soar.management.mods.impl.lyricsky;

import java.util.Locale;

/**
 * Codice di testo per condividere un look: "GLYRICS1:font:RRGGBB:RRGGBB:maiuscole:animazione:alone".
 * Senza dipendenze da Minecraft. decode() valida tutto e ritorna null se il testo non e' un codice valido.
 */
public final class LookCode {

	public static final String PREFIX = "GLYRICS1";

	public static final class Data {

		public final String font;
		public final int a, b, textCase, anim;
		public final boolean glow;

		Data(String font, int a, int b, int textCase, int anim, boolean glow) {
			this.font = font;
			this.a = a;
			this.b = b;
			this.textCase = textCase;
			this.anim = anim;
			this.glow = glow;
		}
	}

	private LookCode() {
	}

	public static String encode(String font, int rgbA, int rgbB, int textCase, int anim, boolean glow) {

		return PREFIX + ':' + font + ':' + hex(rgbA) + ':' + hex(rgbB) + ':' + textCase + ':' + anim + ':' + (glow ? 1 : 0);
	}

	private static String hex(int rgb) {

		String h = Integer.toHexString(rgb & 0xFFFFFF).toUpperCase(Locale.ROOT);

		while (h.length() < 6) {
			h = "0" + h;
		}

		return h;
	}

	public static Data decode(String code) {

		if (code == null) {
			return null;
		}

		String[] p = code.trim().split(":");

		if (p.length != 7 || !p[0].equalsIgnoreCase(PREFIX)) {
			return null;
		}

		String font = p[1].trim().toLowerCase(Locale.ROOT);
		FontCatalog.Entry e = FontCatalog.find(font);

		// "custom" dipende da un file sul PC di chi lo ha creato: non si puo' condividere
		if (e == null || font.equals("custom")) {
			return null;
		}

		try {

			if (p[2].length() != 6 || p[3].length() != 6) {
				return null;
			}

			int a = Integer.parseInt(p[2], 16), b = Integer.parseInt(p[3], 16);
			int textCase = Integer.parseInt(p[4]), anim = Integer.parseInt(p[5]), glow = Integer.parseInt(p[6]);

			if (textCase < 0 || textCase > 2 || anim < 0 || anim > 3 || glow < 0 || glow > 1) {
				return null;
			}

			return new Data(font, a, b, textCase, anim, glow == 1);
		} catch (NumberFormatException ex) {
			return null;
		}
	}
}
