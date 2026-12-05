package com.oceanscenery.zenith.mixin_extension;

import net.minecraft.client.renderer.entity.state.EntityRenderState;

public interface IZenithItemRenderState {
    boolean zenith$entityAllReturn();

    void zenith$setEntityAllReturn(boolean value);

    static IZenithItemRenderState of(EntityRenderState state) {
        return (IZenithItemRenderState) state;
    }
}
