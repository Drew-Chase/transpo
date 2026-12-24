package com.github.drewchase.fabric.transpo.common;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.MixinEnvironment;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Picks the mixins of the build that is going to start. Only the released jar needs this. */
public final class MixinPicker implements IMixinConfigPlugin {
    @Override
    public List<String> getMixins() {
        // Without a build there is nothing to change. The mod itself then says what is wrong.
        Builds.Entry build = Builds.find(Builds.entries());
        List<String> mixins = new ArrayList<>();
        if (build == null) return mixins;
        mixins.addAll(build.mixins());
        if (MixinEnvironment.getCurrentEnvironment().getSide() == MixinEnvironment.Side.CLIENT) mixins.addAll(build.clientMixins());
        return mixins;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
