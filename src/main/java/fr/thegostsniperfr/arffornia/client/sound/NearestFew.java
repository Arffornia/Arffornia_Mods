package fr.thegostsniperfr.arffornia.client.sound;

import java.util.Collection;
import java.util.Comparator;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

/** Which of many sources are heard: the nearest ones. One already heard keeps its place until another is clearly nearer. */
final class NearestFew {
    private static final double CLEARLY = 2;

    private NearestFew() {
    }

    static <T> Set<T> of(Collection<T> all, ToDoubleFunction<T> distance, Predicate<T> isHeard, int most) {
        return all.stream().sorted(Comparator.comparingDouble(one -> distance.applyAsDouble(one) - (isHeard.test(one) ? CLEARLY : 0)))
                .limit(most).collect(Collectors.toSet());
    }
}
