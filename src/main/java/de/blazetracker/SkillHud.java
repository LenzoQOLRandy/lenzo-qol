package de.blazetracker;

import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/** Anzeige „Skill-XP“: Skill des aktuellen Bereichs (Mine → Mining, Angelmine → Fishing, Island → PvE) oder alle. */
public final class SkillHud extends HudBox {
	public static final SkillHud INSTANCE = new SkillHud();

	private SkillHud() {}

	@Override
	public String name() {
		return "Skill-XP";
	}

	@Override
	public String key() {
		return "skillxp";
	}

	@Override
	protected BlazeConfig.HudPos pos() {
		return BlazeConfig.get().skillHud;
	}

	@Override
	public List<List<Seg>> lines(Minecraft mc) {
		BlazeConfig cfg = BlazeConfig.get();
		List<List<Seg>> out = new ArrayList<>();
		SkillXp.Skill here = SkillXp.forArea(Areas.current());
		boolean all = cfg.skillShowAll || here == null;
		for (SkillXp.Skill s : SkillXp.Skill.values()) {
			if (!all && s != here) continue;
			BlazeConfig.SkillData d = SkillXp.data(s);
			if (!d.hud) continue;                    // Zeile im HUD aus (Karte des Skills)
			if (!out.isEmpty()) out.add(List.of(new Seg(" ", Role.MUTED)));
			block(out, s, d);
		}
		if (out.isEmpty()) out.add(List.of(new Seg("Skill-XP", Role.LABEL)));
		return out;
	}

	private static void block(List<List<Seg>> out, SkillXp.Skill s, BlazeConfig.SkillData d) {
		SkillXp.Cur c = SkillXp.current(d);
		String ap = c.estimated() ? "≈" : "";
		List<Seg> head = new ArrayList<>();
		head.add(new Seg(s.xpLabel(), Role.LABEL));
		if (c.level() >= 0) {
			head.add(new Seg(" · Lvl ", Role.MUTED));
			head.add(new Seg(ap + c.level(), Role.VALUE));
			if (c.need() > 0) head.add(new Seg(" (" + (int) Math.floor(c.exp() * 100.0 / c.need()) + " %)", Role.MUTED));
		}
		out.add(head);
		if (c.level() < 0) {
			out.add(List.of(new Seg("Skills-Menü öffnen zum Aktualisieren", Role.MUTED)));
			return;
		}
		out.add(List.of(new Seg(ap + Fmt.num(c.exp()) + " / " + Fmt.num(c.need()), Role.VALUE), new Seg(" EXP", Role.MUTED)));

		double xph = SkillXp.perHour(d);
		List<Seg> rate = new ArrayList<>();
		if (xph > 0) {
			rate.add(new Seg("+" + Fmt.num(Math.round(xph)) + " XP/h", Role.SUCCESS));
			long ms = SkillMath.msFor(Math.max(0, c.need() - c.exp()), xph);
			if (ms >= 0) {
				rate.add(new Seg(" · Level-Up in ", Role.MUTED));
				rate.add(new Seg(ap + Fmt.hm(ms), Role.TIME));
			}
		} else {
			rate.add(new Seg("XP/h: –", Role.MUTED));
		}
		out.add(rate);

		if (d.target > c.level()) {
			boolean[] est = {false};
			long need = SkillMath.toTarget(new SkillMath.Reading(c.level(), c.exp(), c.need()), d.target, d.needs, est);
			String a = est[0] || c.estimated() ? "≈" : "";
			List<Seg> t = new ArrayList<>();
			t.add(new Seg("Ziel Lvl " + d.target + ": ", Role.LABEL));
			t.add(new Seg(a + Fmt.num(need) + " XP", Role.VALUE));
			long ms = SkillMath.msFor(need, xph);
			if (ms >= 0) t.add(new Seg(" · " + a + Fmt.hm(ms), Role.TIME));
			out.add(t);
		}

		List<Seg> ses = new ArrayList<>();
		ses.add(new Seg("Session ", Role.LABEL));
		ses.add(new Seg((d.sessionEstimated ? "≈+" : "+") + Fmt.num(d.sessionXp) + " XP", Role.VALUE));
		ses.add(new Seg(" · " + Fmt.hm(SkillXp.sessionMs(d)), Role.MUTED));
		out.add(ses);
		if (SkillXp.stale(d)) out.add(List.of(new Seg("Skills-Menü öffnen zum Aktualisieren", Role.MUTED)));
	}
}
