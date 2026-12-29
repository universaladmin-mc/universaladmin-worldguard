package dev.universaladmin.worldguard.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldguard.domains.Association;
import com.sk89q.worldguard.protection.FlagValueCalculator;
import com.sk89q.worldguard.protection.RegionResultSet;
import com.sk89q.worldguard.protection.association.RegionAssociable;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.flags.RegionGroup;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.regions.GlobalProtectedRegion;
import com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.util.NormativeOrders;
import dev.universaladmin.worldguard.region.Answer;
import dev.universaladmin.worldguard.region.Answer.Basis;
import dev.universaladmin.worldguard.region.Question;
import dev.universaladmin.worldguard.region.Role;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Against WorldGuard's own rules, not a copy of them. */
class DecisionsTest {

    private static final UUID STEVE = UUID.randomUUID();
    private static final StateFlag.State ALLOW = StateFlag.State.ALLOW;
    private static final StateFlag.State DENY = StateFlag.State.DENY;

    /** Like a player of WorldGuard: their best role in any of the regions or what these inherit from. */
    private static final RegionAssociable SUBJECT = regions -> {
        Association best = Association.NON_MEMBER;
        for (ProtectedRegion region : regions) {
            for (ProtectedRegion at = region; at != null; at = at.getParent()) {
                if (at.getOwners().contains(STEVE)) {
                    return Association.OWNER;
                }
                if (at.getMembers().contains(STEVE)) {
                    best = Association.MEMBER;
                }
            }
        }
        return best;
    };

    private static ProtectedRegion region(String id, int priority) {
        ProtectedRegion region = new ProtectedCuboidRegion(id, BlockVector3.at(0, 0, 0), BlockVector3.at(15, 100, 15));
        region.setPriority(priority);
        return region;
    }

    private static Answer ask(Question question, StateFlag flag, ProtectedRegion global, ProtectedRegion... regions) {
        List<ProtectedRegion> sorted = new ArrayList<>(List.of(regions));
        NormativeOrders.sort(sorted);
        return new Decisions(sorted, global, SUBJECT).explain(question, allowed(sorted, global, flag), flag);
    }

    /** As in {@code RegionQuery#testBuild}: only allowed, or denied, by {@code build} counts on its own. */
    private static boolean allowed(List<ProtectedRegion> sorted, ProtectedRegion global, StateFlag... flags) {
        RegionResultSet here = new RegionResultSet(sorted, global, true);
        StateFlag.State build = here.queryState(SUBJECT, Flags.BUILD);
        return StateFlag.test(StateFlag.combine(StateFlag.denyToNone(build), here.queryState(SUBJECT, flags)));
    }

    private static Answer by(Question question, boolean allowed, Basis basis, String region) {
        return new Answer(question, allowed, basis, region, null, null);
    }

    @Test
    void membersBuildAndStrangersDoNot() {
        ProtectedRegion plot = region("plot", 0);
        assertEquals(by(Question.PLACE, false, Basis.STRANGER, "plot"), ask(Question.PLACE, Flags.BLOCK_PLACE, null, plot));

        plot.getMembers().addPlayer(STEVE);
        assertEquals(by(Question.PLACE, true, Basis.MEMBER, "plot"), ask(Question.PLACE, Flags.BLOCK_PLACE, null, plot));

        plot.getOwners().addPlayer(STEVE);
        assertEquals(by(Question.PLACE, true, Basis.OWNER, "plot"), ask(Question.PLACE, Flags.BLOCK_PLACE, null, plot));
    }

    @Test
    void withoutARegionEverythingGoes() {
        assertEquals(Answer.of(Question.PLACE, true, Basis.NOTHING_HERE), ask(Question.PLACE, Flags.BLOCK_PLACE, null));
        assertEquals(Answer.of(Question.FIGHT, true, Basis.NOTHING_HERE), ask(Question.FIGHT, Flags.PVP, new GlobalProtectedRegion("__global__")));
    }

    @Test
    void theHigherPriorityDecides() {
        ProtectedRegion town = region("town", 0);
        ProtectedRegion shop = region("shop", 10);
        town.getMembers().addPlayer(STEVE);

        assertEquals(by(Question.BREAK, false, Basis.STRANGER, "shop"), ask(Question.BREAK, Flags.BLOCK_BREAK, null, town, shop));

        shop.getMembers().addPlayer(STEVE);
        town.getMembers().removePlayer(STEVE);
        assertEquals(by(Question.BREAK, true, Basis.MEMBER, "shop"), ask(Question.BREAK, Flags.BLOCK_BREAK, null, town, shop));
    }

    @Test
    void withTheSamePriorityAStrangerInOneOfThemIsAStranger() {
        ProtectedRegion a = region("a", 0);
        ProtectedRegion b = region("b", 0);
        a.getMembers().addPlayer(STEVE);

        assertEquals(by(Question.PLACE, false, Basis.STRANGER, "b"), ask(Question.PLACE, Flags.BLOCK_PLACE, null, a, b));
    }

    @Test
    void aFlagLetsStrangersIn() {
        ProtectedRegion market = region("market", 0);
        market.setFlag(Flags.CHEST_ACCESS, ALLOW);

        assertEquals(new Answer(Question.OPEN, true, Basis.FLAG, "market", "chest-access", null),
                ask(Question.OPEN, Flags.CHEST_ACCESS, null, market));
        assertFalse(ask(Question.PLACE, Flags.BLOCK_PLACE, null, market).allowed());
    }

    @Test
    void aFlagForAGroupOnlyDecidesForThatGroup() {
        ProtectedRegion market = region("market", 0);
        market.setFlag(Flags.PVP, DENY);
        market.setFlag(Flags.PVP.getRegionGroupFlag(), RegionGroup.NON_MEMBERS);

        assertEquals(new Answer(Question.FIGHT, false, Basis.FLAG, "market", "pvp", "non_members"),
                ask(Question.FIGHT, Flags.PVP, null, market));

        market.getMembers().addPlayer(STEVE);
        assertTrue(ask(Question.FIGHT, Flags.PVP, null, market).allowed());
    }

    @Test
    void aFlagThatIsInheritedIsNamedWhereItIsSet() {
        ProtectedRegion town = region("town", 0);
        ProtectedRegion house = region("house", 5);
        setParent(house, town);
        town.setFlag(Flags.PVP, DENY);

        assertEquals(new Answer(Question.FIGHT, false, Basis.FLAG, "town", "pvp", null), ask(Question.FIGHT, Flags.PVP, null, house));
        assertEquals("house", ask(Question.PLACE, Flags.BLOCK_PLACE, null, house).region());
    }

    @Test
    void membersOfAParentAreMembersHere() {
        ProtectedRegion town = region("town", 0);
        ProtectedRegion house = region("house", 5);
        setParent(house, town);
        town.getOwners().addPlayer(STEVE);

        assertEquals(by(Question.PLACE, true, Basis.OWNER, "house"), ask(Question.PLACE, Flags.BLOCK_PLACE, null, house, town));
    }

    @Test
    void aRegionThatAllowsWhatWouldBeAllowedAnywayIsNamed() {
        ProtectedRegion park = region("park", 0);
        park.setFlag(Flags.BUILD, ALLOW);

        assertEquals(new Answer(Question.PLACE, true, Basis.FLAG, "park", "build", null), ask(Question.PLACE, Flags.BLOCK_PLACE, null, park));
    }

    @Test
    void buildOnTheWholeWorldForbidsButNeverAllows() {
        GlobalProtectedRegion global = new GlobalProtectedRegion("__global__");
        global.setFlag(Flags.BUILD, DENY);
        assertEquals(new Answer(Question.PLACE, false, Basis.FLAG, "__global__", "build", null), ask(Question.PLACE, Flags.BLOCK_PLACE, global));

        global.setFlag(Flags.BUILD, ALLOW); // WorldGuard ignores that
        assertEquals(Answer.of(Question.PLACE, true, Basis.NOTHING_HERE), ask(Question.PLACE, Flags.BLOCK_PLACE, global));
    }

    @Test
    void theWholeWorldDecidesWhereNoRegionDoes() {
        GlobalProtectedRegion global = new GlobalProtectedRegion("__global__");
        global.setFlag(Flags.PVP, DENY);
        assertEquals(new Answer(Question.FIGHT, false, Basis.FLAG, "__global__", "pvp", null), ask(Question.FIGHT, Flags.PVP, global));

        ProtectedRegion arena = region("arena", 0);
        arena.setFlag(Flags.PVP, ALLOW);
        assertEquals(new Answer(Question.FIGHT, true, Basis.FLAG, "arena", "pvp", null), ask(Question.FIGHT, Flags.PVP, global, arena));

        global.getMembers().addPlayer(UUID.randomUUID());
        assertEquals(by(Question.PLACE, false, Basis.STRANGER, "__global__"), ask(Question.PLACE, Flags.BLOCK_PLACE, global));
        global.getMembers().addPlayer(STEVE);
        assertEquals(by(Question.PLACE, true, Basis.MEMBER, "__global__"), ask(Question.PLACE, Flags.BLOCK_PLACE, global));
    }

    @Test
    void aRegionThatOnlyPassesFlagsOnProtectsNothing() {
        ProtectedRegion zone = region("zone", 0);
        zone.setFlag(Flags.PASSTHROUGH, ALLOW);

        assertEquals(Answer.of(Question.PLACE, true, Basis.NOTHING_HERE), ask(Question.PLACE, Flags.BLOCK_PLACE, null, zone));
    }

    /** Whatever regions there are: the one that is named must matter, and the answer must be WorldGuard's. */
    @Test
    void theNamedRegionAlwaysMatters() {
        Random random = new Random(7);
        for (int round = 0; round < 20_000; round++) {
            List<ProtectedRegion> regions = new ArrayList<>();
            for (int i = 0; i < random.nextInt(5); i++) {
                ProtectedRegion region = region("r" + i, random.nextInt(3));
                if (i > 0 && random.nextInt(4) == 0) {
                    setParent(region, regions.get(random.nextInt(i)));
                }
                decorate(random, region);
                regions.add(region);
            }
            GlobalProtectedRegion global = random.nextBoolean() ? null : new GlobalProtectedRegion("__global__");
            if (global != null) {
                decorate(random, global);
            }
            NormativeOrders.sort(regions);
            for (StateFlag flag : List.of(Flags.PVP, Flags.BLOCK_PLACE, Flags.CHEST_ACCESS)) {
                boolean allowed = allowed(regions, global, flag);
                Answer answer = new Decisions(regions, global, SUBJECT).explain(Question.PLACE, allowed, flag);
                assertEquals(allowed, answer.allowed());
                String about = "round " + round + ", " + flag.getName() + ": " + answer + " of " + described(regions, global);
                if (answer.basis() == Basis.NOTHING_HERE) {
                    assertTrue(allowed, about);
                    assertEquals(FlagValueCalculator.Result.NO_REGIONS, new FlagValueCalculator(regions, global).getMembership(SUBJECT), about);
                    assertNull(new FlagValueCalculator(regions, global).queryState(SUBJECT, flag), about);
                    continue;
                }
                ProtectedRegion named = "__global__".equals(answer.region()) ? global
                        : regions.stream().filter(region -> region.getId().equals(answer.region())).findFirst().orElse(null);
                assertTrue(named != null, about);
                if (answer.basis() == Basis.FLAG) {
                    StateFlag decides = answer.flag().equals("build") ? Flags.BUILD : flag;
                    assertEquals(allowed ? ALLOW : DENY, named.getFlag(decides), about);
                    assertNotDecidedWithout(regions, global, named, decides, flag, allowed, about);
                } else {
                    Association role = SUBJECT.getAssociation(Collections.singletonList(named));
                    assertEquals(allowed ? answer.basis().name() : "NON_MEMBER", role.name(), about);
                }
            }
        }
    }

    private static String described(List<ProtectedRegion> regions, ProtectedRegion global) {
        List<ProtectedRegion> all = new ArrayList<>(regions);
        if (global != null) {
            all.add(global);
        }
        return all.stream().map(region -> region.getId() + " (" + region.getPriority()
                + (region.getParent() == null ? "" : ", from " + region.getParent().getId())
                + (region.getOwners().contains(STEVE) ? ", owner" : region.getMembers().contains(STEVE) ? ", member" : "") + ") "
                + region.getFlags().entrySet().stream().map(flag -> flag.getKey().getName() + "=" + flag.getValue()).toList())
                .collect(Collectors.joining("; "));
    }

    /** Without the flag that is named, the answer is another one or another region gives the same. */
    private static void assertNotDecidedWithout(List<ProtectedRegion> regions, ProtectedRegion global, ProtectedRegion named,
                                                StateFlag decides, StateFlag asked, boolean allowed, String about) {
        StateFlag.State value = named.getFlag(decides);
        named.setFlag(decides, null);
        boolean changes = allowed(regions, global, asked) != allowed;
        Answer without = new Decisions(regions, global, SUBJECT).explain(Question.PLACE, allowed(regions, global, asked), asked);
        named.setFlag(decides, value);
        assertTrue(changes || !(named.getId().equals(without.region()) && decides.getName().equals(without.flag())), about + ", without it " + without);
    }

    private static void decorate(Random random, ProtectedRegion region) {
        if (random.nextInt(3) == 0) {
            (random.nextBoolean() ? region.getOwners() : region.getMembers()).addPlayer(STEVE);
        }
        for (StateFlag flag : Arrays.asList(Flags.PVP, Flags.BLOCK_PLACE, Flags.CHEST_ACCESS, Flags.BUILD, Flags.PASSTHROUGH)) {
            if (random.nextInt(4) == 0) {
                region.setFlag(flag, random.nextBoolean() ? ALLOW : DENY);
                if (flag.getRegionGroupFlag() != null && random.nextInt(3) == 0) {
                    region.setFlag(flag.getRegionGroupFlag(), RegionGroup.values()[random.nextInt(RegionGroup.values().length)]);
                }
            }
        }
    }

    private static void setParent(ProtectedRegion child, ProtectedRegion parent) {
        try {
            child.setParent(parent);
        } catch (ProtectedRegion.CircularInheritanceException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void worldGuardIsWhatIsAsked() {
        // Would the calculator go through the regions in another order, "the last change decides" would name a wrong one.
        ProtectedRegion low = region("low", 0);
        ProtectedRegion high = region("high", 9);
        low.setFlag(Flags.PVP, ALLOW);
        high.setFlag(Flags.PVP, DENY);
        assertEquals(DENY, new FlagValueCalculator(List.of(high, low), null).queryState(SUBJECT, Flags.PVP));
    }

    /** Groups only matter as far as they could make somebody more than they are by name. */
    @Test
    void groupsThatCouldMakeADifference() {
        ProtectedRegion street = region("street", 0);
        ProtectedRegion house = region("house", 0);
        setParent(house, street);
        assertFalse(Decisions.moreByGroup(house, Role.NONE));

        street.getMembers().addGroup("vip");
        assertTrue(Decisions.moreByGroup(house, Role.NONE));
        assertFalse(Decisions.moreByGroup(house, Role.MEMBER));

        street.getOwners().addGroup("staff");
        assertTrue(Decisions.moreByGroup(house, Role.MEMBER));
        assertFalse(Decisions.moreByGroup(house, Role.OWNER));
    }
}
