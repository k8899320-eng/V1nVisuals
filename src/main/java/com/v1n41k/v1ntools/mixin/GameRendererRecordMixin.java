package com.v1n41k.v1ntools.mixin;

import com.v1n41k.v1ntools.cinema.CinemaCamera;
import com.v1n41k.v1ntools.record.Recorder;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderTickCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** После того как кадр полностью нарисован (мир + интерфейс) — отдаём его записи экрана. */
@Mixin(GameRenderer.class)
public class GameRendererRecordMixin {
	@Inject(method = "render", at = @At("HEAD"), require = 0)
	private void v1ntools$cinemaFrame(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
		CinemaCamera.onFrame(MinecraftClient.getInstance());
	}

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void v1ntools$captureFrame(RenderTickCounter tickCounter, boolean tick, CallbackInfo ci) {
		Recorder.onFrame(MinecraftClient.getInstance());
		com.v1n41k.v1ntools.record.CleanShot.onFrameEnd(MinecraftClient.getInstance());
	}
}
