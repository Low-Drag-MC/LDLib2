package com.lowdragmc.lowdraglib2.gui.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;

public final class UISoundPlayerClient {
    private static boolean installed;

    private UISoundPlayerClient() {
    }

    public static void installSharedHooks() {
        if (installed) {
            return;
        }
        UISoundUtils.setSoundPlayer(UISoundPlayerClient::play);
        installed = true;
    }

    private static void play(Holder<SoundEvent> sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }
}
