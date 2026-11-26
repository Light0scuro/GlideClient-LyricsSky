package me.eldodebug.soar.management.mods.impl.lyricsky;

/**
 * Una riga di testo sincronizzata. Tutto cio' che e' derivato (parole, tempi stimati delle parole,
 * layout con il font corrente) viene calcolato una sola volta e riusato ad ogni frame.
 */
public final class LyricLine {

	public final long timeMs;
	public final String text;

	/** Larghezza con il font vanilla (stile "Pannello"), calcolata lazy. */
	public int width = -1;

	/** Parole della riga. */
	public String[] words;

	/**
	 * Frazione (0..1) della durata cantata a cui finisce ogni parola. LRCLIB da' solo i tempi delle righe,
	 * quindi i tempi delle parole sono stimati in proporzione alla lunghezza di ciascuna.
	 */
	public float[] endFrac;

	// layout con il font grande, a capo quando supera il limite di larghezza; valido finche' l'epoca dei font
	// e il limite non cambiano
	public LyricFonts.Word[] bigWords;
	public float[] bigX;
	public int[] bigRow;
	public float[] rowW;
	public int rows;
	public float maxRowW;
	private int bigEpoch = -1;
	private float bigLimit = -1f;
	private int bigCase = -1;

	private String[] cased;
	private int casedMode = -1;

	public LyricLine(long timeMs, String text) {
		this.timeMs = timeMs;
		this.text = text;
	}

	/** Stima grezza delle sillabe: gruppi di vocali; per alfabeti senza vocali (es. cinese) circa un carattere ogni due. */
	static int syllables(String word) {

		int groups = 0;
		int letters = 0;
		boolean inVowel = false;

		for (int i = 0; i < word.length(); i++) {

			char c = Character.toLowerCase(word.charAt(i));

			if (!Character.isLetter(c)) {
				inVowel = false;
				continue;
			}

			letters++;
			boolean vowel = "aeiouy\u00e0\u00e8\u00e9\u00ec\u00f2\u00f9\u00e1\u00ed\u00f3\u00fa\u00e4\u00eb\u00ef\u00f6\u00fc\u00e2\u00ea\u00ee\u00f4\u00fb".indexOf(c) >= 0;

			if (vowel && !inVowel) {
				groups++;
			}

			inVowel = vowel;
		}

		if (groups == 0) {
			return Math.max(1, (letters + 1) / 2);
		}

		return groups;
	}

	public void ensureWords() {

		if (words != null) {
			return;
		}

		String[] w = text.trim().split("\\s+");
		float[] weight = new float[w.length];
		float total = 0f;

		for (int i = 0; i < w.length; i++) {

			char last = w[i].charAt(w[i].length() - 1);
			// piu' sillabe = piu' tempo; la punteggiatura aggiunge una piccola pausa
			weight[i] = 1f + syllables(w[i]) * 3f + w[i].length() * 0.4f + (",.;:!?".indexOf(last) >= 0 ? 2f : 0f);
			total += weight[i];
		}

		float[] end = new float[w.length];
		float acc = 0f;

		for (int i = 0; i < w.length; i++) {
			acc += weight[i];
			end[i] = acc / total;
		}

		end[w.length - 1] = 1f;
		words = w;
		endFrac = end;
	}

	/** Le parole in maiuscolo/minuscolo (LookCatalog.CASE_*), calcolate una volta sola. */
	public String[] cased(int mode) {

		ensureWords();

		if (mode == LookCatalog.CASE_NORMAL) {
			return words;
		}

		if (casedMode != mode) {

			cased = new String[words.length];

			for (int k = 0; k < words.length; k++) {
				cased[k] = mode == LookCatalog.CASE_UPPER ? words[k].toUpperCase(java.util.Locale.ROOT) : words[k].toLowerCase(java.util.Locale.ROOT);
			}

			casedMode = mode;
		}

		return cased;
	}

	/** Prepara parole e posizioni per il font grande, andando a capo oltre rowLimit pixel. Solo dal thread di rendering. */
	public void prepare(LyricFonts fonts, float rowLimit, int textCase) {

		ensureWords();

		if (bigEpoch == fonts.epoch && bigLimit == rowLimit && bigCase == textCase) {
			return;
		}

		int n = words.length;

		if (bigWords == null || bigWords.length != n) {
			bigWords = new LyricFonts.Word[n];
			bigX = new float[n];
			bigRow = new int[n];
			rowW = new float[n];
		}

		String[] shown = cased(textCase);
		float space = fonts.space(LyricFonts.BIG);
		float x = 0f;
		int row = 0;
		maxRowW = 1f;

		for (int k = 0; k < n; k++) {

			LyricFonts.Word w = fonts.get(LyricFonts.BIG, shown[k]);

			if (x > 0f && x + w.adv > rowLimit) {
				rowW[row] = x - space;
				maxRowW = Math.max(maxRowW, rowW[row]);
				row++;
				x = 0f;
			}

			bigWords[k] = w;
			bigRow[k] = row;
			bigX[k] = x;
			x += w.adv + space;
		}

		rowW[row] = Math.max(1f, x - space);
		maxRowW = Math.max(maxRowW, rowW[row]);
		rows = row + 1;
		bigEpoch = fonts.epoch;
		bigLimit = rowLimit;
		bigCase = textCase;
	}
}
