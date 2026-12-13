package com.lowdragmc.lowdraglib2.gui.util;

import com.lowdragmc.lowdraglib2.LDLib2;
import lombok.experimental.UtilityClass;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

@UtilityClass
public class UISoundUtils {
    private static SoundPlayer soundPlayer = (sound, pitch, volume) -> { };

    public static void playButtonClickSound() {
        playSound(SoundEvents.UI_BUTTON_CLICK);
    }

    public static void playSound(Holder<SoundEvent> sound) {
        playSound(sound, 1f, 0.25F);
    }

    public static void playSound(Holder<SoundEvent> sound, float pitch) {
        playSound(sound, pitch, 0.25F);
    }

    public static void playSound(Holder<SoundEvent> sound, float pitch, float volume) {
        if (LDLib2.isClient()) {
            soundPlayer.play(sound, pitch, volume);
        }
    }

    public static void playSound(SoundEvent soundEvent) {
        playSound(Holder.direct(soundEvent));
    }

    public static void playSound(SoundEvent soundEvent, float pitch) {
        playSound(Holder.direct(soundEvent), pitch);
    }

    public static void playSound(SoundEvent soundEvent, float pitch, float volume) {
        playSound(Holder.direct(soundEvent), pitch, volume);
    }

    public static void setSoundPlayer(SoundPlayer soundPlayer) {
        UISoundUtils.soundPlayer = soundPlayer == null ? (sound, pitch, volume) -> { } : soundPlayer;
    }

    @FunctionalInterface
    public interface SoundPlayer {
        void play(Holder<SoundEvent> sound, float pitch, float volume);
    }
}
