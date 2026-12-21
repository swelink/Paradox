package cc.swelink.events;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.LevelRenderState;

public record WorldRenderEvent(PoseStack pose, LevelRenderState state, SubmitNodeCollector collector) {
}
