package fr.thegostsniperfr.arffornia.block.spaceelevator;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NoyauLedgerRestartTest {
    private static final String CORE = "minecraft:heart_of_the_sea";

    private static NoyauLedger afterRestart(NoyauLedger ledger) {
        Tag saved = NoyauLedger.CODEC.encodeStart(NbtOps.INSTANCE, ledger.all()).getOrThrow();
        NoyauLedger loaded = new NoyauLedger();
        loaded.load(NoyauLedger.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow());
        return loaded;
    }

    /** The website may already have counted the batch: it ignores its id from then on, and whatever joined it would be lost. */
    @Test
    void itemsTakenAfterARestartGoInABatchOfTheirOwn() {
        NoyauLedger ledger = new NoyauLedger();
        ledger.add(1, CORE, 3, null);
        NoyauLedger.Batch sent = ledger.close().getFirst();

        NoyauLedger loaded = afterRestart(ledger);
        loaded.add(1, CORE, 2, null);

        assertEquals(List.of(3, 2), loaded.all().stream().map(batch -> batch.delivery().count()).toList());
        assertEquals(sent, loaded.all().getFirst());
    }
}
