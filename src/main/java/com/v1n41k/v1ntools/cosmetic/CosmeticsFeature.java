package com.v1n41k.v1ntools.cosmetic;

import com.v1n41k.v1ntools.skin.SkinService;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.PlayerEntityModel;
import net.minecraft.client.render.entity.state.PlayerEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;

/** Рисует шапку, ботинки, рюкзак/крылья и питомца на игроках с V1nVisuals. */
public class CosmeticsFeature extends FeatureRenderer<PlayerEntityRenderState, PlayerEntityModel> {

	/** Состояние игрока в окне предпросмотра «Скины и косметика». */
	public static volatile Object previewState;

	public CosmeticsFeature(FeatureRendererContext<PlayerEntityRenderState, PlayerEntityModel> context) {
		super(context);
	}

	@Override
	public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, PlayerEntityRenderState state,
	                   float limbAngle, float limbDistance) {
		if (state.invisible) return;
		MinecraftClient mc = MinecraftClient.getInstance();
		if (mc.world == null) return;
		Entity e = mc.world.getEntityById(state.id);
		if (!(e instanceof PlayerEntity player)) return;
		SkinService.Cosmetic c = SkinService.cosmeticsOf(player.getName().getString());
		if (c == null || c.isEmpty()) return;

		PlayerEntityModel model = getContextModel();
		model.setAngles(state);
		float t = state.age;
		Draw d = new Draw(queue, matrices, light);
		final float px = 1f / 16f;

		try {
			if (!c.hat().isEmpty() && state.equippedHeadStack.isEmpty()) {
				d.push();
				model.head.applyTransform(matrices);
				d.scale(px, px, px);
				Models.hat(d, c.hat(), t);
				d.pop();
			}
			if (!c.boots().isEmpty() && state.equippedFeetStack.isEmpty()) {
				d.push();
				model.rightLeg.applyTransform(matrices);
				d.scale(px, px, px);
				Models.boot(d, c.boots());
				d.pop();
				d.push();
				model.leftLeg.applyTransform(matrices);
				d.scale(px, px, px);
				Models.boot(d, c.boots());
				d.pop();
			}
			if (!c.back().isEmpty()) {
				d.push();
				model.body.applyTransform(matrices);
				d.scale(px, px, px);
				Models.back(d, c.back(), t, limbDistance);
				d.pop();
			}
			// в мире питомец ходит сам (Pets), здесь рисуем его только в окне предпросмотра
			if (!c.pet().isEmpty() && state == previewState) {
				d.push();
				d.scale(px, px, px);
				d.translate(-13f, 0, 5f);
				Models.pet(d, c.pet(), t, 0f, 0f);
				d.pop();
			}
		} finally {
			d.flush();
		}
	}
}
