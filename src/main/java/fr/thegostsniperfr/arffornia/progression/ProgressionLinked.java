package fr.thegostsniperfr.arffornia.progression;

/** A block entity that belongs to the progression it was placed for. */
public interface ProgressionLinked {
    long linkedProgression();

    void linkToProgression(long progressionId);
}
