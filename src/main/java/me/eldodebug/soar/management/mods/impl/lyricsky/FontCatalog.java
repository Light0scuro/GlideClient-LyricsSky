package me.eldodebug.soar.management.mods.impl.lyricsky;

/** Elenco dei font disponibili per le lyrics. Generato dai dati in un unico posto, senza dipendenze da Minecraft. */
public final class FontCatalog {

	public static final class Entry {
		public final String id, label, resource;

		Entry(String id, String label, String resource) {
			this.id = id;
			this.label = label;
			this.resource = resource;
		}

		/** True per i font inclusi nel mod (usabili anche nell'HUD e nell'anteprima). */
		public boolean bundled() {
			return resource != null;
		}
	}

	public static final Entry[] ALL = {
		new Entry("poppins", "Poppins", "lyrics/Poppins-SemiBold.ttf"),
		new Entry("montserrat", "Montserrat", "lyrics/Montserrat-SemiBold.ttf"),
		new Entry("kanit", "Kanit", "lyrics/Kanit-SemiBold.ttf"),
		new Entry("fredoka", "Fredoka", "lyrics/Fredoka-SemiBold.ttf"),
		new Entry("unbounded", "Unbounded", "lyrics/Unbounded-SemiBold.ttf"),
		new Entry("bebas", "Bebas Neue", "lyrics/BebasNeue-Regular.ttf"),
		new Entry("pacifico", "Pacifico", "lyrics/Pacifico-Regular.ttf"),
		new Entry("caveat", "Caveat", "lyrics/Caveat-Bold.ttf"),
		new Entry("quicksand", "Quicksand", "lyrics/Quicksand-SemiBold.ttf"),
		new Entry("righteous", "Righteous", "lyrics/Righteous-Regular.ttf"),
		new Entry("orbitron", "Orbitron", "lyrics/Orbitron-Bold.ttf"),
		new Entry("pressstart", "Press Start 2P", "lyrics/PressStart2P-Regular.ttf"),
		new Entry("playfair", "Playfair Display", "lyrics/PlayfairDisplay-Bold.ttf"),
		new Entry("dancing", "Dancing Script", "lyrics/DancingScript-Bold.ttf"),
		new Entry("marker", "Permanent Marker", "lyrics/PermanentMarker-Regular.ttf"),
		new Entry("bangers", "Bangers", "lyrics/Bangers-Regular.ttf"),
		new Entry("lobster", "Lobster", "lyrics/Lobster-Regular.ttf"),
		new Entry("semibold", "Inter SemiBold", "inter/Inter-SemiBold.ttf"),
		new Entry("medium", "Inter Medium", "inter/Inter-Medium.ttf"),
		new Entry("regular", "Inter Regular", "inter/Inter-Regular.ttf"),
		new Entry("mojangles", "Minecraft", "mojangles.ttf"),
		new Entry("sans", "System Sans", null),
		new Entry("serif", "System Serif", null),
		new Entry("mono", "System Mono", null),
		new Entry("custom", "Custom", null)
	};

	private FontCatalog() {
	}

	public static Entry find(String id) {
		for (Entry e : ALL) {
			if (e.id.equals(id)) {
				return e;
			}
		}

		return null;
	}

	/** Percorso della risorsa del font, o null per i font di sistema e quelli dell'utente. */
	public static String resourceFor(String id) {

		Entry e = find(id);
		return e == null ? null : e.resource;
	}
}
