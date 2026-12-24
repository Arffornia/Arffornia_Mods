package fr.thegostsniperfr.arffornia.gametest;

import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.EventHooks;

/** Create is a GameTest pack mod; its types stay out of the holder class, which also loads in runs without it. */
final class CreateContractScenarios {
    private CreateContractScenarios() {
    }

    private static void strikeZombie(GameTestHelper helper, ServerPlayer striker) {
        Zombie zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        zombie.hurt(helper.getLevel().damageSources().playerAttack(striker), 1000);
        helper.assertTrue(zombie.isDeadOrDying(), "setup: the zombie is dead");
    }

    /** A Deployer carries its owner's UUID: the owner is online and must gain nothing. */
    static void aDeployerMakesNoShare(GameTestHelper helper) {
        ServerPlayer owner = ContractGameTests.playerWith(helper, ContractGameTests.ZOMBIES, 100);
        DeployerFakePlayer deployer = new DeployerFakePlayer(helper.getLevel(), owner.getUUID());
        boolean sameName = deployer.getUUID().equals(owner.getUUID());
        strikeZombie(helper, deployer);
        long killedByMachine = ContractGameTests.counted(owner);
        strikeZombie(helper, owner);
        long killedByHand = ContractGameTests.counted(owner);
        ContractGameTests.close(helper, owner);

        ServerPlayer baker = ContractGameTests.playerWith(helper, ContractGameTests.BREAD, 100);
        EventHooks.firePlayerCraftingEvent(new DeployerFakePlayer(helper.getLevel(), baker.getUUID()), new ItemStack(Items.BREAD, 16),
                new TransientCraftingContainer(baker.inventoryMenu, 3, 3));
        long bakedByMachine = ContractGameTests.counted(baker);
        ContractGameTests.close(helper, baker);

        helper.assertTrue(sameName, "setup: the deployer goes by its owner's UUID");
        helper.assertTrue(killedByMachine == 0 && bakedByMachine == 0, "nothing for the owner, got " + killedByMachine + " zombies and " + bakedByMachine + " loaves");
        helper.assertTrue(killedByHand == 1, "their own blow counts, got " + killedByHand);
        helper.succeed();
    }
}
