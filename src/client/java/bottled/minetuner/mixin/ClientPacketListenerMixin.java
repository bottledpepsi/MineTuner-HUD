package bottled.minetuner.mixin;

import bottled.minetuner.MineTunerDataHolder;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerCombatKillPacket;
import net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket;
import net.minecraft.network.protocol.game.ClientboundSetSimulationDistancePacket;
import net.minecraft.network.protocol.game.ClientboundTickingStatePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {

    // require = 0: the tick-rate feature is non-essential, so if a Minecraft update renames
    // handleTickingState the injector is skipped instead of crashing the launch.
    @Inject(method = "handleTickingState", at = @At("TAIL"), require = 0)
    private void minetuner$onTickingState(ClientboundTickingStatePacket packet, CallbackInfo ci) {
        MineTunerDataHolder.tickRate = packet.tickRate();
    }

    @Inject(method = "handleLogin", at = @At("TAIL"), require = 0)
    private void minetuner$onLogin(ClientboundLoginPacket packet, CallbackInfo ci) {
        MineTunerDataHolder.serverViewDistance = packet.chunkRadius();
        MineTunerDataHolder.serverSimDistance = packet.simulationDistance();
    }

    @Inject(method = "handleSetChunkCacheRadius", at = @At("TAIL"), require = 0)
    private void minetuner$onSetChunkCacheRadius(ClientboundSetChunkCacheRadiusPacket packet, CallbackInfo ci) {
        MineTunerDataHolder.serverViewDistance = packet.getRadius();
    }

    @Inject(method = "handleSetSimulationDistance", at = @At("TAIL"), require = 0)
    private void minetuner$onSetSimulationDistance(ClientboundSetSimulationDistancePacket packet, CallbackInfo ci) {
        MineTunerDataHolder.serverSimDistance = packet.simulationDistance();
    }

    @Inject(method = "handlePlayerCombatKill", at = @At("TAIL"), require = 0)
    private void minetuner$onPlayerCombatKill(ClientboundPlayerCombatKillPacket packet, CallbackInfo ci) {
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null && packet.playerId() == player.getId()) MineTunerDataHolder.deathsSession++;
    }
}
