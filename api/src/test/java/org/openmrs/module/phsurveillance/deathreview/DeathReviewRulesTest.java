package org.openmrs.module.phsurveillance.deathreview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import org.junit.Test;
import org.openmrs.module.phsurveillance.domain.HandoverTeamMember;

public class DeathReviewRulesTest {
	
	private static Date day(String text) throws Exception {
		return new SimpleDateFormat("yyyy-MM-dd HH:mm").parse(text.length() == 10 ? text + " 10:00" : text);
	}
	
	private static HandoverTeamMember member(int id, String role, boolean signed, Date at) {
		HandoverTeamMember m = new HandoverTeamMember();
		m.setId(id);
		m.setRole(role);
		m.setSigned(signed);
		m.setDateSigned(at);
		m.setVoided(false);
		return m;
	}
	
	@Test
	public void stage_shouldFollowFormThenMembersThenChair() throws Exception {
		HandoverTeamMember chair = member(1, DeathReviewRules.ROLE_CHAIR, false, null);
		HandoverTeamMember a = member(2, DeathReviewRules.ROLE_MEMBER, false, null);
		List<HandoverTeamMember> team = Arrays.asList(chair, a);
		assertEquals(DeathReviewRules.STAGE_FORM, DeathReviewRules.stage(false, false, team));
		assertEquals(DeathReviewRules.STAGE_SIGNING, DeathReviewRules.stage(false, true, team));
		a.setSigned(true);
		assertEquals(DeathReviewRules.STAGE_CHAIR, DeathReviewRules.stage(false, true, team));
		assertEquals(DeathReviewRules.STAGE_CLOSED, DeathReviewRules.stage(true, true, team));
	}
	
	@Test
	public void cannotSign_shouldNeedTheFormAndLetTheChairCloseLastOrWithANote() throws Exception {
		HandoverTeamMember chair = member(1, DeathReviewRules.ROLE_CHAIR, false, null);
		HandoverTeamMember a = member(2, DeathReviewRules.ROLE_MEMBER, false, null);
		HandoverTeamMember b = member(3, DeathReviewRules.ROLE_MEMBER, false, null);
		List<HandoverTeamMember> team = Arrays.asList(chair, a, b);
		assertNotNull(DeathReviewRules.cannotSign(a, false, false, team, null)); // form not filled
		assertNull(DeathReviewRules.cannotSign(a, false, true, team, null));
		assertEquals("2 members have not signed yet. Wait for them, or write why they did not sign.",
		    DeathReviewRules.cannotSign(chair, false, true, team, null));
		assertNull(DeathReviewRules.cannotSign(chair, false, true, team, "Dr B was on leave"));
		a.setSigned(true);
		b.setSigned(true);
		assertNull(DeathReviewRules.cannotSign(chair, false, true, team, null));
		assertNotNull(DeathReviewRules.cannotSign(a, false, true, team, null)); // already signed
		assertNotNull(DeathReviewRules.cannotSign(chair, true, true, team, null)); // closed
		assertNotNull(DeathReviewRules.cannotSign(null, false, true, team, null)); // not on the committee
	}
	
	@Test
	public void invalidTeam_shouldNeedOneChairAndAMemberWithoutDuplicates() {
		assertNotNull(DeathReviewRules.invalidTeam(null, Arrays.asList(2)));
		assertNotNull(DeathReviewRules.invalidTeam(1, Collections.<Integer> emptyList()));
		assertNotNull(DeathReviewRules.invalidTeam(1, Arrays.asList(2, 1)));
		assertNotNull(DeathReviewRules.invalidTeam(1, Arrays.asList(2, 2)));
		assertNull(DeathReviewRules.invalidTeam(1, Arrays.asList(2, 3)));
	}
	
	@Test
	public void signedBeforeChange_shouldFlagSignaturesOlderThanTheForm() throws Exception {
		HandoverTeamMember early = member(1, DeathReviewRules.ROLE_MEMBER, true, day("2026-12-01 09:00"));
		HandoverTeamMember late = member(2, DeathReviewRules.ROLE_MEMBER, true, day("2026-12-03 09:00"));
		List<HandoverTeamMember> flagged = DeathReviewRules.signedBeforeChange(Arrays.asList(early, late),
		    day("2026-12-02 12:00"));
		assertEquals(1, flagged.size());
		assertEquals(Integer.valueOf(1), flagged.get(0).getId());
	}
	
	@Test
	public void deadlines_shouldBeAWeekAndTheFifthOfNextMonth() throws Exception {
		SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
		assertEquals("2026-12-17", f.format(DeathReviewRules.reviewDue(day("2026-12-10"), 7)));
		assertEquals("2027-01-05", f.format(DeathReviewRules.entryDeadline(day("2026-12-10"))));
		assertEquals("2026-03-05", f.format(DeathReviewRules.entryDeadline(day("2026-02-28"))));
	}
	
	@Test
	public void age_shouldUseDaysMonthsAndYears() throws Exception {
		assertEquals("15 days", DeathReviewRules.ageText(day("2026-11-01"), day("2026-11-16")));
		assertEquals("3 months", DeathReviewRules.ageText(day("2026-08-10"), day("2026-11-12")));
		assertEquals("2 years 4 months", DeathReviewRules.ageText(day("2024-07-01"), day("2026-11-12")));
		assertTrue(DeathReviewRules.underFive(day("2026-11-01"), day("2026-11-09"), 8));
		assertFalse(DeathReviewRules.underFive(day("2026-11-01"), day("2026-11-05"), 8)); // perinatal
		assertTrue(DeathReviewRules.underFive(day("2021-11-13"), day("2026-11-12"), 8));
		assertFalse(DeathReviewRules.underFive(day("2021-11-12"), day("2026-11-12"), 8)); // 5th birthday
	}
}
