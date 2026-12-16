package fr.thegostsniperfr.arffornia.client.multiblock;

import fr.thegostsniperfr.arffornia.block.spaceelevator.ElevatorPhases;

import java.util.List;

/**
 * Which build phase draws each top-level bone of the Space Elevator model, the same split as the part blocks
 * ({@code tools/elevator/layout.py}): pads, legs, deck, bay and core with the foundation; mast, rails, hoops, clamps,
 * field rings and the climber with the tower; crown and beacon last. A field ring {@code halo_<n>} also waits for the
 * team's stage {@code n} to open.
 */
public final class ElevatorModelParts {
    private record Rule(String prefix, int phase) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("burst", ElevatorPhases.CROWN),
            new Rule("crown", ElevatorPhases.CROWN),
            new Rule("rotor_", ElevatorPhases.TOWER),
            new Rule("halo_", ElevatorPhases.TOWER),
            new Rule("ring_", ElevatorPhases.TOWER),
            new Rule("climber", ElevatorPhases.TOWER),
            new Rule("rail_", ElevatorPhases.TOWER),
            new Rule("mast", ElevatorPhases.TOWER),
            new Rule("line_", ElevatorPhases.FOUNDATION),
            new Rule("portal", ElevatorPhases.FOUNDATION),
            new Rule("pod", ElevatorPhases.FOUNDATION),
            new Rule("deck", ElevatorPhases.FOUNDATION),
            new Rule("core", ElevatorPhases.FOUNDATION),
            new Rule("bay", ElevatorPhases.FOUNDATION),
            new Rule("leg_", ElevatorPhases.FOUNDATION));

    private static final String HALO = "halo_";

    private ElevatorModelParts() {
    }

    /** The phase that raises {@code topLevelBone}; an unknown bone is a model the mod does not know how to build. */
    public static int phaseOf(String topLevelBone) {
        for (Rule rule : RULES) {
            if (topLevelBone.startsWith(rule.prefix())) {
                return rule.phase();
            }
        }
        throw new IllegalArgumentException("no build phase for Space Elevator bone " + topLevelBone);
    }

    public static boolean isShown(String topLevelBone, int builtPhase, int openStage) {
        if (phaseOf(topLevelBone) > builtPhase) {
            return false;
        }
        if (topLevelBone.startsWith(HALO)) {
            return Integer.parseInt(topLevelBone.substring(HALO.length())) <= Math.max(1, openStage);
        }
        return true;
    }
}
