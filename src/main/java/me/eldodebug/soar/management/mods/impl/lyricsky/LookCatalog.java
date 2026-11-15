package me.eldodebug.soar.management.mods.impl.lyricsky;

/** Preset di stile: font, gradiente e opzioni. Senza dipendenze da Minecraft. */
public final class LookCatalog {

	public static final int CASE_NORMAL = 0, CASE_UPPER = 1, CASE_LOWER = 2;
	public static final int ANIM_POP = 0, ANIM_FADE = 1, ANIM_RISE = 2, ANIM_ZOOM = 3;

	public static final class Look {
		public final String id, label, font;
		public final float[] a = new float[3], b = new float[3];
		public final int textCase, anim;
		public final boolean glow;

		Look(String id, String label, String font, int ar, int ag, int ab, int br, int bg, int bb, int textCase, boolean glow, int anim) {
			this.id = id;
			this.label = label;
			this.font = font;
			a[0] = ar / 255f;
			a[1] = ag / 255f;
			a[2] = ab / 255f;
			b[0] = br / 255f;
			b[1] = bg / 255f;
			b[2] = bb / 255f;
			this.textCase = textCase;
			this.glow = glow;
			this.anim = anim;
		}

		/** Il preset "Custom" non cambia nulla: l'utente regola tutto a mano. */
		public boolean isCustom() {
			return font == null;
		}
	}

	public static final Look[] ALL = {
		new Look("lavender", "Lavender", "poppins", 255, 255, 255, 196, 181, 253, 0, false, 0),
		new Look("dreamy", "Dreamy", "caveat", 255, 255, 255, 251, 182, 206, 0, true, 2),
		new Look("fight", "Fight", "kanit", 94, 234, 212, 203, 213, 225, 1, false, 0),
		new Look("comic", "Comic", "fredoka", 253, 224, 71, 244, 114, 182, 0, false, 0),
		new Look("script", "Script", "pacifico", 244, 114, 182, 167, 139, 250, 0, true, 1),
		new Look("fire", "Fire", "bebas", 253, 224, 71, 239, 68, 68, 1, true, 0),
		new Look("ice", "Ice", "montserrat", 224, 242, 254, 125, 211, 252, 0, false, 1),
		new Look("royal", "Royal", "unbounded", 167, 139, 250, 250, 204, 21, 0, false, 3),
		new Look("clean", "Clean", "medium", 255, 255, 255, 203, 213, 225, 0, false, 1),
		new Look("neon", "Neon", "orbitron", 34, 255, 247, 255, 64, 200, 1, true, 0),
		new Look("retro", "Retro", "pressstart", 163, 230, 53, 250, 204, 21, 1, false, 3),
		new Look("elegant", "Elegant", "playfair", 255, 255, 255, 250, 204, 21, 0, false, 1),
		new Look("marker", "Marker", "marker", 255, 255, 255, 251, 146, 60, 0, false, 0),
		new Look("pop", "Pop", "bangers", 253, 224, 71, 244, 63, 94, 1, false, 3),
		new Look("soft", "Soft", "quicksand", 251, 207, 232, 186, 230, 253, 0, true, 2),
		new Look("sunset", "Sunset", "righteous", 253, 186, 116, 244, 114, 182, 0, true, 2),
		new Look("aurora", "Aurora", "quicksand", 110, 231, 183, 167, 139, 250, 0, true, 1),
		new Look("cherry", "Cherry", "lobster", 255, 255, 255, 251, 113, 133, 0, false, 0),
		new Look("ocean", "Ocean", "poppins", 103, 232, 249, 59, 130, 246, 0, false, 2),
		new Look("custom", "Custom", null, 0, 0, 0, 0, 0, 0, 0, false, 0)
	};

	private LookCatalog() {
	}

	public static Look find(String id) {
		for (Look l : ALL) {
			if (l.id.equals(id)) {
				return l;
			}
		}

		return null;
	}
}
