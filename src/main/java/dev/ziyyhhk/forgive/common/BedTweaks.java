package dev.ziyyhhk.forgive.common;

import dev.ziyyhhk.forgive.Forgive;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BedItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Every bed becomes a RED bed, no matter which colour was crafted.
 * The placed blockstate is fixed on the server just after placement
 * (both halves), and the red bed textures shipped under
 * assets/minecraft/textures/{block,item/bed}/ make crafting previews red too.
 */
@Mod.EventBusSubscriber(modid = Forgive.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class BedTweaks {

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getItemStack().getItem() instanceof BedItem)) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        BlockPos placedPos = event.getPos().relative(event.getFace());
        serverLevel.getServer().execute(() -> recolorBed(serverLevel, placedPos));
        Forgive.LOGGER.debug("[Forgive] bed placed at {}, dye will be forgiven (made red)", placedPos);
    }

    private static void recolorBed(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof BedBlock)) {
            return;
        }
        level.setBlock(pos, state.setValue(BedBlock.COLOR, DyeColor.RED), 3);

        BlockPos otherPos;
        if (state.getValue(BedBlock.PART) == BedPart.HEAD) {
            otherPos = pos.relative(state.getValue(HorizontalDirectionalBlock.FACING).getOpposite());
        } else {
            otherPos = pos.relative(state.getValue(HorizontalDirectionalBlock.FACING));
        }
        BlockState other = level.getBlockState(otherPos);
        if (other.getBlock() instanceof BedBlock) {
            level.setBlock(otherPos, other.setValue(BedBlock.COLOR, DyeColor.RED), 3);
        }
    }
}
