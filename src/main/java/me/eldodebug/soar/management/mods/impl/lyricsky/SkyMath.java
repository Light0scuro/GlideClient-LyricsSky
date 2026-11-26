package me.eldodebug.soar.management.mods.impl.lyricsky;

/**
 * Geometria del testo "scritto nel cielo": le parole stanno su una cupola attorno al giocatore.
 * Coordinate come nel rendering di Minecraft (origine ai piedi, la camera e' all'altezza degli occhi);
 * yaw 0 guarda verso +Z e ruotare a destra fa AUMENTARE lo yaw.
 */
public final class SkyMath {

	private SkyMath() {
	}

	/**
	 * Posizione di una parola sulla cupola. cx/cy sono in pixel di testo (cy positivo = verso il basso),
	 * s e' la dimensione in unita' di mondo per pixel. Scrive in out: x, y, z, yaw della parola.
	 */
	public static void curved(float[] out, float yawC, float elevDeg, float dist, float cx, float cy, float s, float tanRoll, float eye) {

		float yawK = yawC + (float) Math.toDegrees((cx * s) / dist);
		double yr = Math.toRadians(yawK), er = Math.toRadians(elevDeg), ce = Math.cos(er);

		out[0] = (float) (-Math.sin(yr) * ce * dist);
		out[1] = eye + (float) (Math.sin(er) * dist) - cy * s - cx * s * tanRoll;
		out[2] = (float) (Math.cos(yr) * ce * dist);
		out[3] = yawK;
	}

	/** Come curved(), per un'intera riga piatta (tutte le parole sullo stesso piano). */
	public static void flat(float[] out, float yawC, float elevDeg, float dist, float eye) {
		curved(out, yawC, elevDeg, dist, 0f, 0f, 0f, 0f, eye);
	}

	private static final float[] PHI = { 0.6180339887f, 0.7548776662f, 0.5698402910f, 0.3247179572f };

	/** Numero pseudocasuale deterministico in [0, 1) a partire da due interi. Nessuna allocazione. */
	public static float hash01(int a, int b) {

		int h = a * 0x9E3779B1 ^ b * 0x85EBCA6B;
		h ^= h >>> 15;
		h *= 0x2C1B3C6D;
		h ^= h >>> 12;
		h *= 0x297A2D39;
		h ^= h >>> 15;
		return (h >>> 8) / 16777216f;
	}

	/**
	 * Valore in [0, 1) per la parola k della riga lineIdx, per l'asse indicato (0 yaw, 1 elevazione, 2 inclinazione,
	 * 3 dimensione). Usa una sequenza a bassa discrepanza (rapporto aureo) con un "seme" per riga: le parole di una
	 * stessa riga restano ben distribuite e non si sovrappongono quasi mai, ma la riga e' sempre uguale se la rivedi.
	 */
	public static float scatter(int lineIdx, int k, int axis) {

		float v = hash01(lineIdx, 17 + (axis & 3) * 31) + k * PHI[axis & 3];
		return v - (float) Math.floor(v);
	}
}
