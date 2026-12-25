package com.github.drewchase.fabric.transpo.platform;

import com.github.drewchase.fabric.transpo.client.TranspoClient;
import com.github.drewchase.fabric.transpo.common.Build;
import com.github.drewchase.fabric.transpo.registry.TranspoRegistries;
import org.jetbrains.annotations.Nullable;

public final class LoaderBuild implements Build {
    @Override
    public void start(@Nullable Object context) {
        TranspoRegistries.register();
    }

    @Override
    public void startClient() {
        TranspoClient.start();
    }

    @Override
    public Object configScreen(Object parent) {
        return ClientSetup.configScreen(parent);
    }
}
