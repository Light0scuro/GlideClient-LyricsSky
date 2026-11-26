package me.eldodebug.soar.management.mods.impl.lyricsky;

/** Piccole funzioni di colore, senza dipendenze da Minecraft. */
public final class ColorMath {

	private ColorMath() {
	}

	/** HSV (tutti i valori 0..1, la tinta e' ciclica) -> RGB in out[0..2]. */
	public static void hsv(float h, float s, float v, float[] out) {

		h = h - (float) Math.floor(h);
		float x = h * 6f;
		int i = (int) Math.floor(x);
		float f = x - i;
		float p = v * (1f - s), q = v * (1f - f * s), t = v * (1f - (1f - f) * s);

		switch (i % 6) {
		case 0: out[0] = v; out[1] = t; out[2] = p; break;
		case 1: out[0] = q; out[1] = v; out[2] = p; break;
		case 2: out[0] = p; out[1] = v; out[2] = t; break;
		case 3: out[0] = p; out[1] = q; out[2] = v; break;
		case 4: out[0] = t; out[1] = p; out[2] = v; break;
		default: out[0] = v; out[1] = p; out[2] = q; break;
		}
	}

	/**
	 * Colore "arcobaleno" pastello: f (0..1) e' la posizione lungo la riga, phase (0..1) scorre nel tempo,
	 * cosi' i colori ondeggiano. Satura poco per restare leggibile su qualsiasi sfondo.
	 */
	public static void rainbow(float f, float phase, float[] out) {
		hsv(f * 0.75f + phase, 0.5f, 1f, out);
	}
}
