package com.oceanscenery.zenith.mixin.client;

import com.oceanscenery.zenith.mixin_extension.IZenithItemRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderState.class)
public class EntityRenderStateMixin implements IZenithItemRenderState {
    @Unique
    private boolean zenith$entityAllReturn;

    @Inject(method = "<init>",at = @At("TAIL"))
    private void zenith$init$tail(CallbackInfo ci){
    }

    @Override
    public boolean zenith$entityAllReturn() {
        return this.zenith$entityAllReturn;
    }

    @Override
    public void zenith$setEntityAllReturn(boolean value) {
        this.zenith$entityAllReturn = value;
    }
}
